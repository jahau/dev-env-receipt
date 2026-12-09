package devenvreceipt

/** Markdown renderers. Untrusted values are escaped so they cannot break tables or inject markup. */
object Markdown {
    fun snapshot(s: Snapshot): String {
        val o = StringBuilder()
        o.line("# Development environment receipt")
        o.line()
        o.line("- Label: ${s.label?.let(::cell) ?: "_none_"}")
        o.line("- Tool: dev-env-receipt ${cell(s.tool.version)} (snapshot schema ${cell(s.schemaVersion)})")
        o.line()
        o.line("## Platform")
        o.line()
        o.line("| OS family | OS | OS version | Architecture | Java runtime |")
        o.line("|---|---|---|---|---|")
        val p = s.platform
        o.line("| ${cell(p.osFamily)} | ${cell(p.osName)} | ${cell(p.osVersion)} | ${cell(p.arch)} | ${cell(s.runtime.javaVersion)} (${cell(s.runtime.javaVendor)}) |")
        o.line()
        o.line("## Tools")
        o.line()
        if (s.probes.isEmpty()) {
            o.line("No probes were run.")
        } else {
            o.line("| Tool | Status | Version | Detail |")
            o.line("|---|---|---|---|")
            for (r in s.probes) {
                o.line("| ${cell(r.id)} | ${cell(r.status)} | ${r.version?.let(::cell) ?: "-"} | ${r.detail?.let(::cell) ?: ""} |")
            }
        }
        o.line()
        o.line("## Project files")
        o.line()
        if (s.projectFiles.files.isEmpty()) {
            o.line("No project files were selected or found.")
        } else {
            o.line("| File | Status | Bytes | SHA-256 |")
            o.line("|---|---|---|---|")
            for (f in s.projectFiles.files) {
                val hash = f.sha256?.let { "`${it.take(16)}`" } ?: (f.reason?.let(::cell) ?: "")
                o.line("| ${cell(f.path)} | ${cell(f.status)} | ${f.bytes ?: "-"} | $hash |")
            }
        }
        o.line()
        o.line("## Privacy")
        o.line()
        o.line(if (s.privacy.pathsRedacted) "- Local paths are redacted." else "- Local paths are included (home directory shown as `~`).")
        o.line("- Environment-variable values are never captured.")
        o.line("- Probe output is reduced to a version number; raw output is not stored.")
        o.line("- Review this receipt before sharing it.")
        return o.toString()
    }

    fun diff(d: DiffReport): String {
        val o = StringBuilder()
        o.line("# Development environment diff")
        o.line()
        o.line("- Left: ${side(d.left)}")
        o.line("- Right: ${side(d.right)}")
        o.line("- Summary: ${d.summary.changed} changed, ${d.summary.added} added, ${d.summary.removed} removed, ${d.summary.unchanged} unchanged")
        o.line()
        if (d.changes.isEmpty()) {
            o.line("No differences.")
        } else {
            o.line("| Section | Item | Change | Left | Right |")
            o.line("|---|---|---|---|---|")
            for (c in d.changes) {
                o.line("| ${cell(c.section)} | ${cell(c.key)} | ${cell(c.change)} | ${c.left?.let(::cell) ?: "-"} | ${c.right?.let(::cell) ?: "-"} |")
            }
        }
        if (d.notes.isNotEmpty()) {
            o.line()
            o.line("## Notes")
            o.line()
            d.notes.forEach { o.line("- ${cell(it)}") }
        }
        return o.toString()
    }

    fun compat(c: CompatReport): String {
        val o = StringBuilder()
        o.line("# Development environment compatibility report")
        o.line()
        o.line("- Left: ${side(c.left)}")
        o.line("- Right: ${side(c.right)}")
        val rules = c.rules
        o.line(
            if (rules.schemaVersion == null) "- Rules: none given"
            else "- Rules: ${rules.count} (rules schema ${cell(rules.schemaVersion)}, sha256:${rules.sha256Lf?.take(12) ?: "-"})",
        )
        o.line("- Verdict: **${cell(c.verdict)}**")
        val s = c.summary
        o.line("- Summary: ${s.incompatible} incompatible, ${s.potentiallyIncompatible} potentially incompatible, ${s.unknown} unknown, ${s.compatible} compatible")
        o.line()
        if (c.findings.isEmpty()) {
            o.line("No findings.")
        } else {
            o.line("| Classification | Section | Item | Change | Left | Right | Rule | Reasons |")
            o.line("|---|---|---|---|---|---|---|---|")
            for (f in c.findings) {
                val reasons = f.reasons.joinToString("; ") { cell(it) }
                o.line(
                    "| ${cell(f.classification)} | ${cell(f.section)} | ${cell(f.key)} | ${cell(f.change)} | ${f.left?.let(::cell) ?: "-"} | " +
                        "${f.right?.let(::cell) ?: "-"} | ${cell(f.rule)} | $reasons |",
                )
            }
        }
        val described = c.findings.filter { it.ruleDescription != null }.associate { it.rule to it.ruleDescription!! }
        if (described.isNotEmpty()) {
            o.line()
            o.line("## Rules")
            o.line()
            for ((id, description) in described.toSortedMap()) o.line("- ${cell(id)}: ${cell(description)}")
        }
        o.line()
        o.line("## Notes")
        o.line()
        c.notes.forEach { o.line("- ${cell(it)}") }
        if (c.privacy.redactedValues > 0) o.line("- ${c.privacy.redactedValues} value(s) were redacted.")
        return o.toString()
    }

    private fun side(s: DiffSide): String =
        "${s.label?.let(::cell) ?: "_unlabelled_"} (dev-env-receipt ${cell(s.toolVersion)}, schema ${cell(s.schemaVersion)})"

    /**
     * Escapes a value for a Markdown table cell or list item: control characters become spaces,
     * and characters with Markdown or HTML meaning are backslash-escaped.
     */
    fun cell(value: String): String {
        val sb = StringBuilder()
        for (c in value) {
            when {
                c.code < 32 || c.code == 127 -> sb.append(' ')
                c in MARKDOWN_SPECIAL -> sb.append('\\').append(c)
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private const val MARKDOWN_SPECIAL = "\\`*_{}[]()<>#+!|~"

    private fun StringBuilder.line(text: String = "") {
        append(text).append('\n')
    }
}
