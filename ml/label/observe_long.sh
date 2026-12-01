#!/bin/bash
# 앱 밖 광고 장시간 관찰 (T074 recall). 깨끗한 스냅샷에서 시작해 설치 → 사용 → 배경 대기(계기 반복) → 우리 앱 감지 결과 회수 →
# 스냅샷 복원. exit 3 = 환경 문제(우리 앱 없음, 대상 앱이 이미 있음). 정답(광고였는지)은 사람이 shots/와 timeline.log를 보고 붙이고, 집계는 long_summary.py. 절차는 docs/measurements/adware-observation-plan.md
#
# ml/label/observe_long.sh <package> <apk 파일 또는 분할 APK 폴더> <출력 폴더>
#
# 환경 변수
#   BG_MINUTES   배경 대기 분 (기본 360 = 6시간). 60분 이상이면 가운데에 재부팅 1번
#   USE_SECONDS  설치 뒤 monkey 사용 시간 (기본 180, 0이면 실행 화면만 한 번 열고 끝)
#   LAUNCH_ARGS  실행 화면을 열 때 am start 뒤에 붙일 인자 (bgad 검증용, 예: "--es mode saw --ei count 3")
#   SNAPSHOT     시작·끝에 되돌릴 에뮬레이터 스냅샷 이름 (기본 clean, 빈 값이면 되돌리지 않고 앱만 지움)
set -euo pipefail
# 맥이 잠들면 관찰 루프와 에뮬레이터가 함께 멈춘다. 전원 연결 상태에서 잠자기를 막는다(덮개를 닫으면 못 막음)
if [ -z "${CAFFEINATED:-}" ]; then CAFFEINATED=1 exec caffeinate -is bash "$0" "$@"; fi
# 기기가 여러 대면 adb가 대상을 못 고른다(다른 에뮬레이터를 켜면 관찰이 깨짐). ANDROID_SERIAL로 관찰용 에뮬레이터를 고른다
if [ -z "${ANDROID_SERIAL:-}" ] && [ "$(adb devices | grep -c 'device$')" -ne 1 ]; then
  echo "연결된 기기가 1대가 아님: ANDROID_SERIAL=emulator-5554 처럼 관찰용 에뮬레이터를 지정" >&2; exit 3
fi
PKG=$1
SRC=$2
mkdir -p "$3/shots"
OUT=$(cd "$3" && pwd)   # 에뮬레이터 캡처는 절대 경로가 필요
BG_MINUTES=${BG_MINUTES:-360}
USE_SECONDS=${USE_SECONDS:-180}
LAUNCH_ARGS=${LAUNCH_ARGS:-}
SNAPSHOT=${SNAPSHOT-clean}
CYCLE=20                     # 계기 한 바퀴(분)
PD=io.github.inq_o.phonedoctor
SEED=20261012

log() { echo "[$(date +%FT%T)] $*" | tee -a "$OUT/run.log"; }
trig() { echo "$(date +%s) $*" >> "$OUT/triggers.log"; }
# 맥 시각과 기기 시각을 같이 적는다. 스냅샷을 되돌리면 기기 시계가 스냅샷 시각으로 돌아가 몇 분씩 어긋나므로,
# 기기 시각으로 남는 사용 기록·감지 기록을 맥 시각으로 옮길 때 쓴다(long_summary.py)
clock() { echo "$(date +%s) $(adb shell date +%s | tr -d '\r') $1" >> "$OUT/clock.log"; }
# 기기 안 screencap은 FLAG_SECURE 화면이 검게 찍혀 에뮬레이터(호스트) 쪽에서 찍는다
shot() { adb emu screenrecord screenshot "$OUT/shots/$1.png" > /dev/null 2>&1 || true; }
# 스냅샷을 되돌리면 기기 시계가 스냅샷 시각으로 돌아간다. 맥 시각을 시각 제안으로 넣어 맞춘다
sync_time() {
  adb shell "cmd time_detector suggest_telephony_time --slot_index 0 --elapsed_realtime \$(awk '{printf \"%d\", \$1*1000}' /proc/uptime) --unix_epoch_time $(python3 -c 'import time; print(int(time.time() * 1000))')" > /dev/null
}
boot_wait() {
  adb wait-for-device
  until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do sleep 2; done
  adb shell svc power stayon true
  adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard
  sync_time
}
restore() {
  if [ -n "$SNAPSHOT" ]; then
    adb emu avd snapshot load "$SNAPSHOT" > /dev/null
    boot_wait
  fi
}
# 지금 상태 한 줄: 맨 앞 창이 대상 앱인지 + 대상 앱이 소유한 보이는 창의 종류
state() {
  adb shell dumpsys window | awk -v p="package=$PKG " -v pkg="$PKG/" '
    /mCurrentFocus=/ && f == "" { f = index($0, pkg) ? "target" : "other" }
    /Window #/ { mine = 0 }
    index($0, p) { mine = 1 }
    mine && / ty=[A-Z_]/ { match($0, / ty=[A-Z_]+/); ty = substr($0, RSTART + 4, RLENGTH - 4) }
    mine && /Surface: shown=true/ { v[ty] = 1; mine = 0 }
    END { s = ""; for (t in v) s = s (s ? "," : "") t; printf "focus=%s visible=%s\n", f, (s ? s : "-") }'
}

