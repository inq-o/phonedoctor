"""MalwareBazaar에서 광고 앱 표본 후보를 찾고 받는다 (T074 recall 표본). 직접 실행하는 사람만 쓴다.

키: https://auth.abuse.ch/ 에서 무료로 받은 Auth-Key를 레포 밖 ~/.phonedoctor/abusech.key 에 한 줄로 둔다(chmod 600).
표본은 받은 그대로(비밀번호 걸린 zip) ml/data/adware/zip/ 에만 두고 풀지 않는다. 관찰할 때 observe_long_all.sh가 한 개씩 풀고 지운다.

python3 ml/collect/mb_fetch.py list [--since 2023-01-01]      # 후보 → ml/data/adware/candidates.csv
python3 ml/collect/mb_fetch.py get [--max 60]                 # candidates.csv의 pick=1 줄(없으면 위에서부터)을 받음
python3 ml/collect/mb_fetch.py extract <zip> <폴더>           # zip 하나를 풀고 APK 경로를 출력 (pyzipper 필요)
"""

import argparse
import csv
import json
import sys
import urllib.parse
import urllib.request
from pathlib import Path

API = "https://mb-api.abuse.ch/api/v1/"
KEY_FILE = Path.home() / ".phonedoctor" / "abusech.key"
ROOT = Path("ml/data/adware")
CANDIDATES = ROOT / "candidates.csv"
ZIP_DIR = ROOT / "zip"
# 광고 앱으로 분류되는 이름. 태그·시그니처 이름이 거래소마다 달라 넓게 잡고, 사람이 pick 열로 고른다
TAGS = ["HiddenAds", "hiddenads", "adware", "Adware", "android-adware", "AdDisplay", "Clicker", "ad-fraud"]
SIGNATURES = ["HiddenAds", "Adware"]
AD_WORDS = ("ad", "hiddenads", "clicker", "fraud")
FIELDS = ["pick", "sha256_hash", "first_seen", "signature", "tags", "file_name", "file_size", "found_by"]


def key() -> str:
    try:
        return KEY_FILE.read_text().strip()
    except FileNotFoundError:
        sys.exit(f"{KEY_FILE} 이 없음: auth.abuse.ch 에서 받은 Auth-Key를 한 줄로 넣고 chmod 600")


def post(fields: dict) -> bytes:
    req = urllib.request.Request(
        API, data=urllib.parse.urlencode(fields).encode(), headers={"Auth-Key": key(), "User-Agent": "phonedoctor-research"}
    )
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read()


def query(fields: dict) -> list[dict]:
    res = json.loads(post(fields))
    status = res.get("query_status")
    if status != "ok":
        print(f"  {fields}: {status}", file=sys.stderr)
        return []
    return res.get("data") or []


def is_ad(row: dict) -> bool:
    words = [str(row.get("signature") or "")] + [str(t) for t in row.get("tags") or []]
    return any(w in x.lower() for x in words for w in AD_WORDS)


def cmd_list(args) -> None:
    found: dict[str, dict] = {}

    def add(rows: list[dict], how: str) -> None:
        n = 0
        for r in rows:
            if r.get("file_type") != "apk" or (r.get("first_seen") or "") < args.since:
                continue
            row = found.setdefault(r["sha256_hash"], {
                "pick": "",
                "sha256_hash": r["sha256_hash"],
                "first_seen": r.get("first_seen", ""),
                "signature": r.get("signature") or "",
                "tags": ";".join(r.get("tags") or []),
                "file_name": r.get("file_name", ""),
                "file_size": r.get("file_size", ""),
                "found_by": "",
            })
            row["found_by"] = ";".join(filter(None, [row["found_by"], how]))
            n += 1
        print(f"  {how}: apk {n}", file=sys.stderr)

    for t in TAGS:
        add(query({"query": "get_taginfo", "tag": t, "limit": 1000}), f"tag:{t}")
    for s in SIGNATURES:
        add(query({"query": "get_siginfo", "signature": s, "limit": 1000}), f"sig:{s}")
    add([r for r in query({"query": "get_file_type", "file_type": "apk", "limit": 1000}) if is_ad(r)], "type:apk+ad")
    ROOT.mkdir(parents=True, exist_ok=True)
    rows = sorted(found.values(), key=lambda r: r["first_seen"], reverse=True)
    with CANDIDATES.open("w", newline="") as f:
        w = csv.DictWriter(f, fieldnames=FIELDS)
        w.writeheader()
        w.writerows(rows)
    print(f"후보 {len(rows)}개 → {CANDIDATES} (받을 줄의 pick 열에 1을 적으면 그것만 받음)", file=sys.stderr)


def cmd_get(args) -> None:
    rows = list(csv.DictReader(CANDIDATES.open()))
    picked = [r for r in rows if r["pick"].strip() == "1"] or rows
    ZIP_DIR.mkdir(parents=True, exist_ok=True)
    got = 0
    for r in picked[: args.max]:
        sha = r["sha256_hash"]
        out = ZIP_DIR / f"{sha}.zip"
        if out.exists():
            continue
        body = post({"query": "get_file", "sha256_hash": sha})
        if not body.startswith(b"PK"):
            print(f"  {sha}: 받지 못함 {body[:80]!r}", file=sys.stderr)
            continue
        out.write_bytes(body)
        got += 1
    print(f"새로 받음 {got}개, {ZIP_DIR} 에 모두 {len(list(ZIP_DIR.glob('*.zip')))}개", file=sys.stderr)


def cmd_extract(args) -> None:
    import pyzipper  # MalwareBazaar zip은 AES라 표준 zipfile로 못 푼다

    dest = Path(args.dest)
    dest.mkdir(parents=True, exist_ok=True)
    with pyzipper.AESZipFile(args.zip) as z:
        z.setpassword(b"infected")
        names = [n for n in z.namelist() if not n.endswith("/")]
        if len(names) != 1:
            sys.exit(f"{args.zip}: 파일이 {len(names)}개")
        target = dest / "sample.apk"
        target.write_bytes(z.read(names[0]))
    print(target)


def main() -> None:
    p = argparse.ArgumentParser()
    sub = p.add_subparsers(required=True)
    a = sub.add_parser("list")
    a.add_argument("--since", default="2023-01-01")
    a.set_defaults(fn=cmd_list)
    a = sub.add_parser("get")
    a.add_argument("--max", type=int, default=60)
    a.set_defaults(fn=cmd_get)
    a = sub.add_parser("extract")
    a.add_argument("zip")
    a.add_argument("dest")
    a.set_defaults(fn=cmd_extract)
    args = p.parse_args()
    args.fn(args)


if __name__ == "__main__":
    main()
