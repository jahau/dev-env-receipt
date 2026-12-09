package devenvreceipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class VersionsTest {
    private fun v(text: String) = NumericVersion.parse(text)!!

    private fun inRange(range: String, version: String) = VersionRange.parse(range).contains(v(version))

    @Test
    fun `parses the numeric prefix of recorded versions`() {
        assertEquals("21.0.5", v("21.0.5+11").toString())
        assertEquals("6.8.0", v("6.8.0-synthetic").toString())
        assertEquals("1.8.0", v("1.8.0_392").toString())
        assertEquals("15.1", v("15.1").toString())
        assertNull(NumericVersion.parse("unknown"))
        assertNull(NumericVersion.parse("v20.1.0"))
        assertNull(NumericVersion.parse("1234567890.1"), "more than 9 digits is not a version")
    }

    @Test
    fun `compares component-wise with missing components as zero`() {
        assertTrue(v("20.11.1") > v("20.9.9"))
        assertTrue(v("3.12") < v("3.12.1"))
        assertEquals(v("21"), v("21.0.0"))
        assertTrue(v("20.11.1").samePrefix(v("20.12.0"), 1))
        assertFalse(v("20.11.1").samePrefix(v("20.12.0"), 2))
    }

    @Test
    fun `range comparators, prefixes and alternatives`() {
        assertTrue(inRange(">=20.11 <21", "20.11.0"))
        assertTrue(inRange(">=20.11 <21", "20.19.2"))
        assertFalse(inRange(">=20.11 <21", "20.10.9"))
        assertFalse(inRange(">=20.11 <21", "21.0.0"))
        assertTrue(inRange("20.x", "20.0.1"))
        assertTrue(inRange("20", "20.18.0"))
        assertFalse(inRange("20.x", "21.0.0"))
        assertTrue(inRange("=3.12", "3.12.8"))
        assertFalse(inRange("3.12", "3.13.0"))
        assertTrue(inRange("17.x || 21.x", "21.0.6"))
        assertFalse(inRange("17.x || 21.x", "19.0.2"))
        assertTrue(inRange(">2 <=3", "3.0.0"))
        assertFalse(inRange(">2 <=3", "2.0.0"))
        assertEquals(">=20 <21", VersionRange.parse("  >=20   <21 ").toString())
    }

    @Test
    fun `rejects ranges it cannot interpret`() {
        for (bad in listOf("", "^20", "~1.2", ">=20.x", "20 ||", "latest", ">= 20", "1.2.3.4.5.6.7", "x".repeat(201), List(17) { ">=1" }.joinToString(" "))) {
            assertFailsWith<VersionRange.InvalidRangeException>(bad) { VersionRange.parse(bad) }
        }
    }
}
