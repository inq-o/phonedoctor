package io.github.inq_o.phonedoctor.server

import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.post
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.jetbrains.exposed.v1.core.Table
import org.jetbrains.exposed.v1.core.plus
import org.jetbrains.exposed.v1.javatime.date
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.upsert
import java.time.ZoneOffset

/**
 * 감지 통계 익명 집계 (V8__detection_stat.sql). 판정 개선에 동의한 기기가 "쓰지 않았는데 화면에 뜬" 기록을 하루치씩 보낸다.
 * 기기·사용자를 묶을 수 있는 값(기기 ID, Firebase 사용자, 받은 시각, 한 번에 같이 온 앱 묶음)은 두지 않고 줄마다 더하기만 한다
 */
object DetectionStats : Table("detection_stat") {
    val packageName = text("package_name")
    val versionCode = long("version_code")
    val signingCertSha256 = text("signing_cert_sha256")
    val className = text("class_name")
    val judgeVersion = text("judge_version")
    val manufacturer = text("manufacturer")
    val sdkInt = integer("sdk_int")
    val removed = bool("removed")
    val events = long("events")
    val reports = integer("reports")
    val overDays = integer("over_days")
    val firstDay = date("first_day")
    val lastDay = date("last_day")
    override val primaryKey = PrimaryKey(packageName, versionCode, signingCertSha256, className, judgeVersion, manufacturer, sdkInt, removed)
}

/** 하루치 한 줄: 그날 그 앱의 그 화면이 쓰지 않았는데 뜬 횟수. [removed]는 사용자가 폰주치의에서 그 앱을 지웠는지 */
@Serializable
data class DetectionItem(
    val packageName: String,
    val versionCode: Long,
    val signingCertSha256: String,
    val className: String,
    val count: Int,
    val removed: Boolean = false,
)

@Serializable
data class DetectionReport(
    val detectorVersion: String,
    val manufacturer: String,
    val sdkInt: Int,
    val items: List<DetectionItem>,
)

/** 익명 통계 경로: 오탐 신고와 같이 Firebase 로그인 없이 App Check만 본다 (Auth.kt) */
const val DETECTIONS_PATH = "/v1/feedback/detections"

/** 마지막 보고 뒤 1년이 지나면 지운다 (Jobs.kt) */
const val DETECTION_KEEP_DAYS = 365L

/** 0.2.0까지 앱의 하루 기준(3번). 이 횟수 이상인 날을 [DetectionStats.overDays]로 센다. 0.2.1부터 앱 알림은 짧은 시간 반복·광고 화면 기준이고, 이 값은 판끼리 비교하려고 그대로 둔다 */
const val DETECTION_DAILY_THRESHOLD = 3

/** 한 번에 받는 줄 수와 본문 상한. 하루치 정상 보고는 몇 줄이다 */
const val DETECTION_ITEMS_MAX = 50
private const val DETECTION_BODY_MAX = 32_768L

private val CERT_HEX = Regex("^[0-9a-f]{64}$")
private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+$")

/** 화면(액티비티) 클래스 이름. 자바 식별자를 점으로 이음 ($ 포함: 안쪽 클래스) */
private val CLASS_NAME = Regex("^[A-Za-z_$][A-Za-z0-9_$]*(\\.[A-Za-z_$][A-Za-z0-9_$]*)*$")
private val DETECTOR_VERSION = Regex("^[A-Za-z0-9._-]{1,64}$")

/** 제조사는 소문자로만 받는다 (같은 회사가 대소문자로 갈라지지 않게) */
private val MANUFACTURER = Regex("^[a-z0-9 ._-]{1,32}$")

private fun DetectionReport.validate() {
    check400(DETECTOR_VERSION.matches(detectorVersion)) { "detectorVersion은 64자 이하 영문·숫자·._-" }
    check400(MANUFACTURER.matches(manufacturer)) { "manufacturer는 32자 이하 소문자·숫자·공백·._-" }
    check400(sdkInt in 26..99) { "sdkInt는 26~99" }
    check400(items.size in 1..DETECTION_ITEMS_MAX) { "items는 1~${DETECTION_ITEMS_MAX}줄" }
    for (item in items) {
        check400(item.packageName.length <= 255 && PACKAGE_NAME.matches(item.packageName)) { "packageName 형식이 아님" }
        check400(item.versionCode >= 0) { "versionCode는 0 이상" }
        check400(CERT_HEX.matches(item.signingCertSha256)) { "signingCertSha256은 소문자 16진 64자" }
        check400(item.className.length <= 255 && CLASS_NAME.matches(item.className)) { "className 형식이 아님" }
        check400(item.count in 1..1000) { "count는 1~1000" }
    }
}

/**
 * 판정 개선에 동의한 기기의 하루치 감지 통계 (openapi reportDetections). 오탐 신고와 같이 Idempotency-Key를 받지 않고
 * 재전송으로 생긴 중복은 집계 오차로 받아들인다. 같은 앱·판·화면·판정기·제조사·안드로이드 판이면 더하기만 한다
 */
fun Route.detectionRoutes(deps: Deps) {
    post("/feedback/detections") {
        val body = call.readAnonymousJson<DetectionReport>(deps, DETECTION_BODY_MAX)
        body.validate()
        val today = deps.now().atOffset(ZoneOffset.UTC).toLocalDate()
        val judge = body.detectorVersion.trim()
        withContext(Dispatchers.IO) {
            transaction(deps.db) {
                for (item in body.items) {
                    val over = if (item.count >= DETECTION_DAILY_THRESHOLD) 1 else 0
                    DetectionStats.upsert(
                        onUpdate = {
                            it[DetectionStats.events] = DetectionStats.events + item.count.toLong()
                            it[DetectionStats.reports] = DetectionStats.reports + 1
                            it[DetectionStats.overDays] = DetectionStats.overDays + over
                            it[DetectionStats.lastDay] = today
                        },
                    ) {
                        it[packageName] = item.packageName
                        it[versionCode] = item.versionCode
                        it[signingCertSha256] = item.signingCertSha256
                        it[className] = item.className
                        it[judgeVersion] = judge
                        it[manufacturer] = body.manufacturer
                        it[sdkInt] = body.sdkInt
                        it[removed] = item.removed
                        it[events] = item.count.toLong()
                        it[reports] = 1
                        it[overDays] = over
                        it[firstDay] = today
                        it[lastDay] = today
                    }
                }
            }
        }
        call.respond(HttpStatusCode.Accepted)
    }
}
