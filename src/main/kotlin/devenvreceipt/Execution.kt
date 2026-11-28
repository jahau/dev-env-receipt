package devenvreceipt

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.TimeUnit
import kotlin.io.path.deleteIfExists

/** Finds an allowlisted executable on PATH. */
fun interface ExecutableResolver {
    fun resolve(name: String): Path?
}

/**
 * Looks up executables in the PATH directories only. Relative PATH entries (such as "." or an
 * empty entry) are ignored, so nothing is ever run from the project or current directory. On
 * Windows only `NAME.exe` is considered: `.bat`/`.cmd` launchers would run through cmd.exe.
 * The PATH value itself is used for the lookup and never recorded.
 */
class PathExecutableResolver(
    private val pathValue: String?,
    private val windows: Boolean,
) : ExecutableResolver {
    override fun resolve(name: String): Path? {
        val candidates = if (windows) listOf("$name.exe") else listOf(name)
        for (entry in (pathValue ?: return null).split(File.pathSeparatorChar)) {
            if (entry.isBlank()) continue
            val dir = try {
                Path.of(entry.trim().removeSurrounding("\""))
            } catch (_: java.nio.file.InvalidPathException) {
                continue
            }
            if (!dir.isAbsolute) continue
            for (candidate in candidates) {
                val file = dir.resolve(candidate)
                if (Files.isRegularFile(file) && (windows || Files.isExecutable(file))) return file
            }
        }
        return null
    }

    companion object {
        fun fromEnvironment(): PathExecutableResolver =
            PathExecutableResolver(System.getenv("PATH"), System.getProperty("os.name").startsWith("Windows"))
    }
}

/**
 * Runs a probe directly (never through a shell) in an empty temporary working directory, so
 * project-local configuration, version-manager shims and scripts in the project are not involved.
 * Standard input is closed, output is capped and the process tree is killed on timeout.
 */
class ProcessProbeRunner : ProbeRunner {
    override fun run(executable: Path, args: List<String>, timeout: Duration): ProbeOutcome {
        val workDir = Files.createTempDirectory("dev-env-receipt-probe")
        try {
            val process = try {
                ProcessBuilder(listOf(executable.toString()) + args)
                    .directory(workDir.toFile())
                    .redirectErrorStream(true)
                    .redirectInput(ProcessBuilder.Redirect.from(nullDevice()))
                    .start()
            } catch (e: java.io.IOException) {
                return ProbeOutcome.FailedToStart(e.javaClass.simpleName)
            }
            val buffer = ByteArrayOutputStream()
            val reader = Thread {
                process.inputStream.use { input ->
                    val chunk = ByteArray(8192)
                    while (true) {
                        val n = try { input.read(chunk) } catch (_: java.io.IOException) { -1 }
                        if (n < 0) break
                        synchronized(buffer) {
                            val room = ProbeRunner.MAX_OUTPUT_BYTES - buffer.size()
                            if (room > 0) buffer.write(chunk, 0, minOf(n, room))
                        }
                    }
                }
            }.apply { isDaemon = true; start() }

            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.descendants().forEach { it.destroyForcibly() }
                process.destroyForcibly()
                process.waitFor(2, TimeUnit.SECONDS)
                return ProbeOutcome.TimedOut
            }
            reader.join(2000)
            val text = synchronized(buffer) { buffer.toString(Charsets.UTF_8) }
            return ProbeOutcome.Completed(process.exitValue(), text)
        } finally {
            // Best effort: a killed process may still hold the directory for a moment on Windows,
            // and a probe may have written into it.
            try {
                workDir.toFile().walkBottomUp().forEach { it.delete() }
                workDir.deleteIfExists()
            } catch (_: java.io.IOException) {
            }
        }
    }

    private fun nullDevice(): File =
        File(if (System.getProperty("os.name").startsWith("Windows")) "NUL" else "/dev/null")
}
