package io.github.inq_o.phonedoctor.core.data

import io.github.inq_o.phonedoctor.core.database.SymptomTime
import io.github.inq_o.phonedoctor.core.model.AlertOutcome
import io.github.inq_o.phonedoctor.core.model.AlertStatus
import io.github.inq_o.phonedoctor.core.usage.detector.Detector
import io.github.inq_o.phonedoctor.core.usage.detector.UsageEvent

/**
 * 하루 근거 한 줄. [burst]는 [SymptomPolicy.BURST_WINDOW_MS] 안에 몰린 최대 횟수, [adScreens]는 광고 회사 화면([AdScreens])으로 뜬 횟수
 */
data class DayEvidence(
    val date: String,
    val count: Int,
    val firstAt: Long,
    val lastAt: Long,
    val burst: Int = 0,
    val adScreens: Int = 0,
)

/** 이미 있는 확인 요청의 판단에 필요한 부분 */
/** [closedDate]: 닫힌 요청이면 닫힌(결과를 적은) 현지 날짜 */
data class ExistingAlert(
    val status: AlertStatus,
    val outcome: AlertOutcome?,
    val date: String,
    val openedDate: String,
    val updatedAt: Long,
    val closedDate: String? = null,
)

sealed interface AlertDecision {
    /** 기준을 넘지 않았거나 다시 알릴 조건이 아님 */
    data object None : AlertDecision

    /** 새 요청을 열거나 닫힌 요청을 다시 연다. 시니어에게 알린다 */
    data class Open(val evidence: DayEvidence, val days: Int) : AlertDecision

    /** 열린 요청의 근거만 최신 값으로 바꾼다. 알림은 없다 (FR-023) */
    data class Update(val evidence: DayEvidence, val days: Int) : AlertDecision
}

/** 증상 기준과 확인 요청 규칙 (FR-010·FR-023) */
object SymptomPolicy {
    /*
     * 확인 요청을 여는 기준 (2026-12-03 개정). 하루 횟수만 보던 기준(하루 3번)은 실사용 폰에서 전화 수신·알림 누름·결제 제스처처럼
     * 사용자가 한 일로 뜬 화면이 하루에 몇 번씩 쌓여 넘었다. 그래서 하루 횟수 대신 광고의 모양을 본다.
     * - 짧은 시간에 몰림: 폰을 쓰지 못할 만큼 연달아 뜨는 광고
     * - 광고 회사 화면: 광고 SDK의 전체 화면(실제 앱 150개 매니페스트로 이름 확인)
     * - 안전망: 화면 이름을 바꾸고 띄엄띄엄 띄우는 앱도 하루에 이만큼이면 연다
     * 값은 익명 감지 통계가 쌓이면 다시 맞춘다 (발표 전 임시값)
     */
    const val BURST_WINDOW_MS = 10 * 60_000L
    const val BURST_COUNT = 3
    const val AD_SCREEN_COUNT = 2
    const val DAILY_SAFETY_COUNT = 10

    /**
     * 알림을 누른 것으로 보는 범위. 같은 앱의 사용자 상호작용이 화면이 뜨기 [TAP_BEFORE_MS] 전부터 [TAP_AFTER_MS] 뒤 사이에 있으면 세지 않는다.
     * 갤럭시는 알림을 누른 상호작용을 화면이 뜬 뒤 수십 ms에 남기고, 잠금 화면에서 누르면 잠금 해제까지 몇 초 걸린다 (2026-12-03 실기기)
     */
    const val TAP_BEFORE_MS = 10_000L
    const val TAP_AFTER_MS = 1_000L

    /** 광고로 센 전환의 보관 기간 (data-model.md) */
    const val RETENTION_DAYS = 30L

    /** 판정기·규칙 판. 근거와 함께 남긴다 */
    const val DETECTOR_VERSION = "usage-fx0-r7-n1"

