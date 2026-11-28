package devenvreceipt

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CodecTest {
    private val valid: String by lazy { runCli(listOf("snapshot", "--project", "examples/demo-project-a")).out }

    private fun malformed(text: String): String =
        assertFailsWith<Codec.MalformedInputException> { Codec.decodeSnapshot(text, "x.json") }.message!!

    @Test
    fun `round trips a snapshot`() {
        val snapshot = Codec.decodeSnapshot(valid)
        assertEquals(valid, Codec.encode(snapshot))
    }

    @Test
    fun `rejects malformed JSON and wrong shapes`() {
        assertTrue("not a dev-env-receipt snapshot" in malformed("{"))
        assertTrue("not a dev-env-receipt snapshot" in malformed("[]"))
        assertTrue("not a dev-env-receipt snapshot" in malformed("{}"))
        assertTrue("not a dev-env-receipt snapshot" in malformed(valid.replace("\"probes\": [", "\"probes\": 5, \"x\": [")))
        assertTrue("not a dev-env-receipt snapshot" in malformed(valid.replace("\"paths_redacted\": true", "\"paths_redacted\": \"yes\"")))
        assertTrue("not a dev-env-receipt snapshot" in malformed("$valid,"))
        assertTrue("not a dev-env-receipt snapshot" in malformed(valid.replace("{", "{ // comment\n")))
    }

    @Test
    fun `rejects unsupported schema versions and foreign tools`() {
        assertTrue("unsupported schema_version '2.0'" in malformed(valid.replace("\"schema_version\": \"1.0\"", "\"schema_version\": \"2.0\"")))
        assertTrue("unsupported schema_version" in malformed(valid.replace("\"schema_version\": \"1.0\"", "\"schema_version\": \"1\"")))
        assertTrue("tool.name" in malformed(valid.replace("\"name\": \"dev-env-receipt\"", "\"name\": \"other\"")))
    }

    @Test
    fun `rejects inconsistent content`() {
        assertTrue("unknown status 'installed'" in malformed(valid.replaceFirst("\"status\": \"found\"", "\"status\": \"installed\"")))
        assertTrue("version must be set" in malformed(valid.replaceFirst("\"status\": \"not-found\"", "\"status\": \"found\"")))
        assertTrue("malformed sha256" in malformed(Regex("\"sha256\": \"[0-9a-f]{64}\"").replaceFirst(valid, "\"sha256\": \"ABC\"")))
        val doubled = Codec.decodeSnapshot(valid).let { it.copy(probes = it.probes + it.probes.first()) }
        assertTrue("appears twice" in malformed(Codec.encode(doubled)))
    }

    @Test
    fun `accepts newer minor versions with unknown properties`() {
        val newer = valid.replace("\"schema_version\": \"1.0\"", "\"schema_version\": \"1.7\", \"future_field\": {\"a\": [1, 2]}")
        assertEquals("1.7", Codec.decodeSnapshot(newer).schemaVersion)
    }

    @Test
    fun `error messages neutralise control characters`() {
        val message = malformed(valid.replace("\"schema_version\": \"1.0\"", "\"schema_version\": \"\\u001b[31m9\""))
        assertTrue(Char(27) !in message, message)
    }

    @Test
    fun `rejects oversized, non-UTF-8 and missing files`() = withTempDir { dir ->
        val big = dir.resolve("big.json")
        Files.newOutputStream(big).use { out -> repeat(6) { out.write(ByteArray(1024 * 1024) { ' '.code.toByte() }) } }
        assertTrue("larger than 5 MiB" in assertFailsWith<Codec.MalformedInputException> { Codec.readSnapshot(big) }.message!!)
        val latin1 = dir.writeBytes("latin1.json", byteArrayOf('{'.code.toByte(), 0xE9.toByte(), '}'.code.toByte()))
        assertTrue("not valid UTF-8" in assertFailsWith<Codec.MalformedInputException> { Codec.readSnapshot(latin1) }.message!!)
        assertTrue("not a readable file" in assertFailsWith<Codec.MalformedInputException> { Codec.readSnapshot(dir.resolve("none.json")) }.message!!)
        val bom = dir.writeBytes("bom.json", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + valid.toByteArray())
        assertEquals("1.0", Codec.readSnapshot(bom).schemaVersion)
    }
}
