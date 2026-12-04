#!/usr/bin/env bash
# تثبيت رفيق وردي على سطح المكتب: خدمة خفيفة، أداة تحكّم، وبلازميد KDE.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
DATA="$HOME/.local/share/wirdi-desktop"
BIN="$HOME/.local/bin"
APPS="$HOME/.local/share/applications"
AUTOSTART="$HOME/.config/autostart"

mkdir -p "$DATA" "$BIN" "$APPS" "$AUTOSTART"

cp "$HERE/wirdi_daemon.py" "$DATA/wirdi_daemon.py"
cp "$HERE/wirdi_ctl.py" "$DATA/wirdi_ctl.py"
cp "$HERE/reorder_panel.py" "$DATA/reorder_panel.py"
chmod 0644 "$DATA/wirdi_daemon.py" "$DATA/wirdi_ctl.py" "$DATA/reorder_panel.py"

# إزالة بقايا النسخة القديمة (رمز QR وصفحة الاقتران والواجهة الثقيلة)
rm -f "$DATA/pair.png" "$DATA/wirdi_desktop.py"

# ---------------------------------------------------------------- أوامر التشغيل

cat > "$DATA/wirdi-ctl" <<EOF
#!/usr/bin/env bash
exec /usr/bin/python3 "$DATA/wirdi_ctl.py" "\$@"
EOF
chmod +x "$DATA/wirdi-ctl"

cat > "$DATA/wirdi-daemon" <<EOF
#!/usr/bin/env bash
# يشغّل الخدمة إن لم تكن تعمل مسبقًا.
SOCK="\${XDG_RUNTIME_DIR:-/tmp}/wirdi-desktop/control.sock"
if [ -S "\$SOCK" ]; then
  out="\$(/usr/bin/python3 "$DATA/wirdi_ctl.py" status 2>/dev/null || true)"
  case "\$out" in
    *'"daemon": false'*) ;;
    *'"ok": true'*) exit 0 ;;
  esac
fi
exec /usr/bin/python3 "$DATA/wirdi_daemon.py" "\$@"
EOF
chmod +x "$DATA/wirdi-daemon"

# إظهار رمز الاقتران (بعد تشغيل الخدمة)
cat > "$DATA/wirdi-pair" <<EOF
#!/usr/bin/env bash
"$DATA/wirdi-daemon" >/dev/null 2>&1 &
for i in \$(seq 1 30); do
  sleep 0.2
  code="\$(/usr/bin/python3 "$DATA/wirdi_ctl.py" status 2>/dev/null \\
    | /usr/bin/python3 -c 'import json,sys;print(json.load(sys.stdin).get("pairing_code",""))' 2>/dev/null)"
  if [ -n "\$code" ]; then
    text="افتح وردي على الهاتف ← الإعدادات ← المزامنة مع الكمبيوتر ← ربط الكمبيوتر، ثم أدخل الرمز: \$code"
    command -v notify-send >/dev/null 2>&1 \\
      && notify-send -a "وردي" -i view-calendar-tasks "وردي — رمز الاقتران" "\$text"
    echo "\$text"
    exit 0
  fi
done
exit 1
EOF
chmod +x "$DATA/wirdi-pair"

ln -sf "$DATA/wirdi-ctl" "$BIN/wirdi-ctl"
ln -sf "$DATA/wirdi-daemon" "$BIN/wirdi-daemon"
ln -sf "$DATA/wirdi-pair" "$BIN/wirdi-pair"

# إزالة أوامر النسخة القديمة ذات الواجهة الثقيلة
rm -f "$BIN/wirdi-desktop" "$DATA/wirdi-desktop"

# ---------------------------------------------------------------- مدخل التطبيقات

cat > "$APPS/wirdi.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=وردي
Name[en]=Wirdi
Comment=ربط الهاتف ومتابعة الأوراد من سطح المكتب
Comment[en]=Pair your phone and follow your daily awrad
Exec=$DATA/wirdi-pair
Icon=view-calendar-tasks
Terminal=false
Categories=Utility;
StartupNotify=false
EOF

