#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يضع أداة وردي في لوحة KDE قبل منطقة النظام كي تبقى ظاهرة.

يعيد 0 إذا غيّر الترتيب، و3 إذا لم يحتج تغييرًا، و2 إذا لم يجد الأداة.
"""

import configparser
import os
import re
import subprocess
import sys

RC = os.path.expanduser("~/.config/plasma-org.kde.plasma.desktop-appletsrc")

cp = configparser.RawConfigParser(strict=False, interpolation=None)
try:
    cp.read(RC, encoding="utf-8")
except Exception as e:
    print(f"تعذّر قراءة إعدادات اللوحة: {e}", file=sys.stderr)
    sys.exit(2)

wid = panel = None
by_panel = {}

for sec in cp.sections():
    m = re.match(r"^Containments\]\[(\d+)\]\[Applets\]\[(\d+)$", sec)
    if not m:
        continue
    pid, aid = m.group(1), m.group(2)
    plugin = cp.get(sec, "plugin", fallback="")
    by_panel.setdefault(pid, {})[plugin] = aid
    if plugin == "com.wirdi.daily":
        wid, panel = aid, pid

if not wid or not panel:
    sys.exit(2)

plugins = by_panel.get(panel, {})
tray = plugins.get("org.kde.plasma.systemtray")
clock = plugins.get("org.kde.plasma.digitalclock")
tasks = plugins.get("org.kde.plasma.icontasks")

gen = f"Containments][{panel}][General"
order = cp.get(gen, "AppletOrder", fallback="")
items = [x for x in order.split(";") if x]

if wid in items:
    items.remove(wid)
# القائمة مرتّبة من يمين اللوحة إلى يسارها؛ نضع الأداة بعد منطقة النظام
# كي تظهر بينها وبين الساعة/الأذان لا خارج الشاشة.
if tray and tray in items:
    items.insert(items.index(tray) + 1, wid)
elif clock and clock in items:
    items.insert(items.index(clock), wid)
elif tasks and tasks in items:
    items.insert(items.index(tasks) + 1, wid)
else:
    items.append(wid)

new = ";".join(items)
if new == order:
    sys.exit(3)

subprocess.run([
    "kwriteconfig6", "--file", "plasma-org.kde.plasma.desktop-appletsrc",
    "--group", "Containments", "--group", panel, "--group", "General",
    "--key", "AppletOrder", new,
], check=False)
print(f"AppletOrder={new}")
sys.exit(0)
