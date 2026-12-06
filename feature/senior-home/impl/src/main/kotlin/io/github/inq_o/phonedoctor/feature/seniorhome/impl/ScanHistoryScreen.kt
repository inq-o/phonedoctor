package io.github.inq_o.phonedoctor.feature.seniorhome.impl

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import io.github.inq_o.phonedoctor.core.designsystem.component.AppIcon
import io.github.inq_o.phonedoctor.core.designsystem.component.PdBackButton
import io.github.inq_o.phonedoctor.core.designsystem.component.PdCard
import io.github.inq_o.phonedoctor.core.designsystem.component.SeniorMaxWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.inq_o.phonedoctor.core.data.SymptomRepository
import io.github.inq_o.phonedoctor.core.designsystem.component.PdOutlinedButton
import io.github.inq_o.phonedoctor.core.model.DailyAppCount
import io.github.inq_o.phonedoctor.core.model.ScanResult
import io.github.inq_o.phonedoctor.core.model.ScanRun
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

data class ScanHistoryUiState(val apps: List<DailyAppCount> = emptyList(), val runs: List<ScanRun> = emptyList())

@HiltViewModel
class ScanHistoryViewModel @Inject constructor(repository: SymptomRepository) : ViewModel() {
    val uiState: StateFlow<ScanHistoryUiState> =
        combine(repository.dailyCounts(), repository.recentScans()) { apps, runs -> ScanHistoryUiState(apps, runs) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ScanHistoryUiState())
}

@Composable
fun ScanHistoryScreen(onBack: () -> Unit, modifier: Modifier = Modifier, viewModel: ScanHistoryViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScanHistoryScreen(state, onBack, modifier)
}

/** 살펴본 기록에 보이는 검사 수. 15분마다 쌓여 길어지면 읽기 어렵다 (2026-12 QA) */
private const val RUNS_SHOWN = 10

/** 한 앱의 최근 7일 */
private data class AppSummary(val packageName: String, val label: String, val total: Int, val lastDate: String, val qualifies: Boolean, val installed: Boolean)

private fun summarize(apps: List<DailyAppCount>): List<AppSummary> =
    apps.groupBy { it.packageName }.map { (pkg, days) ->
        AppSummary(pkg, days.first().label, days.sumOf { it.count }, days.maxOf { it.date }, days.any { it.qualifies }, days.all { it.installed })
    }.sortedWith(compareByDescending<AppSummary> { it.qualifies }.thenByDescending { it.lastDate }.thenByDescending { it.total })

/** S4 살펴본 기록. 앱별로 묶어 보여 주고, 살펴보지 못한 때(권한 꺼짐·잠금)도 그대로 보여 준다 */
@Composable
internal fun ScanHistoryScreen(state: ScanHistoryUiState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val apps = remember(state.apps) { summarize(state.apps) }
    Box(modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = SeniorMaxWidth).fillMaxSize()) {
            PdBackButton(stringResource(R.string.feature_senior_home_impl_settings_home), onBack)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    Text(
                        text = stringResource(R.string.feature_senior_home_impl_history_title),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp).semantics { heading() },
                    )
                }
                // 무엇을 찾고 무엇을 못 찾는지. 홈에서 옮겨 왔다 (홈은 상태 문장만, ux-flows S1)
                item { Text(stringResource(R.string.feature_senior_home_impl_scope), style = MaterialTheme.typography.bodyMedium) }
                // 확인 요청 기준(SymptomPolicy.qualifies)을 넘지 않은 앱은 광고로 단정하지 않는다. 통화 수신·결제 단축 같은 정상 화면도 섞일 수 있음 (2026-12 실사용 오탐)
                item { Section(stringResource(R.string.feature_senior_home_impl_history_apps)) }
                item {
                    Text(
                        stringResource(R.string.feature_senior_home_impl_history_apps_note),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (apps.isEmpty()) {
                    item { Line(stringResource(R.string.feature_senior_home_impl_history_apps_empty)) }
                }
                items(apps, key = { it.packageName }) { app -> AppRow(app) }
                item { Section(stringResource(R.string.feature_senior_home_impl_history_runs)) }
                if (state.runs.isEmpty()) {
                    item { Line(stringResource(R.string.feature_senior_home_impl_history_runs_empty)) }
                }
                items(state.runs.take(RUNS_SHOWN)) { run ->
                    val time = zoned(run.startedAt)
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(
                            stringResource(R.string.feature_senior_home_impl_run_time, time.monthValue, time.dayOfMonth, timeOfDay(time)),
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(runSentence(run), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AppRow(app: AppSummary) {
    val date = runCatching { LocalDate.parse(app.lastDate) }.getOrNull()
    PdCard(contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(app.packageName, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(app.label, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
                Text(
                    if (date == null) {
                        stringResource(R.string.feature_senior_home_impl_history_app_total, app.total)
                    } else {
                        stringResource(R.string.feature_senior_home_impl_history_app_row, app.total, date.monthValue, date.dayOfMonth)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val tags = buildList {
                    if (app.qualifies) add(stringResource(R.string.feature_senior_home_impl_history_tag_ad))
                    if (!app.installed) add(stringResource(R.string.feature_senior_home_impl_history_tag_removed))
                }
                if (tags.isNotEmpty()) {
                    Text(tags.joinToString(" · "), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun runSentence(run: ScanRun): String = when (run.result) {
    ScanResult.OK -> when {
        run.quarantined -> stringResource(R.string.feature_senior_home_impl_run_quarantined)
        else -> stringResource(R.string.feature_senior_home_impl_run_ok, run.transitionCount, run.storedCount)
    }
    ScanResult.NO_PERMISSION -> stringResource(R.string.feature_senior_home_impl_run_no_permission)
    ScanResult.LOCKED -> stringResource(R.string.feature_senior_home_impl_run_locked)
    ScanResult.QUERY_NULL -> stringResource(R.string.feature_senior_home_impl_run_query_null)
    ScanResult.CLOCK_DISCARDED -> stringResource(R.string.feature_senior_home_impl_run_clock)
    ScanResult.ERROR -> stringResource(R.string.feature_senior_home_impl_run_error)
}

@Composable
private fun Section(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).semantics { heading() },
    )
}

@Composable
private fun Line(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
}
