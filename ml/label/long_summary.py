"""observe_long.sh 결과를 앱마다 한 줄로 모은다 (T074 recall 초안).

정답(광고였는지)은 사람이 shots/를 보고 정한다. 여기서 내는 auto_type은 그 판단을 돕는 자동 추정일 뿐이다.
  activity  배경에서 대상 앱 화면이 앞으로 왔다(사용 기록 ACTIVITY_RESUMED). 우리 감지가 잡아야 하는 종류
  overlay   화면 전환 없이 대상 앱 창만 보였다(다른 앱 위 창). 우리 감지로는 못 잡는 종류(커버리지로 따로 셈)
  notification  화면 전환·창 없이 헤드업 알림만 떴다(사용 기록 NOTIFICATION_INTERRUPTION). 앱 밖 광고 화면이 아님
  none      배경에서 아무것도 안 보였다

python3 ml/label/long_summary.py ml/data/observe_long/<묶음> [결과 CSV]
"""

import csv
import sys
from datetime import datetime
from pathlib import Path

ALERT_PER_DAY = 3  # DAILY_THRESHOLD와 같은 값


def read_meta(d: Path) -> dict:
    meta = {}
    for line in (d / "meta.txt").read_text().splitlines():
        for part in line.split(" "):
            if "=" in part:
                k, v = part.split("=", 1)
                meta[k] = v
    return meta


def lines(p: Path) -> list[str]:
    return p.read_text().splitlines() if p.exists() else []


def to_host(d: Path):
    """기기 시각(초) → 맥 시각(초). clock.log의 (맥, 기기) 짝 중 그 시각 직전 것의 차이를 쓴다"""
    pairs = sorted((int(g), int(h)) for h, g, _ in (line.split(" ", 2) for line in lines(d / "clock.log")))
    if not pairs:
        return lambda t: t

    def conv(t: int) -> int:
        off = pairs[0][1] - pairs[0][0]
        for g, h in pairs:
            if g <= t:
                off = h - g
        return t + off

    return conv


def usage_events(d: Path, since: int, kind: str) -> list[int]:
    host = to_host(d)
    out = []
    for line in lines(d / "usage_events.txt"):
        if f"type={kind}" not in line:
            continue
        t = line.split('time="', 1)[1].split('"', 1)[0]
        ts = host(int(datetime.strptime(t, "%Y-%m-%d %H:%M:%S").timestamp()))
        if ts >= since:
            out.append(ts)
    return out


def episodes(d: Path, since: int) -> list[tuple[int, str]]:
    """대상 앱이 새로 보이기 시작한 순간들: (시각, activity|overlay)"""
    out, shown = [], False
    for line in lines(d / "timeline.log"):
        ts_s, focus, visible = line.split(" ")
        ts = int(ts_s)
        now = focus == "focus=target" or visible != "visible=-"
        if now and not shown and ts >= since:
            out.append((ts, "activity" if focus == "focus=target" else "overlay"))
        shown = now
    return out


def trigger_before(d: Path, ts: int, window: int = 90) -> str:
    best = ""
    for line in lines(d / "triggers.log"):
        t, name = line.split(" ", 1)
        if int(t) <= ts and ts - int(t) <= window:
            best = name
    return best


