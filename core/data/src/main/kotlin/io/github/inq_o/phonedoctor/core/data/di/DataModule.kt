package io.github.inq_o.phonedoctor.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.inq_o.phonedoctor.core.data.DefaultSiteAlertRepository
import io.github.inq_o.phonedoctor.core.data.DefaultSymptomRepository
import io.github.inq_o.phonedoctor.core.data.DetectionStatsRepository
import io.github.inq_o.phonedoctor.core.data.DetectionStatsSettings
import io.github.inq_o.phonedoctor.core.data.DefaultUserSettingsRepository
import io.github.inq_o.phonedoctor.core.data.SiteAlertRepository
import io.github.inq_o.phonedoctor.core.data.SymptomRepository
import io.github.inq_o.phonedoctor.core.data.UserSettingsRepository
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
interface DataModule {
    @Singleton
    @Binds
    fun bindsSymptomRepository(impl: DefaultSymptomRepository): SymptomRepository

    @Binds
    fun bindsDetectionStatsSettings(impl: DetectionStatsRepository): DetectionStatsSettings

    @Singleton
    @Binds
    fun bindsUserSettingsRepository(impl: DefaultUserSettingsRepository): UserSettingsRepository

    @Binds
    fun bindsSiteAlertRepository(impl: DefaultSiteAlertRepository): SiteAlertRepository
}
