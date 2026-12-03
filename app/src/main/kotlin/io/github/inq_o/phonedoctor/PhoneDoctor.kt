/*
 * Copyright (C) 2022 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.github.inq_o.phonedoctor

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import io.github.inq_o.phonedoctor.core.data.DetectionStatsRepository
import io.github.inq_o.phonedoctor.core.data.ScanScheduler
import io.github.inq_o.phonedoctor.core.network.FamilyFeature
import javax.inject.Inject

@HiltAndroidApp
class PhoneDoctor : Application(), Configuration.Provider {
    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var scanScheduler: ScanScheduler

    @Inject
    lateinit var detectionStats: DetectionStatsRepository

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        // 주기 검사는 앱 프로세스가 처음 뜰 때 건다. 한 번도 열지 않은 앱은 작업 할당량이 없어 첫 실행이 필요하다
        scanScheduler.ensurePeriodic()
        // 서버 요청(가족 연결·감지 통계)에 붙일 App Check 공급자. 설치만 하고, 서버 통신은 연결을 시작하거나 판정 개선 돕기를 켰을 때 처음 한다
        FamilyFeature.install(this)
        // 판정 개선 돕기: 하루 한 번 작업만 걸어 둔다. 사용자가 켜지 않았으면 작업이 아무것도 보내지 않고 끝난다
        detectionStats.ensureScheduled()
    }
}
