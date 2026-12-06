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

package io.github.inq_o.phonedoctor.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// ux-flows.md §5 디자인 토큰 (2026-12 "차분한 진료실"). 대비는 WCAG 상대 휘도 공식으로 계산한 값
// 강조색은 짙은 청록 하나. 빨강은 진짜 오류에만 쓰고 [지우기]도 청록이다 (지우기는 이 앱의 주요 행동이지 위험이 아님)
val Primary = Color(0xFF0E5C55) // 흰 바탕 7.8:1, 회백 바탕 7.1:1
val OnPrimary = Color(0xFFFFFFFF)
val Safe = Color(0xFF1E7A5C)
val Risk = Color(0xFFB42318)
val Caution = Color(0xFFB45309)
val Background = Color(0xFFF5F3EE) // 따뜻한 회백색. 카드(흰색)가 떠 보이게
val OnBackground = Color(0xFF1C2321) // 14.4:1
val OnBackgroundMuted = Color(0xFF4A5552) // 보조 문장 7.0:1
// 카드·테두리 버튼·메뉴 칸 바탕 (ux-flows §5 surface)
val SurfaceLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFECE8DF)
val OutlineLight = Color(0xFF6B7571) // 테두리 버튼 4.3:1 이상 (WCAG 1.4.11 3:1)
val OutlineVariantLight = Color(0xFFCFC9BC) // 메뉴 칸 가는 테두리(흰 채움과 아이콘이 버튼임을 같이 알림)

// 상태 카드: 확인 필요(호박색) / 괜찮음(옅은 청록)
val AttentionContainer = Color(0xFFFBEFD9)
val OnAttentionContainer = Color(0xFF4A3A1E) // 9.6:1
val AttentionAccent = Color(0xFF6B4100)
val AttentionAccentBg = Color(0xFFF3D9A6)
val CalmContainer = Color(0xFFE4EEEC)
val OnCalmContainer = Color(0xFF18413D) // 9.5:1

// 어두운 화면: 같은 대비 기준 (본문 7:1 이상)
val PrimaryDark = Color(0xFF7FD1C4)
val OnPrimaryDark = Color(0xFF0B2B27)
val SafeDark = Color(0xFF86E0B8)
val RiskDark = Color(0xFFFCA5A5)
val CautionDark = Color(0xFFFCD34D)
val BackgroundDark = Color(0xFF121816)
val OnBackgroundDark = Color(0xFFE8ECEA)
val OnBackgroundMutedDark = Color(0xFFB4BEBA)
val SurfaceDark = Color(0xFF1C2421)
val SurfaceVariantDark = Color(0xFF2A3431)
val OutlineDark = Color(0xFF9AA6A2)
val OutlineVariantDark = Color(0xFF3E4A46)
val AttentionContainerDark = Color(0xFF3A2A10)
val OnAttentionContainerDark = Color(0xFFF5D7A1)
val AttentionAccentDark = Color(0xFFF5D7A1)
val AttentionAccentBgDark = Color(0xFF5A4219)
val CalmContainerDark = Color(0xFF16302C)
val OnCalmContainerDark = Color(0xFFC9E6E1)

// 보호자 배지 (ux-flows.md §5 배지 토큰): 글자색을 상태색보다 진하게 해 14sp 배지도 7:1을 넘긴다
val BadgeCautionInk = Color(0xFF78350F)
val BadgeCautionBg = Color(0xFFFEF3C7)
val BadgeRiskInk = Color(0xFF7F1D1D)
val BadgeRiskBg = Color(0xFFFEE2E2)
val BadgeSafeInk = Color(0xFF14532D)
val BadgeSafeBg = Color(0xFFDCFCE7)
val BadgeInfoInk = Color(0xFF18413D)
val BadgeInfoBg = Color(0xFFE4EEEC)
val BadgeNeutralInk = Color(0xFF0F172A)
val BadgeNeutralBg = Color(0xFFE2E8F0)
val BadgeCautionInkDark = Color(0xFFFDE68A)
val BadgeCautionBgDark = Color(0xFF451A03)
val BadgeRiskInkDark = Color(0xFFFECACA)
val BadgeRiskBgDark = Color(0xFF450A0A)
val BadgeSafeInkDark = Color(0xFFBBF7D0)
val BadgeSafeBgDark = Color(0xFF052E16)
val BadgeInfoInkDark = Color(0xFFC9E6E1)
val BadgeInfoBgDark = Color(0xFF16302C)
val BadgeNeutralInkDark = Color(0xFFF8FAFC)
val BadgeNeutralBgDark = Color(0xFF334155)
