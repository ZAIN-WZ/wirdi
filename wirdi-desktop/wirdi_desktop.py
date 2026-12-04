#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
وردي — رفيق سطح المكتب (KDE Plasma)
مزامنة محلية فورية مع تطبيق وردي على الهاتف عبر نفس شبكة Wi-Fi.
لا إنترنت، لا حساب، لا خادم سحابي.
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
import ctypes
import datetime as dt
import uuid
import urllib.parse
import traceback
from pathlib import Path

from PyQt6.QtCore import Qt, QTimer, pyqtSignal, QObject
from PyQt6.QtGui import QPixmap, QImage, QColor, QPainter, QFont, QIcon, QAction
from PyQt6.QtWidgets import (
    QApplication, QMainWindow, QWidget, QVBoxLayout, QHBoxLayout, QLabel,
    QFrame, QPushButton, QCheckBox, QScrollArea, QTabWidget, QSystemTrayIcon,
    QMenu, QProgressBar,
)

APP_ID = "wirdi-desktop"
SYNC_PORT = 47821
PAIR_PORT = 47822
PAIR_UDP = 47823

CONFIG_DIR = Path(os.environ.get("XDG_CONFIG_HOME") or (Path.home() / ".config")) / APP_ID
DATA_DIR = Path(os.environ.get("XDG_DATA_HOME") or (Path.home() / ".local" / "share")) / APP_ID
RUNTIME_DIR = Path(os.environ.get("XDG_RUNTIME_DIR") or "/tmp") / APP_ID
CONFIG_DIR.mkdir(parents=True, exist_ok=True)
DATA_DIR.mkdir(parents=True, exist_ok=True)
RUNTIME_DIR.mkdir(parents=True, exist_ok=True)
CTL_SOCK = RUNTIME_DIR / "control.sock"

TOTAL_PAGES = 604

SURAH_NAMES = ["الفاتحة", "البقرة", "آل عمران", "النساء", "المائدة", "الأنعام", "الأعراف", "الأنفال", "التوبة", "يونس", "هود", "يوسف", "الرعد", "إبراهيم", "الحجر", "النحل", "الإسراء", "الكهف", "مريم", "طه", "الأنبياء", "الحج", "المؤمنون", "النور", "الفرقان", "الشعراء", "النمل", "القصص", "العنكبوت", "الروم", "لقمان", "السجدة", "الأحزاب", "سبأ", "فاطر", "يس", "الصافات", "ص", "الزمر", "غافر", "فصلت", "الشورى", "الزخرف", "الدخان", "الجاثية", "الأحقاف", "محمد", "الفتح", "الحجرات", "ق", "الذاريات", "الطور", "النجم", "القمر", "الرحمن", "الواقعة", "الحديد", "المجادلة", "الحشر", "الممتحنة", "الصف", "الجمعة", "المنافقون", "التغابن", "الطلاق", "التحريم", "الملك", "القلم", "الحاقة", "المعارج", "نوح", "الجن", "المزمل", "المدثر", "القيامة", "الإنسان", "المرسلات", "النبأ", "النازعات", "عبس", "التكوير", "الانفطار", "المطففين", "الانشقاق", "البروج", "الطارق", "الأعلى", "الغاشية", "الفجر", "البلد", "الشمس", "الليل", "الضحى", "الشرح", "التين", "العلق", "القدر", "البينة", "الزلزلة", "العاديات", "القارعة", "التكاثر", "العصر", "الهمزة", "الفيل", "قريش", "الماعون", "الكوثر", "الكافرون", "النصر", "المسد", "الإخلاص", "الفلق", "الناس"]
SURAH_START = [1, 2, 50, 77, 106, 128, 151, 177, 187, 208, 221, 235, 249, 255, 262, 267, 282, 293, 305, 312, 322, 332, 342, 350, 359, 367, 377, 385, 396, 404, 411, 415, 418, 428, 434, 440, 446, 453, 458, 467, 477, 483, 489, 496, 499, 502, 507, 511, 515, 518, 520, 523, 526, 528, 531, 534, 537, 542, 545, 549, 551, 553, 554, 556, 558, 560, 562, 564, 566, 568, 570, 572, 574, 575, 577, 578, 580, 582, 583, 585, 586, 587, 587, 589, 590, 591, 591, 592, 593, 594, 595, 595, 596, 596, 597, 597, 598, 598, 599, 599, 600, 600, 601, 601, 601, 602, 602, 602, 603, 603, 603, 604, 604, 604]
WEEK = ["الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد"]
MONTH = ["يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"]


def log(msg):
    try:
        with open(DATA_DIR / "desktop.log", "a", encoding="utf-8") as f:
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
    start = int(w.get("fromPage") or 1) + adv * ppd + extras
    return min(start, TOTAL_PAGES + 1)


def quran_range(w, today_iso):
    start = quran_start(w, today_iso)
    ppd = max(1, int(w.get("pagesPerDay") or 1))
    if start > TOTAL_PAGES:
        return "أتممت الختمة — تقبّل الله منك"
    end = min(TOTAL_PAGES, start + ppd - 1)
    n1, n2 = surah_name(start), surah_name(end)
    where = f"سورة {n1}" if n1 == n2 else f"من سورة {n1} إلى سورة {n2}"
    return f"من ص {start} إلى ص {end} • {where}"


