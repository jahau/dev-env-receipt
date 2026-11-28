package devenvreceipt

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class ProjectFilesTest {
    @Test
    fun `hashes default files that exist and lists explicit files even when missing`() = withTempDir { root ->
        root.write("package.json", "{}\n")
        root.write("gradle/wrapper/gradle-wrapper.properties", "distributionUrl=x\n")
        root.write("unrelated.txt", "not hashed")
        val files = ProjectFileCollector.collect(root, listOf("config/app.toml"), includeDefaults = true)
        assertEquals(listOf("config/app.toml", "gradle/wrapper/gradle-wrapper.properties", "package.json"), files.map { it.path })
        assertEquals(FileEntry("config/app.toml", "missing", null, null, null, null), files[0])
        val pkg = files[2]
        assertEquals("present", pkg.status)
        assertEquals(3L, pkg.bytes)
        assertEquals(ProjectFileCollector.sha256("{}\n".toByteArray()), pkg.sha256)
    }

    @Test
    fun `no-default-files hashes only explicit files`() = withTempDir { root ->
        root.write("package.json", "{}")
        root.write("docs/setup.md", "setup")
        val files = ProjectFileCollector.collect(root, listOf("docs\\setup.md", "./docs/setup.md"), includeDefaults = false)
        assertEquals(listOf("docs/setup.md"), files.map { it.path })
    }

    @Test
    fun `line-ending-only differences share the normalised hash`() = withTempDir { root ->
        root.writeBytes("a/pom.xml", "<p>\r\n</p>\r\n".toByteArray())
        root.writeBytes("b/pom.xml", "<p>\n</p>\n".toByteArray())
        val a = ProjectFileCollector.collect(root.resolve("a"), emptyList(), true).single()
        val b = ProjectFileCollector.collect(root.resolve("b"), emptyList(), true).single()
        assertEquals(a.sha256Lf, b.sha256Lf)
        assert(a.sha256 != b.sha256)
    }

    @Test
    fun `rejects paths that leave the project`() {
        for (bad in listOf("../secret", "a/../../b", "/etc/passwd", "C:/Windows/win.ini", "", "  ", "a/\u0007b")) {
            assertFailsWith<ProjectFileCollector.InvalidPathException>(bad) { ProjectFileCollector.normalise(bad) }
        }
        assertEquals("a/b.txt", ProjectFileCollector.normalise("./a//b.txt"))
    }

    @Test
    fun `does not follow symbolic links`() = withTempDir { root ->
        val outside = Files.createTempDirectory("der-outside")
        try {
            outside.write("package.json", "outside")
            outside.write("dir/composer.json", "outside")
            val linked = try {
                Files.createSymbolicLink(root.resolve("package.json"), outside.resolve("package.json"))
                Files.createSymbolicLink(root.resolve("dir"), outside.resolve("dir"))
                true
            } catch (_: Exception) {
                false
            }
            org.junit.jupiter.api.Assumptions.assumeTrue(linked, "symbolic links are not available")
            val files = ProjectFileCollector.collect(root, listOf("dir/composer.json"), includeDefaults = true)
            assertEquals(
                listOf(
                    FileEntry("dir/composer.json", "skipped", null, null, null, "symlink"),
                    FileEntry("package.json", "skipped", null, null, null, "symlink"),
                ),
                files,
            )
        } finally {
            outside.toFile().walkBottomUp().forEach { it.delete() }
        }
    }

    @Test
    fun `skips directories and oversized files`() = withTempDir { root ->
        Files.createDirectories(root.resolve("go.mod"))
        root.write("go.sum", "x".repeat(100))
        val files = ProjectFileCollector.collect(root, emptyList(), true, maxBytes = 10)
        assertEquals(FileEntry("go.mod", "skipped", null, null, null, "not-a-file"), files[0])
        assertEquals(FileEntry("go.sum", "skipped", 100, null, null, "too-large"), files[1])
        assertNull(files[1].sha256)
    }
}
