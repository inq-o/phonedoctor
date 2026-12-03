package io.github.inq_o.phonedoctor.core.network

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck

/** 가족 연결(서버 통신) 켜짐 여부와 시작 준비 */
object FamilyFeature {
    /** 이 빌드에서 가족 연결을 쓰는지. 출시 빌드는 개인정보처리방침을 고치기 전까지 꺼 둔다 (build.gradle.kts) */
    const val ENABLED: Boolean = BuildConfig.FAMILY_ENABLED

    /** 켜진 빌드이고 Firebase 설정(google-services.json)을 넣고 빌드했는지. CI 빌드처럼 설정이 없으면 로그인부터 안 되므로 숨긴다 */
    fun isAvailable(context: Context): Boolean = ENABLED && FirebaseApp.getApps(context).isNotEmpty()

    /**
     * 앱 프로세스가 뜰 때(Application.onCreate) 한 번 부른다. App Check 공급자를 설치해 이후 요청에 토큰이 붙게 한다.
     * 설치만 하고 토큰은 첫 요청 때 받는다(연결 전 서버 전송 없음). 꺼진 빌드이거나 Firebase 설정(google-services.json) 없이 빌드했으면 아무것도 안 한다
     */
    fun install(context: Context) {
        if (!isAvailable(context) && !StatsFeature.isAvailable(context)) return
        FirebaseAppCheck.getInstance().installAppCheckProviderFactory(appCheckProviderFactory())
    }
}

/** 판정 개선 돕기(감지 통계 익명 보고). 가족 연결과 따로 켠다: 출시 빌드도 켬, 사용자가 동의해야 보냄 */
object StatsFeature {
    const val ENABLED: Boolean = BuildConfig.STATS_ENABLED

    /** 켜진 빌드이고 Firebase 설정(App Check)을 넣고 빌드했는지. 설정 없는 빌드(CI)에서는 화면에 보이지 않는다 */
    fun isAvailable(context: Context): Boolean = ENABLED && FirebaseApp.getApps(context).isNotEmpty()
}