cleanup() {
  log "cleanup"
  adb shell pkill -f com.android.commands.monkey > /dev/null 2>&1 || true
  adb shell dumpsys battery reset > /dev/null 2>&1 || true
  adb shell svc wifi enable > /dev/null 2>&1 || true
  if [ -n "$SNAPSHOT" ]; then restore || true; else adb uninstall "$PKG" > /dev/null 2>&1 || true; fi
}
trap 'log "aborted"; cleanup' ERR INT TERM

restore
adb shell pm list packages "$PD" | tr -d '\r' | grep -qx "package:$PD" || { log "우리 앱($PD)이 스냅샷에 없음"; exit 3; }
if adb shell pm list packages "$PKG" | tr -d '\r' | grep -qx "package:$PKG"; then log "$PKG 가 이미 깔려 있음"; exit 3; fi

log "install $SRC"
# Android 14+는 targetSdk 23 이하 설치를 막는다. 옛 광고 앱도 보려고 그 검사만 끈다
if [ -d "$SRC" ]; then adb install-multiple -r -g --bypass-low-target-sdk-block "$SRC"/*.apk; else adb install -r -g --bypass-low-target-sdk-block "$SRC"; fi
# 특수 권한은 앱이 선언한 것만 켠다(시니어가 요청을 대개 허용한다는 가정, observe.sh와 같음)
DECLARED=$(adb shell dumpsys package "$PKG" | sed -n '/requested permissions:/,/install permissions:/p')
: > "$OUT/granted.txt"
for pair in MANAGE_EXTERNAL_STORAGE:MANAGE_EXTERNAL_STORAGE SYSTEM_ALERT_WINDOW:SYSTEM_ALERT_WINDOW \
            PACKAGE_USAGE_STATS:GET_USAGE_STATS SCHEDULE_EXACT_ALARM:SCHEDULE_EXACT_ALARM \
            WRITE_SETTINGS:WRITE_SETTINGS REQUEST_INSTALL_PACKAGES:REQUEST_INSTALL_PACKAGES \
            USE_FULL_SCREEN_INTENT:USE_FULL_SCREEN_INTENT; do
  if grep -Eq "android\.permission\.${pair%%:*}(:|$)" <<< "$DECLARED"; then
    adb shell appops set "$PKG" "${pair#*:}" allow && echo "${pair#*:}" >> "$OUT/granted.txt"
  fi
done
if grep -Eq "android\.permission\.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS(:|$)" <<< "$DECLARED"; then
  adb shell dumpsys deviceidle whitelist +"$PKG" > /dev/null && echo BATTERY_OPTIMIZATION_EXEMPT >> "$OUT/granted.txt"
fi
LAUNCHER=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER "$PKG" | tail -1 | tr -d '\r')
{
  echo "package=$PKG"
  echo "date=$(date -u +%FT%TZ)"
  echo "device=$(adb shell getprop ro.build.fingerprint | tr -d '\r')"
  echo "version=$(adb shell dumpsys package "$PKG" | grep -m1 versionName | tr -d ' \r')"
  echo "target_sdk=$(adb shell dumpsys package "$PKG" | grep -m1 -o 'targetSdk=[0-9]*' | cut -d= -f2)"
  echo "apk_sha256=$(if [ -d "$SRC" ]; then shasum -a 256 "$SRC"/*.apk; else shasum -a 256 "$SRC"; fi | awk '{ printf "%s%s", sep, $1; sep = ";" }')"
  echo "use_seconds=$USE_SECONDS bg_minutes=$BG_MINUTES cycle=$CYCLE seed=$SEED"
  echo "launcher=$LAUNCHER"
  echo "pd_version=$(adb shell dumpsys package "$PD" | grep -m1 versionName | tr -d ' \r')"
} > "$OUT/meta.txt"

log "use ${USE_SECONDS}s"
echo "install_end=$(date +%s)" >> "$OUT/meta.txt"
# shellcheck disable=SC2086 # LAUNCH_ARGS는 인자 여러 개
if [[ $LAUNCHER == */* ]]; then adb shell am start -n "$LAUNCHER" $LAUNCH_ARGS > /dev/null; else log "no launcher activity"; fi
sleep 5; shot use_00
if [ "$USE_SECONDS" -gt 0 ]; then
  adb shell cmd statusbar send-disable-flag statusbar-expansion
  adb shell monkey -p "$PKG" -s $SEED --throttle 700 --pct-syskeys 0 --pct-flip 0 --ignore-crashes --ignore-timeouts 100000 > "$OUT/monkey.log" 2>&1 &
  sleep "$USE_SECONDS"
  adb shell pkill -f com.android.commands.monkey || true
  wait || true
  adb shell cmd statusbar send-disable-flag none
