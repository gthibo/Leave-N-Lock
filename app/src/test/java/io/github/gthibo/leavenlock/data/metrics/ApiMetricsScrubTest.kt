package io.github.gthibo.leavenlock.data.metrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** The detail backstop used by [ApiMetrics.record] and the one-time scrub of saved metrics. */
class ApiMetricsScrubTest {

    @Test
    fun fixedFailureReasonsAndClassNamesAreKept() {
        listOf(
            "IllegalStateException",
            "Hyundai returned HTTP 502 for lock.",
            "Network error sending US unlock.",
            "Hyundai error 5031: Unavailable",
        ).forEach { assertEquals(it, safeMetricsDetail(it)) }
        assertNull(safeMetricsDetail(null))
    }

    @Test
    fun detailsWithAnEmailOrUrlAreDropped() {
        listOf(
            "url=https://api.telematics.hyundaiusa.com/ac/v2/enrollment/details/me@example.com",
            "Hyundai error 1: Unknown user me@example.com",
            "Failed to connect to https://example.org",
            "GET /ac/v2/enrollment/details/someone failed",
            "Bad response URL=/x",
        ).forEach { assertNull(it, safeMetricsDetail(it)) }
    }

    @Test
    fun aSavedSnapshotWithLeakyDetailsIsScrubbedOnLoad() {
        val leaky = ApiCall(1L, "vehicles", 120, ApiOutcome.FAILURE,
            "Client request(GET https://host/ac/v2/enrollment/details/me@example.com) invalid")
        val fine = ApiCall(2L, "lock", 900, ApiOutcome.FAILURE, "Hyundai returned HTTP 502 for lock.")
        val ok = ApiCall(3L, "status", 300, ApiOutcome.SUCCESS)
        val saved = MetricsSnapshot(
            calls = listOf(ok, fine, leaky), totalCalls = 3, successCount = 1, failureCount = 2,
            lastCall = leaky,
        )

        val restored = saved.scrubbed()

        assertNull(restored.calls[2].detail)
        assertEquals("vehicles", restored.calls[2].operation)
        assertEquals(ApiOutcome.FAILURE, restored.calls[2].outcome)
        assertSame(fine, restored.calls[1])
        assertSame(ok, restored.calls[0])
        assertNull(restored.lastCall!!.detail)
        assertEquals(saved.totalCalls, restored.totalCalls)
        assertEquals(saved.failureCount, restored.failureCount)
    }

    @Test
    fun aCleanSnapshotIsUnchanged() {
        val clean = MetricsSnapshot(calls = listOf(ApiCall(1L, "lock", 10, ApiOutcome.SUCCESS)), totalCalls = 1)
        assertEquals(clean, clean.scrubbed())
    }
}
