package io.github.inq_o.phonedoctor.feature.seniorappdetail.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.inq_o.phonedoctor.core.designsystem.component.AppIcon
import io.github.inq_o.phonedoctor.core.designsystem.component.PdBackButton
import io.github.inq_o.phonedoctor.core.designsystem.component.PdButtonPair
import io.github.inq_o.phonedoctor.core.designsystem.component.PdCard
import io.github.inq_o.phonedoctor.core.designsystem.component.PdDoneMark
import io.github.inq_o.phonedoctor.core.designsystem.component.PdHint
import io.github.inq_o.phonedoctor.core.designsystem.component.PdOutlinedButton
import io.github.inq_o.phonedoctor.core.designsystem.component.PdPrimaryButton
import io.github.inq_o.phonedoctor.core.designsystem.component.SeniorScreen
import io.github.inq_o.phonedoctor.core.designsystem.theme.PhoneDoctorTheme
import io.github.inq_o.phonedoctor.core.model.AlertFamilyState
import io.github.inq_o.phonedoctor.core.model.AlertStatus
import io.github.inq_o.phonedoctor.core.model.AppIdentity
import io.github.inq_o.phonedoctor.core.model.FamilyDecision
import io.github.inq_o.phonedoctor.core.model.Josa
import io.github.inq_o.phonedoctor.core.model.SymptomAlert
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TimeFormat = DateTimeFormatter.ofPattern("a h:mm", Locale.KOREAN)

/** 근거 시각은 이만큼만 줄로 보이고 나머지는 "그 밖에 N번"으로 묶는다 */
private const val MAX_TIMES = 6

@Composable
fun AppDetailScreen(
    alertId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AppDetailViewModel = hiltViewModel<AppDetailViewModel, AppDetailViewModel.Factory>(
        key = "alert-$alertId",
        creationCallback = { it.create(alertId) },
    ),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.onResume()
        onPauseOrDispose {}
    }
    AppDetailScreen(state = state, onUninstall = viewModel::uninstall, onBack = onBack, modifier = modifier, onKeep = viewModel::keep)
}

/** S2 앱 확인 · 지우기. 지우기는 시스템 확인창에서 시니어가 직접 확인해야 진행된다 */
@Composable
internal fun AppDetailScreen(
    state: AppDetailUiState,
    onUninstall: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onKeep: () -> Unit = {},
) {
    val removed = state is AppDetailUiState.Ready && state.phase == UninstallPhase.REMOVED
    val asking = state is AppDetailUiState.Ready && !removed
    SeniorScreen(
        modifier = modifier,
        centered = !asking,
        topBar = { if (asking) PdBackButton(stringResource(R.string.feature_senior_appdetail_impl_home), onBack) },
        actions = {
            when {
                state is AppDetailUiState.Loading -> Unit
                state is AppDetailUiState.Gone || state is AppDetailUiState.Allowed || removed ->
                    PdPrimaryButton(stringResource(R.string.feature_senior_appdetail_impl_home), onBack)
                // 가족 답을 기다리는 동안은 채운 버튼 대신 테두리 버튼으로 (지우라고 재촉하지 않되, 본인이 정할 수 있게)
                state is AppDetailUiState.Ready && state.waitingForFamily -> PdButtonPair(
                    first = { PdOutlinedButton(stringResource(R.string.feature_senior_appdetail_impl_later), onBack, it) },
                    second = { PdOutlinedButton(stringResource(R.string.feature_senior_appdetail_impl_uninstall_now), onUninstall, it) },
                )
                // 버튼 쌍: 왼쪽 물러나기, 오른쪽 지우기. 바로 뒤에 뜨는 시스템 삭제 창 [취소 | 확인]과 같은 순서.
                // [지우기]는 빨강이 아니라 주요 색이다: 빨강은 진짜 오류에만 (2026-12 디자인 개편, 조사 근거는 ux-flows §5)
                state is AppDetailUiState.Ready -> PdButtonPair(
                    first = {
                        if (state.canKeep) {
                            PdOutlinedButton(stringResource(R.string.feature_senior_appdetail_impl_keep), onKeep, it)
                        } else {
                            PdOutlinedButton(stringResource(R.string.feature_senior_appdetail_impl_later), onBack, it)
                        }
                    },
                    second = {
                        PdPrimaryButton(
                            text = stringResource(
                                if (state.phase == UninstallPhase.IDLE || state.phase == UninstallPhase.REQUESTED) {
                                    R.string.feature_senior_appdetail_impl_uninstall
                                } else {
                                    R.string.feature_senior_appdetail_impl_retry
                                },
                            ),
                            onClick = onUninstall,
                            icon = Icons.Filled.Delete,
                            modifier = it,
                        )
                    },
                )
            }
        },
    ) {
        when (state) {
            AppDetailUiState.Loading -> Unit
            AppDetailUiState.Gone -> Done(
                stringResource(R.string.feature_senior_appdetail_impl_gone_title),
                stringResource(R.string.feature_senior_appdetail_impl_gone_body),
            )
            is AppDetailUiState.Allowed -> if (state.bySelf) {
                Done(
                    stringResource(R.string.feature_senior_appdetail_impl_kept_title),
                    stringResource(R.string.feature_senior_appdetail_impl_kept_body),
                    announce = true,
                )
            } else {
                Done(
                    stringResource(R.string.feature_senior_appdetail_impl_allowed_title),
                    stringResource(R.string.feature_senior_appdetail_impl_allowed_body, guardian(state.guardianName)),
                    quote = state.message?.takeIf { it.isNotBlank() },
                )
            }
            is AppDetailUiState.Ready ->
                if (removed) {
                    Done(
                        stringResource(R.string.feature_senior_appdetail_impl_removed_title, Josa.eulReul(state.alert.label)),
                        stringResource(R.string.feature_senior_appdetail_impl_removed_body),
                        announce = true,
                    )
                } else {
                    Asking(state)
                }
        }
    }
}

