package io.github.inq_o.phonedoctor.feature.seniorhome.impl

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.inq_o.phonedoctor.core.data.DISPLAY_NAME_MAX
import io.github.inq_o.phonedoctor.core.data.KeptApp
import io.github.inq_o.phonedoctor.core.designsystem.component.PdBackButton
import io.github.inq_o.phonedoctor.core.designsystem.component.PdButtonPair
import io.github.inq_o.phonedoctor.core.designsystem.component.PdCard
import io.github.inq_o.phonedoctor.core.designsystem.component.PdOutlinedButton
import io.github.inq_o.phonedoctor.core.designsystem.component.PdPrimaryButton
import io.github.inq_o.phonedoctor.core.designsystem.component.SeniorScreen
import io.github.inq_o.phonedoctor.core.designsystem.theme.PhoneDoctorTheme

@Composable
fun SeniorSettingsScreen(
    onFamilyClick: () -> Unit,
    onSitesClick: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SeniorSettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notificationsOn by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    // 지우는 도중 뒤로 가면 화면과 함께 작업이 취소돼 반쯤 지운 채 남는다
    BackHandler(enabled = state.working) {}
    SeniorSettingsScreen(
        state = state,
        onRename = viewModel::rename,
        onFamilyClick = onFamilyClick,
        onSitesClick = onSitesClick,
        onOpenTextSize = { context.openTextSize() },
        onDeleteAll = viewModel::deleteAll,
        onBack = onBack,
        modifier = modifier,
        onBlockUnknownSources = viewModel::setUnknownSourcesBlocked,
        onUnsuspend = viewModel::unsuspend,
        onStatsChange = viewModel::setStatsEnabled,
        notificationsOn = notificationsOn,
        onOpenNotifications = { context.openNotificationSettings() },
        version = version,
        onOpenPrivacy = { context.openUrl(PRIVACY_POLICY_URL) },
        onUnkeep = viewModel::unkeep,
    )
    LifecycleResumeEffect(Unit) {
        notificationsOn = NotificationManagerCompat.from(context).areNotificationsEnabled()
        viewModel.refreshStrongMode()
        onPauseOrDispose {}
    }
}

/**
 * 글자 크기는 폰 설정을 그대로 따른다 (ux-flows 원칙 7). 글자 크기 화면(Android 13+ "글자와 화면")이 있으면 그 화면을,
 * 없으면 디스플레이 설정을 연다 (2026-12 QA: 디스플레이 설정에서 글자 크기를 다시 찾아야 했음)
 */
private fun Context.openTextSize() {
    for (action in listOf("android.settings.TEXT_READING_SETTINGS", Settings.ACTION_DISPLAY_SETTINGS, Settings.ACTION_SETTINGS)) {
        try {
            startActivity(Intent(action))
            return
        } catch (e: ActivityNotFoundException) {
            continue
        } catch (e: SecurityException) {
            continue
        }
    }
}

/** 개인정보처리방침 (원스토어 등록 정보와 같은 주소) */
internal const val PRIVACY_POLICY_URL = "https://inq-o.github.io/phonedoctor/privacy-policy.html"

private fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        // 브라우저가 없는 폰
    }
}