    /** 하루 근거가 확인 요청을 열 만한지 */
    fun qualifies(day: DayEvidence): Boolean =
        day.burst >= BURST_COUNT || day.adScreens >= AD_SCREEN_COUNT || day.count >= DAILY_SAFETY_COUNT

    /** 한 앱의 전환을 날짜별 근거로 묶는다. 날짜 오름차순 */
    fun days(times: List<SymptomTime>): List<DayEvidence> =
        times.groupBy { it.localDate }.toSortedMap().map { (date, rows) ->
            val ts = rows.map { it.resumedAt }.sorted()
            DayEvidence(
                date = date, count = ts.size, firstAt = ts.first(), lastAt = ts.last(),
                burst = maxInWindow(ts, BURST_WINDOW_MS), adScreens = rows.count { AdScreens.isAdScreen(it.className) },
            )
        }

    /** 정렬된 [ts]에서 길이 [window] 구간에 든 최대 개수 */
    internal fun maxInWindow(ts: List<Long>, window: Long): Int {
        var best = 0
        var lo = 0
        for (hi in ts.indices) {
            while (ts[hi] - ts[lo] >= window) lo++
            best = maxOf(best, hi - lo + 1)
        }
        return best
    }

    /** 화면이 뜬 [at] 앞뒤에 같은 앱의 사용자 상호작용([interactions], 정렬 안 해도 됨)이 있으면 알림을 누른 것으로 본다 */
    fun tapped(at: Long, interactions: List<Long>): Boolean = interactions.any { it in (at - TAP_BEFORE_MS)..(at + TAP_AFTER_MS) }

    /**
     * 사용 기록을 읽기 시작할 시각: 판정 범위 시작 [from]보다 [TAP_BEFORE_MS] 앞.
     * 직전 검사 끝 무렵에 알림을 누르고 다음 검사 범위에서 화면이 뜨면, 누른 기록이 이번 조회에 있어야 [tapped]가 짝지을 수 있다
     */
    fun tapQueryStart(from: Long): Long = maxOf(0L, from - TAP_BEFORE_MS)

    /** [tapQueryStart]부터 읽은 [events]를 판정기에 넘길 것([from] 이후, 앞당기기 전과 같은 범위)과 앱별 상호작용 시각(읽은 범위 전체)으로 나눈다 */
    fun splitTapWindow(events: List<UsageEvent>, from: Long): Pair<List<UsageEvent>, Map<String, List<Long>>> =
        events.filter { it.ts >= from } to events.filter { it.type == Detector.USER_INTERACTION }.groupBy({ it.pkg }, { it.ts })

    /**
     * [days]는 날짜 오름차순의 하루 근거. 열린 요청이 있으면 그 요청이 열린 날부터, 없으면 이번에 새로 센 날부터다.
     * 닫힌 요청은 닫힌 뒤 새 근거가 생겼을 때만 다시 연다. 시니어가 취소한 요청은 다른 날에 다시 넘었을 때만 연다(하루 뒤 재안내).
     */
    fun decide(existing: ExistingAlert?, days: List<DayEvidence>, rule: (DayEvidence) -> Boolean = ::qualifies): AlertDecision {
        val over = days.filter(rule)
        val latest = over.lastOrNull() ?: return AlertDecision.None
        if (existing == null) return AlertDecision.Open(latest, 1)
        if (existing.status == AlertStatus.OPEN) {
            return AlertDecision.Update(latest, over.count { it.date >= existing.openedDate })
        }
        val newEvidence = latest.lastAt > existing.updatedAt
        // 취소한 요청은 취소한 날 다음 날부터 (근거 날짜가 아니라: 전날 근거로 열린 요청을 오늘 취소하고 오늘 또 넘어도 오늘은 다시 열지 않음)
        val anotherDay = latest.date > (existing.closedDate ?: existing.date)
        return if (newEvidence && (existing.outcome != AlertOutcome.DECLINED || anotherDay)) {
            AlertDecision.Open(latest, 1)
        } else {
            AlertDecision.None
        }
    }
}
