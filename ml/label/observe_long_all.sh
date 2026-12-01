#!/bin/bash
# MalwareBazaar 표본(zip)을 하나씩 풀어 observe_long.sh로 관찰하고, 푼 APK는 바로 지운다. 끝난 표본(run.log에 done)은 건너뛴다.
# 에뮬레이터 여러 대로 나눠 돌릴 때: ANDROID_SERIAL=emulator-5556 SHARD=1/2 ml/label/observe_long_all.sh (각 에뮬레이터에 clean 스냅샷 필요)
# exit 0 = 모두 관찰, 1 = 실패한 표본이 있음(다시 실행하면 그것만), 2 = 환경 문제로 중단(스냅샷·우리 앱 없음 등)
#
# ml/label/observe_long_all.sh [zip 폴더, 기본 ml/data/adware/zip] [출력 폴더, 기본 ml/data/observe_long/adware]
set -uo pipefail
# 며칠씩 돈다. 전원을 연결하고 덮개를 열어 둔다(caffeinate는 덮개를 닫으면 잠자기를 못 막음)
if [ -z "${CAFFEINATED:-}" ]; then CAFFEINATED=1 exec caffeinate -is bash "$0" "$@"; fi
# 기기가 여러 대면 adb가 대상을 못 고른다(다른 에뮬레이터를 켜면 관찰이 깨짐). ANDROID_SERIAL로 관찰용 에뮬레이터를 고른다
if [ -z "${ANDROID_SERIAL:-}" ] && [ "$(adb devices | grep -c 'device$')" -ne 1 ]; then
  echo "연결된 기기가 1대가 아님: ANDROID_SERIAL=emulator-5554 처럼 관찰용 에뮬레이터를 지정" >&2; exit 3
fi
ZIPS=${1:-ml/data/adware/zip}
OBS=${2:-ml/data/observe_long/adware}
SHARD=${SHARD:-0/1}
TMP=ml/data/adware/tmp_${ANDROID_SERIAL:-default}
AAPT="$(ls -d ~/Library/Android/sdk/build-tools/*/ | sort -V | tail -1)aapt2"
mkdir -p "$OBS"
failed=
i=-1
for z in "$ZIPS"/*.zip; do
  i=$((i + 1))
  [ $((i % ${SHARD#*/})) -eq "${SHARD%/*}" ] || continue
  sha=$(basename "$z" .zip)
  grep -q '] done' "$OBS/$sha/run.log" 2>/dev/null && continue
  rm -rf "$TMP" "${OBS:?}/${sha:?}"
  if ! apk=$(python3 ml/collect/mb_fetch.py extract "$z" "$TMP"); then failed="$failed $sha"; continue; fi
  if [ "$(shasum -a 256 "$apk" | cut -d' ' -f1)" != "$sha" ]; then
    echo "$sha: 푼 파일의 해시가 다름" >&2; failed="$failed $sha"; rm -rf "$TMP"; continue
  fi
  if ! pkg=$("$AAPT" dump packagename "$apk" 2>/dev/null) || [ -z "$pkg" ]; then
    echo "$sha: 패키지 이름을 못 읽음(APK가 아니거나 깨짐)" >&2; failed="$failed $sha"; rm -rf "$TMP"; continue
  fi
  echo "[$(date +%FT%T)] $sha $pkg"
  ml/label/observe_long.sh "$pkg" "$apk" "$OBS/$sha" < /dev/null
  rc=$?
  rm -rf "$TMP"
  if [ "$rc" -eq 3 ]; then echo "$sha: 환경 문제로 중단" >&2; exit 2; fi
  if [ "$rc" -ne 0 ]; then echo "$sha: 관찰 실패(exit $rc)" >&2; failed="$failed $sha"; fi
done
if [ -n "$failed" ]; then echo "끝내지 못한 표본:$failed" >&2; exit 1; fi