@Composable
private fun Asking(state: AppDetailUiState.Ready) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(state.alert.app.packageName, size = 72.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(state.alert.label, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            state.installedAt?.let {
                val date = zoned(it)
                Text(
                    stringResource(R.string.feature_senior_appdetail_impl_installed, date.monthValue, date.dayOfMonth),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val family = state.alert.family
    if (state.familyRecommends && family != null) {
        // 보호자가 지우자고 함 + 한마디 (ux-flows S2 "💬 민지(딸)")
        Notice(
            stringResource(R.string.feature_senior_appdetail_impl_family_recommends, guardian(family.guardianName)),
            family.messageToSenior?.takeIf { it.isNotBlank() }?.let { "“$it”" }.orEmpty(),
            emphasis = false,
        )
    } else if (state.waitingForFamily) {
        Notice(
            stringResource(R.string.feature_senior_appdetail_impl_family_waiting_title),
            stringResource(R.string.feature_senior_appdetail_impl_family_waiting_body),
            emphasis = false,
        )
    }
    when (state.phase) {
        // 취소는 실패가 아니다: 빨간 글자를 쓰지 않는다 (2026-12 QA)
        UninstallPhase.STILL_INSTALLED -> Notice(
            stringResource(R.string.feature_senior_appdetail_impl_still_title),
            stringResource(R.string.feature_senior_appdetail_impl_still_body),
            emphasis = false,
        )
        UninstallPhase.FAILED -> Notice(
            stringResource(R.string.feature_senior_appdetail_impl_failed_title),
            stringResource(R.string.feature_senior_appdetail_impl_failed_body),
        )
        else -> Unit
    }
    Evidence(state)
    Spacer(Modifier.height(14.dp))
    // 다음에 휴대폰이 무엇을 물을지 미리 알린다 (시스템 삭제 창을 처음 보면 멈칫함, 2026-12 QA)
    PdHint(
        buildAnnotatedString {
            append(stringResource(R.string.feature_senior_appdetail_impl_hint_before))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(stringResource(R.string.feature_senior_appdetail_impl_hint_ok)) }
            append(stringResource(R.string.feature_senior_appdetail_impl_hint_after))
        },
    )
    Spacer(Modifier.height(8.dp))
}

/** 근거: 몇 번, 언제. 숫자와 시각으로 보여 준다 (과장하지 않기) */
@Composable
private fun Evidence(state: AppDetailUiState.Ready) {
    val alert = state.alert
    PdCard {
        Text(
            stringResource(R.string.feature_senior_appdetail_impl_reasons_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text(reasonSentence(alert), style = MaterialTheme.typography.bodyMedium)
        if (alert.days >= 2) {
            Text(stringResource(R.string.feature_senior_appdetail_impl_reason_days, alert.days), style = MaterialTheme.typography.bodyMedium)
        }
        if (state.times.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.times.take(MAX_TIMES).forEach { at ->
                    Row(Modifier.fillMaxWidth()) {
                        Text(TimeFormat.format(zoned(at)), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text(
                            stringResource(R.string.feature_senior_appdetail_impl_time_shown),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (state.times.size > MAX_TIMES) {
                    Text(
                        stringResource(R.string.feature_senior_appdetail_impl_time_more, state.times.size - MAX_TIMES),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.feature_senior_appdetail_impl_reason_explain),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun zoned(millis: Long): ZonedDateTime = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

@Composable
private fun reasonSentence(alert: SymptomAlert): String {
    val date = runCatching { LocalDate.parse(alert.date) }.getOrNull()
    return if (date == null || date == LocalDate.now()) {
        stringResource(R.string.feature_senior_appdetail_impl_reason_today, alert.count)
    } else {
        stringResource(R.string.feature_senior_appdetail_impl_reason_date, date.monthValue, date.dayOfMonth, alert.count)
    }
}

/** 끝난 화면: 표시 + 제목 + 다음에 일어날 일 */
@Composable
private fun Done(title: String, body: String, announce: Boolean = false, quote: String? = null) {
    Spacer(Modifier.height(48.dp))
    PdDoneMark()
    Spacer(Modifier.height(20.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().semantics {
            heading()
            if (announce) liveRegion = LiveRegionMode.Polite
        },
    )
    Spacer(Modifier.height(12.dp))
    Text(body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.fillMaxWidth())
    quote?.let {
        Spacer(Modifier.height(12.dp))
        Text("“$it”", style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * 눈에 띄게 알릴 문장 (지우기가 안 됨, 가족 소식). 화면 낭독이 바뀐 내용을 읽어 준다.
 * [emphasis]가 false면 빨간 글자를 쓰지 않는다 (기다리는 중·취소는 경고가 아님)
 */
@Composable
private fun Notice(title: String, body: String, emphasis: Boolean = true) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = if (emphasis) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (body.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
    }
    Spacer(Modifier.height(16.dp))
}

/** 보호자 이름. 비었으면 "가족" */
@Composable
private fun guardian(name: String?): String =
    name?.trim()?.ifEmpty { null } ?: stringResource(R.string.feature_senior_appdetail_impl_family_fallback)

private val PreviewAlert = SymptomAlert(
    1, AppIdentity("com.example.cleaner", "00", 1), "초고속 클리너", AlertStatus.OPEN, null,
    LocalDate.now().toString(), 5, 2, 0, 0, "preview", 0, 0,
)

private val PreviewTimes = List(5) { System.currentTimeMillis() - (5 - it) * 180_000L }

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun ReadyPreview() {
    PhoneDoctorTheme { AppDetailScreen(AppDetailUiState.Ready(PreviewAlert, UninstallPhase.IDLE, PreviewTimes, System.currentTimeMillis()), {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720, fontScale = 2f)
@Composable
private fun StillInstalledLargeFontPreview() {
    PhoneDoctorTheme { AppDetailScreen(AppDetailUiState.Ready(PreviewAlert, UninstallPhase.STILL_INSTALLED, PreviewTimes), {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun FamilyRecommendsPreview() {
    val alert = PreviewAlert.copy(family = AlertFamilyState(FamilyDecision.RECOMMEND_UNINSTALL, "민지", "엄마 이거 광고 앱이에요", closed = false))
    PhoneDoctorTheme { AppDetailScreen(AppDetailUiState.Ready(alert, UninstallPhase.IDLE), {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720, fontScale = 2f)
@Composable
private fun FamilyWaitingLargeFontPreview() {
    val alert = PreviewAlert.copy(family = AlertFamilyState(null, null, null, closed = false))
    PhoneDoctorTheme { AppDetailScreen(AppDetailUiState.Ready(alert, UninstallPhase.IDLE), {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun RemovedPreview() {
    PhoneDoctorTheme { AppDetailScreen(AppDetailUiState.Ready(PreviewAlert, UninstallPhase.REMOVED), {}, {}) }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 720)
@Composable
private fun KeptPreview() {
    PhoneDoctorTheme { AppDetailScreen(AppDetailUiState.Allowed(null, bySelf = true), {}, {}) }
}