def qr_pixmap(text, scale=7, border=4):
    """يرسم QR عبر libqrencode المثبّتة في فيدورا."""
    try:
        lib = ctypes.CDLL("libqrencode.so.4")
    except Exception:
        return None

    class QRCode(ctypes.Structure):
        _fields_ = [("version", ctypes.c_int),
                    ("width", ctypes.c_int),
                    ("data", ctypes.POINTER(ctypes.c_ubyte))]

    lib.QRcode_encodeString.restype = ctypes.POINTER(QRCode)
    lib.QRcode_encodeString.argtypes = [ctypes.c_char_p, ctypes.c_int,
                                        ctypes.c_int, ctypes.c_int, ctypes.c_int]
    lib.QRcode_free.argtypes = [ctypes.POINTER(QRCode)]
    ptr = lib.QRcode_encodeString(text.encode("utf-8"), 0, 1, 2, 1)
    if not ptr:
        return None
    qr = ptr.contents
    w = qr.width
    img = QImage((w + border * 2) * scale, (w + border * 2) * scale,
                 QImage.Format.Format_RGB32)
    img.fill(QColor("#FFFFFF"))
    p = QPainter(img)
    p.setPen(Qt.PenStyle.NoPen)
    p.setBrush(QColor("#0B0F0D"))
    for y in range(w):
        for x in range(w):
            if qr.data[y * w + x] & 1:
                p.drawRect((x + border) * scale, (y + border) * scale, scale, scale)
    p.end()
    lib.QRcode_free(ptr)
    return QPixmap.fromImage(img)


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


class ControlServer(QObject):
    """قناة تحكّم محلية للبلازميد والأدوات: Unix socket + JSON lines."""

    toggleRequested = pyqtSignal(str, bool)
    refreshed = pyqtSignal()

    def __init__(self, store, cfg, status_fn):
        super().__init__()
        self.store = store
        self.cfg = cfg
        self.status_fn = status_fn
        self._sock = None
        self._stop = False
        self._thread = None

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
            self._thread = threading.Thread(target=self._loop, daemon=True)
            self._thread.start()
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

    def _loop(self):
        while not self._stop:
            try:
                conn, _ = self._sock.accept()
            except socket.timeout:
                continue
            except Exception:
                break
            threading.Thread(target=self._handle, args=(conn,), daemon=True).start()

    def status_dict(self):
        snap = self.store.snapshot or {}
        today = snap.get("today") or dt.date.today().isoformat()
        ids = set((snap.get("completions") or {}).get(today, []))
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
        return {
            "ok": True,
            "connected": self.status_fn(),
            "paired": bool(self.cfg["paired"]),
            "today": today,
            "gregorian": snap.get("gregorian") or "",
            "hijri": snap.get("hijri") or "",
            "total": total,
            "done": done_n,
            "remaining": max(0, total - done_n),
            "flame": int(snap.get("flame", snap.get("streak", 0)) or 0),
            "percent": int(snap.get("percent", 0) or 0),
            "pending": len(pending),
            "wirds": wirds,
        }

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
                resp = self.status_dict()
            elif action in ("toggle", "setDone"):
                wid = str(req.get("wirdId") or req.get("id") or "")
                done = bool(req.get("done", True))
                if not wid:
                    resp = {"ok": False, "error": "missing wirdId"}
                else:
                    self.toggleRequested.emit(wid, done)
                    resp = {"ok": True, "queued": True,
                            "pending": len(self.store.pending_map())}
            elif action == "refresh":
                self.refreshed.emit()
                resp = self.status_dict()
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



class PairingService(QObject):
    paired = pyqtSignal(str)
    error = pyqtSignal(str)

    def __init__(self, cfg):
        super().__init__()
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

    def stop(self):
        self._stop = True
        for s in (self._usock, self._tsock):
            try:
                s.close()
            except Exception:
                pass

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
            self.error.emit("تعذّر فتح منفذ البحث")

    def _tcp_loop(self):
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
            s.bind(("", PAIR_PORT))
            s.listen(5)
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
            self.error.emit("تعذّر فتح منفذ الاقتران (47822)")

    def _handle(self, conn, addr):
        conn.settimeout(8)
        try:
            # حماية بسيطة من تخمين الرمز: قفل مؤقت بعد محاولات فاشلة متكررة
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
            self.paired.emit(addr[0])
        except Exception as e:
            log(f"pair handle: {e}")
        finally:
            try:
                conn.close()
            except Exception:
                pass


