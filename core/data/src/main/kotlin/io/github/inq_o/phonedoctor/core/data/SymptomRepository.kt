package io.github.inq_o.phonedoctor.core.data

import io.github.inq_o.phonedoctor.core.database.AlertLocalDao
import io.github.inq_o.phonedoctor.core.database.AllowEntryDao
import io.github.inq_o.phonedoctor.core.database.AllowEntryEntity
import io.github.inq_o.phonedoctor.core.database.DatabaseTransactions
import io.github.inq_o.phonedoctor.core.database.ScanRunDao
import io.github.inq_o.phonedoctor.core.database.SymptomEventDao
import io.github.inq_o.phonedoctor.core.model.AlertOutcome
import io.github.inq_o.phonedoctor.core.model.AlertStatus
import io.github.inq_o.phonedoctor.core.model.DailyAppCount
import io.github.inq_o.phonedoctor.core.model.ScanResult
import io.github.inq_o.phonedoctor.core.model.ScanRun
import io.github.inq_o.phonedoctor.core.model.SymptomAlert
import io.github.inq_o.phonedoctor.core.packages.InstalledApps
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

interface SymptomRepository {
    /** 확인이 필요한 앱 (열린 요청), 최근 광고 순 */
    val openAlerts: Flow<List<SymptomAlert>>

    /** 사용 기록을 끝까지 살펴본 마지막 검사. 권한이 없거나 잠겨서 못 본 검사는 빼고 센다 */
    val latestScan: Flow<ScanRun?>

    val scanning: StateFlow<Boolean>

    /** 사용 기록을 끝까지 살펴본 첫 검사 시각 (보관 기간 안에서). 아직 없으면 null */
    val firstScanAt: Flow<Long?> get() = flowOf(null)

    fun alert(id: Long): Flow<SymptomAlert?>

    fun recentScans(limit: Int = 30): Flow<List<ScanRun>>

    /** 최근 [days]일의 앱별 하루 횟수 */
    fun dailyCounts(days: Long = 7): Flow<List<DailyAppCount>>

    /** 요청 근거 날짜에 광고로 본 시각들 (앱 확인 화면의 시각 목록) */
    suspend fun evidenceTimes(id: Long): List<Long> = emptyList()

    /** 요청한 앱을 이 폰에 처음 설치한 시각. 지워졌거나 못 읽으면 null */
    suspend fun installedAt(id: Long): Long? = null

    /**
     * 시니어가 [계속 쓸게요]를 누름 (가족에게 보내지 않은 요청만). 이 판을 허용 목록에 넣고 요청을 닫는다.
     * 같은 판은 다시 묻지 않고, 앱이 업데이트되면 새로 센다 (FR-007 허용과 같은 규칙)
     */
    suspend fun keep(id: Long) = Unit

    /** 시니어가 [계속 쓸게요]로 남긴 앱 중 아직 이 폰에 있는 것 (설정에서 되돌리기) */
    val keptApps: Flow<List<KeptApp>> get() = flowOf(emptyList())

    /** [계속 쓸게요]를 되돌린다: 다음 검사부터 이 판도 다시 센다 */
    suspend fun unkeep(app: KeptApp) = Unit

    /** 삭제 시도의 결과를 남긴다. 실패는 요청을 닫지 않는다 */
    suspend fun recordOutcome(id: Long, outcome: AlertOutcome)

    /**
     * 앱이 실제로 없어졌는지 다시 조회해, 없으면 요청을 닫는다. [requested]는 이 앱에서 삭제를 요청했는지.
     * 없어졌으면 true, 아직 있으면 false, 확인하지 못했으면 null.
     */
    suspend fun confirmRemoved(id: Long, requested: Boolean): Boolean?
}

/** 시니어가 삭제 창에서 취소한 요청을 하루 뒤 한 번 다시 알리도록 맡긴다 (spec US5 시나리오 4, data-model `declined`) */
fun interface DeclineNudgeScheduler {
    fun schedule(alertId: Long)
}