/** S7 설정. 지우기는 확인창을 거친다 */
@Composable
internal fun SeniorSettingsScreen(
    state: SeniorSettingsUiState,
    onRename: (String) -> Unit,
    onFamilyClick: () -> Unit,
    onSitesClick: () -> Unit,
    onOpenTextSize: () -> Unit,
    onDeleteAll: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onBlockUnknownSources: (Boolean) -> Unit = {},
    onUnsuspend: (String) -> Unit = {},
    onStatsChange: (Boolean) -> Unit = {},
    notificationsOn: Boolean = true,
    onOpenNotifications: () -> Unit = {},
    version: String = "",
    onOpenPrivacy: () -> Unit = {},
    onUnkeep: (KeptApp) -> Unit = {},
) {
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    SeniorScreen(
        modifier = modifier,
        centered = false,
        topBar = { PdBackButton(stringResource(R.string.feature_senior_home_impl_settings_home), onBack) },
    ) {
        Text(
            stringResource(R.string.feature_senior_home_impl_settings),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp).semantics { heading() },
        )
        state.result?.let { ResultText(it) }
        if (state.working) CircularProgressIndicator()
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            // 알림: 첫 설정에서 [나중에]를 눌렀어도 여기서 켤 수 있다 (2026-12 QA)
            Section(stringResource(R.string.feature_senior_home_impl_settings_notifications_title)) {
                Body(
                    stringResource(
                        if (notificationsOn) R.string.feature_senior_home_impl_settings_notifications_on else R.string.feature_senior_home_impl_settings_notifications_off,
                    ),
                )
                if (notificationsOn) {
                    PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_notifications_open), onOpenNotifications)
                } else {
                    PdPrimaryButton(stringResource(R.string.feature_senior_home_impl_notifications_open), onOpenNotifications)
                }
            }
            if (state.familyAvailable) {
                Section(stringResource(R.string.feature_senior_home_impl_settings_name_title)) {
                    // 정하지 않았으면 가족 폰에는 가족이 정한 이름이나 "연결한 폰"으로 보인다 (역할 이름 기본값 없음, ux-flows §2)
                    Body(
                        state.displayName?.let { stringResource(R.string.feature_senior_home_impl_settings_name_body, it) }
                            ?: stringResource(R.string.feature_senior_home_impl_settings_name_unset),
                    )
                    PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_name_change), { renaming = true }, enabled = !state.working)
                }
                Section(stringResource(R.string.feature_senior_home_impl_settings_family_title)) {
                    PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_family_open), onFamilyClick)
                }
            }
            if (state.siteAlertsAvailable) {
                Section(stringResource(R.string.feature_senior_home_impl_settings_sites_title)) {
                    Body(stringResource(R.string.feature_senior_home_impl_settings_sites_body))
                    PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_sites_open), onSitesClick)
                }
            }
            state.strongMode?.let { strong ->
                Section(stringResource(R.string.feature_senior_home_impl_settings_strong_title)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .toggleable(value = strong.unknownSourcesBlocked, role = Role.Switch, onValueChange = onBlockUnknownSources),
                    ) {
                        Text(
                            stringResource(R.string.feature_senior_home_impl_settings_strong_unknown),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(16.dp))
                        Switch(checked = strong.unknownSourcesBlocked, onCheckedChange = null)
                    }
                    if (strong.suspended.isEmpty()) {
                        Body(stringResource(R.string.feature_senior_home_impl_settings_strong_none))
                    } else {
                        Body(stringResource(R.string.feature_senior_home_impl_settings_strong_suspended))
                        strong.suspended.forEach { app ->
                            PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_strong_unsuspend, app.label), { onUnsuspend(app.packageName) })
                        }
                    }
                }
            }
            if (state.statsAvailable) {
                // 판정 개선 돕기: 기본 끔. 익명 감지 통계 (docs/privacy-policy.md 0.2)
                Section(stringResource(R.string.feature_senior_home_impl_settings_stats_title)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            .toggleable(value = state.statsEnabled, role = Role.Switch, onValueChange = onStatsChange),
                    ) {
                        Text(
                            stringResource(R.string.feature_senior_home_impl_settings_stats_switch),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(16.dp))
                        Switch(checked = state.statsEnabled, onCheckedChange = null)
                    }
                    Body(stringResource(R.string.feature_senior_home_impl_settings_stats_body))
                }
            }
            if (state.keptApps.isNotEmpty()) {
                Section(stringResource(R.string.feature_senior_home_impl_settings_kept_title)) {
                    Body(stringResource(R.string.feature_senior_home_impl_settings_kept_body))
                    state.keptApps.forEach { app ->
                        PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_unkeep, app.label), { onUnkeep(app) })
                    }
                }
            }
            Section(stringResource(R.string.feature_senior_home_impl_settings_text_title)) {
                Body(stringResource(R.string.feature_senior_home_impl_settings_text_sample))
                PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_text_open), onOpenTextSize)
            }
            Section(stringResource(R.string.feature_senior_home_impl_settings_about_title)) {
                Body(stringResource(R.string.feature_senior_home_impl_settings_about_body))
                if (version.isNotEmpty()) Body(stringResource(R.string.feature_senior_home_impl_settings_version, version))
                PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_privacy), onOpenPrivacy)
            }
            if (state.familyAvailable) {
                Section(stringResource(R.string.feature_senior_home_impl_settings_delete_title)) {
                    Body(stringResource(R.string.feature_senior_home_impl_settings_delete_body))
                    PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_delete), { confirmingDelete = true }, enabled = !state.working)
                }
            }
        }
    }
    if (renaming) {
        RenameDialog(
            current = state.displayName.orEmpty(),
            onSave = {
                renaming = false
                onRename(it)
            },
            onCancel = { renaming = false },
        )
    }
    if (confirmingDelete) {
        DeleteDialog(
            onDelete = {
                confirmingDelete = false
                onDeleteAll()
            },
            onKeep = { confirmingDelete = false },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    PdCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth().semantics { heading() })
            content()
        }
    }
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun ResultText(result: SettingsResult) {
    val ok = result == SettingsResult.NAME_SAVED || result == SettingsResult.DELETED
    Text(
        stringResource(
            when (result) {
                SettingsResult.NAME_SAVED -> R.string.feature_senior_home_impl_settings_saved
                SettingsResult.DELETED -> R.string.feature_senior_home_impl_settings_deleted
                SettingsResult.NETWORK -> R.string.feature_senior_home_impl_settings_network
                SettingsResult.APP_CHECK -> R.string.feature_senior_home_impl_settings_app_check
                SettingsResult.BUSY -> R.string.feature_senior_home_impl_settings_busy
                SettingsResult.FAILED -> R.string.feature_senior_home_impl_settings_failed
            },
        ),
        style = MaterialTheme.typography.titleLarge,
        color = if (ok) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.error,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun RenameDialog(current: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(current) }
    val valid = name.trim().length in 1..DISPLAY_NAME_MAX
    Dialog(onDismissRequest = onCancel) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(R.string.feature_senior_home_impl_settings_name_dialog),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(DISPLAY_NAME_MAX) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    label = { Text(stringResource(R.string.feature_senior_home_impl_settings_name_label)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_keep), onCancel)
                PdPrimaryButton(stringResource(R.string.feature_senior_home_impl_settings_name_save), { onSave(name) }, enabled = valid)
            }
        }
    }
}

/** 바깥을 누르거나 뒤로 가면 그대로 둔다 (지우는 건 빨간 버튼으로만) */
@Composable
private fun DeleteDialog(onDelete: () -> Unit, onKeep: () -> Unit) {
    Dialog(onDismissRequest = onKeep) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    stringResource(R.string.feature_senior_home_impl_settings_delete_dialog_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                Text(stringResource(R.string.feature_senior_home_impl_settings_delete_dialog_body), style = MaterialTheme.typography.bodyLarge)
                PdButtonPair(
                    first = { PdOutlinedButton(stringResource(R.string.feature_senior_home_impl_settings_keep), onKeep, it) },
                    second = { PdPrimaryButton(stringResource(R.string.feature_senior_home_impl_settings_delete), onDelete, it, danger = true) },
                )
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun SettingsPreview() {
    PhoneDoctorTheme { SeniorSettingsScreen(SeniorSettingsUiState(familyAvailable = true, displayName = "엄마", siteAlertsAvailable = true), {}, {}, {}, {}, {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun SettingsReleaseLargeFontPreview() {
    PhoneDoctorTheme { SeniorSettingsScreen(SeniorSettingsUiState(familyAvailable = false), {}, {}, {}, {}, {}, {}) }
}
