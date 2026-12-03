package io.github.inq_o.phonedoctor.core.data

/**
 * 광고 회사(SDK) 화면. 사용 기록의 화면 이름이 이 패키지로 시작하면 광고 화면으로 본다.
 * 목록은 실제 앱 150개(T026 표본)의 매니페스트에서 광고 SDK 액티비티를 세어 확인한 것만 넣었다 (2026-12-03).
 * 이름을 바꾼 악성 앱은 피해 가므로 이것만으로 판정하지 않는다 ([SymptomPolicy.qualifies]의 한 갈래)
 */
object AdScreens {
    val PREFIXES = listOf(
        "com.google.android.gms.ads.", "com.google.android.libraries.ads.", "com.facebook.ads.", "com.applovin.", "com.vungle.",
        "com.mbridge.msdk.", "com.inmobi.ads.", "com.unity3d.ads.", "com.unity3d.services.ads.", "com.bytedance.sdk.openadsdk.",
        "com.fyber.inneractive.", "com.ironsource.", "com.yandex.mobile.ads.", "com.moloco.sdk.", "com.kakao.adfit.", "com.igaworks.",
        "sg.bigo.ads.", "net.pubnative.", "com.amazon.device.ads.", "io.bidmachine.", "com.chartboost.", "com.smaato.", "com.ogury.",
        "com.fsn.cauly.", "com.naver.gfpsdk.", "com.my.target.", "com.mobon.", "com.tnkfactory.", "com.tapjoy.", "com.startapp.",
    )

    fun isAdScreen(className: String): Boolean = PREFIXES.any { className.startsWith(it) }
}
