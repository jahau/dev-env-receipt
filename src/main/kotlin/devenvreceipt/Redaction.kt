package devenvreceipt

/**
 * Removes user names, credentials, secret-looking values and local paths from text that goes into
 * a compatibility report. It uses fixed patterns only (nothing about the machine running the
 * tool), so the same input always gives the same output. Snapshots should not contain any of this
 * in the first place; this is a second line of defence for hand-edited or hostile input and for
 * free text such as labels and rule descriptions.
 */
class Redactor {
    private val changed = HashSet<String>()

    /** How many distinct input values [redact] has changed. */
    val redactedValues: Int get() = changed.size

    fun redact(value: String): String {
        val result = apply(value)
        if (result != value) changed += value
        return result
    }

    fun redactOrNull(value: String?): String? = value?.let(::redact)

    companion object {
        const val SECRET = "<redacted:secret>"
        const val CREDENTIALS = "<redacted:credentials>"
        const val EMAIL = "<redacted:email>"
        const val HOME = "<redacted:home>"
        const val PATH = "<redacted:path>"

        private val PATTERNS: List<Pair<Regex, String>> = listOf(
            // PEM blocks, then well-known token formats.
            Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----.*?(-----END [A-Z ]*PRIVATE KEY-----|$)", RegexOption.DOT_MATCHES_ALL) to SECRET,
            Regex("\\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|glpat-[A-Za-z0-9_-]{20,}|xox[abprs]-[A-Za-z0-9-]{10,}|(?:AKIA|ASIA)[0-9A-Z]{16}|sk-[A-Za-z0-9_-]{20,}|npm_[A-Za-z0-9]{30,})") to SECRET,
            Regex("\\beyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}") to SECRET,
            Regex("(?i)\\b(bearer|basic)\\s+[A-Za-z0-9._~+/=-]{8,}") to "$1 $SECRET",
            // user:password@ in URLs.
            Regex("\\b([A-Za-z][A-Za-z0-9+.-]{0,15}://)[^/\\s:@]+(?::[^/\\s@]*)?@") to "$1$CREDENTIALS@",
            // NAME=value or NAME: value where NAME looks like a secret.
            Regex(
                "(?i)\\b([A-Za-z0-9_.-]*(?:password|passwd|pwd|secret|token|api[_-]?key|access[_-]?key|private[_-]?key|credentials?|auth)[A-Za-z0-9_.-]*)" +
                    "(\\s*[=:]\\s*)(\"[^\"]*\"|'[^']*'|[^\\s,;]+)",
            ) to "$1$2$SECRET",
            Regex("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b") to EMAIL,
            // Home directories (they contain the user name), then any other absolute path.
            Regex("(?i)\\b[A-Z]:[\\\\/](?:Users|Documents and Settings)[\\\\/][^\\\\/\\s]+") to HOME,
            Regex("(?<![\\w.~-])/(?:home|Users|export/home)/[^/\\s]+") to HOME,
            Regex("(?<![\\w.~-])/root(?![\\w.-])") to HOME,
            Regex("(?<![\\w.-])~[A-Za-z0-9._-]+") to HOME,
            Regex("(?i)\\b[A-Z]:[\\\\/][^\\s]*") to PATH,
            Regex("\\\\\\\\[^\\\\\\s]+\\\\[^\\s]*") to PATH,
            Regex("(?<![\\w.~<>:/-])/[^/\\s]+(?:/[^/\\s]*)+") to PATH,
        )

        fun apply(value: String): String = PATTERNS.fold(value) { acc, (regex, replacement) -> regex.replace(acc, replacement) }
    }
}
