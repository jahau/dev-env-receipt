package devenvreceipt

/** Validated compatibility rules with their version ranges parsed. */
class RuleSet(
    val schemaVersion: String,
    val rules: List<CompatRule>,
    /** SHA-256 of the rules file after CRLF-to-LF conversion, so a report names the exact rules used. */
    val sha256Lf: String?,
) {
    internal val ranges: Map<String, VersionRange> =
        rules.mapNotNull { r -> r.versions?.let { r.id to VersionRange.parse(it) } }.toMap()

    companion object {
        val SECTIONS = listOf("platform", "runtime", "probe", "file")
        val PLATFORM_KEYS = listOf("os_family", "os_name", "os_version", "arch")
        val RUNTIME_KEYS = listOf("java_vendor", "java_version")
        val SEVERITIES = setOf(Finding.INCOMPATIBLE, Finding.POTENTIALLY_INCOMPATIBLE)
        val VERSION_MATCHES = setOf("exact", "major", "minor")
        val FILE_MATCHES = setOf("exact", "ignore-line-endings")

        /** Items whose values are versions: every probe, the OS version and the Java version. */
        fun isVersioned(section: String, key: String) =
            section == "probe" || (section == "platform" && key == "os_version") || (section == "runtime" && key == "java_version")
    }
}

/**
 * Builds a compatibility report on top of [Differ]: the diff supplies the list of differences,
 * the per-item values and the notes; configured rules classify them. A difference that no rule
 * covers is `unknown`. Only a failed rule makes a finding `incompatible` or
 * `potentially-incompatible`, and every finding names the rule that produced it.
 */
object Compatibility {
    private const val PASS = 0
    private const val UNKNOWN = 1
    private const val FAIL = 2

    private class Outcome(val result: Int, val message: String)

    /** What a snapshot says about one item. */
    private sealed interface Side {
        data class Value(val text: String) : Side
        data class Absent(val status: String) : Side
        data class Undetermined(val why: String) : Side
    }

    fun report(left: Snapshot, right: Snapshot, rules: RuleSet?, toolVersion: String): CompatReport {
        val diff = Differ.diff(left, right, toolVersion)
        val redactor = Redactor()
        val r = redactor::redact
        val changes = diff.changes.associateBy { it.section to it.key }
        val ruleList = rules?.rules.orEmpty()
        val findings = mutableListOf<Finding>()

        for (rule in ruleList) {
            val change = changes[rule.section to rule.key]
            val l = side(left, rule.section, rule.key)
            val rt = side(right, rule.section, rule.key)
            val outcomes = evaluate(rule, rules?.ranges?.get(rule.id), l, rt, left, right, r)
            val worst = outcomes.maxOf { it.result }
            val classification = when (worst) {
                FAIL -> rule.severity
                UNKNOWN -> Finding.UNKNOWN
                else -> Finding.COMPATIBLE
            }
            val reasons = outcomes.filter { worst == PASS || it.result != PASS }.map { it.message }
            findings += Finding(
                section = rule.section,
                key = r(rule.key),
                change = change?.change ?: Finding.UNCHANGED,
                left = display(left, rule.section, rule.key)?.let(r),
                right = display(right, rule.section, rule.key)?.let(r),
                classification = classification,
                rule = rule.id,
                ruleDescription = redactor.redactOrNull(rule.description),
                reasons = reasons,
            )
        }

        for (change in diff.changes) {
            val applicable = ruleList.filter { it.section == change.section && it.key == change.key }
            val l = side(left, change.section, change.key)
            val rt = side(right, change.section, change.key)
            val availabilityChanged = (l is Side.Value) != (rt is Side.Value)
            val covered = applicable.any { it.allowed != null || it.versions != null || it.match != null || (it.required == true && availabilityChanged) }
            if (!covered) {
                val reason = if (applicable.isEmpty()) {
                    "No rule covers ${change.section} '${r(change.key)}'; a difference without a rule is not classified as compatible or incompatible."
                } else {
                    "Rules ${applicable.joinToString { it.id }} only check presence; no rule covers this change of value."
                }
                findings += Finding(
                    change.section, r(change.key), change.change, change.left?.let(r), change.right?.let(r),
                    Finding.UNKNOWN, Finding.NO_MATCHING_RULE, null, listOf(reason),
                )
            }
        }

        findings.sortWith(
            compareBy<Finding>({ RuleSet.SECTIONS.indexOf(it.section) }, { keyOrder(it) }, { it.key }, { it.rule.startsWith("builtin:") }, { it.rule }),
        )

        val count = { c: String -> findings.count { it.classification == c } }
        val summary = CompatSummary(count(Finding.COMPATIBLE), count(Finding.POTENTIALLY_INCOMPATIBLE), count(Finding.INCOMPATIBLE), count(Finding.UNKNOWN))
        val verdict = findings.maxByOrNull { Finding.SEVERITY_ORDER.indexOf(it.classification) }?.classification ?: Finding.COMPATIBLE

        val notes = diff.notes.map(r).toMutableList()
        if (rules == null) {
            notes += "No rules were given, so every difference is classified as unknown."
        }
        notes += "Differences that no rule covers are unknown (rule ${Finding.NO_MATCHING_RULE}); only a failed rule makes a finding incompatible or potentially incompatible."
        if (findings.isEmpty()) notes += "The snapshots do not differ and no rules were evaluated."

        return CompatReport(
            schemaVersion = COMPAT_SCHEMA_VERSION,
            tool = ToolInfo("dev-env-receipt", toolVersion),
            left = diff.left.copy(label = redactor.redactOrNull(diff.left.label)),
            right = diff.right.copy(label = redactor.redactOrNull(diff.right.label)),
            rules = RulesInfo(rules?.schemaVersion, ruleList.size, rules?.sha256Lf),
            verdict = verdict,
            summary = summary,
            findings = findings,
            notes = notes,
            privacy = CompatPrivacy(redactedValues = redactor.redactedValues),
        )
    }