class DefaultSymptomRepository @Inject constructor(
    private val alertDao: AlertLocalDao,
    private val allowDao: AllowEntryDao,
    private val transactions: DatabaseTransactions,
    private val scanRunDao: ScanRunDao,
    private val symptomDao: SymptomEventDao,
    private val installedApps: InstalledApps,
    scanner: SymptomScanner,
    private val familySync: FamilySyncScheduler,
    private val declineNudge: DeclineNudgeScheduler,
) : SymptomRepository {
    override val openAlerts: Flow<List<SymptomAlert>> = alertDao.observeOpen().map { list -> list.map { it.toModel() } }

    override val latestScan: Flow<ScanRun?> = scanRunDao.observeLatest(ScanResult.OK.name).map { it?.toModel() }

    override val scanning: StateFlow<Boolean> = scanner.scanning

    override val firstScanAt: Flow<Long?> = scanRunDao.observeFirst(ScanResult.OK.name)

    override fun alert(id: Long): Flow<SymptomAlert?> = alertDao.observe(id).map { it?.toModel() }

    override fun recentScans(limit: Int): Flow<List<ScanRun>> = scanRunDao.observeRecent(limit).map { list -> list.map { it.toModel() } }

    override fun dailyCounts(days: Long): Flow<List<DailyAppCount>> =
        symptomDao.observeTimes(LocalDate.now().minusDays(days - 1).toString())
            .map { list ->
                // 이미 지운 앱은 이름을 읽을 수 없어 확인 요청에 남긴 이름을 쓴다
                val saved = alertDao.all().associate { it.packageName to it.label }
                list.groupBy { Triple(it.packageName, it.signingCertSha256, it.versionCode) }
                    .flatMap { (app, times) ->
                        val current = installedApps.label(app.first)
                        val label = current ?: saved[app.first] ?: app.first
                        SymptomPolicy.days(times).map {
                            DailyAppCount(app.first, label, it.date, it.count, SymptomPolicy.qualifies(it), installed = current != null)
                        }
                    }
                    .sortedWith(compareByDescending<DailyAppCount> { it.date }.thenByDescending { it.count })
            }
            .flowOn(Dispatchers.IO)

    override val keptApps: Flow<List<KeptApp>> = allowDao.observeBy(KEPT_BY_SENIOR)
        .map { rows ->
            rows.mapNotNull { row ->
                val label = installedApps.label(row.packageName) ?: return@mapNotNull null
                KeptApp(row.packageName, row.signingCertSha256, row.versionCode, label)
            }
        }
        .flowOn(Dispatchers.IO)

    override suspend fun unkeep(app: KeptApp) = withContext(Dispatchers.IO) {
        allowDao.delete(app.packageName, app.signingCertSha256, app.versionCode)
    }

    override suspend fun evidenceTimes(id: Long): List<Long> = withContext(Dispatchers.IO) {
        val alert = alertDao.get(id) ?: return@withContext emptyList()
        symptomDao.times(alert.packageName, alert.signingCertSha256, alert.versionCode, alert.date)
            .filter { it.localDate == alert.date }
            .map { it.resumedAt }
    }

    override suspend fun installedAt(id: Long): Long? = withContext(Dispatchers.IO) {
        val alert = alertDao.get(id) ?: return@withContext null
        installedApps.details(alert.packageName)?.firstInstallTime
    }

    override suspend fun keep(id: Long) {
        // 허용 줄과 요청 닫기를 함께: 사이에 프로세스가 끝나면 허용 줄만 남아 요청이 열린 채 다시 묻지도 닫히지도 않는다
        val closed = transactions.run {
            val alert = alertDao.get(id) ?: return@run false
            val now = System.currentTimeMillis()
            allowDao.insert(AllowEntryEntity(alert.packageName, alert.signingCertSha256, alert.versionCode, KEPT_BY_SENIOR, now))
            alertDao.setOutcome(id, AlertStatus.RESOLVED.name, AlertOutcome.ALLOWED.name, now)
            true
        }
        // 가족에게 보내지 않은 요청이라 동기화는 표시만 지운다 (recordOutcome과 같은 규칙)
        if (closed) familySync.schedule(urgent = true)
    }

    override suspend fun recordOutcome(id: Long, outcome: AlertOutcome) {
        val alert = alertDao.get(id) ?: return
        // 이미 닫힌 요청(예: 강력 모드로 멈춤)의 삭제 실패는 결과를 덮지 않는다 (멈춤 결과와 S2를 지키게)
        if (outcome == AlertOutcome.FAILED && alert.status != AlertStatus.OPEN.name) return
        val status = if (outcome == AlertOutcome.FAILED) alert.status else AlertStatus.RESOLVED.name
        // 열 단위로: 그사이 가족 동기화가 서버 ID·보호자 응답을 썼을 수 있다
        alertDao.setOutcome(id, status, outcome.name, System.currentTimeMillis())
        // 가족에게 보낸 요청이면 결과를 알린다 (보내지 않은 요청이면 동기화가 표시만 지운다. 읽은 뒤 서버 ID가 생겼을 수 있어 늘 맡긴다)
        familySync.schedule(urgent = true)
        // 취소(아직 안 지움): 보호자에게는 동기화가 declined로 알리고, 시니어에게는 하루 뒤 한 번 다시 알린다
        if (outcome == AlertOutcome.DECLINED) declineNudge.schedule(id)
    }

    override suspend fun confirmRemoved(id: Long, requested: Boolean): Boolean? = withContext(Dispatchers.IO) {
        val alert = alertDao.get(id) ?: return@withContext null
        val installed = installedApps.isInstalled(alert.packageName) ?: return@withContext null
        if (!installed && alert.outcome != AlertOutcome.UNINSTALLED.name) {
            recordOutcome(id, if (requested) AlertOutcome.UNINSTALLED else AlertOutcome.ALREADY_REMOVED)
        }
        !installed
    }
}

/** 시니어가 [계속 쓸게요]로 남긴 앱 (허용 목록 한 줄) */
data class KeptApp(val packageName: String, val signingCertSha256: String, val versionCode: Long, val label: String)

/**
 * 허용 목록의 allowedBy: 보호자가 아니라 시니어 본인이 [계속 쓸게요]로 남긴 줄.
 * 보호자 줄은 보호자 표시 이름을 넣는다. 이름이 우연히 이 값과 같으면 저장할 때 바꾼다 ([guardianAllowedBy])
 */
const val KEPT_BY_SENIOR = ":self:"

/** 보호자 허용 줄의 allowedBy. 본인 표시와 겹치지 않게 한다 */
internal fun guardianAllowedBy(name: String?): String = name.orEmpty().let { if (it == KEPT_BY_SENIOR) "$it(가족)" else it }