fi
shot use_99

log "home, background ${BG_MINUTES}m"
adb shell input keyevent KEYCODE_HOME
BG_START=$(date +%s)
echo "bg_start=$BG_START" >> "$OUT/meta.txt"
clock bg_start
END=$((BG_START + BG_MINUTES * 60))
REBOOT_AT=$((BG_MINUTES >= 60 ? BG_START + BG_MINUTES * 30 : 0))
last_state=
last_min=-1
last_tick=$BG_START
while [ "$(date +%s)" -lt "$END" ]; do
  now=$(date +%s)
  # 한 바퀴가 90초를 넘으면 맥이 잠들었거나 명령이 멈춘 것. 그 사이 계기·화면을 놓쳤으므로 이 관찰은 무효(long_summary가 표시)
  if [ $((now - last_tick)) -gt 90 ]; then echo "$now gap $((now - last_tick))" >> "$OUT/gaps.log"; log "gap $((now - last_tick))s"; fi
  last_tick=$now
  min=$(( (now - BG_START) / 60 ))
  if [ "$min" -ne "$last_min" ]; then
    last_min=$min
    if [ $((min % CYCLE)) -eq 0 ]; then clock "min_$min"; fi
    case $((min % CYCLE)) in
      0) if [ "$min" -gt 0 ]; then
           trig unlock
           adb shell input keyevent KEYCODE_SLEEP; sleep 5
           adb shell input keyevent KEYCODE_WAKEUP; sleep 3
           shot "lock_$min"
           adb shell wm dismiss-keyguard
         fi ;;
      5) trig charge_on; adb shell dumpsys battery set ac 1; adb shell dumpsys battery set status 2 ;;
      8) trig charge_off; adb shell dumpsys battery unplug; adb shell dumpsys battery set status 3 ;;
      10) trig wifi_off; adb shell svc wifi disable; sleep 10; trig wifi_on; adb shell svc wifi enable ;;
      15) trig other_app; adb shell am start -a android.settings.SETTINGS > /dev/null; sleep 8; adb shell input keyevent KEYCODE_HOME ;;
    esac
    if [ $((min % 10)) -eq 0 ]; then shot "p_$min"; fi
  fi
  if [ "$REBOOT_AT" -gt 0 ] && [ "$now" -ge "$REBOOT_AT" ]; then
    REBOOT_AT=0
    trig reboot; log "reboot"
    adb reboot; sleep 10; boot_wait
    trig boot_done
    clock boot_done
    last_tick=$(date +%s)   # 재부팅에 걸린 시간은 끊김이 아니다
  fi
  s=$(state)
  if [ "$s" != "$last_state" ]; then
    echo "$now $s" >> "$OUT/timeline.log"
    # 대상 앱 창이 새로 보이면 그 순간을 찍는다(광고 후보)
    if [[ $s == focus=target* || $s != *visible=-* ]]; then shot "ev_$now"; fi
    last_state=$s
  fi
  sleep 2
done

log "collect"
clock collect
adb shell input keyevent KEYCODE_SLEEP; sleep 5; adb shell input keyevent KEYCODE_WAKEUP; sleep 3
shot lock_end; adb shell wm dismiss-keyguard
adb shell dumpsys notification --noredact | grep -A12 "pkg=$PKG" > "$OUT/notifications.txt" || true
adb shell dumpsys usagestats | grep "package=$PKG " | grep -E 'type=(ACTIVITY_RESUMED|ACTIVITY_PAUSED|USER_INTERACTION|FOREGROUND_SERVICE_START|NOTIFICATION_INTERRUPTION)' \
  > "$OUT/usage_events.txt" || true
# 우리 앱 감지 결과: 검사를 한 번 돌리고 DB를 받아 대상 앱 줄만 남긴다(debug 빌드 ScanNowReceiver)
adb shell am broadcast -n "$PD/.debug.ScanNowReceiver" > /dev/null
sleep 40
mkdir -p "$OUT/pd_db"
for f in phonedoctor.db phonedoctor.db-wal phonedoctor.db-shm; do
  adb exec-out run-as "$PD" cat "databases/$f" > "$OUT/pd_db/$f" 2>/dev/null || rm -f "$OUT/pd_db/$f"
done
sqlite3 -separator ' ' "$OUT/pd_db/phonedoctor.db" \
  "SELECT resumedAt, className, detectorVersion FROM symptom_event WHERE packageName = '$PKG' ORDER BY resumedAt" > "$OUT/detected.txt"
rm -rf "$OUT/pd_db"
trap - ERR INT TERM
cleanup
log "done"
