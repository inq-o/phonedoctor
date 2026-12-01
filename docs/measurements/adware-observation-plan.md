# 실제 광고 앱 장시간 관찰 (T074 recall)

작성 2026-12-01. 목표는 앱 밖 광고를 띄우는 실제 광고 앱에서 증상 감지 recall(SC-002 ≥ 90%)을 재는 것이다.

## 1. 배경

- T026 일반 앱 147개 관찰(사용 3분 + 홈 10분)에서 앱 밖 광고 0건
- 추정 원인
  - 표본: 스토어에 남아 있는 앱만 봄
  - 시간: 광고 앱은 설치 뒤 몇 시간~며칠 지나 광고를 띄움
  - 계기: 잠금 해제·충전·네트워크 변경·재부팅에 반응하는 앱이 많은데 거의 주지 않음
  - Android 10+ 백그라운드 화면 시작 제한: 오버레이 권한·전체 화면 알림으로 우회하는 경우가 많음

## 2. 범위

- 표본: MalwareBazaar(무료 Auth-Key)만. AndroZoo 신청은 하지 않음
- 기기: 관찰 전용 에뮬레이터 `Observe_API_35`(Android 15, Google 계정 없음)만. 실기기는 쓰지 않음
- 시간: 앱당 배경 6시간(시범). 시범 결과를 보고 줄임

## 3. 도구

| 파일 | 하는 일 |
|---|---|
| `ml/collect/mb_fetch.py` | MalwareBazaar 후보 찾기(`list`), 받기(`get`), 하나 풀기(`extract`) |
| `ml/label/observe_long.sh` | 표본 하나를 깨끗한 스냅샷에서 설치 → 사용 3분 → 배경 관찰 → 우리 앱 감지 결과 회수 → 스냅샷 복원 |
| `ml/label/observe_long_all.sh` | zip 폴더 전체를 차례로 관찰. 푼 APK는 관찰마다 지움 |
| `ml/label/long_summary.py` | 결과를 앱마다 한 줄로 모으고 자동 추정 종류·감지 여부를 냄 |

배경 관찰 중 계기(20분 한 바퀴)

| 분 | 계기 |
|---|---|
| 0 | 화면 끄고 켠 뒤 잠금 해제(잠금화면 사진) |
| 5 / 8 | 충전기 연결 / 분리 흉내 |
| 10 | 와이파이 끄고 10초 뒤 켜기 |
| 15 | 설정 앱 열었다가 홈 |
| 전체의 절반 | 재부팅 1번 |

기록

- `timeline.log`: 2초마다 맨 앞 창이 대상 앱인지, 대상 앱이 소유한 보이는 창 종류. 바뀔 때만 적고 그 순간 사진(`shots/ev_*.png`)
- `triggers.log`, `clock.log`(맥·기기 시각 짝), `gaps.log`(90초 넘게 끊긴 구간)
- `usage_events.txt`: 대상 앱의 `ACTIVITY_RESUMED`·`NOTIFICATION_INTERRUPTION` 등 사용 기록
- `detected.txt`: 우리 앱(debug 빌드)이 그 앱을 광고로 센 기록(`symptom_event`)

## 4. 도구 검증 (bgad, 2026-12-01)

bgad로 광고를 4분 간격 4번(각 5초) 띄움

| 광고 방식 | 관찰 도구 | 우리 감지 | 비고 |
|---|---|---|---|
| 화면 전환(`saw`) | 4번 모두 기록 | 4번 모두, 알림 기준 도달 | 오전 실행(맥이 잠들기 전 구간). 오후 재실행은 맥 잠자기로 끊겨 무효 처리됨 |
| 전체 화면 알림(`fsi`) | 화면이 켜져 있으면 헤드업 알림으로만 뜸. 사용 기록 `NOTIFICATION_INTERRUPTION` 4번 | 없음(화면 전환이 없으므로 맞음) | 알림형으로 따로 셈 |
| 오버레이(`overlay`) | `APPLICATION_OVERLAY` 창 3번 기록(5초 간격 확인이라 1번 놓침 → 2초로 줄임) | 없음(커버리지 한계, spec G2) | 커버리지로 따로 셈 |

검증 중 고친 것

- 스냅샷을 되돌리면 기기 시계가 스냅샷 시각으로 돌아감 → 되돌린 직후·재부팅 직후 맥 시각으로 맞춤(`time_detector suggest_telephony_time`)
- 맥 덮개를 닫아 잠자기에 들어가면 관찰이 멈춤 → `caffeinate`로 감싸고, 끊긴 구간이 있으면 무효 표시
- 기기가 여러 대면 adb가 대상을 못 고름 → `ANDROID_SERIAL` 없이 여러 대면 시작하지 않음
- `dumpsys window` 전체 출력에는 `mViewVisibility`가 없음 → `Surface: shown=true`로 보이는지 판단

## 5. 실행 순서

1. 준비(한 번)
   - https://auth.abuse.ch/ 에서 Auth-Key 발급 → `~/.phonedoctor/abusech.key`에 한 줄로 저장, `chmod 600`
   - `python3 -m pip install --user pyzipper`(MalwareBazaar zip은 AES 암호)
   - 관찰용 에뮬레이터에 `clean` 스냅샷: 우리 앱 debug 빌드 설치, 사용 기록 접근 허용, 한 번 실행(주기 검사 등록) 뒤 홈에서 `adb emu avd snapshot save clean`
2. 후보 찾기: `python3 ml/collect/mb_fetch.py list` → `ml/data/adware/candidates.csv`
   - 받을 줄의 `pick` 열에 1(태그·시그니처를 보고 광고 계열만)
3. 받기: `python3 ml/collect/mb_fetch.py get --max 10`(시범 10개)
4. 관찰: 맥은 전원 연결 + 덮개 열기
   ```zsh
   ANDROID_SERIAL=emulator-5554 ml/label/observe_long_all.sh
   ```
   - 실행 중에는 레포의 관찰 스크립트를 고치지 않음(bash가 실행 중인 파일을 이어서 읽음)
   - 다른 에뮬레이터를 같이 켜도 되지만 `ANDROID_SERIAL`을 꼭 줌
5. 집계: `python3 ml/label/long_summary.py ml/data/observe_long/adware ml/data/observe_long/adware.csv`
   - 정답은 사람이 `shots/`를 보고 정함. `auto_type`은 추정
   - `gap_seconds`가 0이 아닌 표본은 다시 관찰

## 6. 안전

- 실제 악성 표본이라 광고 외 동작도 할 수 있음
  - 관찰은 계정 없는 에뮬레이터에서만, 표본마다 스냅샷으로 되돌림
  - 표본은 비밀번호 걸린 zip 그대로 `ml/data/adware/zip/`(git 제외)에 두고, 관찰할 때만 한 개씩 풀고 지움
  - 레포에는 SHA-256과 결과만 남김
- 표본 받기와 관찰 실행(설치 포함)은 사람이 직접 함

## 7. 결과 기록

시범 10개가 끝나면 이 문서 아래에 앱별 결과(종류·첫 광고까지 시간·계기·감지 여부)와 recall 초안을 붙인다.
