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
    @Test fun countdown() {
        assertEquals("01:23:45.678", TimeUtil.formatCountdown(5025678))
    }
}
