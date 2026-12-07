package io.github.inq_o.phonedoctor.core.data

import io.github.inq_o.phonedoctor.core.database.SymptomTime
import io.github.inq_o.phonedoctor.core.model.AlertOutcome
import io.github.inq_o.phonedoctor.core.model.AlertStatus
import io.github.inq_o.phonedoctor.core.usage.detector.Detector
import io.github.inq_o.phonedoctor.core.usage.detector.UsageEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SymptomPolicyTest {
    private fun day(date: String, count: Int, lastAt: Long = 1_000) = DayEvidence(date, count, 100, lastAt)

    @Test
    fun belowThreshold_noAlert() {
        assertEquals(AlertDecision.None, SymptomPolicy.decide(null, listOf(day("2026-11-11", 2)), rule = { it.count >= 3 }))
    }

    @Test
    fun firstCrossing_opens() {
        val d = day("2026-11-11", 3)
        assertEquals(AlertDecision.Open(d, 1), SymptomPolicy.decide(null, listOf(d), rule = { it.count >= 3 }))
    }

    @Test
    fun openAlert_updatesEvidenceAndCountsDaysOverThreshold() {
        val open = ExistingAlert(AlertStatus.OPEN, null, "2026-11-10", "2026-11-10", 500)
        val days = listOf(day("2026-11-10", 4), day("2026-11-11", 1), day("2026-11-12", 5))
        assertEquals(AlertDecision.Update(days[2], 2), SymptomPolicy.decide(open, days, rule = { it.count >= 3 }))
    }

    @Test
    fun openAlert_keepsLatestDayOverThreshold() {
        // 오늘은 아직 기준 아래면 근거는 기준을 넘은 마지막 날 그대로
        val open = ExistingAlert(AlertStatus.OPEN, null, "2026-11-10", "2026-11-10", 500)
        val days = listOf(day("2026-11-10", 4), day("2026-11-11", 1))
        assertEquals(AlertDecision.Update(days[0], 1), SymptomPolicy.decide(open, days, rule = { it.count >= 3 }))
    }

    @Test
    fun declined_sameDay_doesNotReopen() {
        val declined = ExistingAlert(AlertStatus.RESOLVED, AlertOutcome.DECLINED, "2026-11-11", "2026-11-11", 2_000)
        assertEquals(AlertDecision.None, SymptomPolicy.decide(declined, listOf(day("2026-11-11", 9, lastAt = 3_000)), rule = { it.count >= 3 }))
    }

    @Test
    fun declined_evidenceFromAnEarlierDay_doesNotReopenOnTheDeclineDay() {
        // 11일 근거로 열린 요청을 12일에 취소: 12일에 또 넘어도 다시 열지 않고, 13일에 넘으면 연다
        val declined = ExistingAlert(AlertStatus.RESOLVED, AlertOutcome.DECLINED, "2026-11-11", "2026-11-11", 2_000, closedDate = "2026-11-12")
        assertEquals(AlertDecision.None, SymptomPolicy.decide(declined, listOf(day("2026-11-12", 9, lastAt = 3_000)), rule = { it.count >= 3 }))
        val next = day("2026-11-13", 3, lastAt = 9_000)
        assertEquals(AlertDecision.Open(next, 1), SymptomPolicy.decide(declined, listOf(next), rule = { it.count >= 3 }))
    }

    @Test
    fun declined_anotherDay_reopens() {
        val declined = ExistingAlert(AlertStatus.RESOLVED, AlertOutcome.DECLINED, "2026-11-11", "2026-11-11", 2_000)
        val d = day("2026-11-12", 3, lastAt = 9_000)
        assertEquals(AlertDecision.Open(d, 1), SymptomPolicy.decide(declined, listOf(d), rule = { it.count >= 3 }))
    }

    @Test
    fun resolved_withoutNewEvidence_staysClosed() {
        val removed = ExistingAlert(AlertStatus.RESOLVED, AlertOutcome.UNINSTALLED, "2026-11-11", "2026-11-11", 5_000)
        assertEquals(AlertDecision.None, SymptomPolicy.decide(removed, listOf(day("2026-11-11", 5, lastAt = 4_000)), rule = { it.count >= 3 }))
    }

    @Test
    fun reinstalledSameVersion_newEvidence_reopens() {
        val removed = ExistingAlert(AlertStatus.RESOLVED, AlertOutcome.UNINSTALLED, "2026-11-11", "2026-11-11", 5_000)
        val d = day("2026-11-11", 6, lastAt = 8_000)
        assertEquals(AlertDecision.Open(d, 1), SymptomPolicy.decide(removed, listOf(d), rule = { it.count >= 3 }))
    }

    // ── 2026-12-03 개정 기준: 짧은 시간 반복 · 광고 화면 · 안전망 ──

    private val min = 60_000L
    private fun t(date: String, at: Long, cls: String = "com.app.Screen") = SymptomTime("com.app", "c".repeat(64), 1, date, at, cls)

    @Test
    fun spreadOutDetections_belowSafety_doNotQualify() {
        // 아버님 폰 12/3 카카오톡: 하루 6번이지만 10분 안에 3번 몰린 적이 없음 (보이스톡·알림·통화 종료)
        val times = listOf(0L, 241, 349, 361, 381, 626).map { t("2026-12-03", it * min) }
        val day = SymptomPolicy.days(times).single()
        assertEquals(6, day.count)
        assertEquals(1, day.burst)
        assertFalse(SymptomPolicy.qualifies(day))
        assertEquals(AlertDecision.None, SymptomPolicy.decide(null, listOf(day)))
    }

    @Test
    fun threeWithinTenMinutes_qualifies() {
        // 광고 재현 E4: 4분마다 (0·4·8분) → 10분 안에 3번
        val day = SymptomPolicy.days(listOf(0L, 4, 8).map { t("2026-10-27", it * min) }).single()
        assertEquals(3, day.burst)
        assertTrue(SymptomPolicy.qualifies(day))
        assertEquals(AlertDecision.Open(day, 1), SymptomPolicy.decide(null, listOf(day)))
    }

    @Test
    fun burstWindowIsHalfOpen() {
        // 정확히 10분 떨어진 세 번째는 같은 구간이 아님
        assertEquals(2, SymptomPolicy.maxInWindow(listOf(0, 5 * min, 10 * min), SymptomPolicy.BURST_WINDOW_MS))
        assertEquals(3, SymptomPolicy.maxInWindow(listOf(0, 5 * min, 10 * min - 1), SymptomPolicy.BURST_WINDOW_MS))
        assertEquals(0, SymptomPolicy.maxInWindow(emptyList(), SymptomPolicy.BURST_WINDOW_MS))
    }

    @Test
    fun twoAdSdkScreensInADay_qualify() {
        val ad = "com.google.android.gms.ads.AdActivity"
        val one = SymptomPolicy.days(listOf(t("2026-12-03", 0, ad), t("2026-12-03", 300 * min))).single()
        assertEquals(1, one.adScreens)
        assertFalse(SymptomPolicy.qualifies(one))
        val two = SymptomPolicy.days(listOf(t("2026-12-03", 0, ad), t("2026-12-03", 300 * min, "com.bytedance.sdk.openadsdk.activity.single.TTAdActivity"))).single()
        assertEquals(2, two.adScreens)
        assertTrue(SymptomPolicy.qualifies(two))
    }

    @Test
    fun safetyNet_manySpreadOut_qualifies() {
        val nine = SymptomPolicy.days((0 until 9).map { t("2026-12-03", it * 60 * min) }).single()
        assertFalse(SymptomPolicy.qualifies(nine))
        val ten = SymptomPolicy.days((0 until 10).map { t("2026-12-03", it * 60 * min) }).single()
        assertTrue(SymptomPolicy.qualifies(ten))
    }

    @Test
    fun days_groupByDateInOrder() {
        val days = SymptomPolicy.days(listOf(t("2026-12-03", 5), t("2026-12-02", 9), t("2026-12-03", 1)))
        assertEquals(listOf("2026-12-02", "2026-12-03"), days.map { it.date })
        assertEquals(1L, days[1].firstAt)
        assertEquals(5L, days[1].lastAt)
    }

    @Test
    fun tapped_interactionAroundResume() {
        // 갤럭시: 알림을 누른 상호작용이 화면이 뜬 뒤 15ms에 기록됨, 잠금 화면에서는 4.5초 앞에
        assertTrue(SymptomPolicy.tapped(10_000, listOf(10_015)))
        assertTrue(SymptomPolicy.tapped(10_000, listOf(5_500)))
        assertTrue(SymptomPolicy.tapped(20_000, listOf(10_000)))
        assertFalse(SymptomPolicy.tapped(20_000, listOf(9_999)))
        assertFalse(SymptomPolicy.tapped(10_000, listOf(11_001)))
        assertFalse(SymptomPolicy.tapped(10_000, emptyList()))
    }

    @Test
    fun tapWindow_interactionJustBeforeQueryStart() {
        // 직전 검사가 from에서 끝났고, 그 5초 전에 알림을 눌러 다음 검사 범위 2초에 화면이 떴다
        val from = 100_000L
        val start = SymptomPolicy.tapQueryStart(from)
        assertEquals(90_000L, start)
        val read = listOf(
            UsageEvent(80_000, Detector.USER_INTERACTION, "a"), // 앞당긴 범위보다도 앞: 조회에 안 들어옴(가정)
            UsageEvent(95_000, Detector.USER_INTERACTION, "a"),
            UsageEvent(96_000, Detector.RESUMED, "b", "B"),
            UsageEvent(102_000, Detector.RESUMED, "a", "A"),
        ).filter { it.ts >= start }
        val (events, interactions) = SymptomPolicy.splitTapWindow(read, from)
        // 판정기에는 앞당기기 전과 같은 범위만
        assertEquals(listOf(102_000L), events.map { it.ts })
        // 앞당긴 범위의 누름으로 다음 검사 첫 화면을 알림 누름으로 본다
        assertTrue(SymptomPolicy.tapped(102_000, interactions["a"].orEmpty()))
        assertFalse(SymptomPolicy.tapped(102_000, interactions["b"].orEmpty()))
        assertEquals(0L, SymptomPolicy.tapQueryStart(3_000))
    }

    @Test
    fun adScreens_prefixMatchOnly() {
        assertTrue(AdScreens.isAdScreen("com.applovin.adview.AppLovinFullscreenActivity"))
        assertTrue(AdScreens.isAdScreen("com.kakao.adfit.ads.AdActivity"))
        assertFalse(AdScreens.isAdScreen("com.kakao.talk.activity.notification.NotificationGatewayActivity"))
        assertFalse(AdScreens.isAdScreen("com.example.myads.AdActivity"))
    }
}