class SyncClient(QObject):
    snapshot = pyqtSignal(dict)
    status = pyqtSignal(str)
    acked = pyqtSignal(str)
    error = pyqtSignal(str)

    def __init__(self, cfg, store):
        super().__init__()
        self.cfg = cfg
        self.store = store
        self._q = queue.Queue()
        self._stop = False
        self._sock = None
        self._lock = threading.Lock()

    def start(self):
        threading.Thread(target=self._loop, daemon=True).start()

    def stop(self):
        self._stop = True
        try:
            self._sock.close()
        except Exception:
            pass

    def enqueue(self, cmd):
        self._q.put(cmd)

    @staticmethod
    def _send(sock, obj):
        sock.sendall((json.dumps(obj, ensure_ascii=False) + "\n").encode("utf-8"))

    def _discover(self):
        """يبحث عن الهاتف على الشبكة عند تغيّر عنوانه (DHCP)."""
        if os.environ.get("WIRDI_TEST_HOST") or not self.cfg["paired"]:
            return
        s = None
        try:
            s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            s.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            s.settimeout(0.8)
            s.sendto(json.dumps({"type": "discover"}).encode("utf-8"),
                     ("255.255.255.255", 47820))
            end = time.time() + 1.6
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
                return
        except Exception as e:
            log(f"discover: {e}")
        finally:
            try:
                if s:
                    s.close()
            except Exception:
                pass

    def _loop(self):
        while not self._stop:
            if not self.cfg["paired"]:
                self.status.emit("waiting")
                time.sleep(1)
                continue
            host = os.environ.get("WIRDI_TEST_HOST") or self.cfg["phone_host"]
            try:
                self.status.emit("connecting")
                sock = socket.create_connection((host, int(self.cfg["phone_port"])), 5)
                sock.settimeout(1.0)
                self._sock = sock
                self._send(sock, {"type": "hello", "token": self.cfg["token"],
                                  "client": "desktop"})
                with self._lock:
                    for cmd in list(self.store.outbox):
                        self._q.put(cmd)
                self.status.emit("online")
                log(f"sync connected to {host}:{self.cfg['phone_port']}")
                buf = b""
                last_ping = time.time()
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
                            raise ConnectionError("closed")
                    except socket.timeout:
                        pass
                    if chunk:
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
                                self.snapshot.emit(obj)
                            elif t == "ack":
                                self.acked.emit(str(obj.get("cmdId", "")))
                            elif t == "error":
                                log(f"phone error: {obj}")
                    if time.time() - last_ping > 15:
                        self._send(sock, {"type": "ping"})
                        last_ping = time.time()
                    time.sleep(0.02)
            except Exception as e:
                self.status.emit("offline")
                log(f"sync: {e}")
                try:
                    sock.close()
                except Exception:
                    pass
                while True:
                    try:
                        self._q.get_nowait()
                    except queue.Empty:
                        break
                self._discover()
                time.sleep(2)


