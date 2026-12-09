package devenvreceipt

/**
 * A version as recorded in a snapshot, reduced to its leading numeric components: `21.0.5+11`
 * becomes [21, 0, 5], `6.8.0-synthetic` becomes [6, 8, 0]. Suffixes (pre-release, build) are
 * ignored for comparisons. Missing components compare as 0.
 */
class NumericVersion private constructor(val parts: List<Long>) : Comparable<NumericVersion> {
    override fun compareTo(other: NumericVersion): Int {
        for (i in 0 until maxOf(parts.size, other.parts.size)) {
            val c = parts.getOrElse(i) { 0 }.compareTo(other.parts.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    /** True when the first [n] components are equal (missing components count as 0). */
    fun samePrefix(other: NumericVersion, n: Int): Boolean =
        (0 until n).all { parts.getOrElse(it) { 0 } == other.parts.getOrElse(it) { 0 } }

    override fun equals(other: Any?) = other is NumericVersion && compareTo(other) == 0
    override fun hashCode() = parts.dropLastWhile { it == 0L }.hashCode()
    override fun toString() = parts.joinToString(".")

    companion object {
        private val LEADING = Regex("^([0-9]{1,9}(?:\\.[0-9]{1,9}){0,5})(?![0-9])")

        /** Null when [text] does not start with a number of at most 9 digits. */
        fun parse(text: String): NumericVersion? {
            val m = LEADING.find(text) ?: return null
            return NumericVersion(m.groupValues[1].split('.').map { it.toLong() })
        }
    }
}

/**
 * A version range: alternatives separated by `||`, each a space-separated list of comparators
 * that must all hold. A comparator is `>=`, `>`, `<=` or `<` followed by a version, or a bare
 * version (optionally `=`-prefixed, optionally ending in `.x` or `.*`), which matches every
 * version that starts with the given components: `20` and `20.x` match 20.11.1 but not 21.0.0.
 */
class VersionRange private constructor(val text: String, private val alternatives: List<List<Comparator>>) {
    private class Comparator(val op: String, val version: NumericVersion, val prefixLength: Int) {
        fun matches(v: NumericVersion): Boolean = when (op) {
            ">=" -> v >= version
            ">" -> v > version
            "<=" -> v <= version
            "<" -> v < version
            else -> v.samePrefix(version, prefixLength)
        }
    }

    fun contains(v: NumericVersion): Boolean = alternatives.any { all -> all.all { it.matches(v) } }

    override fun toString() = text

    class InvalidRangeException(message: String) : IllegalArgumentException(message)

    companion object {
        private const val MAX_LENGTH = 200
        private const val MAX_COMPARATORS = 16
        private val COMPARATOR = Regex("^(>=|<=|>|<|=)?([0-9]{1,9}(?:\\.[0-9]{1,9}){0,5})(\\.[x*])?$")

        fun parse(text: String): VersionRange {
            fun fail(msg: String): Nothing = throw InvalidRangeException("invalid version range '${Codec.clip(text)}': $msg")
            if (text.length > MAX_LENGTH) fail("longer than $MAX_LENGTH characters")
            val alternatives = text.split("||").map { alt ->
                val tokens = alt.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                if (tokens.isEmpty()) fail("empty alternative")
                tokens.map { token ->
                    val m = COMPARATOR.matchEntire(token) ?: fail("'${Codec.clip(token)}' is not a comparator such as >=20, <21 or 20.x")
                    val op = m.groupValues[1].ifEmpty { "=" }
                    val wildcard = m.groupValues[3].isNotEmpty()
                    if (wildcard && op != "=") fail("'${Codec.clip(token)}': .x is only allowed without an operator")
                    val version = NumericVersion.parse(m.groupValues[2])!!
                    Comparator(op, version, version.parts.size)
                }
            }
            if (alternatives.sumOf { it.size } > MAX_COMPARATORS) fail("more than $MAX_COMPARATORS comparators")
            return VersionRange(text.trim().replace(Regex("\\s+"), " "), alternatives)
        }
    }
}
