package devenvreceipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Classification behaviour of [Compatibility] on the fixtures in src/test/fixtures/compat. */
class CompatTest {
    private val fixtures = repoRoot.resolve("src/test/fixtures/compat")
    private fun receipt(name: String) = Codec.readSnapshot(fixtures.resolve("receipts/$name.json"))
    private val team by lazy { Codec.readRules(fixtures.resolve("rules/team.json")) }
    private val a by lazy { receipt("v0.1.0-machine-a") }
    private val b by lazy { receipt("v0.1.0-machine-b") }

    private fun rules(vararg rules: CompatRule) = RuleSet("1.0", rules.toList(), null)

    private fun CompatReport.find(rule: String, key: String? = null) =
        findings.single { it.rule == rule && (key == null || it.key == key) }

    @Test
    fun `without rules every difference is unknown and nothing is incompatible`() {
        val report = Compatibility.report(a, b, null, "0.1.0")
        val diff = Differ.diff(a, b, "0.1.0")
        assertEquals(diff.changes.size, report.findings.size)
        assertTrue(report.findings.all { it.classification == Finding.UNKNOWN && it.rule == Finding.NO_MATCHING_RULE })
        assertEquals(Finding.UNKNOWN, report.verdict)
        assertTrue("No rules were given" in report.notes.joinToString())
    }

    @Test
    fun `every diff change appears in the report and every finding names a rule`() {
        val report = Compatibility.report(a, b, team, "0.1.0")
        val diff = Differ.diff(a, b, "0.1.0")
        val items = report.findings.map { it.section to it.key }.toSet()
        for (c in diff.changes) assertTrue((c.section to c.key) in items, "missing ${c.section}/${c.key}")
        val ids = team.rules.map { it.id }.toSet() + Finding.NO_MATCHING_RULE
        assertTrue(report.findings.all { it.rule in ids && it.reasons.isNotEmpty() })
        assertEquals(team.rules.map { it.id }.sorted(), report.findings.map { it.rule }.filter { it != Finding.NO_MATCHING_RULE }.sorted())
    }

    @Test
    fun `version ranges and missing tools`() {
        val report = Compatibility.report(a, receipt("node18-no-git"), team, "0.1.0")
        val node = report.find("node-range")
        assertEquals(Finding.INCOMPATIBLE, node.classification)
        assertEquals(listOf("right: node 18.19.0 is outside the range >=20.11 <21"), node.reasons)
        assertEquals(Finding.POTENTIALLY_INCOMPATIBLE, report.find("node-same-minor").classification)
        val git = report.find("git-required")
        assertEquals(Finding.INCOMPATIBLE, git.classification)
        assertTrue("right: required git is not-found" in git.reasons, git.reasons.toString())
        assertEquals(Finding.INCOMPATIBLE, report.find("lockfile-required").classification)
        assertEquals(Finding.COMPATIBLE, report.find("java-lts").classification, "17 and 21 are both allowed")
        assertEquals(Finding.POTENTIALLY_INCOMPATIBLE, report.find("java-same-major").classification)
        assertEquals(Finding.COMPATIBLE, report.find("python-3.12").classification)
        assertEquals(Finding.INCOMPATIBLE, report.verdict)
    }

    @Test
    fun `platform differences`() {
        val report = Compatibility.report(a, receipt("windows-x86"), team, "0.1.0")
        assertEquals(Finding.INCOMPATIBLE, report.find("os-family").classification)
        assertEquals(listOf("right: os_family 'windows' is not one of the allowed values [linux, macos]"), report.find("os-family").reasons)
        assertEquals(Finding.INCOMPATIBLE, report.find("arch-64-bit").classification)
        assertEquals(Finding.POTENTIALLY_INCOMPATIBLE, report.find("same-arch").classification)
        val macos = Compatibility.report(a, b, team, "0.1.0")
        assertEquals(Finding.COMPATIBLE, macos.find("os-family").classification)
        assertEquals(Finding.POTENTIALLY_INCOMPATIBLE, macos.find("same-arch").classification, "x86_64 vs aarch64")
    }

