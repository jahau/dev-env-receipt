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

    fun encode(report: CompatReport): String = writer.encodeToString(CompatReport.serializer(), report) + "\n"

    fun readSnapshot(file: Path): Snapshot {
        val name = file.fileName?.toString() ?: file.toString()
        return decodeSnapshot(readText(file, name), name)
    }

    fun readRules(file: Path): RuleSet {
        val name = file.fileName?.toString() ?: file.toString()
        return decodeRules(readText(file, name), name)
    }

    /** Reads untrusted input: a regular file of at most [MAX_INPUT_BYTES], strict UTF-8, BOM removed. */
    private fun readText(file: Path, name: String): String {
        if (!Files.isRegularFile(file)) throw MalformedInputException("$name is not a readable file")
        val size = Files.size(file)
        if (size > MAX_INPUT_BYTES) throw MalformedInputException("$name is larger than ${MAX_INPUT_BYTES / 1024 / 1024} MiB")
        val bytes = Files.readAllBytes(file)
        val text = try {
            Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: java.nio.charset.CharacterCodingException) {
            throw MalformedInputException("$name is not valid UTF-8")
        }
        return text.removePrefix(Char(0xFEFF).toString())
    }

    // Rules are strict: an unknown or misspelt property is an error, never silently ignored.
    private val rulesReader = Json {
        ignoreUnknownKeys = false
        isLenient = false
        allowSpecialFloatingPointValues = false
        allowTrailingComma = false
        allowComments = false
    }

    private const val MAX_RULES = 1000
    private val RULE_ID = Regex("^[a-z0-9][a-z0-9._-]{0,63}$")
    private val PROBE_ID = Regex("^[a-z0-9][a-z0-9._-]{0,31}$")

    fun decodeRules(text: String, name: String = "rules"): RuleSet {
        val rules = try {
            rulesReader.decodeFromString(CompatRules.serializer(), text)
        } catch (e: SerializationException) {
            throw MalformedInputException("$name is not a dev-env-receipt rules file: ${firstLine(e.message)}")
        } catch (e: IllegalArgumentException) {
            throw MalformedInputException("$name is not a dev-env-receipt rules file: ${firstLine(e.message)}")
        }
        validate(rules, name)
        val sha = java.util.HexFormat.of().formatHex(
            java.security.MessageDigest.getInstance("SHA-256").digest(text.replace("\r\n", "\n").toByteArray(Charsets.UTF_8)),
        )
        return RuleSet(rules.schemaVersion, rules.rules, sha)
    }

    private fun validate(set: CompatRules, name: String) {
        if (!SCHEMA_1.matches(set.schemaVersion)) {
            throw MalformedInputException("$name: unsupported schema_version '${clip(set.schemaVersion)}' (this version reads 1.x)")
        }
        if (set.rules.size > MAX_RULES) throw MalformedInputException("$name: too many rules (${set.rules.size})")
        val ids = HashSet<String>()
        for (r in set.rules) {
            fun fail(msg: String): Nothing = throw MalformedInputException("$name: rule '${clip(r.id)}': $msg")
            if (!RULE_ID.matches(r.id)) fail("id must be 1 to 64 lower-case letters, digits, '.', '_' or '-'")
            if (!ids.add(r.id)) fail("id appears twice")
            if (r.section !in RuleSet.SECTIONS) fail("section must be one of ${RuleSet.SECTIONS.joinToString()}")
            when (r.section) {
                "platform" -> if (r.key !in RuleSet.PLATFORM_KEYS) fail("platform key must be one of ${RuleSet.PLATFORM_KEYS.joinToString()}")
                "runtime" -> if (r.key !in RuleSet.RUNTIME_KEYS) fail("runtime key must be one of ${RuleSet.RUNTIME_KEYS.joinToString()}")
                "probe" -> if (!PROBE_ID.matches(r.key)) fail("probe key '${clip(r.key)}' is not a probe id")
                "file" -> {
                    val normalised = try {
                        ProjectFileCollector.normalise(r.key)
                    } catch (e: ProjectFileCollector.InvalidPathException) {
                        fail("file key: ${e.message}")
                    }
                    if (normalised != r.key || r.key.length > 512) fail("file key must be a normalised relative path such as 'gradle/libs.versions.toml'")
                }
            }
            if (r.severity !in RuleSet.SEVERITIES) fail("severity must be '${Finding.INCOMPATIBLE}' or '${Finding.POTENTIALLY_INCOMPATIBLE}'")
            r.description?.let { if (it.length > 200 || it.any { c -> c.code < 32 || c.code == 127 }) fail("description must be at most 200 characters without control characters") }
            if (r.required != true && r.allowed == null && r.versions == null && r.match == null) {
                fail("has no check; give at least one of required, allowed, versions or match")
            }
            if (r.required != null && r.section !in setOf("probe", "file")) fail("required applies only to probe and file rules")
            r.allowed?.let { allowed ->
                if (r.section !in setOf("platform", "runtime")) fail("allowed applies only to platform and runtime rules")
                if (allowed.isEmpty() || allowed.size > 100) fail("allowed must list 1 to 100 values")
                if (allowed.any { it.isEmpty() || it.length > 128 || it.any { c -> c.code < 32 || c.code == 127 } }) fail("allowed values must be 1 to 128 characters")
            }
            r.versions?.let { range ->
                if (!RuleSet.isVersioned(r.section, r.key)) fail("versions applies only to probes, platform os_version and runtime java_version")
                try {
                    VersionRange.parse(range)
                } catch (e: VersionRange.InvalidRangeException) {
                    fail(e.message.orEmpty())
                }
            }
            r.match?.let { match ->
                val allowed = when {
                    r.section == "file" -> RuleSet.FILE_MATCHES
                    RuleSet.isVersioned(r.section, r.key) -> RuleSet.VERSION_MATCHES
                    else -> setOf("exact")
                }
                if (match !in allowed) fail("match for ${r.section} '${clip(r.key)}' must be one of ${allowed.sorted().joinToString()}")
            }
        }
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
