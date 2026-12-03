package io.github.inq_o.phonedoctor.core.data

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.inq_o.phonedoctor.core.database.AlertLocalDao
import io.github.inq_o.phonedoctor.core.database.ScreenDailyCount
import io.github.inq_o.phonedoctor.core.database.SymptomEventDao
import io.github.inq_o.phonedoctor.core.datastore.UserPreferences
import io.github.inq_o.phonedoctor.core.network.PhoneDoctorNetworkDataSource
import io.github.inq_o.phonedoctor.core.network.StatsFeature
import io.github.inq_o.phonedoctor.core.network.model.NetworkDetectionItem
import io.github.inq_o.phonedoctor.core.network.model.NetworkDetectionReport
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** 감지 통계를 하루 한 번 보내는 작업 예약 (sync:work) */
interface DetectionStatsScheduler {
    /** 하루 한 번 반복. 이미 걸려 있으면 그대로 둔다 */
    fun ensurePeriodic()

    /** 켠 직후 한 번 바로 (망이 있을 때) */
    fun sendSoon()
}

/** 화면(설정·첫 실행 안내)이 보는 판정 개선 돕기 상태 */
interface DetectionStatsSettings {
    /** 이 빌드에서 쓸 수 있는지 */
    val available: Boolean
    val enabled: Flow<Boolean>

    /** 첫 실행 안내에서 물었는지 (답과 상관없이) */
    val asked: Flow<Boolean>
    suspend fun setEnabled(on: Boolean)
}

/** 보낸 결과. 망·서버 오류는 예외로 올라가 작업이 다시 시도한다 */
enum class DetectionStatsResult { DISABLED, NOTHING, SENT }

/**
 * 판정 개선 돕기: 쓰지 않았는데 화면에 뜬 기록(symptom_event)을 하루치씩 묶어 익명으로 보낸다 (openapi reportDetections).
 * - 사용자가 켠 경우만. 켜면 그날부터가 아니라 최근 [BACKFILL_DAYS]일치부터 보낸다 (안내 문구에 적음)
 * - 기기 ID·계정·설치 앱 목록은 보내지 않는다. 서버는 줄마다 더하기만 한다
 * - 오늘은 아직 끝나지 않은 날이라 보내지 않고, 보낸 날은 표시해 다시 보내지 않는다
 */
@Singleton
class DetectionStatsRepository @Inject constructor(
    @ApplicationContext context: Context,
    private val preferences: UserPreferences,
    private val symptoms: SymptomEventDao,
    private val alerts: AlertLocalDao,
    private val network: PhoneDoctorNetworkDataSource,
    private val scheduler: DetectionStatsScheduler,
) : DetectionStatsSettings {
    /** 이 빌드에서 쓸 수 있는지 (Firebase 설정 없이 만든 빌드는 숨김) */
    override val available: Boolean = StatsFeature.isAvailable(context)

    override val enabled: Flow<Boolean> = preferences.detectionStats
    override val asked: Flow<Boolean> = preferences.detectionStatsAsked

    override suspend fun setEnabled(on: Boolean) {
        preferences.setDetectionStats(on)
        if (on && available) scheduler.sendSoon()
    }

    /** 앱이 뜰 때. 꺼져 있어도 걸어 두고 작업이 켜졌는지 보고 바로 끝낸다 (켜는 즉시 따로 [DetectionStatsScheduler.sendSoon]) */
    fun ensureScheduled() {
        if (available) scheduler.ensurePeriodic()
    }

    suspend fun sendPending(today: LocalDate = LocalDate.now()): DetectionStatsResult {
        if (!available || !preferences.detectionStats.first()) return DetectionStatsResult.DISABLED
        val sentThrough = preferences.detectionStatsSentThrough.first()?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val earliest = today.minusDays(BACKFILL_DAYS)
        var day = maxOf(sentThrough?.plusDays(1) ?: earliest, earliest)
        val removed = alerts.uninstalledPackages().toSet()
        var sent = false
        while (day.isBefore(today)) {
            val rows = symptoms.screenCounts(day.toString())
            for (report in reports(rows, removed)) {
                network.reportDetections(report)
                sent = true
            }
            preferences.setDetectionStatsSentThrough(day.toString())
            day = day.plusDays(1)
        }
        return if (sent) DetectionStatsResult.SENT else DetectionStatsResult.NOTHING
    }

    companion object {
        /** 처음 켤 때 거슬러 보내는 날 수 (기기 보관은 30일) */
        const val BACKFILL_DAYS = 7L

        /** 한 번에 보내는 줄 수 (서버 상한과 같음) */
        const val ITEMS_PER_REPORT = 50

        /** 서버가 받는 제조사 형식(소문자·숫자·공백·._-, 32자)으로 */
        internal fun manufacturer(raw: String? = Build.MANUFACTURER): String =
            raw.orEmpty().lowercase().map { if (it in 'a'..'z' || it in '0'..'9' || it in " ._-") it else '-' }
                .joinToString("").trim().take(32).ifEmpty { "unknown" }

        /** 판정기 판별로 나누고 [ITEMS_PER_REPORT]줄씩 자른다. 서버 형식에 맞지 않는 줄(이름·횟수)은 뺀다 */
        internal fun reports(
            rows: List<ScreenDailyCount>,
            removed: Set<String>,
            manufacturer: String = manufacturer(),
            sdkInt: Int = Build.VERSION.SDK_INT,
        ): List<NetworkDetectionReport> =
            rows.filter { it.count in 1..1000 && CLASS_NAME.matches(it.className) && it.className.length <= 255 && CERT.matches(it.signingCertSha256) }
                .groupBy { it.detectorVersion }
                .filterKeys { DETECTOR.matches(it) }
                .flatMap { (version, list) ->
                    list.chunked(ITEMS_PER_REPORT).map { chunk ->
                        NetworkDetectionReport(
                            detectorVersion = version,
                            manufacturer = manufacturer,
                            sdkInt = sdkInt,
                            items = chunk.map {
                                NetworkDetectionItem(it.packageName, it.versionCode, it.signingCertSha256, it.className, it.count, it.packageName in removed)
                            },
                        )
                    }
                }

        private val CLASS_NAME = Regex("^[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*$")
        private val CERT = Regex("^[0-9a-f]{64}$")
        private val DETECTOR = Regex("^[A-Za-z0-9._-]{1,64}$")
    }
}