    @Test
    fun `undetermined values are unknown, never incompatible`() {
        // machine-a's docker probe timed out: the range rule cannot be checked.
        val docker = Compatibility.report(a, b, team, "0.1.0").find("docker-recent")
        assertEquals(Finding.UNKNOWN, docker.classification)
        assertEquals(listOf("left: docker could not be checked (probe status timeout)"), docker.reasons)
        // An absent tool is only classified by a rule that marks it required.
        val optional = rules(CompatRule("go-range", "probe", "go", Finding.INCOMPATIBLE, versions = ">=1.22"))
        val noGo = a.copy(probes = a.probes.map { if (it.id == "go") ProbeResult("go", ProbeResult.NOT_FOUND, null, null, null) else it })
        val go = Compatibility.report(noGo, b, optional, "0.1.0").find("go-range")
        assertEquals(Finding.UNKNOWN, go.classification)
        assertTrue("does not mark it required" in go.reasons.single(), go.reasons.toString())
        // A tool that was not probed at all.
        val unprobed = Compatibility.report(a.copy(probes = emptyList()), b, optional, "0.1.0").find("go-range")
        assertEquals(listOf("left: go could not be checked (not probed)"), unprobed.reasons)
    }

    @Test
    fun `a presence-only rule does not classify a change of version`() {
        val presence = rules(CompatRule("node-present", "probe", "node", Finding.INCOMPATIBLE, required = true))
        val report = Compatibility.report(a, b, presence, "0.1.0")
        assertEquals(Finding.COMPATIBLE, report.find("node-present").classification)
        val builtin = report.findings.single { it.key == "node" && it.rule == Finding.NO_MATCHING_RULE }
        assertEquals(Finding.UNKNOWN, builtin.classification)
        assertTrue("only check presence" in builtin.reasons.single())
    }

    @Test
    fun `older and newer 1_x receipts compare`() {
        val newer = receipt("newer-minor-1.4")
        assertEquals("1.4", newer.schemaVersion)
        val report = Compatibility.report(a, newer, team, "0.2.0")
        assertEquals("1.0", report.left.schemaVersion)
        assertEquals("1.4", report.right.schemaVersion)
        assertEquals(Finding.COMPATIBLE, report.find("node-range").classification)
        assertTrue("different schema versions (1.0 and 1.4)" in report.notes.joinToString())
    }

    @Test
    fun `reports are deterministic and independent of input order`() {
        val first = Compatibility.report(a, b, team, "0.1.0")
        val shuffled = b.copy(probes = b.probes.reversed(), projectFiles = b.projectFiles.copy(files = b.projectFiles.files.reversed()))
        val reversedRules = RuleSet(team.schemaVersion, team.rules.reversed(), team.sha256Lf)
        assertEquals(first, Compatibility.report(a, shuffled, reversedRules, "0.1.0"))
        assertEquals(Codec.encode(first), Codec.encode(Compatibility.report(a, b, team, "0.1.0")))
        val sections = first.findings.map { RuleSet.SECTIONS.indexOf(it.section) }
        assertEquals(sections.sorted(), sections)
    }

    @Test
    fun `fail-on thresholds`() {
        val report = Compatibility.report(a, b, team, "0.1.0")
        assertTrue(Compatibility.fails(report, Finding.UNKNOWN))
        val clean = Compatibility.report(a, a, null, "0.1.0")
        assertEquals(emptyList(), clean.findings)
        assertEquals(Finding.COMPATIBLE, clean.verdict)
        assertTrue(!Compatibility.fails(clean, Finding.UNKNOWN))
        // Identical receipts, but a rule that cannot be checked (docker timed out) stays unknown.
        val same = Compatibility.report(a, a, team, "0.1.0")
        assertEquals(Finding.UNKNOWN, same.verdict)
        assertEquals(Finding.UNKNOWN, same.find("docker-recent").classification)
        assertTrue(!Compatibility.fails(same, Finding.POTENTIALLY_INCOMPATIBLE))
        val unknownOnly = Compatibility.report(a, b, null, "0.1.0")
        assertTrue(Compatibility.fails(unknownOnly, Finding.UNKNOWN))
        assertTrue(!Compatibility.fails(unknownOnly, Finding.POTENTIALLY_INCOMPATIBLE))
        assertTrue(!Compatibility.fails(unknownOnly, Finding.INCOMPATIBLE))
    }

    @Test
    fun `sensitive values never reach the report`() {
        val report = Compatibility.report(a, receipt("sensitive-include-paths"), team, "0.1.0")
        val outputs = listOf(Codec.encode(report), Markdown.compat(report))
        for (text in outputs) {
            for (secret in listOf("alice", "s3cr3t", "example-not-a-real-token", "deploy:", "/Users/", "/home/", "acme-internal", "scoop", "/.nvm/")) {
                assertTrue(secret !in text, "report leaks '$secret'")
            }
        }
        assertEquals("<redacted:email>", report.right.label)
        assertTrue(report.privacy.redactedValues >= 4, "${report.privacy.redactedValues}")
        assertEquals(false, report.privacy.pathsCompared)
    }
}