    /** True when [report] has a finding at least as severe as [threshold]. */
    fun fails(report: CompatReport, threshold: String): Boolean {
        val limit = Finding.SEVERITY_ORDER.indexOf(threshold)
        return report.findings.any { Finding.SEVERITY_ORDER.indexOf(it.classification) >= limit }
    }

    private fun keyOrder(f: Finding): Int = when (f.section) {
        "platform" -> RuleSet.PLATFORM_KEYS.indexOf(f.key)
        "runtime" -> RuleSet.RUNTIME_KEYS.indexOf(f.key)
        else -> 0
    }

    /** The value shown for an unchanged item, in the same form as diff values. */
    private fun display(s: Snapshot, section: String, key: String): String? = when (section) {
        "platform", "runtime" -> scalar(s, section, key)
        "probe" -> s.probes.firstOrNull { it.id == key }?.let(Differ::probeValue)
        else -> s.projectFiles.files.firstOrNull { it.path == key }?.let(Differ::fileValue)
    }

    private fun scalar(s: Snapshot, section: String, key: String): String = when ("$section/$key") {
        "platform/os_family" -> s.platform.osFamily
        "platform/os_name" -> s.platform.osName
        "platform/os_version" -> s.platform.osVersion
        "platform/arch" -> s.platform.arch
        "runtime/java_vendor" -> s.runtime.javaVendor
        "runtime/java_version" -> s.runtime.javaVersion
        else -> error("unknown item $section/$key")
    }

    private fun side(s: Snapshot, section: String, key: String): Side = when (section) {
        "platform", "runtime" -> scalar(s, section, key).let { if (it == "unknown") Side.Undetermined("recorded as 'unknown'") else Side.Value(it) }
        "probe" -> {
            val p = s.probes.firstOrNull { it.id == key }
            when (p?.status) {
                null -> Side.Undetermined("not probed")
                ProbeResult.FOUND -> Side.Value(p.version!!)
                ProbeResult.NOT_FOUND -> Side.Absent(ProbeResult.NOT_FOUND)
                else -> Side.Undetermined("probe status ${p.status}")
            }
        }
        else -> {
            val f = s.projectFiles.files.firstOrNull { it.path == key }
            when (f?.status) {
                null -> Side.Undetermined("not recorded in the snapshot")
                FileEntry.PRESENT -> Side.Value(f.sha256!!)
                FileEntry.MISSING -> Side.Absent(FileEntry.MISSING)
                else -> Side.Undetermined("skipped (${f.reason ?: "unknown"})")
            }
        }
    }