# ---------------------------------------------------------------- التشغيل التلقائي
# إزالة تشغيل النسخة القديمة ذات الواجهة الثقيلة.
rm -f "$AUTOSTART/wirdi-desktop.desktop" "$AUTOSTART/wirdi.desktop"

cat > "$AUTOSTART/wirdi-daemon.desktop" <<EOF
[Desktop Entry]
Type=Application
Name=وردي — الخدمة
Comment=مزامنة محلية مع الهاتف في الخلفية
Exec=$DATA/wirdi-daemon
Icon=view-calendar-tasks
Terminal=false
NoDisplay=true
X-GNOME-Autostart-enabled=true
EOF

# ---------------------------------------------------------------- البلازميد

if kpackagetool6 --type Plasma/Applet --install "$HERE/plasmoid" >/dev/null 2>&1; then
    echo "ثُبّت البلازميد."
else
    kpackagetool6 --type Plasma/Applet --upgrade "$HERE/plasmoid" >/dev/null
    echo "حُدّث البلازميد."
fi

# إضافة الأداة إلى اللوحة إن لم تكن موجودة
QDBUS=""
for c in qdbus-qt6 qdbus6 qdbus; do
    if command -v "$c" >/dev/null 2>&1; then QDBUS="$c"; break; fi
done
if [ -n "$QDBUS" ]; then
    SCRIPT='var found=false;for(var i=0;i<panelIds.length;i++){var p=panelById(panelIds[i]);var ws=p.widgets();for(var j=0;j<ws.length;j++){if(ws[j].type==="com.wirdi.daily"){found=true;}}}if(!found&&panelIds.length>0){panelById(panelIds[0]).addWidget("com.wirdi.daily");print("added");}else{print("exists");}'
    ADD_OUT="$(timeout 15 "$QDBUS" org.kde.plasmashell /PlasmaShell org.kde.PlasmaShell.evaluateScript "$SCRIPT" 2>/dev/null || true)"
    case "$ADD_OUT" in
        *added*) echo "أُضيفت الأداة إلى اللوحة." ;;
    esac
    sleep 1
fi

# ترتيب الأداة قبل منطقة النظام كي تبقى ظاهرة ولا تدخل في قائمة الفائض
RC="$HOME/.config/plasma-org.kde.plasma.desktop-appletsrc"
if [ -f "$RC" ]; then
    set +e
    /usr/bin/python3 "$DATA/reorder_panel.py"
    REORDER_RC=$?
    set -e
    if [ "$REORDER_RC" -eq 0 ]; then
        echo "رُتّبت الأداة قبل منطقة النظام."
        systemctl --user restart plasma-plasmashell.service >/dev/null 2>&1 || true
        sleep 2
    fi
fi

kbuildsycoca6 --noincremental >/dev/null 2>&1 || true

# إعادة تشغيل الخدمة لتحديث الكود
if [ -S "${XDG_RUNTIME_DIR:-/tmp}/wirdi-desktop/control.sock" ]; then
    /usr/bin/python3 "$DATA/wirdi_ctl.py" quit >/dev/null 2>&1 || true
    sleep 0.5
fi
pkill -f "$DATA/wirdi_daemon.py" >/dev/null 2>&1 || true
sleep 0.5

# تشغيل الخدمة الآن في الخلفية
nohup "$DATA/wirdi-daemon" >/dev/null 2>&1 &
disown 2>/dev/null || true
sleep 0.6

echo
echo "تم تثبيت رفيق وردي:"
echo "  الخدمة:          $DATA/wirdi-daemon   (خفيفة، بلا نافذة)"
echo "  أداة التحكّم:    $DATA/wirdi-ctl"
echo "  فتح الاقتران:    $DATA/wirdi-pair"
echo "  الأداة:          «وردي» في اللوحة / شريط المهام"
echo "  التشغيل التلقائي: $AUTOSTART/wirdi-daemon.desktop"
