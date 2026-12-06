package io.github.inq_o.phonedoctor.core.designsystem.component

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** 가로 화면·태블릿에서 줄이 너무 길어지지 않게 하는 내용 폭 */
val SeniorMaxWidth = 600.dp

/**
 * 시니어 화면 틀. 읽는 내용은 위, 누르는 버튼은 아래에 고정한다 (ux-flows.md 원칙 8).
 * 글꼴을 크게 해도 잘리지 않게 위쪽 내용은 스크롤되고, 아래에 더 있으면 아래 화살표 버튼이 떠서 알려 준다.
 *
 * [footer]는 홈 메뉴 칸처럼 아래쪽에 두지만 고정하지 않는 영역이다. 자리가 남으면 바닥에 붙고,
 * 글꼴을 키워 한 화면에 안 들어가면 위 내용 아래에 이어 붙어 같이 스크롤된다 (위 내용을 가리지 않음).
 * [centered]가 false면 내용을 왼쪽에 맞춘다 (카드와 목록이 있는 화면).
 * 화면 루트로만 쓴다 (BoxWithConstraints라 IntrinsicSize 측정 안에 넣으면 예외).
 */
@Composable
fun SeniorScreen(
    modifier: Modifier = Modifier,
    topBar: @Composable () -> Unit = {},
    actions: (@Composable ColumnScope.() -> Unit)? = null,
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    centered: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    Box(modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = SeniorMaxWidth).fillMaxSize()) {
            topBar()
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                val viewport = maxHeight
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(scroll).heightIn(min = viewport)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        Modifier.fillMaxWidth(),
                        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
                        content = content,
                    )
                    if (footer != null) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            content = footer,
                        )
                    }
                }
                // 큰 글꼴에서 아래 내용이 잘린 줄 모르는 일이 없게 (2026-12 QA). 누르면 한 화면 가까이 내려간다.
                // 화면 낭독은 스스로 넘기므로 낭독에서는 뺀다
                if (scroll.canScrollForward) {
                    Surface(
                        onClick = { scope.launch { scroll.animateScrollBy(scroll.viewportSize * 0.8f) } },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shadowElevation = 4.dp,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).size(56.dp).clearAndSetSemantics {},
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(36.dp))
                        }
                    }
                }
            }
            if (actions != null) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 16.dp, top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = actions,
                )
            }
        }
    }
}
