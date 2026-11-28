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
