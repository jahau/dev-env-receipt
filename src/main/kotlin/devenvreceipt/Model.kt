package devenvreceipt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Snapshot schema version written by this tool. Readers accept any 1.x. */
const val SNAPSHOT_SCHEMA_VERSION = "1.0"

/** Diff report schema version written by this tool. */
const val DIFF_SCHEMA_VERSION = "1.0"

@Serializable
data class ToolInfo(val name: String, val version: String)

@Serializable
data class PlatformInfo(
    @SerialName("os_family") val osFamily: String,
    @SerialName("os_name") val osName: String,
    @SerialName("os_version") val osVersion: String,
    val arch: String,
)

@Serializable
data class RuntimeInfo(
    @SerialName("java_version") val javaVersion: String,
    @SerialName("java_vendor") val javaVendor: String,
    @SerialName("java_home") val javaHome: String?,
)

/** Result of one allowlisted version probe. Raw probe output is never stored. */
@Serializable
data class ProbeResult(
    val id: String,
    val status: String,
    val version: String?,
    val executable: String?,
    val detail: String?,
) {
    companion object {
        const val FOUND = "found"
        const val NOT_FOUND = "not-found"
        const val TIMEOUT = "timeout"
        const val ERROR = "error"
        const val UNPARSED = "unparsed"
        val STATUSES = setOf(FOUND, NOT_FOUND, TIMEOUT, ERROR, UNPARSED)
    }
}

@Serializable
data class FileEntry(
    val path: String,
    val status: String,
    val bytes: Long?,
    val sha256: String?,
    @SerialName("sha256_lf") val sha256Lf: String?,
    val reason: String?,
) {
    companion object {
        const val PRESENT = "present"
        const val MISSING = "missing"
        const val SKIPPED = "skipped"
        val STATUSES = setOf(PRESENT, MISSING, SKIPPED)
    }
}

@Serializable
data class ProjectFiles(val root: String?, val files: List<FileEntry>)

@Serializable
data class Privacy(
    @SerialName("paths_redacted") val pathsRedacted: Boolean,
    @SerialName("environment_values") val environmentValues: String = "never-captured",
    @SerialName("probe_output") val probeOutput: String = "version-only",
)

@Serializable
data class Snapshot(
    @SerialName("schema_version") val schemaVersion: String,
    val tool: ToolInfo,
    val label: String? = null,
    val platform: PlatformInfo,
    val runtime: RuntimeInfo,
    val probes: List<ProbeResult>,
    @SerialName("project_files") val projectFiles: ProjectFiles,
    val privacy: Privacy,
)

@Serializable
data class DiffSide(
    val label: String?,
    @SerialName("schema_version") val schemaVersion: String,
    @SerialName("tool_version") val toolVersion: String,
)

@Serializable
data class DiffSummary(val added: Int, val removed: Int, val changed: Int, val unchanged: Int)

@Serializable
data class Change(
    val section: String,
    val key: String,
    val change: String,
    val left: String?,
    val right: String?,
) {
    companion object {
        const val ADDED = "added"
        const val REMOVED = "removed"
        const val CHANGED = "changed"
        const val LINE_ENDINGS_ONLY = "line-endings-only"
    }
}

@Serializable
data class DiffReport(
    @SerialName("schema_version") val schemaVersion: String,
    val tool: ToolInfo,
    val left: DiffSide,
    val right: DiffSide,
    val summary: DiffSummary,
    val changes: List<Change>,
    val notes: List<String>,
)

/** Compatibility report schema version written by this tool. */
const val COMPAT_SCHEMA_VERSION = "1.0"

/** Compatibility rules schema version written in examples. Readers accept any 1.x. */
const val COMPAT_RULES_SCHEMA_VERSION = "1.0"

/**
 * One configurable compatibility rule. It targets one item of the diff model ([section] and [key]
 * as in [Change]) and holds one or more checks; [severity] is the classification when a check
 * fails. Unknown properties are rejected so a misspelt check cannot be silently ignored.
 */
@Serializable
data class CompatRule(
    val id: String,
    val section: String,
    val key: String,
    val severity: String,
    val description: String? = null,
    val required: Boolean? = null,
    val allowed: List<String>? = null,
    val versions: String? = null,
    val match: String? = null,
)

@Serializable
data class CompatRules(
    @SerialName("schema_version") val schemaVersion: String,
    val rules: List<CompatRule>,
)

@Serializable
data class RulesInfo(
    @SerialName("schema_version") val schemaVersion: String?,
    val count: Int,
    @SerialName("sha256_lf") val sha256Lf: String?,
)

@Serializable
data class CompatSummary(
    val compatible: Int,
    @SerialName("potentially_incompatible") val potentiallyIncompatible: Int,
    val incompatible: Int,
    val unknown: Int,
)

/** A classified finding: which rule produced it, for which diff item, and why. */
@Serializable
data class Finding(
    val section: String,
    val key: String,
    val change: String,
    val left: String?,
    val right: String?,
    val classification: String,
    val rule: String,
    @SerialName("rule_description") val ruleDescription: String?,
    val reasons: List<String>,
) {
    companion object {
        const val COMPATIBLE = "compatible"
        const val POTENTIALLY_INCOMPATIBLE = "potentially-incompatible"
        const val INCOMPATIBLE = "incompatible"
        const val UNKNOWN = "unknown"

        /** From least to most severe; used for the verdict and `--fail-on`. */
        val SEVERITY_ORDER = listOf(COMPATIBLE, UNKNOWN, POTENTIALLY_INCOMPATIBLE, INCOMPATIBLE)

        /** [change] of a finding whose item is identical in both snapshots. */
        const val UNCHANGED = "unchanged"

        /** Rule id of findings for differences that no configured rule covers. */
        const val NO_MATCHING_RULE = "builtin:no-matching-rule"
    }
}

@Serializable
data class CompatPrivacy(
    @SerialName("redacted_values") val redactedValues: Int,
    @SerialName("paths_compared") val pathsCompared: Boolean = false,
)

@Serializable
data class CompatReport(
    @SerialName("schema_version") val schemaVersion: String,
    val tool: ToolInfo,
    val left: DiffSide,
    val right: DiffSide,
    val rules: RulesInfo,
    val verdict: String,
    val summary: CompatSummary,
    val findings: List<Finding>,
    val notes: List<String>,
    val privacy: CompatPrivacy,
)
