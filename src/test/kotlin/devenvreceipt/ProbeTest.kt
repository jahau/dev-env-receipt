package devenvreceipt

import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProbeTest {
    private fun parse(id: String, output: String) = Probes.parseVersion(Probes.BY_ID.getValue(id), output)

    @Test
    fun `parses real-world version outputs`() {
        assertEquals("2.47.1.windows.2", parse("git", "git version 2.47.1.windows.2\n"))
        assertEquals("21.0.5", parse("java", "openjdk version \"21.0.5\" 2024-10-15 LTS\nOpenJDK Runtime Environment\n"))
        assertEquals("1.8.0_392", parse("java", "java version \"1.8.0_392\"\nJava(TM) SE Runtime Environment\n"))
        assertEquals("21.0.5", parse("java", "Picked up JAVA_TOOL_OPTIONS: -Dfoo=bar\nopenjdk version \"21.0.5\"\n"))
        assertEquals("17.0.9", parse("javac", "javac 17.0.9\r\n"))
        assertEquals("20.11.1", parse("node", "v20.11.1\n"))
        assertEquals("10.2.4", parse("npm", "10.2.4\n"))
        assertEquals("10.0.100", parse("dotnet", "10.0.100\n"))
        assertEquals("1.23.4", parse("go", "go version go1.23.4 linux/amd64\n"))
        assertEquals("9.9.3", parse("gradle", "\n----\nGradle 9.9.3\n----\nKotlin: 2.4.21\n"))
        assertEquals("3.9.9", parse("mvn", "Apache Maven 3.9.9 (8e8579a9e76f7d015ee5ec7bfcdc97d260186937)\n"))
        assertEquals("27.3.1", parse("docker", "Docker version 27.3.1, build ce12230\n"))
        assertEquals("3.12.3", parse("python3", "Python 3.12.3\n"))
        assertEquals("8.3.14", parse("php", "PHP 8.3.14 (cli) (built: Nov 19 2024)\n"))
        assertEquals("3.3.6", parse("ruby", "ruby 3.3.6 (2024-11-05 revision 75015d4c1f) [x86_64-linux]\n"))
        assertEquals("1.83.0", parse("rustc", "rustc 1.83.0 (90b35a623 2024-11-26)\n"))
        assertEquals("1.83.0", parse("cargo", "cargo 1.83.0 (5ffbef321 2024-10-29)\n"))
        assertEquals("2.1.0", parse("kotlinc", "info: kotlinc-jvm 2.1.0 (JRE 21.0.5+11-LTS)\n"))
    }

    @Test
    fun `keeps only the version, never surrounding output`() {
        // A hostile or chatty tool cannot smuggle paths, secrets or markup into the snapshot.
        assertEquals("1.2.3", parse("node", "v1.2.3\n"))
        assertNull(parse("node", "v1.2.3 /home/alice/.secret-token=abc\n"))
        assertEquals("1.0", parse("git", "git version 1.0;rm -rf /\n"))
        assertEquals("1", parse("rustc", "rustc 1|<script>\n"))
        assertNull(parse("npm", "npm warn config\n"))
        assertNull(parse("java", "Error: could not find java.dll\n"))
    }

    @Test
    fun `overlong version tokens are rejected rather than truncated`() {
        assertNull(parse("npm", "1" + "2".repeat(100) + "\n"))
        assertNull(parse("cargo", "cargo 1" + "2".repeat(100)))
        assertEquals("1" + "2".repeat(63), parse("cargo", "cargo 1" + "2".repeat(63)))
    }

    @Test
    fun `probes are sorted and ids are unique`() {
        assertEquals(Probes.ALL.map { it.id }.sorted(), Probes.ALL.map { it.id })
        assertEquals(Probes.ALL.size, Probes.BY_ID.size)
    }

    @Test
    fun `classifies every outcome`() {
        val results = Probes.runAll(
            Probes.ALL, FakeResolver(LINUX_MACHINE.outcomes.keys + "php"), FakeRunner(LINUX_MACHINE.outcomes + ("php" to completed("unexpected\n"))),
            Duration.ofMillis(500), PathRedactor(includePaths = false, home = null),
        ).associateBy { it.id }
        assertEquals(ProbeResult(id = "git", status = "found", version = "2.47.1", executable = null, detail = null), results["git"])
        assertEquals("timeout", results.getValue("docker").status)
        assertEquals("no answer within 500 ms", results.getValue("docker").detail)
        assertEquals("error", results.getValue("go").status)
        assertEquals("exit code 2", results.getValue("go").detail)
        assertEquals("unparsed", results.getValue("php").status)
        assertEquals(ProbeResult("ruby", "not-found", null, null, null), results["ruby"])
        assertTrue(results.values.none { it.detail?.contains("/home/dev") == true }, "raw output must not leak into details")
    }

    @Test
    fun `start failures are errors and include-paths shows the executable`() {
        val runner = ProbeRunner { _, _, _ -> ProbeOutcome.FailedToStart("IOException") }
        val result = Probes.runAll(listOf(Probes.BY_ID.getValue("git")), FakeResolver(setOf("git")), runner, Duration.ofSeconds(1),
            PathRedactor(includePaths = true, home = "/opt")).single()
        assertEquals(ProbeResult("git", "error", null, "~/fake/bin/git", "could not start: IOException"), result.copy(executable = result.executable?.replace('\\', '/')))
    }

    @Test
    fun `runs probes with fixed arguments in id order`() {
        val runner = FakeRunner(LINUX_MACHINE.outcomes)
        Probes.runAll(Probes.ALL.reversed(), FakeResolver(setOf("node", "git")), runner, Duration.ofSeconds(1), PathRedactor(false, null))
        assertEquals(listOf("git" to listOf("--version"), "node" to listOf("--version")), runner.calls)
    }
}
