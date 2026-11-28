package devenvreceipt

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

/** JSON encoding and strict decoding of snapshots and diff reports. */
object Codec {
    /** Largest snapshot file `diff` will read. */
    const val MAX_INPUT_BYTES: Long = 5L * 1024 * 1024

    private const val MAX_PROBES = 500
    private const val MAX_FILES = 10_000
    private val SCHEMA_1 = Regex("^1\\.[0-9]{1,4}$")
    private val SHA256 = Regex("^[0-9a-f]{64}$")

    private val writer = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        encodeDefaults = true
        explicitNulls = true
    }

    // Unknown properties are ignored so 1.x readers accept files from later 1.y writers.
    private val reader = Json {
        ignoreUnknownKeys = true
        isLenient = false
        allowSpecialFloatingPointValues = false
        allowTrailingComma = false
        allowComments = false
    }

    class MalformedInputException(message: String) : Exception(message)

    fun encode(snapshot: Snapshot): String = writer.encodeToString(Snapshot.serializer(), snapshot) + "\n"

    fun encode(diff: DiffReport): String = writer.encodeToString(DiffReport.serializer(), diff) + "\n"

    fun readSnapshot(file: Path): Snapshot {
        val name = file.fileName?.toString() ?: file.toString()
        if (!Files.isRegularFile(file)) throw MalformedInputException("$name is not a readable file")
        val size = Files.size(file)
        if (size > MAX_INPUT_BYTES) throw MalformedInputException("$name is larger than ${MAX_INPUT_BYTES / 1024 / 1024} MiB")
        val bytes = Files.readAllBytes(file)
        val text = try {
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            throw MalformedInputException("$name is not valid UTF-8")
        }
        return decodeSnapshot(text.removePrefix(Char(0xFEFF).toString()), name)
    }

    fun decodeSnapshot(text: String, name: String = "input"): Snapshot {
        val snapshot = try {
            reader.decodeFromString(Snapshot.serializer(), text)
        } catch (e: SerializationException) {
            throw MalformedInputException("$name is not a dev-env-receipt snapshot: ${firstLine(e.message)}")
        } catch (e: IllegalArgumentException) {
            throw MalformedInputException("$name is not a dev-env-receipt snapshot: ${firstLine(e.message)}")
        }
        validate(snapshot, name)
        return snapshot
    }

    private fun validate(s: Snapshot, name: String) {
        fun fail(msg: String): Nothing = throw MalformedInputException("$name: $msg")
        if (!SCHEMA_1.matches(s.schemaVersion)) {
            fail("unsupported schema_version '${clip(s.schemaVersion)}' (this version reads 1.x)")
        }
        if (s.tool.name != "dev-env-receipt") fail("tool.name is '${clip(s.tool.name)}', expected 'dev-env-receipt'")
        if (s.probes.size > MAX_PROBES) fail("too many probes (${s.probes.size})")
        if (s.projectFiles.files.size > MAX_FILES) fail("too many project files (${s.projectFiles.files.size})")
        val ids = HashSet<String>()
        for (p in s.probes) {
            if (p.status !in ProbeResult.STATUSES) fail("probe '${clip(p.id)}' has unknown status '${clip(p.status)}'")
            if (!ids.add(p.id)) fail("probe '${clip(p.id)}' appears twice")
            if ((p.status == ProbeResult.FOUND) != (p.version != null)) fail("probe '${clip(p.id)}': version must be set exactly when status is found")
        }
        val paths = HashSet<String>()
        for (f in s.projectFiles.files) {
            if (f.status !in FileEntry.STATUSES) fail("file '${clip(f.path)}' has unknown status '${clip(f.status)}'")
            if (!paths.add(f.path)) fail("file '${clip(f.path)}' appears twice")
            if (f.status == FileEntry.PRESENT && (f.sha256 == null || f.sha256Lf == null)) fail("file '${clip(f.path)}' is present but has no hash")
            for (h in listOfNotNull(f.sha256, f.sha256Lf)) {
                if (!SHA256.matches(h)) fail("file '${clip(f.path)}' has a malformed sha256")
            }
        }
    }

    private fun firstLine(message: String?): String = clip(message?.lineSequence()?.firstOrNull().orEmpty(), 200)

    /** Shortens and neutralises untrusted text before it appears in an error message. */
    fun clip(value: String, max: Int = 80): String {
        val safe = value.map { if (it.code < 32 || it.code == 127) '?' else it }.joinToString("")
        return if (safe.length <= max) safe else safe.take(max) + "..."
    }
}
