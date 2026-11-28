package devenvreceipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DiffTest {
    private fun snapshot(project: String, machine: Machine, label: String) =
        Codec.decodeSnapshot(runCli(listOf("snapshot", "--project", project, "--label", label), machine).out)

    private val a by lazy { snapshot("examples/demo-project-a", LINUX_MACHINE, "machine-a") }
    private val b by lazy { snapshot("examples/demo-project-b", MAC_MACHINE, "machine-b") }

    @Test
    fun `identical snapshots have no changes`() {
        val d = Differ.diff(a, a, "0.1.0")
        assertEquals(emptyList(), d.changes)
        assertEquals(DiffSummary(0, 0, 0, d.summary.unchanged), d.summary)
        assertTrue(d.summary.unchanged > 10)
    }

    @Test
    fun `classifies changes and keeps a fixed order`() {
        val d = Differ.diff(a, b, "0.1.0")
        val byKey = d.changes.associateBy { "${it.section}/${it.key}" }
        assertEquals(Change("platform", "os_family", "changed", "linux", "macos"), byKey["platform/os_family"])
        assertEquals(Change("probe", "node", "changed", "20.11.1", "22.3.0"), byKey["probe/node"])
        assertEquals(Change("probe", "docker", "changed", "timeout", "27.3.1"), byKey["probe/docker"])
        assertEquals(Change("probe", "gradle", "changed", "not-found", "9.9.3"), byKey["probe/gradle"])
        assertEquals("line-endings-only", byKey.getValue("file/build.gradle.kts").change)
        assertEquals("changed", byKey.getValue("file/package-lock.json").change)
        assertEquals(Change("file", ".nvmrc", "changed", byKey.getValue("file/.nvmrc").left, byKey.getValue("file/.nvmrc").right), byKey["file/.nvmrc"])
        assertEquals(null, byKey["probe/git"], "unchanged entries are not listed")
        val sections = d.changes.map { it.section }
        assertEquals(sections.sortedBy { listOf("platform", "runtime", "probe", "file").indexOf(it) }, sections)
        for (section in sections.distinct()) {
            val keys = d.changes.filter { it.section == section }.map { it.key }
            if (section == "probe" || section == "file") assertEquals(keys.sorted(), keys)
        }
    }

    @Test
    fun `added and removed entries`() {
        val fewer = a.copy(probes = a.probes.filter { it.id != "node" }, projectFiles = a.projectFiles.copy(files = emptyList()))
        val d = Differ.diff(fewer, a, "0.1.0")
        assertTrue(Change("probe", "node", "added", null, "20.11.1") in d.changes)
        assertTrue(d.changes.any { it.section == "file" && it.change == "added" })
        val r = Differ.diff(a, fewer, "0.1.0")
        assertTrue(Change("probe", "node", "removed", "20.11.1", null) in r.changes)
        assertTrue("different probe sets" in r.notes.joinToString())
    }

    @Test
    fun `reordered input gives the same diff`() {
        val shuffled = b.copy(probes = b.probes.reversed(), projectFiles = b.projectFiles.copy(files = b.projectFiles.files.reversed()))
        assertEquals(Differ.diff(a, b, "0.1.0"), Differ.diff(a, shuffled, "0.1.0"))
    }

    @Test
    fun `markdown escapes untrusted values`() {
        val hostile = a.copy(label = "x | y <img src=x> `z`", probes = a.probes.map { if (it.id == "git") it.copy(id = "git|evil\n# heading") else it })
        val md = Markdown.diff(Differ.diff(hostile, b, "0.1.0"))
        assertTrue("x \\| y \\<img src=x\\> \\`z\\`" in md, md)
        assertTrue("git\\|evil \\# heading" in md, md)
        assertTrue(md.lines().none { it.startsWith("# heading") })
    }
}
