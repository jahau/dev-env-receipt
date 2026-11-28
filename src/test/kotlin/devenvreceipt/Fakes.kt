package devenvreceipt

import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

val repoRoot: Path = Path.of(System.getProperty("devenvreceipt.repoRoot") ?: ".").toAbsolutePath().normalize()

/** Pretends the given tools are installed at /opt/fake/bin/NAME. */
class FakeResolver(private val installed: Set<String>) : ExecutableResolver {
    override fun resolve(name: String): Path? = if (name in installed) Path.of("/opt/fake/bin", name) else null
}

/** Returns scripted outcomes by executable name and records every call. */
class FakeRunner(private val outcomes: Map<String, ProbeOutcome>) : ProbeRunner {
    val calls = mutableListOf<Pair<String, List<String>>>()

    override fun run(executable: Path, args: List<String>, timeout: Duration): ProbeOutcome {
        val name = executable.fileName.toString()
        calls += name to args
        return outcomes[name] ?: ProbeOutcome.Completed(127, "")
    }
}

fun completed(output: String, exit: Int = 0) = ProbeOutcome.Completed(exit, output)

/** A fake machine: system properties plus scripted probe outputs. */
data class Machine(val properties: Map<String, String>, val outcomes: Map<String, ProbeOutcome>) {
    val platform = PlatformSource { properties[it] }
}

val LINUX_MACHINE = Machine(
    mapOf(
        "os.name" to "Linux", "os.version" to "6.8.0-synthetic", "os.arch" to "amd64",
        "java.version" to "21.0.5", "java.vendor" to "Eclipse Adoptium", "java.home" to "/home/dev/.sdkman/candidates/java/21.0.5-tem",
    ),
    mapOf(
        "git" to completed("git version 2.47.1\n"),
        "java" to completed("openjdk version \"21.0.5\" 2024-10-15 LTS\nOpenJDK Runtime Environment Temurin-21.0.5+11 (build 21.0.5+11-LTS)\n"),
        "javac" to completed("javac 21.0.5\n"),
        "node" to completed("v20.11.1\n"),
        "npm" to completed("10.2.4\n"),
        "python3" to completed("Python 3.12.3\n"),
        "docker" to ProbeOutcome.TimedOut,
        "go" to completed("go: cannot find GOROOT directory: /home/dev/go-missing\n", exit = 2),
    ),
)

val MAC_MACHINE = Machine(
    mapOf(
        "os.name" to "Mac OS X", "os.version" to "15.1", "os.arch" to "aarch64",
        "java.version" to "21.0.6", "java.vendor" to "Azul Systems, Inc.", "java.home" to "/Users/dev/Library/Java/zulu-21",
    ),
    mapOf(
        "git" to completed("git version 2.47.1\n"),
        "java" to completed("openjdk version \"21.0.6\" 2025-01-21 LTS\nOpenJDK Runtime Environment Zulu21.40+17-CA (build 21.0.6+7-LTS)\n"),
        "javac" to completed("javac 21.0.6\n"),
        "node" to completed("v22.3.0\n"),
        "npm" to completed("10.8.1\n"),
        "python3" to completed("Python 3.13.0\n"),
        "gradle" to completed("\n------------------------------------------------------------\nGradle 9.9.3\n------------------------------------------------------------\n"),
        "docker" to completed("Docker version 27.3.1, build ce12230\n"),
        "go" to completed("go version go1.23.4 darwin/arm64\n"),
    ),
)

class Captured(val code: Int, val out: String, val err: String)

fun runCli(
    args: List<String>,
    machine: Machine = LINUX_MACHINE,
    workingDirectory: Path = repoRoot,
    home: String? = "/home/dev",
    runner: ProbeRunner = FakeRunner(machine.outcomes),
): Captured {
    val out = ByteArrayOutputStream()
    val err = ByteArrayOutputStream()
    val ctx = Context(
        out = PrintStream(out, true, Charsets.UTF_8),
        err = PrintStream(err, true, Charsets.UTF_8),
        workingDirectory = workingDirectory,
        resolver = FakeResolver(machine.outcomes.keys),
        runner = runner,
        platform = machine.platform,
        home = home,
    )
    val code = Cli.run(args, ctx)
    return Captured(code, out.toString(Charsets.UTF_8), err.toString(Charsets.UTF_8))
}

/** A temporary directory deleted after [block]. */
fun <T> withTempDir(block: (Path) -> T): T {
    val dir = Files.createTempDirectory("der-test")
    try {
        return block(dir)
    } finally {
        dir.toFile().walkBottomUp().forEach { it.delete() }
    }
}

fun Path.write(relative: String, text: String): Path = writeBytes(relative, text.toByteArray(Charsets.UTF_8))

fun Path.writeBytes(relative: String, bytes: ByteArray): Path {
    val file = resolve(relative)
    Files.createDirectories(file.parent)
    Files.write(file, bytes)
    return file
}

val isWindows: Boolean = System.getProperty("os.name").startsWith("Windows")