def summarize(d: Path) -> dict:
    meta = read_meta(d)
    bg = int(meta["bg_start"])
    resumed = usage_events(d, bg, "ACTIVITY_RESUMED")
    notified = usage_events(d, bg, "NOTIFICATION_INTERRUPTION")
    gaps = [int(line.split(" ")[2]) for line in lines(d / "gaps.log")]
    eps = episodes(d, bg)
    host = to_host(d)
    detected = [host(int(line.split(" ", 1)[0]) // 1000) for line in lines(d / "detected.txt") if line]
    detected_bg = [t for t in detected if t >= bg]
    per_day: dict[str, int] = {}
    for t in detected_bg:
        day = datetime.fromtimestamp(t).strftime("%Y-%m-%d")
        per_day[day] = per_day.get(day, 0) + 1
    first = min([t for t, _ in eps] + resumed, default=None)
    overlay_eps = sum(1 for _, k in eps if k == "overlay")
    auto = "activity" if resumed else ("overlay" if overlay_eps else ("notification" if notified else "none"))
    return {
        "dir": d.name,
        "package": meta.get("package", ""),
        "target_sdk": meta.get("target_sdk", ""),
        "bg_minutes": meta.get("bg_minutes", ""),
        "bg_resumed": len(resumed),
        "activity_episodes": sum(1 for _, k in eps if k == "activity"),
        "overlay_episodes": overlay_eps,
        "notifications": len(notified),
        "fsi_notification": int("fullScreenIntent=PendingIntent" in (d / "notifications.txt").read_text())
        if (d / "notifications.txt").exists()
        else 0,
        "first_min": "" if first is None else (first - bg) // 60,
        "first_trigger": "" if first is None else trigger_before(d, first),
        "detected_bg": len(detected_bg),
        "alerted": int(any(n >= ALERT_PER_DAY for n in per_day.values())),
        "auto_type": auto,
        # 맥 잠자기 등으로 관찰이 끊긴 초. 0이 아니면 계기·화면을 놓쳤으니 다시 관찰한다
        "gap_seconds": sum(gaps),
    }


def main() -> None:
    root = Path(sys.argv[1])
    rows = [
        summarize(d)
        for d in sorted(p for p in root.iterdir() if p.is_dir())
        if any(line.endswith("] done") for line in lines(d / "run.log"))
    ]
    if not rows:
        sys.exit(f"{root}: 끝난 관찰이 없음")
    out = open(sys.argv[2], "w", newline="") if len(sys.argv) > 2 else sys.stdout
    w = csv.DictWriter(out, fieldnames=list(rows[0]))
    w.writeheader()
    w.writerows(rows)
    bad = [r["dir"] for r in rows if r["gap_seconds"]]
    if bad:
        print(f"\n관찰이 끊긴 표본(다시 관찰): {' '.join(bad)}", file=sys.stderr)
    rows = [r for r in rows if not r["gap_seconds"]]
    act = [r for r in rows if r["auto_type"] == "activity"]
    caught = sum(1 for r in act if r["detected_bg"] > 0)
    alerted = sum(1 for r in act if r["alerted"])
    print(
        f"\n관찰 {len(rows)}개 · 화면 전환형(자동 추정) {len(act)} · 오버레이형 "
        f"{sum(1 for r in rows if r['auto_type'] == 'overlay')} · 알림형 "
        f"{sum(1 for r in rows if r['auto_type'] == 'notification')} · 안 보임 {sum(1 for r in rows if r['auto_type'] == 'none')}",
        file=sys.stderr,
    )
    if act:
        print(f"화면 전환형 중 감지 기록 {caught}/{len(act)}, 알림 기준 도달 {alerted}/{len(act)} (사람 확인 전 추정)", file=sys.stderr)


def _check() -> None:
    """실측 자료 없이 가짜 관찰 폴더로 시각 변환·종류 추정·끊김 표시를 확인한다 (CI Script self-checks)"""
    import tempfile

    with tempfile.TemporaryDirectory() as tmp:
        d = Path(tmp) / "x"
        d.mkdir()
        bg = 1_800_000_000
        guest = bg - 3600  # 기기 시계가 1시간 늦은 상태
        (d / "meta.txt").write_text(f"package=a.b\nuse_seconds=0 bg_minutes=60 cycle=20 seed=1\nbg_start={bg}\n")
        (d / "clock.log").write_text(f"{bg} {guest} bg_start\n")
        t = datetime.fromtimestamp(guest + 300).strftime("%Y-%m-%d %H:%M:%S")
        (d / "usage_events.txt").write_text(f'    time="{t}" type=ACTIVITY_RESUMED package=a.b class=a.b.Ad\n')
        (d / "timeline.log").write_text(f"{bg} focus=other visible=-\n{bg + 302} focus=target visible=-\n{bg + 307} focus=other visible=-\n")
        (d / "triggers.log").write_text(f"{bg + 290} charge_on\n")
        (d / "detected.txt").write_text(f"{(guest + 300) * 1000} a.b.Ad usage-fx0-r7\n")
        r = summarize(d)
        assert r["auto_type"] == "activity" and r["bg_resumed"] == 1, r
        assert r["first_min"] == 5 and r["first_trigger"] == "charge_on", r
        assert r["detected_bg"] == 1 and r["alerted"] == 0 and r["gap_seconds"] == 0, r
        (d / "gaps.log").write_text(f"{bg + 900} gap 600\n")
        assert summarize(d)["gap_seconds"] == 600
    print("long_summary ok")


if __name__ == "__main__":
    main()
