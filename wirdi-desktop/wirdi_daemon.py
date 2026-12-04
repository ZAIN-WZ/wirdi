#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
وردي — خدمة سطح المكتب (بلا واجهة ثقيلة)
تزامن محلي مع الهاتف، اقتران برمز من ٦ أرقام، إشعارات، وقناة تحكّم للبلازميد.
تعتمد على مكتبة بايثون القياسية فقط لتبقى خفيفة (ذاكرة منخفضة).
"""

import sys
import os
import json
import socket
import threading
import queue
import time
import random
import subprocess
import datetime as dt
import uuid
import traceback
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

APP_ID = "wirdi-desktop"
SYNC_PORT = 47821
DISCOVER_PORT = 47820
PAIR_PORT = 47822
PAIR_UDP = 47823
TOTAL_PAGES = 604
AUTO_SLOTS = [8, 12, 15, 17, 18, 19, 20, 21]

# اقتباسات احتياطية (نفس اقتباسات الهاتف) حين لا تتوفّر لقطة حديثة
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


def fallback_quote():
    return GENERAL_QUOTES[dt.date.today().timetuple().tm_yday % len(GENERAL_QUOTES)]

CONFIG_DIR = Path(os.environ.get("XDG_CONFIG_HOME") or (Path.home() / ".config")) / APP_ID
DATA_DIR = Path(os.environ.get("XDG_DATA_HOME") or (Path.home() / ".local" / "share")) / APP_ID
RUNTIME_DIR = Path(os.environ.get("XDG_RUNTIME_DIR") or "/tmp") / APP_ID
for d in (CONFIG_DIR, DATA_DIR, RUNTIME_DIR):
    d.mkdir(parents=True, exist_ok=True)
CTL_SOCK = RUNTIME_DIR / "control.sock"

SURAH_NAMES = ["الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال", "التوبة", "يونس", "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون", "النور", "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة", "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر", "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح", "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر", "الرحمن", "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون", "التغابن", "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج", "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ", "النازعات", "عبس", "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق", "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين", "العلق", "القدر", "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر", "الكافرون", "النصر", "المسد", "الإخلاص", "الفلق", "الناس"]
SURAH_START = [1, 2, 50, 77, 106, 128, 151, 177, 187, 208, 221, 235, 249, 255, 262, 267, 282, 293, 305, 312, 322, 332, 342, 350, 359, 367, 377, 385, 396, 404, 411, 415, 418, 428, 434, 440, 446, 453, 458, 467, 477, 483, 489, 496, 499, 502, 507, 511, 515, 518, 520, 523, 526, 528, 531, 534, 537, 542, 545, 549, 551, 553, 554, 556, 558, 560, 562, 564, 566, 568, 570, 572, 574, 575, 577, 578, 580, 582, 583, 585, 586, 587, 587, 589, 590, 591, 591, 592, 593, 594, 595, 595, 596, 596, 597, 597, 598, 598, 599, 599, 600, 600, 601, 601, 601, 602, 602, 602, 603, 603, 603, 604, 604, 604]


def log(msg):
    try:
        with open(DATA_DIR / "daemon.log", "a", encoding="utf-8") as f:
            f.write(f"{dt.datetime.now():%Y-%m-%d %H:%M:%S} {msg}\n")
    except Exception:
        pass


def load_json(path, default):
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except Exception:
        return default


def save_json(path, obj):
    try:
        path = Path(path)
        tmp = path.with_suffix(path.suffix + ".tmp")
        tmp.write_text(json.dumps(obj, ensure_ascii=False, indent=2), encoding="utf-8")
        tmp.replace(path)
    except Exception as e:
        log(f"save_json: {e}")


def new_code():
    return f"{random.randint(0, 999999):06d}"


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


def epoch_day(d):
    return (d - dt.date(1970, 1, 1)).days


def surah_name(page):
    page = max(1, min(TOTAL_PAGES, int(page)))
    idx = 0
    for i in range(1, len(SURAH_START)):
        if SURAH_START[i] <= page:
            idx = i
    return SURAH_NAMES[idx]


def quran_start(w, today_iso):
    try:
        d = dt.date.fromisoformat(today_iso)
    except Exception:
        d = dt.date.today()
    ppd = max(1, int(w.get("pagesPerDay") or 1))
    adv = int(w.get("advancedDays", -1))
    if adv < 0:
        base = int(w.get("startEpochDay") or 0)
        if base <= 0:
            base = epoch_day(d)
        adv = max(0, epoch_day(d) - base)
    extras = 0
    for k, v in (w.get("extraByDay") or {}).items():
        try:
            if int(k) < epoch_day(d):
                extras += max(0, int(v))
        except Exception:
            pass
    return min(int(w.get("fromPage") or 1) + adv * ppd + extras, TOTAL_PAGES + 1)


def quran_range(w, today_iso):
    start = quran_start(w, today_iso)
    ppd = max(1, int(w.get("pagesPerDay") or 1))
    if start > TOTAL_PAGES:
        return "أتممت الختمة — تقبّل الله منك"
    end = min(TOTAL_PAGES, start + ppd - 1)
    n1, n2 = surah_name(start), surah_name(end)
    where = f"سورة {n1}" if n1 == n2 else f"من سورة {n1} إلى سورة {n2}"
    return f"من ص {start} إلى ص {end} • {where}"


# ---------------------------------------------------------------- التخزين


class Config:
    def __init__(self):
        self.path = CONFIG_DIR / "config.json"
        base = {
            "desktop_name": socket.gethostname() or "الكمبيوتر",
            "code": new_code(),
            "paired": False,
            "phone_host": "",
            "phone_port": SYNC_PORT,
            "phone_name": "",
            "phone_id": "",
            "token": "",
            "notify": True,
            "last_notify_date": "",
            "last_all_done_date": "",
            "last_slot": "",
        }
        base.update(load_json(self.path, {}) or {})
        if not base.get("code"):
            base["code"] = new_code()
        self.data = base
        self.save()

    def save(self):
        save_json(self.path, self.data)

    def __getitem__(self, k):
        return self.data.get(k)

    def __setitem__(self, k, v):
        self.data[k] = v

    def get(self, k, default=None):
        return self.data.get(k, default)


class Store:
    def __init__(self):
        self.snapshot_path = DATA_DIR / "state.json"
        self.outbox_path = DATA_DIR / "outbox.json"
        self.snapshot = load_json(self.snapshot_path, {}) or {}
        out = load_json(self.outbox_path, [])
        self.outbox = out if isinstance(out, list) else []
        self.lock = threading.Lock()

    def save_snapshot(self, snap):
        with self.lock:
            self.snapshot = snap
            save_json(self.snapshot_path, snap)

    def pending_map(self):
        with self.lock:
            return {(c.get("date"), c.get("wirdId")): bool(c.get("done"))
                    for c in self.outbox}

    def enqueue(self, cmd):
        key = (cmd.get("date"), cmd.get("wirdId"))
        with self.lock:
            self.outbox = [c for c in self.outbox
                           if (c.get("date"), c.get("wirdId")) != key]
            self.outbox.append(cmd)
            save_json(self.outbox_path, self.outbox)

    def ack(self, cmd_id):
        with self.lock:
            self.outbox = [c for c in self.outbox if c.get("cmdId") != cmd_id]
            save_json(self.outbox_path, self.outbox)


# ---------------------------------------------------------------- الإشعارات


def notify(cfg, title, body):
    if not cfg["notify"]:
        return
    try:
        subprocess.Popen(["notify-send", "-a", "وردي", "-t", "9000",
                          "-i", "view-calendar-tasks", title, body],
                         stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    except Exception as e:
        log(f"notify: {e}")


# ---------------------------------------------------------------- الاقتران


class PairingService:
    def __init__(self, cfg):
        self.cfg = cfg
        self._stop = False
        self._usock = None
        self._tsock = None
        self._fail_lock = threading.Lock()
        self._fail_count = 0
        self._fail_until = 0.0

    def start(self):
        threading.Thread(target=self._udp_loop, daemon=True).start()
        threading.Thread(target=self._tcp_loop, daemon=True).start()
        threading.Thread(target=self._rotate_loop, daemon=True).start()

    def rotate_code(self):
        if self.cfg["paired"]:
            return
        self.cfg["code"] = new_code()
        self.cfg.save()

    def _rotate_loop(self):
        while not self._stop:
            time.sleep(60)
            if not self.cfg["paired"]:
                # كل ١٠ دقائق
                self._rotate_tick = getattr(self, "_rotate_tick", 0) + 1
                if self._rotate_tick >= 10:
                    self._rotate_tick = 0
                    self.rotate_code()

    def _udp_loop(self):
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            s.bind(("", PAIR_UDP))
            s.settimeout(1.0)
            self._usock = s
            while not self._stop:
                try:
                    data, addr = s.recvfrom(2048)
                except socket.timeout:
                    continue
                except Exception:
                    break
                if data.strip() == b"WIRDI_PAIR_DISCOVER":
                    reply = json.dumps({
                        "type": "wirdi-desktop",
                        "name": self.cfg["desktop_name"],
                        "port": PAIR_PORT,
                    }, ensure_ascii=False).encode("utf-8")
                    try:
                        s.sendto(reply, addr)
                    except Exception:
                        pass
        except Exception as e:
            log(f"pair udp: {e}")

    def _tcp_loop(self):
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            s.bind(("", PAIR_PORT))
            s.listen(8)
            s.settimeout(1.0)
            self._tsock = s
            while not self._stop:
                try:
                    conn, addr = s.accept()
                except socket.timeout:
                    continue
                except Exception:
                    break
                threading.Thread(target=self._handle, args=(conn, addr), daemon=True).start()
        except Exception as e:
            log(f"pair tcp: {e}")

    def _handle(self, conn, addr):
        conn.settimeout(8)
        try:
            with self._fail_lock:
                if time.time() < self._fail_until:
                    conn.sendall((json.dumps({"ok": False, "message": "محاولات كثيرة — انتظر قليلًا"},
                                             ensure_ascii=False) + "\n").encode("utf-8"))
                    return
            buf = b""
            while b"\n" not in buf and len(buf) < 65536:
                chunk = conn.recv(4096)
                if not chunk:
                    break
                buf += chunk
            if not buf:
                return
            req = json.loads(buf.split(b"\n", 1)[0].decode("utf-8"))
            if req.get("type") != "pair":
                return
            code = str(req.get("code", "")).strip()
            if code != str(self.cfg["code"]):
                with self._fail_lock:
                    self._fail_count += 1
                    if self._fail_count >= 8:
                        self._fail_until = time.time() + 30
                        self._fail_count = 0
                time.sleep(0.4)
                conn.sendall((json.dumps({"ok": False, "message": "الرمز غير صحيح"},
                                         ensure_ascii=False) + "\n").encode("utf-8"))
                return
            token = str(req.get("syncToken", ""))
            if len(token) < 16:
                conn.sendall((json.dumps({"ok": False, "message": "بيانات غير صالحة"},
                                         ensure_ascii=False) + "\n").encode("utf-8"))
                return
            with self._fail_lock:
                self._fail_count = 0
            self.cfg["paired"] = True
            self.cfg["phone_host"] = addr[0]
            self.cfg["phone_port"] = int(req.get("port", SYNC_PORT))
            self.cfg["token"] = token
            self.cfg["phone_id"] = str(req.get("phoneId", ""))
            self.cfg["phone_name"] = str(req.get("phoneName", "وردي"))
            self.cfg["code"] = new_code()
            self.cfg.save()
            conn.sendall((json.dumps({"ok": True,
                                      "desktopName": self.cfg["desktop_name"]},
                                     ensure_ascii=False) + "\n").encode("utf-8"))
            log(f"paired with {addr[0]}")
        except Exception as e:
            log(f"pair handle: {e}")
        finally:
            try:
                conn.close()
            except Exception:
                pass

    def stop(self):
        self._stop = True
        for s in (self._usock, self._tsock):
            try:
                s.close()
            except Exception:
                pass


# ---------------------------------------------------------------- المزامنة


class SyncClient:
    def __init__(self, cfg, store, on_snapshot):
        self.cfg = cfg
        self.store = store
        self.on_snapshot = on_snapshot
        self._q = queue.Queue()
        self._stop = False
        self._sock = None
        self._status = "waiting"
        self._lock = threading.Lock()
        self._fails = 0
        self._last_log = ""
        self._last_log_time = 0.0
        self._last_discover = 0.0
        self._last_scan = 0.0

    @property
    def status(self):
        with self._lock:
            return self._status

    def _set_status(self, s):
        with self._lock:
            self._status = s

    def _sleep(self, seconds):
        """نوم قابل للمقاطعة كي يستجيب stop() فورًا."""
        end = time.time() + seconds
        while not self._stop and time.time() < end:
            time.sleep(min(0.2, end - time.time()))

    def start(self):
        threading.Thread(target=self._loop, daemon=True).start()

    def stop(self):
        self._stop = True
        try:
            if self._sock:
                self._sock.close()
        except Exception:
            pass

    def disconnect(self):
        """قطع الجلسة الحالية فورًا (يُستخدم عند إلغاء الاقتران)."""
        self._set_status("offline")
        try:
            if self._sock:
                self._sock.close()
        except Exception:
            pass

    def enqueue(self, cmd):
        self._q.put(cmd)

    @staticmethod
    def _send(sock, obj):
        sock.sendall((json.dumps(obj, ensure_ascii=False) + "\n").encode("utf-8"))

    def _discover(self):
        """يبحث عن الهاتف على الشبكة المحدودة ويحدّث عنوانه إن تغيّر.

        يُستدعى عند كل فشل اتصال (مع خفض التكرار) لأن عنوان الهاتف قد
        يتغيّر بعد إعادة تشغيل الراوتر أو الجهاز، ولأن الشبكة قد لا تكون
        جاهزة بعد عند بدء تشغيل الكمبيوتر.
        """
        if os.environ.get("WIRDI_TEST_HOST") or not self.cfg["paired"]:
            return False
        s = None
        found = False
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            s.settimeout(0.4)
            targets = {"255.255.255.255"}
            ip = lan_ip()
            if ip and ip.count(".") == 3 and not ip.startswith("127."):
                targets.add(ip.rsplit(".", 1)[0] + ".255")
            msg = json.dumps({"type": "discover"}).encode("utf-8")
            for _ in range(2):
                for t in targets:
                    try:
                        s.sendto(msg, (t, DISCOVER_PORT))
                    except Exception:
                        pass
            end = time.time() + 1.0
            while time.time() < end:
                try:
                    data, addr = s.recvfrom(2048)
                except socket.timeout:
                    break
                try:
                    o = json.loads(data.decode("utf-8"))
                except Exception:
                    continue
                if o.get("type") != "discover":
                    continue
                pid = str(o.get("phoneId", ""))
                if self.cfg["phone_id"] and pid and pid != self.cfg["phone_id"]:
                    continue
                host = addr[0]
                port = int(o.get("port", SYNC_PORT))
                if host != self.cfg["phone_host"] or port != int(self.cfg["phone_port"]):
                    self.cfg["phone_host"] = host
                    self.cfg["phone_port"] = port
                    self.cfg.save()
                    log(f"discovered phone at {host}:{port}")
                found = True
                break
        except Exception as e:
            log(f"discover: {e}")
        finally:
            try:
                if s:
                    s.close()
            except Exception:
                pass
        return found

    def _scan_lan(self):
        """يبحث عن الهاتف بمسح منفذ المزامنة في الشبكة المحلية.

        بعض الراوترات تحجب حزم البثّ، فلا يصل إعلان الاكتشاف. المسح
        يعالج تغيّر عنوان الهاتف بعد إعادة تشغيل الراوتر أو الجهاز.
        """
        if os.environ.get("WIRDI_TEST_HOST") or not self.cfg["paired"]:
            return False
        ip = lan_ip()
        if not ip or ip.count(".") != 3 or ip.startswith("127."):
            return False
        base = ip.rsplit(".", 1)[0]
        me = ip
        port = int(self.cfg["phone_port"] or SYNC_PORT)

        def probe(n):
            host = f"{base}.{n}"
            if host == me:
                return None
            try:
                sock = socket.create_connection((host, port), 0.9)
                sock.close()
                return host
            except Exception:
                return None

        found = None
        try:
            with ThreadPoolExecutor(max_workers=64) as ex:
                for r in ex.map(probe, range(1, 255)):
                    if r and not found:
                        found = r
        except Exception as e:
            log(f"scan: {e}")
        if found:
            if found != self.cfg["phone_host"]:
                self.cfg["phone_host"] = found
                self.cfg.save()
                log(f"found phone at {found} (lan scan)")
            return True
        return False

    def _loop(self):
        while not self._stop:
            if not self.cfg["paired"]:
                self._set_status("waiting")
                time.sleep(1)
                continue
            host = os.environ.get("WIRDI_TEST_HOST") or self.cfg["phone_host"]
            sock = None
            try:
                self._set_status("connecting")
                sock = socket.create_connection((host, int(self.cfg["phone_port"])), 5)
                sock.settimeout(1.0)
                self._sock = sock
                self._send(sock, {"type": "hello", "token": self.cfg["token"],
                                  "client": "desktop"})
                # تجنّب إرسال الأمر مرتين: قائمة الانتظار قد تحمل نسخًا
                # من أوامر ما زالت محفوظة في outbox بعد انقطاع سابق.
                while True:
                    try:
                        self._q.get_nowait()
                    except queue.Empty:
                        break
                with self.store.lock:
                    for cmd in list(self.store.outbox):
                        self._q.put(cmd)
                self._set_status("online")
                self._fails = 0
                log(f"sync connected to {host}:{self.cfg['phone_port']}")
                buf = b""
                last_ping = 0.0
                last_rx = time.time()
                while not self._stop:
                    while True:
                        try:
                            cmd = self._q.get_nowait()
                        except queue.Empty:
                            break
                        self._send(sock, cmd)
                    chunk = b""
                    try:
                        chunk = sock.recv(65536)
                        if not chunk:
                            raise ConnectionError("closed by phone")
                    except socket.timeout:
                        pass
                    now = time.time()
                    if chunk:
                        last_rx = now
                        buf += chunk
                        while b"\n" in buf:
                            line, buf = buf.split(b"\n", 1)
                            if not line.strip():
                                continue
                            try:
                                obj = json.loads(line.decode("utf-8"))
                            except Exception:
                                continue
                            t = obj.get("type")
                            if t == "snapshot":
                                self.store.save_snapshot(obj)
                                self.on_snapshot(obj)
                            elif t == "ack":
                                self.store.ack(str(obj.get("cmdId", "")))
                            elif t == "error":
                                log(f"phone error: {obj}")
                    if now - last_ping >= 6:
                        self._send(sock, {"type": "ping"})
                        last_ping = now
                    # إذا توقّف الهاتف عن الرد (انقطاع Wi-Fi أو إغلاق التطبيق)
                    # نغلق الجلسة كي لا تبقى الواجهة تقول «متصل».
                    if now - last_rx > 20:
                        raise ConnectionError("heartbeat timeout")
                    time.sleep(0.02)
            except Exception as e:
                self._set_status("offline")
                self._fails += 1
                msg = str(e) or e.__class__.__name__
                now = time.time()
                if msg != self._last_log or now - self._last_log_time > 60:
                    log(f"sync: {msg}")
                    self._last_log = msg
                    self._last_log_time = now
                try:
                    if sock:
                        sock.close()
                except Exception:
                    pass
                while True:
                    try:
                        self._q.get_nowait()
                    except queue.Empty:
                        break
                # الاكتشاف عند كل فشل (بحد أقصى كل ٤ ثوانٍ) كي يعود
                # الاتصال سريعًا بعد إعادة التشغيل أو تغيّر عنوان الهاتف.
                now = time.time()
                if now - self._last_discover >= 4:
                    self._last_discover = now
                    if self._discover():
                        continue
                if now - self._last_scan >= 12:
                    self._last_scan = now
                    if self._scan_lan():
                        continue
                # تراجع قصير: لا نترك الواجهة «غير متصلة» دقيقة كاملة.
                self._sleep(min(5.0, 1.0 + self._fails * 0.5))


# ---------------------------------------------------------------- التحكّم


class ControlServer:
    def __init__(self, daemon):
        self.daemon = daemon
        self._sock = None
        self._stop = False

    def start(self):
        try:
            if CTL_SOCK.exists():
                try:
                    CTL_SOCK.unlink()
                except Exception:
                    pass
            s = socket.socket(socket.AF_UNIX, socket.SOCK_STREAM)
            s.bind(str(CTL_SOCK))
            s.listen(8)
            s.settimeout(1.0)
            self._sock = s
            threading.Thread(target=self._loop, daemon=True).start()
            log(f"control socket at {CTL_SOCK}")
        except Exception as e:
            log(f"control start: {e}")

    def stop(self):
        self._stop = True
        try:
            if self._sock:
                self._sock.close()
        except Exception:
            pass
        try:
            if CTL_SOCK.exists():
                CTL_SOCK.unlink()
        except Exception:
            pass

    def _scan_lan(self):
        """يبحث عن الهاتف بمسح منفذ المزامنة في الشبكة المحلية.

        بعض الراوترات تحجب حزم البثّ، فلا يصل إعلان الاكتشاف. المسح
        يعالج تغيّر عنوان الهاتف بعد إعادة تشغيل الراوتر أو الجهاز.
        """
        if os.environ.get("WIRDI_TEST_HOST") or not self.cfg["paired"]:
            return False
        ip = lan_ip()
        if not ip or ip.count(".") != 3 or ip.startswith("127."):
            return False
        base = ip.rsplit(".", 1)[0]
        me = ip
        port = int(self.cfg["phone_port"] or SYNC_PORT)

        def probe(n):
            host = f"{base}.{n}"
            if host == me:
                return None
            try:
                sock = socket.create_connection((host, port), 0.9)
                sock.close()
                return host
            except Exception:
                return None

        found = None
        try:
            with ThreadPoolExecutor(max_workers=64) as ex:
                for r in ex.map(probe, range(1, 255)):
                    if r and not found:
                        found = r
        except Exception as e:
            log(f"scan: {e}")
        if found:
            if found != self.cfg["phone_host"]:
                self.cfg["phone_host"] = found
                self.cfg.save()
                log(f"found phone at {found} (lan scan)")
            return True
        return False

    def _loop(self):
        while not self._stop:
            try:
                conn, _ = self._sock.accept()
            except socket.timeout:
                continue
            except Exception:
                break
            threading.Thread(target=self._handle, args=(conn,), daemon=True).start()

    def _handle(self, conn):
        try:
            conn.settimeout(5)
            buf = b""
            while b"\n" not in buf and len(buf) < 65536:
                chunk = conn.recv(4096)
                if not chunk:
                    break
                buf += chunk
            if not buf.strip():
                return
            req = json.loads(buf.split(b"\n", 1)[0].decode("utf-8"))
            action = str(req.get("action") or req.get("type") or "status")
            if action in ("status", "getState", "ping"):
                resp = self.daemon.status_dict()
            elif action in ("toggle", "setDone"):
                wid = str(req.get("wirdId") or req.get("id") or "")
                done = bool(req.get("done", True))
                if not wid:
                    resp = {"ok": False, "error": "missing wirdId"}
                else:
                    self.daemon.set_wird_done(wid, done)
                    resp = {"ok": True, "queued": True}
            elif action == "refresh":
                resp = self.daemon.status_dict()
            elif action == "refresh-pairing":
                self.daemon.pairing.rotate_code()
                resp = self.daemon.status_dict()
            elif action == "unpair":
                self.daemon.unpair()
                resp = self.daemon.status_dict()
            elif action in ("quit", "shutdown"):
                resp = {"ok": True}
                threading.Timer(0.2, self.daemon.shutdown).start()
            else:
                resp = {"ok": False, "error": "unknown action"}
            conn.sendall((json.dumps(resp, ensure_ascii=False) + "\n").encode("utf-8"))
        except Exception as e:
            try:
                conn.sendall((json.dumps({"ok": False, "error": str(e)},
                                         ensure_ascii=False) + "\n").encode("utf-8"))
            except Exception:
                pass
        finally:
            try:
                conn.close()
            except Exception:
                pass


# ---------------------------------------------------------------- الخدمة


class Daemon:
    def __init__(self):
        self.cfg = Config()
        self.store = Store()
        self.snap = self.store.snapshot or {}
        self.sync = SyncClient(self.cfg, self.store, self.on_snapshot)
        self.pairing = PairingService(self.cfg)
        self.ctl = ControlServer(self)
        self._stop = False

    def on_snapshot(self, snap):
        self.snap = snap
        self.check_notifications()

    def effective_done(self, w):
        today = self.snap.get("today") or dt.date.today().isoformat()
        ids = set((self.snap.get("completions") or {}).get(today, []))
        done = w.get("id") in ids
        key = (today, w.get("id"))
        pending = self.store.pending_map()
        if key in pending:
            done = pending[key]
        return done

    def status_dict(self):
        snap = self.store.snapshot or {}
        real_today = dt.date.today().isoformat()
        # لقطة يوم سابق لا تُحتسب كإنجاز اليوم
        fresh = snap.get("today") == real_today
        today = real_today
        ids = set((snap.get("completions") or {}).get(today, [])) if fresh else set()
        pending = self.store.pending_map()
        wirds = []
        for w in snap.get("wirds") or []:
            wid = w.get("id")
            done = wid in ids
            key = (today, wid)
            if key in pending:
                done = pending[key]
            item = dict(w)
            item["done"] = bool(done)
            if w.get("kind") == "quran":
                item["range"] = quran_range(w, today)
                item["surah"] = surah_name(quran_start(w, today))
            wirds.append(item)
        wirds.sort(key=lambda w: 0 if w.get("kind") == "quran" else 1)
        total = int(snap.get("total", 0) or 0)
        done_n = sum(1 for w in wirds if w.get("done"))
        quote = snap.get("quote") or ""
        quote_ref = snap.get("quoteRef") or ""
        if not quote:
            quote, quote_ref = fallback_quote()
        ip = lan_ip()
        return {
            "ok": True,
            "connected": self.sync.status,
            "paired": bool(self.cfg["paired"]),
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
            "pairing_code": self.cfg["code"],
            "phone_name": self.cfg["phone_name"],
            "phone_host": self.cfg["phone_host"],
            "phone_port": self.cfg["phone_port"],
        }

    def set_wird_done(self, wird_id, done):
        today = self.snap.get("today") or dt.date.today().isoformat()
        cmd = {
            "type": "setDone",
            "cmdId": uuid.uuid4().hex,
            "date": today,
            "wirdId": wird_id,
            "done": bool(done),
        }
        self.store.enqueue(cmd)
        self.sync.enqueue(cmd)

    def unpair(self):
        self.cfg["paired"] = False
        self.cfg["token"] = ""
        self.cfg["phone_host"] = ""
        self.cfg["phone_name"] = ""
        self.cfg["phone_id"] = ""
        self.cfg["code"] = new_code()
        self.cfg.save()
        self.snap = {}
        self.sync.disconnect()

    def check_notifications(self):
        snap = self.store.snapshot or {}
        if not snap or not self.cfg["notify"]:
            return
        today = snap.get("today") or dt.date.today().isoformat()
        remaining = int(snap.get("remaining", 0) or 0)
        flame = int(snap.get("flame", snap.get("streak", 0)) or 0)
        now = dt.datetime.now()
        if remaining <= 0:
            if self.cfg["last_all_done_date"] != today:
                self.cfg["last_all_done_date"] = today
                self.cfg.save()
                notify(self.cfg, "أتممت أوراد اليوم ✓", f"🔥 السلسلة {flame}")
            return
        due = [h for h in AUTO_SLOTS if now.hour >= h]
        if not due:
            return
        key = f"{today}:{due[-1]}"
        if self.cfg.get("last_slot") == key:
            return
        self.cfg["last_slot"] = key
        self.cfg.save()
        word = "ورد واحد" if remaining == 1 else ("وردان" if remaining == 2 else f"{remaining} أوراد")
        notify(self.cfg, "وردي — تذكير", f"بقي {word} • 🔥 السلسلة {flame}")

    def tick_loop(self):
        while not self._stop:
            try:
                self.check_notifications()
            except Exception as e:
                log(f"notify tick: {e}")
            time.sleep(30)

    def shutdown(self):
        log("daemon stopping")
        self._stop = True
        try:
            self.ctl.stop()
        except Exception:
            pass
        try:
            self.sync.stop()
        except Exception:
            pass
        try:
            self.pairing.stop()
        except Exception:
            pass

    def run(self):
        log("daemon started")
        self.pairing.start()
        self.sync.start()
        self.ctl.start()
        threading.Thread(target=self.tick_loop, daemon=True).start()
        while not self._stop:
            time.sleep(1)


def main():
    try:
        Daemon().run()
    except KeyboardInterrupt:
        pass
    except Exception:
        log(traceback.format_exc())
        traceback.print_exc()
        sys.exit(1)


if __name__ == "__main__":
    main()
