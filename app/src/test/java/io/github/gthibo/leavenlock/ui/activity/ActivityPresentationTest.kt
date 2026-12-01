package io.github.gthibo.leavenlock.ui.activity

import io.github.gthibo.leavenlock.domain.ActivityItem
import io.github.gthibo.leavenlock.domain.LogEntry
import io.github.gthibo.leavenlock.domain.LogLevel
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ActivityPresentationTest {
    private val zone = ZoneId.of("America/Chicago")
    private fun at(m: Int, d: Int, h: Int, min: Int): Long =
        LocalDateTime.of(2026, m, d, h, min).atZone(zone).toInstant().toEpochMilli()
    private val now = at(12, 1, 10, 0)

    private fun entry(
        t: Long,
        message: String = "msg",
        level: LogLevel = LogLevel.INFO,
        runId: Long? = null,
        outcome: Boolean = false,
        prelude: Boolean = false,
        headline: String? = null,
        detail: String? = null,
        manual: Boolean = false,
    ) = LogEntry(t, level, message, runId, outcome, prelude, headline, detail, manual)

    private fun run(id: Long, t: Long, headline: String?, withOutcome: Boolean = true): ActivityItem.Run {
        val start = entry(t, "Started", runId = id)
        val end = if (withOutcome) {
            entry(t + 1000, "$headline. long", LogLevel.SUCCESS, id, outcome = true, headline = headline, detail = "d")
        } else null
        return ActivityItem.Run(id, listOfNotNull(start, end), end, t)
    }

    @Test fun runWithOutcomeUsesHeadlineAndDetail() {
        val out = entry(2000, "Locked. Hyundai confirmed it.", LogLevel.SUCCESS, 1, true, headline = "Locked", detail = "Hyundai confirmed it")
        val item = ActivityItem.Run(1, listOf(entry(1000, runId = 1), out), out, 1000)
        assertEquals(RowText("Locked", "Hyundai confirmed it", LogLevel.SUCCESS, false, false, true), rowText(item))
    }

    @Test fun oldEntryWithoutHeadlineFallsBackToMessage() {
        val out = entry(2000, "Locked. Hyundai confirmed it.", LogLevel.SUCCESS, 1, true)
        val item = ActivityItem.Run(1, listOf(out), out, 2000)
        val r = rowText(item)
        assertEquals("Locked. Hyundai confirmed it.", r.headline)
        assertEquals(null, r.detail)
    }

    @Test fun runWithoutOutcomeShowsLatestStepAndIsNotCounted() {
        val item = ActivityItem.Run(1, listOf(entry(1000, "first", runId = 1), entry(2000, "latest step", LogLevel.WARN, 1)), null, 1000)
        assertEquals(RowText("latest step", null, LogLevel.INFO, false, false, true), rowText(item))
        assertEquals(emptyList<Pair<String, Int>>(), dayGroups(listOf(item), now, zone).single().counts)
    }

    @Test fun pendingArrivalIsAQuietRow() {
        val r = rowText(ActivityItem.Single(entry(1000, "Arrived", prelude = true)))
        assertEquals(true, r.pendingArrival)
        assertEquals(false, r.hasSteps)
    }

    @Test fun manualLineIsTaggedAndHasNoSteps() {
        val r = rowText(ActivityItem.Single(entry(1000, "Unlocked", manual = true, headline = "Unlocked")))
        assertEquals(true, r.manual)
        assertEquals(false, r.hasSteps)
    }

    @Test fun todayYesterdayEarlier() {
        assertEquals(ActivityWhen.Today, activityWhen(at(12, 1, 9, 0), now, zone))
        assertEquals(ActivityWhen.Yesterday, activityWhen(at(11, 30, 18, 41), now, zone))
        assertEquals(ActivityWhen.Earlier(LocalDate.of(2026, 11, 29)), activityWhen(at(11, 29, 7, 58), now, zone))
    }

    @Test fun yesterdayIsTheCalendarDayBefore() {
        assertEquals(ActivityWhen.Yesterday, activityWhen(at(11, 30, 23, 59), now, zone))
        assertEquals(ActivityWhen.Today, activityWhen(at(12, 1, 0, 1), now, zone))
    }

    @Test fun runIsGroupedByItsStartDay() {
        val start = at(11, 30, 23, 59)
        val out = entry(at(12, 1, 0, 2), "Locked", LogLevel.SUCCESS, 1, true, headline = "Locked")
        val item = ActivityItem.Run(1, listOf(entry(start, runId = 1), out), out, start)
        val groups = dayGroups(listOf(item), now, zone)
        assertEquals(listOf(ActivityWhen.Yesterday), groups.map { it.day })
    }

    @Test fun countsAreRunsByHeadlineMostCommonFirstMaxThree() {
        val items = listOf(
            run(1, at(12, 1, 9, 0), "Locked"),
            run(2, at(12, 1, 8, 50), "Already locked"),
            run(3, at(12, 1, 8, 40), "Cancelled"),
            run(4, at(12, 1, 8, 30), "Locked"),
            run(5, at(12, 1, 8, 20), "Already locked"),
            run(6, at(12, 1, 8, 10), "Cancelled"),
            run(7, at(12, 1, 8, 0), "Not locked"),
            ActivityItem.Single(entry(at(12, 1, 7, 50), "Unlocked", manual = true, headline = "Unlocked")),
            ActivityItem.Single(entry(at(12, 1, 7, 40), "Arrived", prelude = true)),
        )
        assertEquals(
            listOf("Locked" to 2, "Already locked" to 2, "Cancelled" to 2),
            dayGroups(items, now, zone).single().counts,
        )
    }

    @Test fun groupsAreNewestFirst() {
        val a = ActivityItem.Single(entry(at(11, 29, 8, 0), "a"))
        val b = ActivityItem.Single(entry(at(12, 1, 7, 0), "b"))
        val c = ActivityItem.Single(entry(at(11, 30, 9, 0), "c"))
        val d = ActivityItem.Single(entry(at(12, 1, 9, 0), "d"))
        val groups = dayGroups(listOf(a, b, c, d), now, zone)
        assertEquals(
            listOf(ActivityWhen.Today, ActivityWhen.Yesterday, ActivityWhen.Earlier(LocalDate.of(2026, 11, 29))),
            groups.map { it.day },
        )
        assertEquals(listOf(d, b), groups[0].items)
    }
}