    private fun evaluate(
        rule: CompatRule,
        range: VersionRange?,
        left: Side,
        right: Side,
        leftSnapshot: Snapshot,
        rightSnapshot: Snapshot,
        r: (String) -> String,
    ): List<Outcome> {
        val key = r(rule.key)
        val sides = listOf("left" to left, "right" to right)
        val out = mutableListOf<Outcome>()

        /** Null when the side is absent and a `required` check on the same rule already reports it. */
        fun notAvailable(name: String, s: Side): Outcome? = when (s) {
            is Side.Absent ->
                if (rule.required == true) null
                else Outcome(UNKNOWN, "$name: $key is ${s.status} and the rule does not mark it required, so its absence is not classified")
            is Side.Undetermined -> Outcome(UNKNOWN, "$name: $key could not be checked (${r(s.why)})")
            is Side.Value -> error("available")
        }

        /** The failed or unknown side results; or one summary when both sides passed. */
        fun combine(each: List<Outcome?>, pass: () -> String): List<Outcome> {
            val problems = each.filterNotNull().filter { it.result != PASS }
            return when {
                problems.isNotEmpty() -> problems
                each.all { it != null } -> listOf(Outcome(PASS, pass()))
                else -> emptyList()
            }
        }

        if (rule.required == true) {
            out += combine(
                sides.map { (name, s) ->
                    when (s) {
                        is Side.Value -> Outcome(PASS, "")
                        is Side.Absent -> Outcome(FAIL, "$name: required $key is ${s.status}")
                        is Side.Undetermined -> Outcome(UNKNOWN, "$name: required $key could not be checked (${r(s.why)})")
                    }
                },
            ) { "required $key is available on both sides" }
        }

        rule.allowed?.let { allowed ->
            val list = allowed.joinToString(", ") { r(it) }
            out += combine(
                sides.map { (name, s) ->
                    if (s !is Side.Value) notAvailable(name, s)
                    else if (s.text in allowed) Outcome(PASS, "")
                    else Outcome(FAIL, "$name: $key '${r(s.text)}' is not one of the allowed values [$list]")
                },
            ) { "left '${r((left as Side.Value).text)}' and right '${r((right as Side.Value).text)}' are allowed values of $key" }
        }

        range?.let { rng ->
            out += combine(
                sides.map { (name, s) ->
                    if (s !is Side.Value) return@map notAvailable(name, s)
                    val v = NumericVersion.parse(s.text) ?: return@map Outcome(UNKNOWN, "$name: '${r(s.text)}' is not a numeric version")
                    if (rng.contains(v)) Outcome(PASS, "") else Outcome(FAIL, "$name: $key ${r(s.text)} is outside the range $rng")
                },
            ) { "left ${r((left as Side.Value).text)} and right ${r((right as Side.Value).text)} are within the range $rng" }
        }

        rule.match?.let { match ->
            if (left !is Side.Value || right !is Side.Value) {
                out += sides.filter { it.second !is Side.Value }.mapNotNull { (name, s) -> notAvailable(name, s) }
            } else {
                out += matchOutcome(rule, match, left.text, right.text, leftSnapshot, rightSnapshot, key, r)
            }
        }
        return out
    }

    private fun matchOutcome(
        rule: CompatRule,
        match: String,
        left: String,
        right: String,
        leftSnapshot: Snapshot,
        rightSnapshot: Snapshot,
        key: String,
        r: (String) -> String,
    ): Outcome {
        if (rule.section == "file") {
            val lf = leftSnapshot.projectFiles.files.first { it.path == rule.key }
            val rf = rightSnapshot.projectFiles.files.first { it.path == rule.key }
            val same = if (match == "exact") lf.sha256 == rf.sha256 else lf.sha256Lf == rf.sha256Lf
            val how = if (match == "exact") "content" else "content apart from line endings"
            return if (same) Outcome(PASS, "$key has the same $how on both sides") else Outcome(FAIL, "$key differs in $how between left and right")
        }
        if (match == "exact") {
            return if (left == right) Outcome(PASS, "left and right $key are both '${r(left)}'")
            else Outcome(FAIL, "left $key '${r(left)}' and right '${r(right)}' are not the same")
        }
        val lv = NumericVersion.parse(left)
        val rv = NumericVersion.parse(right)
        return when {
            lv == null || rv == null -> Outcome(UNKNOWN, "cannot compare the $match versions of '${r(left)}' and '${r(right)}': not numeric")
            lv.samePrefix(rv, if (match == "major") 1 else 2) -> Outcome(PASS, "left ${r(left)} and right ${r(right)} have the same $match version")
            else -> Outcome(FAIL, "left ${r(left)} and right ${r(right)} differ in the $match version")
        }
    }
}
