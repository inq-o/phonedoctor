package io.github.inq_o.phonedoctor.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import io.github.inq_o.phonedoctor.core.designsystem.theme.LocalCardColors
import io.github.inq_o.phonedoctor.core.designsystem.theme.LocalStatusColors

/** 폰주치의 표시: 휴대폰 + 진료 십자 (앱 아이콘과 같은 모양) */
val PhoneDoctorMark: ImageVector by lazy {
    ImageVector.Builder("PhoneDoctorMark", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(
            pathData = addPathNodes("M9 2.5h6a3 3 0 0 1 3 3v13a3 3 0 0 1 -3 3H9a3 3 0 0 1 -3 -3v-13a3 3 0 0 1 3 -3z"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
        addPath(
            pathData = addPathNodes("M12 8.5v6M9 11.5h6"),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2.4f,
            strokeLineCap = StrokeCap.Round,
        )
    }.build()
}

/** 화면 맨 위 표시 (홈). 청록 네모 안의 휴대폰 + 이름 */
@Composable
fun BrandHeader(name: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.primary).clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Icon(PhoneDoctorMark, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(10.dp))
        Text(name, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), modifier = Modifier.semantics { heading() })
    }
}

/**
 * 화면 위 [홈으로] 같은 물러나기 버튼. 글자만 있는 버튼은 쓰지 않으므로 화살표·테두리를 함께 둔다 (ux-flows 원칙 1).
 * 누르는 영역 56dp 이상 (시니어 화면 기준)
 */
@Composable
fun PdBackButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onBackground,
        ),
        contentPadding = PaddingValues(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        modifier = modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp).heightIn(min = 56.dp),
    ) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null, modifier = Modifier.size(28.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold))
    }
}

/**
 * 홈 맨 위 상태 카드. 확인 필요는 호박색 바탕, 괜찮음은 옅은 청록 바탕. 색만으로 구분하지 않고 아이콘과 [label]을 같이 쓴다.
 * [title]은 화면의 제목(낭독 heading)이다
 */
@Composable
fun PdStatusCard(
    kind: StatusKind,
    label: String,
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
) {
    val cards = LocalCardColors.current
    val attention = kind == StatusKind.ATTENTION
    val container = if (attention) cards.attention else cards.calm
    val ink = if (attention) cards.onAttention else cards.onCalm
    val accent = if (attention) cards.attentionAccent else MaterialTheme.colorScheme.primary
    val accentBg = if (attention) cards.attentionAccentBg else MaterialTheme.colorScheme.surface
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(container).padding(horizontal = 22.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(accentBg), contentAlignment = Alignment.Center) {
                Icon(if (attention) Icons.Filled.Search else Icons.Filled.Check, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(10.dp))
            // 괜찮음 바탕에서 청록 글자는 6.6:1이라 글자는 진한 색으로 (본문 7:1), 아이콘만 강조색
            Text(label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold), color = if (attention) accent else ink)
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.semantics { heading() })
        if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium, color = ink)
    }
}

/** 흰 카드. [onClick]이 있으면 카드 전체가 버튼이다 */
@Composable
fun PdCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    val colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.onBackground)
    val elevation = CardDefaults.cardElevation(defaultElevation = 1.dp, pressedElevation = 3.dp)
    if (onClick != null) {
        Card(onClick = onClick, shape = shape, colors = colors, elevation = elevation, modifier = modifier.fillMaxWidth()) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    } else {
        Card(shape = shape, colors = colors, elevation = elevation, modifier = modifier.fillMaxWidth()) {
            Column(Modifier.padding(contentPadding), content = content)
        }
    }
}

/** 미리 알려 주는 안내 (예: 다음에 휴대폰이 무엇을 물을지). 옅은 청록 바탕 + 정보 아이콘 */
@Composable
fun PdHint(text: AnnotatedString, modifier: Modifier = Modifier) {
    val cards = LocalCardColors.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cards.calm).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 2.dp).size(24.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = cards.onCalm)
    }
}

@Composable
fun PdHint(text: String, modifier: Modifier = Modifier) = PdHint(AnnotatedString(text), modifier)

/** 끝난 화면의 표시 (지웠어요, 켜졌어요). 옅은 원 안에 체크. 뜻은 바로 아래 제목이 말하므로 낭독에서는 뺀다 */
@Composable
fun PdDoneMark(modifier: Modifier = Modifier, size: Dp = 132.dp) {
    val cards = LocalCardColors.current
    Box(modifier.size(size).clip(CircleShape).background(cards.calm).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Box(Modifier.size(size * 0.7f).clip(CircleShape).background(LocalStatusColors.current.safe), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Check, contentDescription = null, tint = LocalStatusColors.current.onStatus, modifier = Modifier.size(size * 0.4f))
        }
    }
}
