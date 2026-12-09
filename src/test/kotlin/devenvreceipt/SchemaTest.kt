package devenvreceipt

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A minimal JSON Schema checker for the keywords the two schemas use (type, const, enum,
 * properties, required, items, minimum, maxLength, maxItems, pattern, local ref), so the tests
 * need no schema library.
 */
private class Validator(private val root: JsonObject) {
    private val known = setOf(
        "\$schema", "\$id", "title", "description", "type", "const", "enum", "properties", "required",
        "items", "minimum", "maxLength", "maxItems", "pattern", "\$ref", "\$defs",
    )

    fun validate(value: JsonElement): List<String> = mutableListOf<String>().also { check(root, value, "$", it) }

    private fun check(schema: JsonObject, value: JsonElement, at: String, errors: MutableList<String>) {
        schema.keys.firstOrNull { it !in known }?.let { error("unsupported keyword $it") }
        schema["\$ref"]?.let { ref ->
            val name = ref.jsonPrimitive.content.removePrefix("#/\$defs/")
            check(root.getValue("\$defs").jsonObject.getValue(name).jsonObject, value, at, errors)
            return
        }
        schema["type"]?.let { t ->
            val types = if (t is JsonArray) t.map { it.jsonPrimitive.content } else listOf(t.jsonPrimitive.content)
            if (types.none { matches(value, it) }) {
                errors += "$at: expected $types"
                return
            }
        }
        schema["const"]?.let { if (it != value) errors += "$at: expected const $it" }
        schema["enum"]?.let { if (value !in it.jsonArray) errors += "$at: $value not in ${it.jsonArray}" }
        if (value is JsonPrimitive && value !is JsonNull) {
            schema["minimum"]?.let { m -> value.doubleOrNull?.let { if (it < m.jsonPrimitive.content.toDouble()) errors += "$at: below minimum" } }
            if (value.isString) {
                schema["maxLength"]?.let { if (value.content.length > it.jsonPrimitive.content.toInt()) errors += "$at: too long" }
                schema["pattern"]?.let { if (!Regex(it.jsonPrimitive.content).containsMatchIn(value.content)) errors += "$at: pattern" }
            }
        }
        if (value is JsonObject) {
            schema["required"]?.jsonArray?.forEach { r -> if (r.jsonPrimitive.content !in value) errors += "$at: missing ${r.jsonPrimitive.content}" }
            val props = schema["properties"]?.jsonObject
            for ((k, v) in value) props?.get(k)?.let { check(it.jsonObject, v, "$at.$k", errors) }
        }
        if (value is JsonArray) {
            schema["maxItems"]?.let { if (value.size > it.jsonPrimitive.content.toInt()) errors += "$at: too many items" }
            schema["items"]?.let { item -> value.forEachIndexed { i, v -> check(item.jsonObject, v, "$at[$i]", errors) } }
        }
    }

    private fun matches(v: JsonElement, type: String) = when (type) {
        "object" -> v is JsonObject
        "array" -> v is JsonArray
        "null" -> v is JsonNull
        "string" -> v is JsonPrimitive && v !is JsonNull && v.isString
        "boolean" -> v is JsonPrimitive && !v.isString && v.booleanOrNull != null
        "integer" -> v is JsonPrimitive && !v.isString && v.longOrNull != null
        "number" -> v is JsonPrimitive && !v.isString && v.doubleOrNull != null
        else -> error("unknown type $type")
    }
}

class SchemaTest {
    private fun schema(name: String) = Files.readString(repoRoot.resolve("schemas/$name")).replace("\r\n", "\n")

    private fun validator(name: String) = Validator(Json.parseToJsonElement(schema(name)).jsonObject)

    @Test
    fun `snapshots validate against the snapshot schema`() {
        val v = validator("snapshot-v1.schema.json")
        for (args in listOf(
            listOf("snapshot", "--project", "examples/demo-project-a", "--label", "a"),
            listOf("snapshot", "--project", "examples/demo-project-b", "--include-paths", "--file", "missing.txt"),
            listOf("snapshot", "--no-probes", "--no-default-files"),
        )) {
            assertEquals(emptyList(), v.validate(Json.parseToJsonElement(runCli(args).out)), "args $args")
        }
    }

    @Test
    fun `diff reports validate against the diff schema`() {
        val text = Files.readString(repoRoot.resolve("examples/diff.json"))
        assertEquals(emptyList(), validator("diff-v1.schema.json").validate(Json.parseToJsonElement(text)))
    }

    @Test
    fun `compatibility reports validate against the compat schema`() {
        val v = validator("compat-v1.schema.json")
        val dir = "src/test/fixtures/compat"
        for (args in listOf(
            listOf("compat", "examples/machine-a.json", "examples/machine-b.json", "--rules", "examples/compat-rules.json"),
            listOf("compat", "examples/machine-a.json", "examples/machine-b.json"),
            listOf("compat", "$dir/receipts/v0.1.0-machine-a.json", "$dir/receipts/sensitive-include-paths.json", "--rules", "$dir/rules/team.json"),
            listOf("compat", "$dir/receipts/v0.1.0-machine-a.json", "$dir/receipts/v0.1.0-machine-a.json"),
        )) {
            assertEquals(emptyList(), v.validate(Json.parseToJsonElement(runCli(args + listOf("--format", "json")).out)), "args $args")
        }
    }

    @Test
    fun `rules files validate against the rules schema`() {
        val v = validator("compat-rules-v1.schema.json")
        for (file in listOf("examples/compat-rules.json", "src/test/fixtures/compat/rules/team.json")) {
            assertEquals(emptyList(), v.validate(Json.parseToJsonElement(Files.readString(repoRoot.resolve(file)))), file)
        }
    }

    /**
     * Published 1.0 schemas are frozen: compatible additions bump the 1.x version constant and
     * these hashes together with docs/schema-compatibility.md; breaking changes need v2 files.
     */
    @Test
    fun `published schemas are frozen`() {
        fun sha(name: String) = java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(schema(name).toByteArray()))
        assertEquals(
            mapOf(
                "snapshot" to (SNAPSHOT_SCHEMA_VERSION to SNAPSHOT_SHA),
                "diff" to (DIFF_SCHEMA_VERSION to DIFF_SHA),
                "compat" to (COMPAT_SCHEMA_VERSION to COMPAT_SHA),
                "compat-rules" to (COMPAT_RULES_SCHEMA_VERSION to COMPAT_RULES_SHA),
            ),
            mapOf(
                "snapshot" to (SNAPSHOT_SCHEMA_VERSION to sha("snapshot-v1.schema.json")),
                "diff" to (DIFF_SCHEMA_VERSION to sha("diff-v1.schema.json")),
                "compat" to (COMPAT_SCHEMA_VERSION to sha("compat-v1.schema.json")),
                "compat-rules" to (COMPAT_RULES_SCHEMA_VERSION to sha("compat-rules-v1.schema.json")),
            ),
        )
    }

    private companion object {
        const val SNAPSHOT_SHA = "76cf48438dc232b20c477dae47bb9192a8e7dd98af01bf566b6408060cc143dd"
        const val DIFF_SHA = "869d43f00fc62c6b5b628023a2179333539f1c761187ca7b6f3410950ca94774"
        const val COMPAT_SHA = "00092c9c687bfb1a10f27109c790aa48fe15cfd1711eb08b39fe459578a47c13"
        const val COMPAT_RULES_SHA = "6f0e8bd756767862bb59045441978ee2b44fb541234e11734bed846fd0d5dfd4"
    }
}
