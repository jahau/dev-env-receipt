package devenvreceipt

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CliTest {
    private val snapshotA = listOf("snapshot", "--project", "examples/demo-project-a", "--label", "machine-a")

    @Test
    fun `help, version and probe list`() {
        assertEquals(Cli.OK, runCli(listOf("--help")).code)
        assertTrue("Usage:" in runCli(listOf("--help")).out)
        assertEquals("dev-env-receipt 0.1.0\n", runCli(listOf("--version")).out)
        val probes = runCli(listOf("probes")).out.lines().filter { it.isNotBlank() }
        assertEquals(Probes.ALL.map { it.id }, probes.map { it.substringBefore(' ') })
    }

    @Test
    fun `snapshot output is deterministic and redacts paths by default`() {
        val first = runCli(snapshotA)
        val second = runCli(snapshotA)
        assertEquals(Cli.OK, first.code, first.err)
        assertEquals(first.out, second.out)
        for (secret in listOf("/home/dev", "sdkman", repoRoot.toString(), repoRoot.toString().replace('\\', '/'), "/opt/fake")) {
            assertTrue(secret !in first.out, "snapshot leaks '$secret'")
        }
        val s = Codec.decodeSnapshot(first.out)
        assertEquals(true, s.privacy.pathsRedacted)
        assertEquals(null, s.runtime.javaHome)
        assertEquals(null, s.projectFiles.root)
        assertTrue(s.probes.all { it.executable == null })
    }

    @Test
    fun `include-paths shows paths with the home directory abbreviated`() {
        val s = Codec.decodeSnapshot(runCli(snapshotA + "--include-paths").out)
        assertEquals(false, s.privacy.pathsRedacted)
        assertEquals("~/.sdkman/candidates/java/21.0.5-tem", s.runtime.javaHome)
        assertEquals("/opt/fake/bin/git", s.probes.single { it.id == "git" }.executable?.replace('\\', '/'))
    }

    @Test
    fun `environment variable values are never captured`() {
        val path = System.getenv("PATH").orEmpty()
        val out = runCli(snapshotA + "--include-paths").out
        assertTrue(path.length < 5 || path !in out)
        assertTrue("PATH" !in out && "HOME" !in out)
    }

    @Test
    fun `probe selection`() {
        val s = Codec.decodeSnapshot(runCli(snapshotA + listOf("--probe", "node", "--probe", "git", "--probe", "node")).out)
        assertEquals(listOf("git", "node"), s.probes.map { it.id })
        assertEquals(emptyList(), Codec.decodeSnapshot(runCli(snapshotA + "--no-probes").out).probes)
    }

    @Test
    fun `markdown snapshot`() {
        val md = runCli(snapshotA + listOf("--format", "markdown")).out
        assertTrue(md.startsWith("# Development environment receipt\n"))
        assertTrue("| node | found | 20.11.1 |  |" in md, md)
        assertTrue("Environment-variable values are never captured." in md)
    }

    @Test
    fun `usage errors exit 2`() {
        val cases = listOf(
            emptyList(), listOf("bogus"), listOf("snapshot", "extra"), listOf("snapshot", "--format", "xml"),
            listOf("snapshot", "--probe", "nope"), listOf("snapshot", "--probe", "git", "--no-probes"),
            listOf("snapshot", "--timeout-ms", "10"), listOf("snapshot", "--timeout-ms", "abc"),
            listOf("snapshot", "--label", ""), listOf("snapshot", "--label", "x".repeat(65)), listOf("snapshot", "--label", "a\nb"),
            listOf("snapshot", "--project", "does-not-exist"), listOf("snapshot", "--file", "../outside"),
            listOf("snapshot", "--format", "json", "--format", "markdown"), listOf("snapshot", "--no-probes=1"),
            listOf("diff", "one.json"), listOf("diff", "a", "b", "--format", "html"), listOf("probes", "x"), listOf("schema"), listOf("schema", "x"),
            listOf("compat", "one.json"), listOf("compat", "a", "b", "--format", "html"), listOf("compat", "a", "b", "--fail-on", "changes"),
            listOf("compat", "a", "b", "--fail-on-changes"), listOf("compat", "a", "b", "--rules", "x", "--rules", "y"),
            listOf("compat", "examples/machine-a.json", "examples/machine-b.json", "--rules", "missing-rules.json"),
        )
        for (args in cases) {
            val r = runCli(args)
            assertEquals(Cli.USAGE, r.code, "args $args")
            assertTrue(r.err.startsWith("error: "), "args $args: ${r.err}")
            assertEquals("", r.out, "args $args")
        }
    }

    @Test
    fun `refuses to overwrite output unless forced`() = withTempDir { dir ->
        val target = dir.resolve("receipt.json")
        assertEquals(Cli.OK, runCli(snapshotA + listOf("--output", target.toString())).code)
        val before = Files.readString(target)
        val again = runCli(listOf("snapshot", "--project", "examples/demo-project-b", "--output", target.toString()))
        assertEquals(Cli.USAGE, again.code)
        assertTrue("already exists; use --force" in again.err)
        assertEquals(before, Files.readString(target))
        assertEquals(Cli.OK, runCli(listOf("snapshot", "--project", "examples/demo-project-b", "--output", target.toString(), "--force")).code)
        assertTrue(Files.readString(target) != before)
        assertEquals(listOf("receipt.json"), Files.list(dir).use { s -> s.map { it.fileName.toString() }.toList() }, "no temporary files left behind")
    }

    @Test
    fun `diff exit codes and malformed input`() = withTempDir { dir ->
        val a = dir.write("a.json", runCli(snapshotA).out)
        val b = dir.write("b.json", runCli(listOf("snapshot", "--project", "examples/demo-project-b"), MAC_MACHINE).out)
        assertEquals(Cli.OK, runCli(listOf("diff", a.toString(), b.toString())).code)
        assertEquals(Cli.CHANGES, runCli(listOf("diff", a.toString(), b.toString(), "--fail-on-changes")).code)
        assertEquals(Cli.OK, runCli(listOf("diff", a.toString(), a.toString(), "--fail-on-changes")).code)
        val broken = dir.write("broken.json", "{\"schema_version\": \"1.0\"")
        val r = runCli(listOf("diff", a.toString(), broken.toString()))
        assertEquals(Cli.USAGE, r.code)
        assertTrue(r.err.startsWith("error: broken.json is not a dev-env-receipt snapshot"), r.err)
    }

    @Test
    fun `schema command prints the bundled schemas`() {
        val snapshot = runCli(listOf("schema", "snapshot")).out
        assertEquals(Files.readString(repoRoot.resolve("schemas/snapshot-v1.schema.json")).replace("\r\n", "\n"), snapshot)
        assertTrue("\"title\": \"dev-env-receipt diff report\"" in runCli(listOf("schema", "diff")).out)
        assertTrue("\"title\": \"dev-env-receipt compatibility report\"" in runCli(listOf("schema", "compat")).out)
        assertTrue("\"title\": \"dev-env-receipt compatibility rules\"" in runCli(listOf("schema", "compat-rules")).out)
    }
}
