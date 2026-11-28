package devenvreceipt

import java.time.Duration

/**
 * An allowlisted version probe: a fixed executable name, fixed arguments and a pattern that
 * extracts only a version number from the output. Nothing else from the output is kept.
 */
data class ProbeSpec(
    val id: String,
    val executable: String,
    val args: List<String>,
    val pattern: Regex,
    val description: String,
)

/** Captured output of a probe process, already truncated to [ProbeRunner.MAX_OUTPUT_BYTES]. */
sealed interface ProbeOutcome {
    data class Completed(val exitCode: Int, val output: String) : ProbeOutcome
    data object TimedOut : ProbeOutcome
    data class FailedToStart(val reason: String) : ProbeOutcome
}

fun interface ProbeRunner {
    fun run(executable: java.nio.file.Path, args: List<String>, timeout: Duration): ProbeOutcome

    companion object {
        const val MAX_OUTPUT_BYTES = 64 * 1024
    }
}

object Probes {
    // A version starts with a digit and uses a small, safe alphabet; at most 64 characters. The
    // lookahead rejects longer tokens instead of silently truncating them.
    private const val V = "([0-9][0-9A-Za-z.+_-]{0,63})(?![0-9A-Za-z.+_-])"

    private fun spec(id: String, executable: String, args: List<String>, pattern: String, description: String) =
        ProbeSpec(id, executable, args, Regex(pattern, RegexOption.MULTILINE), description)

    /** Supported probes, sorted by id. Adding a probe is a code change reviewed like any other. */
    val ALL: List<ProbeSpec> = listOf(
        spec("cargo", "cargo", listOf("--version"), "^cargo $V", "Rust package manager"),
        spec("docker", "docker", listOf("--version"), "^Docker version $V", "Docker CLI (client version only)"),
        spec("dotnet", "dotnet", listOf("--version"), "^$V\\s*$", ".NET SDK"),
        spec("git", "git", listOf("--version"), "^git version $V", "Git"),
        spec("go", "go", listOf("version"), "^go version go$V", "Go toolchain"),
        spec("gradle", "gradle", listOf("--version"), "^Gradle $V", "Gradle on PATH (never a project wrapper)"),
        spec("java", "java", listOf("-version"), "version \"$V\"", "Java runtime on PATH"),
        spec("javac", "javac", listOf("-version"), "^javac $V", "Java compiler"),
        spec("kotlinc", "kotlinc", listOf("-version"), "kotlinc-jvm $V", "Kotlin compiler"),
        spec("mvn", "mvn", listOf("--version"), "^Apache Maven $V", "Maven"),
        spec("node", "node", listOf("--version"), "^v$V\\s*$", "Node.js"),
        spec("npm", "npm", listOf("--version"), "^$V\\s*$", "npm"),
        spec("php", "php", listOf("--version"), "^PHP $V", "PHP CLI"),
        spec("python", "python", listOf("--version"), "^Python $V", "Python (python)"),
        spec("python3", "python3", listOf("--version"), "^Python $V", "Python (python3)"),
        spec("ruby", "ruby", listOf("--version"), "^ruby $V", "Ruby"),
        spec("rustc", "rustc", listOf("--version"), "^rustc $V", "Rust compiler"),
    ).sortedBy { it.id }

    val BY_ID: Map<String, ProbeSpec> = ALL.associateBy { it.id }

    /** Extracts the version from probe output, or null. Only the first match's group is used. */
    fun parseVersion(spec: ProbeSpec, output: String): String? =
        spec.pattern.find(output)?.groupValues?.get(1)?.trimEnd('.', '-', '_', '+')?.takeIf { it.isNotEmpty() }

    /**
     * Runs the selected probes in id order. A probe whose executable is not found on PATH is
     * reported as not found; nothing is installed or downloaded.
     */
    fun runAll(
        specs: List<ProbeSpec>,
        resolver: ExecutableResolver,
        runner: ProbeRunner,
        timeout: Duration,
        paths: PathRedactor,
    ): List<ProbeResult> = specs.sortedBy { it.id }.map { spec ->
        val executable = resolver.resolve(spec.executable)
            ?: return@map ProbeResult(spec.id, ProbeResult.NOT_FOUND, null, null, null)
        val shownPath = paths.show(executable)
        when (val outcome = runner.run(executable, spec.args, timeout)) {
            is ProbeOutcome.TimedOut ->
                ProbeResult(spec.id, ProbeResult.TIMEOUT, null, shownPath, "no answer within ${timeout.toMillis()} ms")
            is ProbeOutcome.FailedToStart ->
                ProbeResult(spec.id, ProbeResult.ERROR, null, shownPath, "could not start: ${outcome.reason}")
            is ProbeOutcome.Completed -> {
                val version = parseVersion(spec, outcome.output)
                when {
                    version != null -> ProbeResult(spec.id, ProbeResult.FOUND, version, shownPath, null)
                    outcome.exitCode != 0 -> ProbeResult(spec.id, ProbeResult.ERROR, null, shownPath, "exit code ${outcome.exitCode}")
                    else -> ProbeResult(spec.id, ProbeResult.UNPARSED, null, shownPath, "no version number in the output")
                }
            }
        }
    }
}
