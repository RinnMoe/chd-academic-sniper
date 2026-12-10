package com.chd.academicsniper.core

import kotlin.test.*

class CoreRegressionTest {
    @Test fun creditClassification() {
        assertEquals(CreditKey.Practice, Classification.creditOf("青咖沙龙", "校级实践活动", null).key)
        assertEquals(CreditKey.Academic, Classification.creditOf("长安大讲堂", "校级讲座", null).key)
    }
    @Test fun campusAndPeriod() {
        assertEquals(Classification.CAMPUS_WEISHUI, Classification.campusOf("渭水", null, null))
        assertEquals(Classification.PERIOD_EVENING, Classification.periodOf("2026-12-10 19:00:00"))
    }
    @Test fun unknownVotesAreNotSoldOut() {
        val a = Activity("1", "活动", ticketStartMs = 10, ticketEndMs = 30, votes = 80)
        assertFalse(a.isSoldOut)
        assertEquals("--", VotesLabels.of(a, 20).numerator)
        assertEquals(CardAction.Register, CardActions.of(a, 20))
    }
    @Test fun deadlineAndUnknownWindowAreNotAllowed() {
        val a = Activity("1", "活动", ticketStartMs = 10, ticketEndMs = 30)
        assertTrue(GrabGate.allowsRegistration(a, 20))
        assertFalse(GrabGate.allowsRegistration(a, 30))
        assertFalse(GrabGate.allowsRegistration(a.copy(ticketEndMs = null), 20))
        assertFalse(GrabGate.allowsRegistration(null, 20))
        assertEquals(CardAction.None, CardActions.of(a.copy(ticketEndMs = null), 20))
    }
    @Test fun firstPageRetainsHistoryAndDoesNotMutatePrevious() {
        val old = ActivityCacheSnapshot(listOf(Activity("old", "历史"), Activity("1", "旧", votes = 80)), 1, 2, false)
        val fresh = ActivityCache.mergeFirstPage(old, ActivityPage(listOf(Activity("1", "新", votes = 4)), 2), 2)
        assertEquals(listOf("1", "old"), fresh.activities.map { it.id })
        assertEquals(80, fresh.activities.first().totalVotes)
        assertEquals("旧", old.activities.last().name)
        assertTrue(fresh.partial)
    }
    @Test fun incompleteFullSyncRejected() {
        assertFailsWith<IllegalArgumentException> {
            ActivityCache.replaceComplete(null, listOf(ActivityPage(listOf(Activity("1", "活动")), 2)), 2)
        }
    }
    @Test fun unknownTotalRequiresExplicitLastPage() {
        val rows = listOf(Activity("1", "活动"))
        assertFailsWith<IllegalArgumentException> {
            ActivityCache.replaceComplete(null, listOf(ActivityPage(rows, null)), 2)
        }
        assertFalse(ActivityCache.replaceComplete(null, listOf(ActivityPage(rows, null, false)), 2).partial)
    }
    @Test fun mismatchedRegistrationDetailRejected() {
        assertFailsWith<IllegalArgumentException> {
            TicketRows.of(Registration("r", "a"), RegistrationDetail("wrong", "a"), null)
        }
    }
    @Test fun ticketDetailDoesNotInventAttendance() {
        val row = Registration("r", "a", useState = "1")
        val rows = TicketRows.of(row, null, null)
        assertEquals("1", rows.single { it.label == "报名状态位 (useState)" }.value)
        assertFalse(rows.any { it.label == "学生姓名" })
    }
    @Test fun probesExpireIndependentlyOfListCache() {
        val a = Activity("a", "活动", remainingVotes = 0, votesFetchedAt = 100)
        assertFalse(ActivityCache.needsVotesProbe(a, 144, 45))
        assertTrue(ActivityCache.needsVotesProbe(a, 145, 45))
        assertTrue(ActivityCache.needsVotesProbe(a, 99, 45))
        assertTrue(ActivityCache.needsVotesProbe(a.copy(votesFetchedAt = null), 144, 45))
        assertTrue(ActivityCache.needsVotesProbe(a.copy(remainingVotes = null), 144, 45))
        assertTrue(ActivityCache.needsVotesProbe(a.copy(remainingVotes = -1), 144, 45))
        assertFailsWith<IllegalArgumentException> { ActivityCache.needsVotesProbe(a, 144, 0) }
    }
    @Test fun listRefreshPreservesLastRealProbe() {
        val a = Activity("a", "旧", votes = 80, remainingVotes = 0, votesFetchedAt = 100)
        val old = ActivityCacheSnapshot(listOf(a), 110, 1, false)
        val page = ActivityPage(listOf(Activity("a", "新", votes = 80)), 1, false)
        for (next in listOf(ActivityCache.mergeFirstPage(old, page, 200),
            ActivityCache.replaceComplete(old, listOf(page), 200))) {
            assertEquals("新", next.activities.single().name)
            assertEquals(0, next.activities.single().remainingVotes)
            assertEquals(100L, next.activities.single().votesFetchedAt)
            assertTrue(ActivityCache.needsVotesProbe(next.activities.single(), 200, 45))
        }
        val older = ActivityPage(listOf(a.copy(remainingVotes = 10, votesFetchedAt = 90)), 1)
        assertEquals(0, ActivityCache.mergeFirstPage(old, older, 200).activities.single().remainingVotes)
        val newer = ActivityPage(listOf(a.copy(remainingVotes = 10, votesFetchedAt = 120)), 1)
        assertEquals(10, ActivityCache.mergeFirstPage(old, newer, 200).activities.single().remainingVotes)
        assertEquals("旧", old.activities.single().name)
    }
    @Test fun listQuotaIsNotMeasuredVotes() {
        val page = ActivityPage(listOf(Activity("a", "活动", votes = 80, remainingVotes = 0)), 1, false)
        val next = ActivityCache.mergeFirstPage(null, page, 200)
        assertNull(next.activities.single().remainingVotes)
        assertNull(next.activities.single().votesFetchedAt)
        assertEquals(80, next.activities.single().totalVotes)
    }
    @Test fun onlyVisibleEligibleStaleRowsAreProbed() {
        val rows = listOf(
            Activity("new", "未探测"),
            Activity("fresh", "已探测", remainingVotes = 3, votesFetchedAt = 190),
            Activity("stale", "过期", remainingVotes = 3, votesFetchedAt = 100),
            Activity("closed", "已截止", ticketEndMs = 199),
            Activity("finished", "已结束", endMs = 199),
            Activity("offpage", "不在当前页")
        )
        val snapshot = ActivityCacheSnapshot(rows, 190, rows.size, false)
        assertEquals(listOf("stale", "new"), ActivityCache.votesProbeTargets(snapshot,
            listOf("stale", "fresh", "closed", "finished", "new", "stale", "missing"), 200, 45))
    }
    @Test fun detailProbeRejectsMissingNegativeAndOlderSamples() {
        val a = Activity("a", "活动", votes = 80, remainingVotes = 4, votesFetchedAt = 100)
        val old = ActivityCacheSnapshot(listOf(a), 50, 1, false)
        assertEquals(old, ActivityCache.updateDetail(old, Activity("a", "活动"), 120))
        assertEquals(old, ActivityCache.updateDetail(old, Activity("a", "活动", votes = -1), 120))
        assertEquals(old, ActivityCache.updateDetail(old, Activity("a", "活动", votes = 5), 90))
        assertEquals(old, ActivityCache.updateDetail(old, Activity("other", "其他", votes = 1), 120))
        val next = ActivityCache.updateDetail(old, Activity("a", "活动", votes = 0), 120)
        assertEquals(0, next.activities.single().remainingVotes)
        assertEquals(120L, next.activities.single().votesFetchedAt)
        assertEquals(80, next.activities.single().totalVotes)
        assertEquals(old.savedAt, next.savedAt)
        assertEquals(4, old.activities.single().remainingVotes)
    }
    @Test fun invalidateOnlyMatchingActivityAfterMutation() {
        val a = Activity("a", "活动", votes = 80, remainingVotes = 0, votesFetchedAt = 100)
        val b = a.copy(id = "b")
        val old = ActivityCacheSnapshot(listOf(a,b), 50, 2, false)
        val next = ActivityCache.invalidateVotes(old, "a")
        assertNull(next.activities.first().remainingVotes)
        assertNull(next.activities.first().votesFetchedAt)
        assertEquals(b, next.activities.last())
        assertTrue(ActivityCache.needsVotesProbe(next.activities.first(), 120, 45))
    }
    @Test fun staleZeroIsNotCurrentSoldOut() {
        val a = Activity("a", "活动", ticketStartMs = 1, ticketEndMs = 1000,
            remainingVotes = 0, votesFetchedAt = 100)
        assertEquals(CardAction.SoldOut, CardActions.of(a, 144, 45))
        assertFalse(GrabGate.allowsRegistration(a, 144, 45))
        assertEquals("已抢光", VotesLabels.of(a, 144, 45).tag)
        assertEquals(CardAction.Register, CardActions.of(a, 145, 45))
        assertTrue(GrabGate.allowsRegistration(a, 145, 45))
        assertEquals("上次余票（待刷新）", VotesLabels.of(a, 145, 45).tag)
        assertEquals("0", VotesLabels.of(a, 145, 45).numerator)
        assertEquals(CardAction.GrabEnded, CardActions.of(a, 1000, 45))
    }
    @Test fun cachePoliciesAreSeparateAndFinite() {
        val s = ActivitySettings()
        assertEquals(120, s.cacheTtlMinutes)
        assertEquals(45_000L, s.votesTtlMillis)
        assertTrue(s.autoProbeVisibleVotes)
        assertFailsWith<IllegalArgumentException> { ActivitySettings(votesTtlSeconds = 0) }
        assertFailsWith<IllegalArgumentException> { ActivitySettings(cacheTtlMinutes = 0) }
    }
    @Test fun countdown() {
        assertEquals("01:23:45.678", TimeUtil.formatCountdown(5025678))
    }
}
