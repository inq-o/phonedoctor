package io.github.inq_o.phonedoctor.sync.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.inq_o.phonedoctor.core.data.DetectionStatsRepository
import io.github.inq_o.phonedoctor.core.data.DetectionStatsScheduler
import io.github.inq_o.phonedoctor.core.network.ApiException
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * 판정 개선 돕기를 켠 기기의 하루치 감지 통계를 보낸다 (core:data DetectionStatsRepository).
 * 망 문제·서버 일시 오류·App Check 일시 실패는 다시 시도하고, 형식 오류(4xx)는 그날 묶음을 넘기지 않고 다음 주기에 다시 본다
 */
@HiltWorker
class DetectionStatsWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val stats: DetectionStatsRepository,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        stats.sendPending()
        Result.success()
    } catch (_: IOException) {
        // 망 문제와 App Check 토큰 실패(AppCheckException도 IOException)
        Result.retry()
    } catch (e: ApiException) {
        if (e.status >= 500 || e.status == 429 || e.status == 401) Result.retry() else Result.failure()
    }
}

class WorkManagerDetectionStatsScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) : DetectionStatsScheduler {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    override fun ensurePeriodic() {
        val request = PeriodicWorkRequestBuilder<DetectionStatsWorker>(1, TimeUnit.DAYS)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun sendSoon() {
        val request = OneTimeWorkRequestBuilder<DetectionStatsWorker>()
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request)
    }

    private companion object {
        const val PERIODIC = "detection-stats-daily"
        const val NOW = "detection-stats-now"
    }
}
