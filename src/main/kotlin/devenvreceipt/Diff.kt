package devenvreceipt

/**
 * Compares two snapshots field by field. Output order is fixed: platform, runtime, probes, files;
 * within a section by key. Paths and probe executables are not compared (they are machine-local
 * and usually redacted).
 */
object Differ {
    fun diff(left: Snapshot, right: Snapshot, toolVersion: String): DiffReport {
        val changes = mutableListOf<Change>()
        var unchanged = 0

        fun compare(section: String, key: String, l: String?, r: String?) {
            when {
                l == r -> unchanged++
                l == null -> changes += Change(section, key, Change.ADDED, null, r)
                r == null -> changes += Change(section, key, Change.REMOVED, l, null)
                else -> changes += Change(section, key, Change.CHANGED, l, r)
            }
        }

        compare("platform", "os_family", left.platform.osFamily, right.platform.osFamily)
        compare("platform", "os_name", left.platform.osName, right.platform.osName)
        compare("platform", "os_version", left.platform.osVersion, right.platform.osVersion)
        compare("platform", "arch", left.platform.arch, right.platform.arch)
        compare("runtime", "java_vendor", left.runtime.javaVendor, right.runtime.javaVendor)
        compare("runtime", "java_version", left.runtime.javaVersion, right.runtime.javaVersion)

        val lp = left.probes.associateBy { it.id }
        val rp = right.probes.associateBy { it.id }
        for (id in (lp.keys + rp.keys).sorted()) {
            compare("probe", id, lp[id]?.let(::probeValue), rp[id]?.let(::probeValue))
        }

        val lf = left.projectFiles.files.associateBy { it.path }
        val rf = right.projectFiles.files.associateBy { it.path }
        for (path in (lf.keys + rf.keys).sorted()) {
            val l = lf[path]
            val r = rf[path]
            if (l != null && r != null && l.status == FileEntry.PRESENT && r.status == FileEntry.PRESENT &&
                l.sha256 != r.sha256 && l.sha256Lf == r.sha256Lf
            ) {
                changes += Change("file", path, Change.LINE_ENDINGS_ONLY, fileValue(l), fileValue(r))
            } else {
                compare("file", path, l?.let(::fileValue), r?.let(::fileValue))
            }
        }

        val notes = mutableListOf<String>()
        if (left.schemaVersion != right.schemaVersion) {
            notes += "The snapshots use different schema versions (${left.schemaVersion} and ${right.schemaVersion})."
        }
        val lIds = lp.keys
        val rIds = rp.keys
        if (lIds != rIds) notes += "The snapshots ran different probe sets; added or removed probes may only reflect that."
        notes += "Paths, probe executables and java_home are not compared."

        return DiffReport(
            DIFF_SCHEMA_VERSION,
            ToolInfo("dev-env-receipt", toolVersion),
            DiffSide(left.label, left.schemaVersion, left.tool.version),
            DiffSide(right.label, right.schemaVersion, right.tool.version),
            DiffSummary(
                added = changes.count { it.change == Change.ADDED },
                removed = changes.count { it.change == Change.REMOVED },
                changed = changes.count { it.change == Change.CHANGED || it.change == Change.LINE_ENDINGS_ONLY },
                unchanged = unchanged,
            ),
            changes,
            notes,
        )
    }

    /** "21.0.5" when found, otherwise the status ("not-found", "timeout", ...). */
    fun probeValue(p: ProbeResult): String = if (p.status == ProbeResult.FOUND) p.version!! else p.status

    /** "sha256:<first 12>" when present, otherwise the status (and reason). */
    fun fileValue(f: FileEntry): String = when (f.status) {
        FileEntry.PRESENT -> "sha256:" + f.sha256!!.take(12)
        FileEntry.SKIPPED -> "skipped (${f.reason ?: "unknown"})"
        else -> f.status
    }
}
