package app.txttopdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {

    private val hour = 60 * 60 * 1000L
    private val install = 1_000_000_000_000L

    private fun policy(start: Long, minutes: Int = 1, permanent: Boolean = false, manual: Boolean = false) =
        LogPolicy(install, start, minutes, permanent, manual)

    @Test fun logActiveDuringFirst24Hours() {
        val p = policy(start = install + 5 * hour)
        assertTrue(p.isActive(install + 23 * hour))
        assertEquals(install + 24 * hour, p.activeUntil(install + 23 * hour))
    }

    @Test fun logOnlyFirstMinuteAfterRestartLater() {
        val start = install + 48 * hour
        val p = policy(start)
        assertTrue(p.isActive(start + 30_000))
        assertFalse(p.isActive(start + 61_000))
        assertNull(p.activeUntil(start + 61_000))
    }

    @Test fun logCustomMinutesAfterStart() {
        val start = install + 48 * hour
        val p = policy(start, minutes = 15)
        assertTrue(p.isActive(start + 14 * 60_000))
        assertFalse(p.isActive(start + 16 * 60_000))
    }

    @Test fun logPermanentAndManual() {
        val start = install + 48 * hour
        assertTrue(policy(start, permanent = true).isActive(start + 1000 * hour))
        assertTrue(policy(start, manual = true).isActive(start + 1000 * hour))
        assertEquals(Long.MAX_VALUE, policy(start, manual = true).activeUntil(start))
    }

    @Test fun durationFormat() {
        assertEquals("0:00", TimeFormat.duration(0))
        assertEquals("1:05", TimeFormat.duration(65_000))
        assertEquals("1:02:05", TimeFormat.duration(3_725_000))
    }

    @Test fun etaNeedsSomeProgress() {
        assertNull(Eta.remainingMs(500, 0.5f))
        assertNull(Eta.remainingMs(10_000, 0.001f))
        assertEquals(10_000L, Eta.remainingMs(10_000, 0.5f))
        assertEquals(0L, Eta.remainingMs(10_000, 1f))
    }

    @Test fun overallProgressWeightedBySize() {
        val sizes = listOf(100L, 300L)
        assertEquals(0f, Eta.overall(sizes, 0, 0f), 0.0001f)
        assertEquals(0.25f, Eta.overall(sizes, 0, 1f), 0.0001f)
        assertEquals(0.625f, Eta.overall(sizes, 1, 0.5f), 0.0001f)
        assertEquals(1f, Eta.overall(sizes, 1, 1f), 0.0001f)
        // unknown sizes count equally
        assertEquals(0.5f, Eta.overall(listOf(0L, 0L), 1, 0f), 0.0001f)
    }

    @Test fun elevenLanguages() {
        assertEquals(11, Languages.all.size)
        assertEquals(listOf("de", "en", "zh", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur"), Languages.all.map { it.tag })
    }
}
