package devenvreceipt

import java.nio.file.Files
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * End-to-end `compat` runs over the fixtures in src/test/fixtures/compat, compared with the
 * committed expected reports. Regenerate them with scripts/update-examples.sh.
 *
 * receipts/v0.1.0-machine-*.json are byte-for-byte the receipts published with release v0.1.0
 * (snapshot schema 1.0); the other receipts are derived from them by hand.
 */
class CompatFixturesTest {
    private val update = System.getenv("UPDATE_EXAMPLES") == "1"
    private val dir = "src/test/fixtures/compat"

    private class Case(val name: String, val left: String, val right: String, val rules: String?)

    private val cases = listOf(
        Case("platform-differences", "v0.1.0-machine-a", "v0.1.0-machine-b", "team"),
        Case("version-ranges-and-missing-tools", "v0.1.0-machine-a", "node18-no-git", "team"),
        Case("windows-x86", "v0.1.0-machine-a", "windows-x86", "team"),
        Case("no-rules", "v0.1.0-machine-a", "v0.1.0-machine-b", null),
        Case("older-and-newer-schema", "v0.1.0-machine-a", "newer-minor-1.4", "team"),
        Case("redaction", "v0.1.0-machine-a", "sensitive-include-paths", "team"),
    )

    private fun args(c: Case, format: String) = listOf("compat", "$dir/receipts/${c.left}.json", "$dir/receipts/${c.right}.json", "--format", format) +
        (c.rules?.let { listOf("--rules", "$dir/rules/$it.json") } ?: emptyList())

    private fun check(name: String, actual: String) {
        val file = repoRoot.resolve("$dir/expected/$name")
        if (update) Files.writeString(file, actual)
        assertEquals(Files.readString(file).replace("\r\n", "\n"), actual, "$dir/expected/$name is stale; run scripts/update-examples.sh")
    }

    @Test
    fun `expected reports are current`() {
        for (c in cases) {
            for ((format, ext) in listOf("json" to "json", "markdown" to "md")) {
                val r = runCli(args(c, format))
                assertEquals(Cli.OK, r.code, "${c.name}: ${r.err}")
                check("${c.name}.$ext", r.out)
            }
        }
    }

    @Test
    fun `fail-on exit codes`() {
        val incompatible = args(cases[1], "json")
        assertEquals(Cli.CHANGES, runCli(incompatible + listOf("--fail-on", "incompatible")).code)
        val noRules = args(cases[3], "json")
        assertEquals(Cli.OK, runCli(noRules + listOf("--fail-on", "incompatible")).code, "unknown differences never fail an incompatible gate")
        assertEquals(Cli.OK, runCli(noRules + listOf("--fail-on", "potentially-incompatible")).code)
        assertEquals(Cli.CHANGES, runCli(noRules + listOf("--fail-on", "unknown")).code)
        // Identical receipts: no differences, but machine-a's docker probe timed out, so the docker
        // rule cannot be checked and is unknown even though nothing differs.
        val same = listOf("compat", "$dir/receipts/v0.1.0-machine-a.json", "$dir/receipts/v0.1.0-machine-a.json", "--rules", "$dir/rules/team.json", "--fail-on")
        assertEquals(Cli.OK, runCli(same + "potentially-incompatible").code)
        assertEquals(Cli.CHANGES, runCli(same + "unknown").code)
    }

    @Test
    fun `malformed receipts are rejected with exit code 2`() {
        val expected = mapOf(
            "truncated.json" to "is not a dev-env-receipt snapshot",
            "schema-2.0.json" to "unsupported schema_version '2.0'",
            "found-without-version.json" to "version must be set exactly when status is found",
            "unknown-probe-status.json" to "unknown status 'installed'",
            "diff-report-not-a-receipt.json" to "is not a dev-env-receipt snapshot",
        )
        val files = repoRoot.resolve("$dir/malformed-receipts").listDirectoryEntries().map { it.name }.sorted()
        assertEquals(expected.keys.sorted(), files)
        for ((file, message) in expected) {
            val r = runCli(listOf("compat", "$dir/receipts/v0.1.0-machine-a.json", "$dir/malformed-receipts/$file", "--rules", "$dir/rules/team.json"))
            assertEquals(Cli.USAGE, r.code, file)
            assertEquals("", r.out, file)
            assertTrue(r.err.startsWith("error: $file") && message in r.err, "$file: ${r.err}")
        }
    }

    @Test
    fun `malformed rules are rejected with exit code 2`() {
        val expected = mapOf(
            "unknown-property.json" to "is not a dev-env-receipt rules file",
            "invalid-range.json" to "invalid version range '^20.1'",
            "duplicate-id.json" to "rule 'node': id appears twice",
            "schema-2.0.json" to "unsupported schema_version '2.0'",
            "check-not-allowed-for-section.json" to "versions applies only to",
            "no-check.json" to "has no check",
            "unknown-severity.json" to "severity must be",
            "file-outside-project.json" to "may not leave the project directory",
            "not-json.json" to "is not a dev-env-receipt rules file",
        )
        val files = repoRoot.resolve("$dir/malformed-rules").listDirectoryEntries().map { it.name }.sorted()
        assertEquals(expected.keys.sorted(), files)
        for ((file, message) in expected) {
            val r = runCli(listOf("compat", "$dir/receipts/v0.1.0-machine-a.json", "$dir/receipts/v0.1.0-machine-b.json", "--rules", "$dir/malformed-rules/$file"))
            assertEquals(Cli.USAGE, r.code, file)
            assertTrue(r.err.startsWith("error: $file") && message in r.err, "$file: ${r.err}")
        }
    }

    @Test
    fun `v0_1_0 receipts are unchanged release artefacts`() {
        // Pins the fixture bytes to the files published in the v0.1.0 tag (examples/machine-*.json).
        fun sha(name: String) = java.util.HexFormat.of().formatHex(
            java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(repoRoot.resolve("$dir/receipts/$name"))),
        )
        assertEquals("94c0462aa6a095b28932e2264479bf810ba0a4a67f3c2ebb3b36a6e836c27218", sha("v0.1.0-machine-a.json"))
        assertEquals("1.0", Codec.readSnapshot(repoRoot.resolve("$dir/receipts/v0.1.0-machine-b.json")).schemaVersion)
    }
}
