# 폰주치의

시니어 스마트폰에 설치된 악성·광고 앱을 기기 안에서 판별하고, 가족(보호자)의 승인을 거쳐 삭제·차단하는 Android 앱.

- 기획 문서: [specs](specs/README.md) · 원칙: [.specify/memory/constitution.md](.specify/memory/constitution.md) · 결정 기록: [docs/adr](docs/adr)
- 최우선 지표: 오탐률(FPR) 5% 이하

## 현재 상태

- **출시**: 원스토어 2026-11-27 검증 통과·판매 중 ([상품 0001013583](https://m.onestore.co.kr/v2/ko-kr/app/0001013583)). 등록 문서는 [docs/onestore-listing.md](docs/onestore-listing.md)
- **0.2.0 (versionCode 3) 등록 준비**: 새 알림 기준(10분 안 3번·광고 회사 화면 하루 2번·하루 10번), 화면 개편, [계속 사용], 판정 개선 돕기(익명 감지 통계, 기본 꺼짐)
- **시니어 기기**: 첫 설정 → 앱 밖 광고 증상 감지(사용 기록, 판정은 모두 기기 안) → 확인이 필요한 앱 → 시스템 삭제 창. Chrome 사이트 광고 알림 끄기
- **가족 연결**: 서버·보호자 화면·연결 코드까지 구현. 출시 빌드에서는 개인정보처리방침을 고치기 전까지 꺼 둔다(`core/network` `FAMILY_ENABLED`)
- **서버**: Ktor + Postgres, Cloud Run 운영 중. 자세한 내용은 [server/README.md](server/README.md)

## 구조

| 경로 | 내용 |
|---|---|
| `app/` | 앱 진입점·내비게이션 |
| `feature/` | onboarding(첫 설정) · senior-home(홈·검사 기록·설정) · senior-appdetail(앱 확인·삭제) · senior-family(가족 연결) · senior-sites(사이트 광고 알림) · guardian(보호자 화면), 각 `api`/`impl` |
| `core/` | usage(사용 기록 판정기) · packages(설치 앱·삭제) · data · database · datastore · network(서버·Firebase) · notifications · classifier(설치 앱 특징 추출) · model · designsystem · testing |
| `sync/work/` | 주기 검사·가족 동기화·감지 통계 전송 (WorkManager) |
| `server/` | 연결·요청 중계 API와 익명 감지 통계 (앱과 따로 빌드) |
| `testapps/` | 시험용 광고 재현 앱·사용 기록 수집기와 기기 시험 스크립트 (`poc/`) |
| `build-logic/` | Gradle 컨벤션 플러그인 ([Now in Android](https://github.com/android/nowinandroid) 구조) |
| `ml/` | 학습 데이터 전처리·특징 스키마 (데이터 파일은 저장소에 포함하지 않음) |

## 빌드

```sh
./gradlew test :app:assembleDebug
```

JDK 17 이상, Android SDK 36. 출시 서명은 [docs/onestore-listing.md](docs/onestore-listing.md) 6절, 가족 연결을 시험하려면 `app/google-services.json`과 App Check 디버그 토큰이 필요하다.

## 기기에서 시험

```sh
./gradlew :app:assembleDebug :testapps:bgad:assembleDebug
ANDROID_SERIAL=<기기> testapps/poc/product_smoke.sh
```

재현 앱이 광고 화면을 5번 띄우고, 앱이 그 앱을 짚어 확인 요청을 여는지 본다. 재현 앱을 깔기 때문에 시험용 기기에서만 돌린다. 감지 경로가 도는지 보는 스모크이고 탐지율·오탐률 측정은 아니다.

## 라이선스

[Apache License 2.0](LICENSE)
