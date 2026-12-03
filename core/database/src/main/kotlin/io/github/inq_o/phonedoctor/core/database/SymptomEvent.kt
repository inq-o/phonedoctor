package io.github.inq_o.phonedoctor.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * 광고로 센 화면 전환 1건 (FR-009·010). 기기 밖으로 보내지 않는다.
 * 서명·버전은 판정할 때 설치돼 있던 판의 값이다. 정상으로 본 전환은 저장하지 않는다.
 */
@Entity(
    tableName = "symptom_event",
    indices = [Index("packageName", "signingCertSha256", "versionCode", "localDate"), Index("resumedAt")],
)
data class SymptomEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val packageName: String,
    val signingCertSha256: String,
    val versionCode: Long,
    val className: String,
    val resumedAt: Long,
    /** 기록할 때의 기기 시간대 기준 날짜 (yyyy-MM-dd) */
    val localDate: String,
    val segmentId: Int,
    val detectorVersion: String,
)

/** 광고로 센 전환 1건의 날짜·시각·화면 (알림 기준 계산용: 짧은 시간 반복, 광고 화면) */
data class SymptomTime(
    val packageName: String,
    val signingCertSha256: String,
    val versionCode: Long,
    val localDate: String,
    val resumedAt: Long,
    val className: String,
)

/** 하루 동안 한 앱의 한 화면이 쓰지 않았는데 뜬 횟수 (감지 통계용) */
data class ScreenDailyCount(
    val packageName: String,
    val signingCertSha256: String,
    val versionCode: Long,
    val className: String,
    val detectorVersion: String,
    @ColumnInfo(name = "n") val count: Int,
)

@Dao
interface SymptomEventDao {
    /** 그날([localDate]) 화면별 횟수. 감지 통계 익명 보고에 쓴다 */
    @Query(
        "SELECT packageName, signingCertSha256, versionCode, className, detectorVersion, COUNT(*) AS n FROM symptom_event " +
            "WHERE localDate = :localDate GROUP BY packageName, signingCertSha256, versionCode, className, detectorVersion ORDER BY n DESC",
    )
    suspend fun screenCounts(localDate: String): List<ScreenDailyCount>

    @Insert
    suspend fun insert(events: List<SymptomEventEntity>)

    @Query(
        "SELECT packageName, signingCertSha256, versionCode, localDate, resumedAt, className FROM symptom_event " +
            "WHERE packageName = :packageName AND signingCertSha256 = :cert AND versionCode = :versionCode " +
            "AND localDate >= :sinceDate ORDER BY resumedAt",
    )
    suspend fun times(packageName: String, cert: String, versionCode: Long, sinceDate: String): List<SymptomTime>

    /** [after] 뒤의 전환만 (보호자가 허용한 뒤에 생긴 근거) */
    @Query(
        "SELECT packageName, signingCertSha256, versionCode, localDate, resumedAt, className FROM symptom_event " +
            "WHERE packageName = :packageName AND signingCertSha256 = :cert AND versionCode = :versionCode " +
            "AND resumedAt > :after ORDER BY resumedAt",
    )
    suspend fun timesAfter(packageName: String, cert: String, versionCode: Long, after: Long): List<SymptomTime>

    /** 검사 기록 화면: 최근 며칠의 전환 전부 (앱·날짜별로 묶는 건 SymptomPolicy) */
    @Query(
        "SELECT packageName, signingCertSha256, versionCode, localDate, resumedAt, className FROM symptom_event " +
            "WHERE localDate >= :sinceDate ORDER BY resumedAt",
    )
    fun observeTimes(sinceDate: String): Flow<List<SymptomTime>>

    @Query("DELETE FROM symptom_event WHERE resumedAt < :before")
    suspend fun deleteOlderThan(before: Long)
}
