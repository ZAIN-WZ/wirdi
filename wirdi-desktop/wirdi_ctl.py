#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
وردي — أداة تحكّم محلية
تتواصل مع خدمة سطح المكتب عبر Unix socket، أو تقرأ الحالة من القرص
إذا لم تكن الخدمة مشغّلة (فتُحفظ التعليمات في قائمة الانتظار).

الاستخدام:
  wirdi_ctl.py status
  wirdi_ctl.py toggle <wirdId> <0|1>
  wirdi_ctl.py set-done <wirdId>
  wirdi_ctl.py set-undone <wirdId>
  wirdi_ctl.py refresh
  wirdi_ctl.py refresh-pairing
  wirdi_ctl.py unpair
"""

import sys
import os
import json
import socket
import uuid
import datetime as dt
from pathlib import Path

APP_ID = "wirdi-desktop"
SYNC_PORT = 47821
PAIR_PORT = 47822

RUNTIME_DIR = Path(os.environ.get("XDG_RUNTIME_DIR") or "/tmp") / APP_ID
CTL_SOCK = RUNTIME_DIR / "control.sock"
DATA_DIR = Path(os.environ.get("XDG_DATA_HOME") or (Path.home() / ".local" / "share")) / APP_ID
STATE_PATH = DATA_DIR / "state.json"
OUTBOX_PATH = DATA_DIR / "outbox.json"
CONFIG_DIR = (Path(os.environ.get("XDG_CONFIG_HOME") or (Path.home() / ".config")) / APP_ID)
CONFIG_PATH = CONFIG_DIR / "config.json"

GENERAL_QUOTES = [
    ("«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ»", "سورة الرعد: 28"),
    ("«يَا أَيُّهَا الَّذِينَ آمَنُوا اذْكُرُوا اللَّهَ ذِكْرًا كَثِيرًا»", "سورة الأحزاب: 41"),
    ("«وَاذْكُر رَّبَّكَ إِذَا نَسِيتَ»", "سورة الكهف: 24"),
    ("«وَلَذِكْرُ اللَّهِ أَكْبَرُ»", "سورة العنكبوت: 45"),
    ("«مثل الذي يذكر ربه والذي لا يذكر ربه كمثل الحي والميت»", "صحيح البخاري 6407"),
    ("«اقْرَؤُوا الْقُرْآنَ فَإِنَّهُ يَأْتِي يَوْمَ الْقِيَامَةِ شَفِيعًا لِأَصْحَابِهِ»", "صحيح مسلم 804"),
    ("«من ذكرني في نفسه ذكرته في نفسي، ومن ذكرني في ملأ ذكرته في ملأ خير منهم»",
     "صحيح البخاري 7405، وصحيح مسلم 2675"),
    ("«خيركم من تعلم القرآن وعلمه»", "صحيح البخاري 5027"),
]


def load_json(path, default):
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except Exception:
        return default


def save_json(path, obj):
    try:
        path = Path(path)
        path.parent.mkdir(parents=True, exist_ok=True)
        tmp = path.with_suffix(path.suffix + ".tmp")
        tmp.write_text(json.dumps(obj, ensure_ascii=False, indent=2), encoding="utf-8")
        tmp.replace(path)
    except Exception:
        pass


def lan_ip():
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.settimeout(0.4)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        try:
            return socket.gethostbyname(socket.gethostname())
        except Exception:
            return "127.0.0.1"


def send(req, timeout=5.0):
    s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
    s.settimeout(timeout)
    s.connect(str(CTL_SOCK))
    s.sendall((json.dumps(req, ensure_ascii=False) + "\n").encode("utf-8"))
    buf = b""
    while b"\n" not in buf:
        chunk = s.recv(65536)
        if not chunk:
            break
        buf += chunk
    s.close()
    if not buf.strip():
        raise RuntimeError("empty reply")
    return json.loads(buf.split(b"\n", 1)[0].decode("utf-8"))


def offline_status():
    snap = load_json(STATE_PATH, {}) or {}
    cfg = load_json(CONFIG_PATH, {}) or {}
    outbox = load_json(OUTBOX_PATH, []) or []
    real_today = dt.date.today().isoformat()
    fresh = snap.get("today") == real_today
    today = real_today
    ids = set((snap.get("completions") or {}).get(today, [])) if fresh else set()
    pending = {}
    if isinstance(outbox, list):
        for c in outbox:
            if isinstance(c, dict):
                pending[(c.get("date"), c.get("wirdId"))] = bool(c.get("done"))
    wirds = []
    for w in snap.get("wirds") or []:
        wid = w.get("id")
        done = wid in ids
        key = (today, wid)
        if key in pending:
            done = pending[key]
        item = dict(w)
        item["done"] = bool(done)
        wirds.append(item)
    wirds.sort(key=lambda w: 0 if w.get("kind") == "quran" else 1)
    total = int(snap.get("total", 0) or 0)
    done_n = sum(1 for w in wirds if w.get("done"))
    quote = snap.get("quote") or ""
    quote_ref = snap.get("quoteRef") or ""
    if not quote:
        quote, quote_ref = GENERAL_QUOTES[dt.date.today().timetuple().tm_yday % len(GENERAL_QUOTES)]
    paired = bool(cfg.get("paired"))
    ip = lan_ip()
    return {
        "ok": True,
        "connected": "offline",
        "paired": paired,
        "daemon": False,
        "today": today,
        "gregorian": snap.get("gregorian") or "",
        "hijri": snap.get("hijri") or "",
        "quote": quote,
        "quoteRef": quote_ref,
        "total": total,
        "done": done_n,
        "remaining": max(0, total - done_n),
        "flame": int(snap.get("flame", snap.get("streak", 0)) or 0),
        "percent": int(snap.get("percent", 0) or 0),
        "pending": len(pending),
        "wirds": wirds,
        "desktop_ip": ip,
        "pair_port": PAIR_PORT,
        "pairing_code": cfg.get("code") or "",
        "phone_name": cfg.get("phone_name") or "",
        "phone_host": cfg.get("phone_host") or "",
        "phone_port": cfg.get("phone_port") or SYNC_PORT,
    }


def offline_toggle(wird_id, done):
    snap = load_json(STATE_PATH, {}) or {}
    today = snap.get("today") or dt.date.today().isoformat()
    outbox = load_json(OUTBOX_PATH, []) or []
    if not isinstance(outbox, list):
        outbox = []
    outbox = [c for c in outbox
              if not (isinstance(c, dict) and c.get("date") == today
                      and c.get("wirdId") == wird_id)]
    outbox.append({
        "type": "setDone",
        "cmdId": uuid.uuid4().hex,
        "date": today,
        "wirdId": wird_id,
        "done": bool(done),
    })
    save_json(OUTBOX_PATH, outbox)
    return {"ok": True, "queued": True, "daemon": False, "pending": len(outbox)}


def offline_unpair():
    cfg = load_json(CONFIG_PATH, {}) or {}
    cfg.update({"paired": False, "token": "", "phone_host": "",
                "phone_name": "", "phone_id": ""})
    save_json(CONFIG_PATH, cfg)
    save_json(STATE_PATH, {})
    return offline_status()


def main(argv):
    if len(argv) < 2:
        print(json.dumps({"ok": False, "error": "missing command"}, ensure_ascii=False))
        return 2
    cmd = argv[1].lower()

    try:
        if cmd in ("status", "get", "state", "refresh", "wake"):
            resp = send({"action": "status"})
        elif cmd in ("refresh-pairing", "pairing", "new-code"):
            resp = send({"action": "refresh-pairing"})
        elif cmd in ("unpair", "disconnect"):
            resp = send({"action": "unpair"})
        elif cmd in ("quit", "shutdown", "stop"):
            resp = send({"action": "quit"})
        elif cmd in ("toggle", "set-done", "set-undone"):
            wid = argv[2] if len(argv) > 2 else ""
            if cmd == "set-done":
                done = True
            elif cmd == "set-undone":
                done = False
            else:
                done = (argv[3] not in ("0", "false", "no")) if len(argv) > 3 else True
            if not wid:
                print(json.dumps({"ok": False, "error": "missing wirdId"}, ensure_ascii=False))
                return 2
            resp = send({"action": "toggle", "wirdId": wid, "done": done})
        elif cmd == "open":
            # لا نافذة للخدمة؛ إظهار الحالة فقط.
            resp = send({"action": "status"})
        else:
            print(json.dumps({"ok": False, "error": f"unknown command: {cmd}"},
                             ensure_ascii=False))
            return 2
    except Exception:
        # الخدمة غير مشغّلة — نعمل من الملفات مباشرة.
        if cmd in ("status", "get", "state", "refresh", "wake", "open"):
            resp = offline_status()
        elif cmd == "unpair":
            resp = offline_unpair()
        elif cmd in ("quit", "shutdown", "stop"):
            resp = send({"action": "quit"})
        elif cmd in ("quit", "shutdown", "stop"):
            resp = {"ok": True, "daemon": False}
        elif cmd == "refresh-pairing":
            resp = {"ok": False, "error": "الخدمة غير مشغّلة"}
        elif cmd in ("toggle", "set-done", "set-undone"):
            wid = argv[2] if len(argv) > 2 else ""
            if not wid:
                print(json.dumps({"ok": False, "error": "missing wirdId"}, ensure_ascii=False))
                return 2
            if cmd == "set-done":
                done = True
            elif cmd == "set-undone":
                done = False
            else:
                done = (argv[3] not in ("0", "false", "no")) if len(argv) > 3 else True
            resp = offline_toggle(wid, done)
        else:
            resp = {"ok": False, "error": "daemon offline"}

    print(json.dumps(resp, ensure_ascii=False))
    return 0 if resp.get("ok") else 1


if __name__ == "__main__":
    try:
        sys.exit(main(sys.argv))
    except Exception as e:
        print(json.dumps({"ok": False, "error": str(e)}, ensure_ascii=False))
        sys.exit(1)