def notify(cfg, title, body, icon_path=None):
    if not cfg["notify"]:
        return
    try:
        cmd = ["notify-send", "-a", "وردي", "-t", "9000"]
        if icon_path and Path(icon_path).exists():
            cmd += ["-i", str(icon_path)]
        cmd += [title, body]
        subprocess.Popen(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    except Exception as e:
        log(f"notify: {e}")


QSS = """
QMainWindow, QWidget#root { background: #0E1512; }
QLabel { color: #E8F5EE; }
QFrame#card { background: #16211C; border-radius: 16px; }
QFrame#row { background: #16211C; border-radius: 14px; }
QPushButton { background: #1A7D4D; color: white; border: none;
              border-radius: 10px; padding: 10px 16px; font-weight: bold; }
QPushButton:hover { background: #21935C; }
QPushButton#ghost { background: #203229; color: #9FE3BF; }
QPushButton#danger { background: #7A2E2E; color: #FFD9D9; }
QCheckBox { color: #E8F5EE; spacing: 8px; }
QScrollArea { border: none; background: transparent; }
QTabWidget::pane { border: none; }
QTabBar::tab { background: #16211C; color: #9DB8AA; padding: 9px 20px;
               border-radius: 9px; margin: 3px; }
QTabBar::tab:selected { background: #1A7D4D; color: white; }
QProgressBar { background: #203229; border: none; border-radius: 6px;
               height: 12px; text-align: center; color: transparent; }
QProgressBar::chunk { background: #1A7D4D; border-radius: 6px; }
QLabel#qr { background: white; border-radius: 12px; padding: 8px; }
QLabel#chipOnline { background: #163D2A; color: #6BE3A4; border-radius: 9px;
                    padding: 5px 10px; font-weight: bold; }
QLabel#chipOffline { background: #3D1C1C; color: #FF9D9D; border-radius: 9px;
                     padding: 5px 10px; font-weight: bold; }
QLabel#chipWait { background: #3A3320; color: #F0D48A; border-radius: 9px;
                  padding: 5px 10px; font-weight: bold; }
"""


class MainWindow(QMainWindow):
    def __init__(self, cfg, store):
        super().__init__()
        self.cfg = cfg
        self.store = store
        self.snap = store.snapshot or {}
        self.pending = store.pending_map()
        self._building = False
        self._offline_notified = False
        self._last_status = "waiting"
        self._icon_path = DATA_DIR / "icon.png"

        self.setWindowTitle("وردي")
        self.setLayoutDirection(Qt.LayoutDirection.RightToLeft)
        self.resize(570, 800)
        self.setStyleSheet(QSS)

        root = QWidget()
        root.setObjectName("root")
        self.setCentralWidget(root)
        v = QVBoxLayout(root)
        v.setContentsMargins(16, 14, 16, 14)
        v.setSpacing(10)

        head = QHBoxLayout()
        titles = QVBoxLayout()
        t = QLabel("وردي")
        f = QFont()
        f.setPointSize(20)
        f.setBold(True)
        t.setFont(f)
        titles.addWidget(t)
        self.sub = QLabel("رفيق سطح المكتب — مزامنة محلية")
        self.sub.setStyleSheet("color:#8FAEA0;font-size:11px;")
        titles.addWidget(self.sub)
        head.addLayout(titles, 1)
        self.chip = QLabel("بانتظار الربط")
        self.chip.setObjectName("chipWait")
        head.addWidget(self.chip, 0, Qt.AlignmentFlag.AlignTop)
        v.addLayout(head)

        self.tabs = QTabWidget()
        v.addWidget(self.tabs, 1)

        self._build_today()
        self._build_stats()
        self._build_pair()

        self.pairing = PairingService(cfg)
        self.pairing.paired.connect(self.on_paired)
        self.pairing.error.connect(self.on_pair_error)

        self.sync = SyncClient(cfg, store)
        self.sync.snapshot.connect(self.on_snapshot)
        self.sync.status.connect(self.on_status)
        self.sync.acked.connect(self.on_ack)
        self.sync.error.connect(lambda m: log(m))

        self.ctl = ControlServer(store, cfg, lambda: self._last_status)
        self.ctl.toggleRequested.connect(self.on_control_toggle)
        self.ctl.refreshed.connect(self.refresh_all)

        self._make_tray()
        self.refresh_all()
        self.update_pair_tab()

        self.timer = QTimer(self)
        self.timer.timeout.connect(self.tick)
        self.timer.start(30000)

        self.rotate_timer = QTimer(self)
        self.rotate_timer.timeout.connect(self.rotate_code)
        self.rotate_timer.start(10 * 60 * 1000)

        self.tabs.setCurrentIndex(0)

    # ------------------------------------------------------------ بناء الواجهة

    def _build_today(self):
        page = QWidget()
        v = QVBoxLayout(page)
        v.setContentsMargins(0, 6, 0, 0)
        v.setSpacing(10)

        hero = QFrame()
        hero.setObjectName("card")
        hv = QVBoxLayout(hero)
        hv.setContentsMargins(18, 16, 18, 16)
        hv.setSpacing(6)
        self.lbl_remaining = QLabel("—")
        f = QFont()
        f.setPointSize(26)
        f.setBold(True)
        self.lbl_remaining.setFont(f)
        hv.addWidget(self.lbl_remaining)
        self.lbl_sub = QLabel("افتح الهاتف واربطه للبدء")
        self.lbl_sub.setStyleSheet("color:#9FE3BF;font-size:12px;")
        hv.addWidget(self.lbl_sub)
        self.lbl_date = QLabel("")
        self.lbl_date.setStyleSheet("color:#8FAEA0;font-size:11px;")
        hv.addWidget(self.lbl_date)
        self.bar = QProgressBar()
        self.bar.setRange(0, 100)
        self.bar.setTextVisible(False)
        self.bar.setFixedHeight(12)
        hv.addWidget(self.bar)
        v.addWidget(hero)

        self.list_scroll = QScrollArea()
        self.list_scroll.setWidgetResizable(True)
        self.list_host = QWidget()
        self.list_layout = QVBoxLayout(self.list_host)
        self.list_layout.setContentsMargins(0, 0, 0, 0)
        self.list_layout.setSpacing(8)
        self.list_layout.addStretch(1)
        self.list_scroll.setWidget(self.list_host)
        v.addWidget(self.list_scroll, 1)

        self.tabs.addTab(page, "اليوم")

    def _build_stats(self):
        page = QWidget()
        v = QVBoxLayout(page)
        v.setContentsMargins(0, 6, 0, 0)
        v.setSpacing(10)
        self.stats_title = QLabel("آخر ٧ أيام")
        f = QFont()
        f.setPointSize(14)
        f.setBold(True)
        self.stats_title.setFont(f)
        v.addWidget(self.stats_title)
        self.stats_summary = QLabel("")
        self.stats_summary.setStyleSheet("color:#9FE3BF;font-size:12px;")
        v.addWidget(self.stats_summary)

        self.stats_scroll = QScrollArea()
        self.stats_scroll.setWidgetResizable(True)
        self.stats_host = QWidget()
        self.stats_layout = QVBoxLayout(self.stats_host)
        self.stats_layout.setContentsMargins(0, 0, 0, 0)
        self.stats_layout.setSpacing(8)
        self.stats_layout.addStretch(1)
        self.stats_scroll.setWidget(self.stats_host)
        v.addWidget(self.stats_scroll, 1)
        self.tabs.addTab(page, "الإحصاء")

    def _build_pair(self):
        page = QWidget()
        v = QVBoxLayout(page)
        v.setContentsMargins(0, 6, 0, 0)
        v.setSpacing(10)

        self.pair_card = QFrame()
        self.pair_card.setObjectName("card")
        pv = QVBoxLayout(self.pair_card)
        pv.setContentsMargins(18, 16, 18, 16)
        pv.setSpacing(8)

        self.qr_label = QLabel()
        self.qr_label.setObjectName("qr")
        self.qr_label.setAlignment(Qt.AlignmentFlag.AlignCenter)
        pv.addWidget(self.qr_label, 0, Qt.AlignmentFlag.AlignHCenter)

        self.code_label = QLabel("——— ———")
        f = QFont()
        f.setPointSize(24)
        f.setBold(True)
        self.code_label.setFont(f)
        self.code_label.setAlignment(Qt.AlignmentFlag.AlignCenter)
        pv.addWidget(self.code_label)

        self.pair_hint = QLabel(
            "١) افتح تطبيق وردي على الهاتف ← الإعدادات ← المزامنة مع الكمبيوتر.\n"
            "٢) اضغط «ربط الكمبيوتر» وامسح رمز QR بكاميرا الهاتف.\n"
            "٣) أو أدخل الرمز الظاهر أعلاه بعد الضغط على «ابحث عن الكمبيوتر».")
        self.pair_hint.setWordWrap(True)
        self.pair_hint.setStyleSheet("color:#9DB8AA;font-size:11px;")
        pv.addWidget(self.pair_hint)

        self.target_label = QLabel("")
        self.target_label.setStyleSheet("color:#7FD3A7;font-size:11px;")
        self.target_label.setWordWrap(True)
        pv.addWidget(self.target_label)

        self.pair_status = QLabel("")
        self.pair_status.setStyleSheet("color:#F0D48A;font-size:11px;")
        self.pair_status.setWordWrap(True)
        pv.addWidget(self.pair_status)

        row = QHBoxLayout()
        self.btn_refresh_qr = QPushButton("تحديث الرمز")
        self.btn_refresh_qr.setObjectName("ghost")
        self.btn_refresh_qr.clicked.connect(self.rotate_code)
        row.addWidget(self.btn_refresh_qr)
        self.btn_unpair = QPushButton("فصل الهاتف")
        self.btn_unpair.setObjectName("danger")
        self.btn_unpair.clicked.connect(self.unpair)
        row.addWidget(self.btn_unpair)
        pv.addLayout(row)

        v.addWidget(self.pair_card)

        opts = QFrame()
        opts.setObjectName("card")
        ov = QVBoxLayout(opts)
        ov.setContentsMargins(18, 14, 18, 14)
        self.chk_notify = QCheckBox("إشعارات سطح المكتب")
        self.chk_notify.setChecked(bool(self.cfg["notify"]))
        self.chk_notify.stateChanged.connect(self.toggle_notify)
        ov.addWidget(self.chk_notify)
        note = QLabel("يُنبّهك عند بقاء أوراد بعد الساعة ٨ مساءً، وعند إتمام اليوم. "
                      "منبهات الهاتف تبقى على الهاتف.")
        note.setWordWrap(True)
        note.setStyleSheet("color:#8FAEA0;font-size:10.5px;")
        ov.addWidget(note)
        v.addWidget(opts)
        v.addStretch(1)
        self.tabs.addTab(page, "الربط")

    def _make_tray(self):
        self.tray = QSystemTrayIcon(self)
        self.tray.setToolTip("وردي")
        menu = QMenu()
        act_open = QAction("فتح وردي", self)
        act_open.triggered.connect(self.show_window)
        menu.addAction(act_open)
        act_test = QAction("إشعار تجريبي", self)
        act_test.triggered.connect(lambda: notify(self.cfg, "وردي",
                                                  self.notification_text(), self._icon_path))
        menu.addAction(act_test)
        menu.addSeparator()
        act_quit = QAction("خروج", self)
        act_quit.triggered.connect(self.quit_app)
        menu.addAction(act_quit)
        self.tray.setContextMenu(menu)
        self.tray.activated.connect(self.on_tray)
        try:
            self.tray.show()
        except Exception:
            pass

    def start_services(self):
        self.pairing.start()
        self.sync.start()
        self.ctl.start()
        self.update_pair_tab()
        self.update_tray()

    # ------------------------------------------------------------ المزامنة

    def on_snapshot(self, snap):
        self.snap = snap
        self.pending = self.store.pending_map()
        self.refresh_all()
        self.check_notifications()

    def on_ack(self, cmd_id):
        self.store.ack(cmd_id)
        self.pending = self.store.pending_map()
        self.refresh_all()

    def on_status(self, status):
        self._last_status = status
        if status == "online":
            self.chip.setText("متصل ✓")
            self.chip.setObjectName("chipOnline")
            self._offline_notified = False
            self.sub.setText("متصل بالهاتف — البيانات متطابقة")
        elif status == "offline":
            self.chip.setText("غير متصل")
            self.chip.setObjectName("chipOffline")
            self.sub.setText("غير متصل — التعديلات في الانتظار")
            if not self._offline_notified:
                self._offline_notified = True
                notify(self.cfg, "وردي", "انقطع الاتصال بالهاتف. تعليماتك محفوظة وستُطبّق عند العودة.",
                       self._icon_path)
        elif status == "connecting":
            self.chip.setText("جارٍ الاتصال...")
            self.chip.setObjectName("chipWait")
        else:
            self.chip.setText("بانتظار الربط")
            self.chip.setObjectName("chipWait")
            self.sub.setText("افتح الهاتف واربطه للبدء")
        self.chip.style().unpolish(self.chip)
        self.chip.style().polish(self.chip)
        self.update_tray()

    def on_paired(self, host):
        self.pending = self.store.pending_map()
        self.update_pair_tab()
        self.update_tray()
        notify(self.cfg, "تم الربط ✓", f"الهاتف {self.cfg['phone_name']} مرتبط بالكمبيوتر.",
               self._icon_path)
        self.refresh_all()

    def on_pair_error(self, msg):
        self.pair_status.setText(msg)

    def effective_done(self, w):
        today = self.snap.get("today") or dt.date.today().isoformat()
        ids = set((self.snap.get("completions") or {}).get(today, []))
        done = w.get("id") in ids
        key = (today, w.get("id"))
        if key in self.pending:
            done = self.pending[key]
        return done

    def toggle_wird(self, w, checked):
        if self._building:
            return
        self.set_wird_done(w.get("id"), bool(checked))

    def set_wird_done(self, wird_id, done):
        if not wird_id:
            return
        today = self.snap.get("today") or dt.date.today().isoformat()
        cmd = {
            "type": "setDone",
            "cmdId": uuid.uuid4().hex,
            "date": today,
            "wirdId": wird_id,
            "done": bool(done),
        }
        self.store.enqueue(cmd)
        self.pending = self.store.pending_map()
        self.sync.enqueue(cmd)
        self.refresh_all()

    def on_control_toggle(self, wird_id, done):
        self.set_wird_done(wird_id, done)

    # ------------------------------------------------------------ التحديث

    def refresh_all(self):
        snap = self.snap or {}
        total = int(snap.get("total", 0) or 0)
        done = int(snap.get("done", 0) or 0)
        remaining = int(snap.get("remaining", max(0, total - done)) or 0)
        pct = int(snap.get("percent", 0) or 0)
        flame = int(snap.get("flame", snap.get("streak", 0)) or 0)

        if total == 0:
            self.lbl_remaining.setText("لا توجد أوراد بعد")
            self.lbl_sub.setText("أضف أورادك من الهاتف وستظهر هنا")
        elif remaining == 0:
            self.lbl_remaining.setText("أتممت أوراد اليوم ✓")
            self.lbl_sub.setText(f"أنجزت {done} من {total} • 🔥 السلسلة {flame}")
        else:
            word = "ورد واحد" if remaining == 1 else ("وردان" if remaining == 2 else f"{remaining} أوراد")
            self.lbl_remaining.setText(f"بقي {word}")
            self.lbl_sub.setText(f"أنجزت {done} من {total} • 🔥 السلسلة {flame}")

        hijri = snap.get("hijri") or ""
        greg = snap.get("gregorian") or ""
        self.lbl_date.setText(" • ".join(x for x in (greg, hijri) if x))
        self.bar.setValue(max(0, min(100, pct)))

        self.rebuild_list()
        self.rebuild_stats()
        self.update_tray()

    def rebuild_list(self):
        self._building = True
        while self.list_layout.count():
            item = self.list_layout.takeAt(0)
            w = item.widget()
            if w:
                w.deleteLater()
        wirds = list(self.snap.get("wirds") or [])
        wirds.sort(key=lambda w: 0 if w.get("kind") == "quran" else 1)
        if not wirds:
            empty = QLabel("لا توجد أوراد بعد — أضفها من الهاتف.")
            empty.setStyleSheet("color:#8FAEA0;padding:20px;")
            empty.setAlignment(Qt.AlignmentFlag.AlignCenter)
            self.list_layout.addWidget(empty)
        today = self.snap.get("today") or dt.date.today().isoformat()
        for w in wirds:
            self.list_layout.addWidget(self.wird_row(w, today))
        self.list_layout.addStretch(1)
        self._building = False

    def wird_row(self, w, today):
        card = QFrame()
        card.setObjectName("row")
        h = QHBoxLayout(card)
        h.setContentsMargins(14, 12, 14, 12)
        h.setSpacing(10)

        box = QCheckBox()
        box.setChecked(self.effective_done(w))
        box.stateChanged.connect(lambda st, ww=w: self.toggle_wird(ww, st == Qt.CheckState.Checked.value))
        h.addWidget(box, 0, Qt.AlignmentFlag.AlignTop)

        texts = QVBoxLayout()
        texts.setSpacing(3)
        name = QLabel(str(w.get("name") or "ورد"))
        f = QFont()
        f.setPointSize(12)
        f.setBold(True)
        name.setFont(f)
        texts.addWidget(name)

        if w.get("kind") == "quran":
            mode = "حفظ" if w.get("quranMode") == "hifz" else "قراءة"
            sub = f"ورد القرآن • {mode} • {int(w.get('pagesPerDay') or 0)} صفحات يوميًا\n{quran_range(w, today)}"
        else:
            sub = f"العدد المطلوب: {int(w.get('count') or 1)} مرة"
        s = QLabel(sub)
        s.setWordWrap(True)
        s.setStyleSheet("color:#9DB8AA;font-size:11px;")
        texts.addWidget(s)

        key = (today, w.get("id"))
        if key in self.pending:
            p = QLabel("⏳ في الانتظار — سيُطبّق عند عودة الاتصال")
            p.setStyleSheet("color:#F0D48A;font-size:10px;")
            texts.addWidget(p)
        h.addLayout(texts, 1)
        return card

    def rebuild_stats(self):
        self._building = True
        while self.stats_layout.count():
            item = self.stats_layout.takeAt(0)
            w = item.widget()
            if w:
                w.deleteLater()

        snap = self.snap or {}
        wirds = list(snap.get("wirds") or [])
        comp = snap.get("completions") or {}
        try:
            today = dt.date.fromisoformat(snap.get("today"))
        except Exception:
            today = dt.date.today()

        total_done = 0
        total_pages = 0
        rows = []
        for i in range(6, -1, -1):
            d = today - dt.timedelta(days=i)
            ids = set(comp.get(d.isoformat(), []))
            done = sum(1 for w in wirds if w.get("id") in ids)
            pages = sum(int(w.get("pagesPerDay") or 0)
                        for w in wirds
                        if w.get("id") in ids and w.get("kind") == "quran")
            total_done += done
            total_pages += pages
            rows.append((d, done, pages))

        self.stats_summary.setText(
            f"أنجزت {total_done} وردًا • قرأت {total_pages} صفحة قرآن" if wirds
            else "لا توجد بيانات بعد")

        for d, done, pages in rows:
            card = QFrame()
            card.setObjectName("row")
            h = QHBoxLayout(card)
            h.setContentsMargins(14, 10, 14, 10)
            h.setSpacing(10)
            day = QLabel(f"{WEEK[d.weekday()]} {d.day} {MONTH[d.month-1]}")
            day.setStyleSheet("font-size:11.5px;")
            h.addWidget(day, 1)
            val = QLabel(f"{done}/{len(wirds)}" + (f" • {pages} ص" if pages else ""))
            val.setStyleSheet("color:#9FE3BF;font-size:11px;font-weight:bold;")
            h.addWidget(val)
            bar = QProgressBar()
            bar.setRange(0, max(1, len(wirds)))
            bar.setValue(done)
            bar.setTextVisible(False)
            bar.setFixedWidth(110)
            bar.setFixedHeight(8)
            h.addWidget(bar)
            self.stats_layout.addWidget(card)
        self.stats_layout.addStretch(1)
        self._building = False

    def update_pair_tab(self):
        paired = bool(self.cfg["paired"])
        if paired:
            self.qr_label.hide()
            self.code_label.hide()
            self.btn_refresh_qr.hide()
            self.btn_unpair.show()
            self.pair_hint.setText(
                "الهاتف مرتبط. أي تعديل من الكمبيوتر يُطبَّق على الهاتف فورًا، "
                "وأي تعديل على الهاتف يظهر هنا فورًا.")
            self.target_label.setText(
                f"الهاتف: {self.cfg['phone_name'] or 'وردي'} — {self.cfg['phone_host']}:{self.cfg['phone_port']}")
            self.pair_status.setText("✓ جاهز للمزامنة")
            self.pair_card.setStyleSheet("QFrame#card{background:#143224;border-radius:16px;}")
        else:
            self.qr_label.show()
            self.code_label.show()
            self.btn_refresh_qr.show()
            self.btn_unpair.hide()
            self.pair_card.setStyleSheet("")
            code = str(self.cfg["code"])
            self.code_label.setText(f"{code[:3]} {code[3:]}")
            ip = lan_ip()
            self.target_label.setText(
                f"عنوان الكمبيوتر على الشبكة: {ip}:{PAIR_PORT}\n"
                f"اسم الجهاز: {self.cfg['desktop_name']}")
            uri = (f"wirdi://pair?h={ip}&p={PAIR_PORT}&c={code}"
                   f"&n={urllib.parse.quote(str(self.cfg['desktop_name']))}")
            pix = qr_pixmap(uri)
            if pix:
                self.qr_label.setPixmap(pix)
                self.pair_status.setText("افتح الهاتف وامسح الرمز")
            else:
                self.qr_label.setText("مولّد QR غير متوفر — استخدم الرمز والأرقام، "
                                      "أو ثبّت qrencode-libs")
                self.qr_label.setWordWrap(True)
                self.qr_label.setFixedSize(320, 120)
                self.pair_status.setText("أدخل الرمز في الهاتف بعد «ابحث عن الكمبيوتر»")

    def rotate_code(self):
        if self.cfg["paired"]:
            return
        self.cfg["code"] = new_code()
        self.cfg.save()
        self.update_pair_tab()

    def unpair(self):
        self.cfg["paired"] = False
        self.cfg["token"] = ""
        self.cfg["phone_host"] = ""
        self.cfg["phone_name"] = ""
        self.cfg["phone_id"] = ""
        self.cfg["code"] = new_code()
        self.cfg.save()
        self.snap = {}
        self.update_pair_tab()
        self.refresh_all()
        self.on_status("waiting")
        notify(self.cfg, "وردي", "تم فصل الهاتف. يمكنك ربطه من جديد بمسح رمز QR.",
               self._icon_path)

    def toggle_notify(self):
        self.cfg["notify"] = bool(self.chk_notify.isChecked())
        self.cfg.save()

    # ------------------------------------------------------------ الإشعارات

    def notification_text(self):
        snap = self.snap or {}
        remaining = int(snap.get("remaining", 0) or 0)
        flame = int(snap.get("flame", snap.get("streak", 0)) or 0)
        if remaining <= 0:
            return f"أتممت أوراد اليوم • 🔥 السلسلة {flame}"
        word = "ورد واحد" if remaining == 1 else ("وردان" if remaining == 2 else f"{remaining} أوراد")
        return f"بقي {word} • 🔥 السلسلة {flame}"

    def check_notifications(self):
        snap = self.snap or {}
        if not snap or not self.cfg["notify"]:
            return
        today = snap.get("today") or dt.date.today().isoformat()
        remaining = int(snap.get("remaining", 0) or 0)
        now = dt.datetime.now()
        if remaining == 0:
            if self.cfg["last_all_done_date"] != today:
                self.cfg["last_all_done_date"] = today
                self.cfg.save()
                notify(self.cfg, "أتممت أوراد اليوم ✓",
                       self.notification_text(), self._icon_path)
        elif now.hour >= 20:
            if self.cfg["last_notify_date"] != today:
                self.cfg["last_notify_date"] = today
                self.cfg.save()
                notify(self.cfg, "وردي — تذكير", self.notification_text(), self._icon_path)

    def tick(self):
        self.check_notifications()
        self.update_tray()
        if self._last_status == "waiting" and self.cfg["paired"]:
            pass

    # ------------------------------------------------------------ الأيقونة

    def update_tray(self):
        snap = self.snap or {}
        total = int(snap.get("total", 0) or 0)
        remaining = int(snap.get("remaining", 0) or 0)
        flame = int(snap.get("flame", snap.get("streak", 0)) or 0)
        pm = QPixmap(64, 64)
        pm.fill(Qt.GlobalColor.transparent)
        p = QPainter(pm)
        p.setRenderHint(QPainter.RenderHint.Antialiasing)
        p.setPen(Qt.PenStyle.NoPen)
        p.setBrush(QColor("#1A7D4D"))
        p.drawEllipse(2, 2, 60, 60)
        p.setPen(QColor("#FFFFFF"))
        f = QFont()
        f.setPixelSize(30)
        f.setBold(True)
        p.setFont(f)
        if total == 0:
            txt = "و"
        elif remaining == 0:
            txt = "✓"
        else:
            txt = str(remaining)
        p.drawText(pm.rect(), Qt.AlignmentFlag.AlignCenter, txt)
        p.end()
        icon = QIcon(pm)
        try:
            pm.save(str(self._icon_path), "PNG")
        except Exception:
            pass
        if getattr(self, "tray", None):
            self.tray.setIcon(icon)
            self.tray.setToolTip("وردي — " + self.notification_text())
        self.setWindowIcon(icon)

    # ------------------------------------------------------------ التبويبات

    def on_tray(self, reason):
        if reason == QSystemTrayIcon.ActivationReason.Trigger:
            self.show_window()

    def show_window(self):
        self.showNormal()
        self.raise_()
        self.activateWindow()

    def closeEvent(self, event):
        if getattr(self, "tray", None) and self.tray.isVisible():
            event.ignore()
            self.hide()
        else:
            event.accept()

    def quit_app(self):
        try:
            self.pairing.stop()
            self.sync.stop()
            self.ctl.stop()
        except Exception:
            pass
        QApplication.quit()


def main():
    app = QApplication(sys.argv)
    app.setApplicationName("وردي")
    app.setApplicationDisplayName("وردي")
    app.setQuitOnLastWindowClosed(False)

    # إعدادات الخط العربي الافتراضي
    try:
        from PyQt6.QtGui import QFontDatabase
        for fam in ("Noto Sans Arabic", "Cairo", "Amiri", "DejaVu Sans"):
            if fam in QFontDatabase.families():
                app.setFont(QFont(fam, 10))
                break
    except Exception:
        pass

    cfg = Config()
    store = Store()

    win = MainWindow(cfg, store)
    win.start_services()

    # إذا لم يكن مرتبطًا، افتح نافذة الربط تلقائيًا
    if not cfg["paired"]:
        win.show()
    else:
        win.show()

    log("desktop started")
    sys.exit(app.exec())


if __name__ == "__main__":
    try:
        main()
    except Exception:
        log(traceback.format_exc())
        traceback.print_exc()
        sys.exit(1)
