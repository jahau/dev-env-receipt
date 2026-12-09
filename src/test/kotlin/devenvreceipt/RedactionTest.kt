package devenvreceipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RedactionTest {
    private fun redact(text: String) = Redactor.apply(text)

    @Test
    fun `leaves ordinary report values alone`() {
        for (value in listOf(
            "Linux", "Mac OS X", "6.8.0-synthetic", "Azul Systems, Inc.", "21.0.5", "not-found", "skipped (too-large)",
            "sha256:a5f676ab77b9", "gradle/wrapper/gradle-wrapper.properties", ">=20.11 <21 || 22.x", "machine-a", "~/.sdkman/candidates",
        )) {
            assertEquals(value, redact(value))
        }
    }

    @Test
    fun `redacts home directories and other absolute paths`() {
        assertEquals("<redacted:home>/.sdkman", redact("/home/alice/.sdkman"))
        assertEquals("<redacted:home>/Library/Java", redact("/Users/alice/Library/Java"))
        assertEquals("<redacted:home>\\scoop\\git.exe", redact("C:\\Users\\alice\\scoop\\git.exe"))
        assertEquals("<redacted:home>/x", redact("c:/Users/alice/x"))
        assertEquals("<redacted:home>/.npmrc", redact("/root/.npmrc"))
        assertEquals("<redacted:home>/bin", redact("~alice/bin"))
        assertEquals("tool at <redacted:path>", redact("tool at /opt/tools/bin/node"))
        assertEquals("<redacted:path>", redact("D:\\work\\project"))
        assertEquals("<redacted:path>", redact("\\\\fileserver\\share\\dir"))
    }

    @Test
    fun `redacts credentials, tokens, secrets and e-mail addresses`() {
        assertEquals("https://<redacted:credentials>@repo.example.com/x", redact("https://deploy:s3cr3t@repo.example.com/x"))
        assertEquals("API_TOKEN=<redacted:secret>", redact("API_TOKEN=abc123"))
        assertEquals("password: <redacted:secret> rest", redact("password: \"two words\" rest"))
        assertEquals("<redacted:email>", redact("alice@example.com"))
        assertEquals("Bearer <redacted:secret>", redact("Bearer abcdefghijkl"))
        // Built by concatenation so no token-shaped literal is committed.
        val github = "gh" + "p_" + "A1b2C3d4E5f6G7h8I9j0K1l2"
        val aws = "AK" + "IA" + "ABCDEFGHIJKLMNOP"
        assertEquals("x <redacted:secret> y <redacted:secret>", redact("x $github y $aws"))
        val pem = "-----BEGIN " + "PRIVATE KEY-----\nMIIabc\n-----END " + "PRIVATE KEY-----"
        assertEquals("<redacted:secret>", redact(pem))
    }

    @Test
    fun `counts distinct redacted values`() {
        val r = Redactor()
        r.redact("/home/alice/a")
        r.redact("/home/alice/a")
        r.redact("Linux")
        r.redact("bob@example.com")
        assertEquals(2, r.redactedValues)
        assertTrue(r.redactOrNull(null) == null)
    }
}
