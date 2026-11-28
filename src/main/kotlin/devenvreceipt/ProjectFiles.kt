package devenvreceipt

import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.security.MessageDigest

/**
 * Hashes selected project files. Files are only read, never executed or parsed. Paths must be
 * relative to the project root and may not leave it; symbolic links (the file or any parent
 * directory below the root) are not followed.
 */
object ProjectFileCollector {
    const val DEFAULT_MAX_BYTES: Long = 10L * 1024 * 1024

    /** Well-known manifest, lock and version files hashed when present at the project root. */
    val DEFAULT_FILES: List<String> = listOf(
        ".java-version", ".node-version", ".nvmrc", ".python-version", ".ruby-version", ".sdkmanrc", ".tool-versions",
        "Cargo.lock", "Cargo.toml", "Directory.Packages.props", "Gemfile", "Gemfile.lock", "Pipfile.lock",
        "build.gradle", "build.gradle.kts", "composer.json", "composer.lock", "global.json", "go.mod", "go.sum",
        "gradle/libs.versions.toml", "gradle/wrapper/gradle-wrapper.properties", "package-lock.json", "package.json",
        "pnpm-lock.yaml", "poetry.lock", "pom.xml", "pyproject.toml", "requirements.txt", "rust-toolchain.toml",
        "settings.gradle", "settings.gradle.kts", "uv.lock", "yarn.lock",
    ).sorted()

    class InvalidPathException(message: String) : IllegalArgumentException(message)

    /** Normalises a user-supplied relative path to '/' form, or throws [InvalidPathException]. */
    fun normalise(raw: String): String {
        val p = raw.replace('\\', '/').trim()
        if (p.isEmpty()) throw InvalidPathException("empty file path")
        if (p.startsWith("/") || (p.length >= 2 && p[1] == ':')) throw InvalidPathException("'$raw' must be relative to the project")
        val segments = p.split('/').filter { it.isNotEmpty() && it != "." }
        if (segments.isEmpty() || segments.any { it == ".." }) throw InvalidPathException("'$raw' may not leave the project directory")
        if (segments.any { s -> s.any { it.code < 32 } }) throw InvalidPathException("'$raw' contains control characters")
        return segments.joinToString("/")
    }

    fun collect(root: Path, explicit: List<String>, includeDefaults: Boolean, maxBytes: Long = DEFAULT_MAX_BYTES): List<FileEntry> {
        val wanted = sortedSetOf<String>()
        wanted.addAll(explicit.map(::normalise))
        val explicitSet = wanted.toSet()
        if (includeDefaults) wanted.addAll(DEFAULT_FILES)
        return wanted.mapNotNull { rel -> entry(root, rel, maxBytes, reportMissing = rel in explicitSet) }
    }

    private fun entry(root: Path, rel: String, maxBytes: Long, reportMissing: Boolean): FileEntry? {
        var current = root
        val segments = rel.split('/')
        for ((i, segment) in segments.withIndex()) {
            current = current.resolve(segment)
            if (Files.isSymbolicLink(current)) return skipped(rel, "symlink")
            val last = i == segments.lastIndex
            if (!Files.exists(current, LinkOption.NOFOLLOW_LINKS)) {
                return if (reportMissing) FileEntry(rel, FileEntry.MISSING, null, null, null, null) else null
            }
            if (!last && !Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                return if (reportMissing) FileEntry(rel, FileEntry.MISSING, null, null, null, null) else null
            }
        }
        if (!Files.isRegularFile(current, LinkOption.NOFOLLOW_LINKS)) return skipped(rel, "not-a-file")
        return try {
            val size = Files.size(current)
            if (size > maxBytes) return FileEntry(rel, FileEntry.SKIPPED, size, null, null, "too-large")
            val bytes = Files.newInputStream(current, LinkOption.NOFOLLOW_LINKS).use { it.readNBytes((maxBytes + 1).toInt()) }
            if (bytes.size > maxBytes) return FileEntry(rel, FileEntry.SKIPPED, null, null, null, "too-large")
            FileEntry(rel, FileEntry.PRESENT, bytes.size.toLong(), sha256(bytes), sha256(crlfToLf(bytes)), null)
        } catch (_: java.io.IOException) {
            skipped(rel, "unreadable")
        } catch (_: SecurityException) {
            skipped(rel, "unreadable")
        }
    }

    private fun skipped(rel: String, reason: String) = FileEntry(rel, FileEntry.SKIPPED, null, null, null, reason)

    fun sha256(bytes: ByteArray): String =
        java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))

    /** CRLF becomes LF, so the same file checked out with different line endings hashes the same. */
    fun crlfToLf(bytes: ByteArray): ByteArray {
        val out = java.io.ByteArrayOutputStream(bytes.size)
        var i = 0
        while (i < bytes.size) {
            if (bytes[i] == '\r'.code.toByte() && i + 1 < bytes.size && bytes[i + 1] == '\n'.code.toByte()) {
                i++
                continue
            }
            out.write(bytes[i].toInt())
            i++
        }
        return out.toByteArray()
    }
}
