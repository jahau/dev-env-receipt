package devenvreceipt

import java.nio.file.Path

/**
 * Decides how local paths appear in a snapshot. By default every path is redacted (null). With
 * `--include-paths`, absolute paths are kept but the user's home directory becomes `~`.
 */
class PathRedactor(private val includePaths: Boolean, private val home: String?) {
    val redacted: Boolean get() = !includePaths

    fun show(path: Path): String? = if (!includePaths) null else show(path.normalize().toString())

    fun show(path: String): String? {
        if (!includePaths) return null
        val p = path.replace('\\', '/')
        val h = home?.replace('\\', '/')?.trimEnd('/')
        if (!h.isNullOrEmpty() && (p == h || p.startsWith("$h/"))) {
            return "~" + p.substring(h.length)
        }
        return path
    }
}

/** Reads platform facts from system properties (injectable for tests). Nothing else is read. */
class PlatformSource(private val properties: (String) -> String?) {
    fun platform(): PlatformInfo {
        val osName = properties("os.name").orEmpty()
        val family = when {
            osName.startsWith("Windows") -> "windows"
            osName.startsWith("Mac") || osName.startsWith("Darwin") -> "macos"
            osName.startsWith("Linux") -> "linux"
            else -> "other"
        }
        return PlatformInfo(family, clean(osName), clean(properties("os.version").orEmpty()), arch(properties("os.arch").orEmpty()))
    }

    fun runtime(paths: PathRedactor): RuntimeInfo = RuntimeInfo(
        clean(properties("java.version").orEmpty()),
        clean(properties("java.vendor").orEmpty()),
        properties("java.home")?.let { paths.show(it) },
    )

    companion object {
        val SYSTEM = PlatformSource { System.getProperty(it) }

        fun arch(raw: String): String = when (raw.lowercase()) {
            "amd64", "x86_64", "x64" -> "x86_64"
            "aarch64", "arm64" -> "aarch64"
            "x86", "i386", "i486", "i586", "i686" -> "x86"
            else -> clean(raw)
        }

        /** Keeps printable ASCII, collapses whitespace and caps the length at 128. */
        fun clean(value: String): String {
            val sb = StringBuilder()
            for (c in value) {
                if (sb.length >= 128) break
                sb.append(if (c in ' '..'~') c else ' ')
            }
            return sb.toString().trim().replace(Regex(" +"), " ").ifEmpty { "unknown" }
        }
    }
}
