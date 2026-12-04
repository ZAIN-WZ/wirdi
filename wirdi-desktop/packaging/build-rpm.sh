#!/usr/bin/env bash
# بناء حزمة RPM لرفيق وردي على سطح المكتب.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
SRC="$(cd "$HERE/.." && pwd)"
VERSION="$(awk '/^Version:/{print $2; exit}' "$HERE/wirdi-desktop.spec")"
NAME="wirdi-desktop"
TOPDIR="${RPMBUILD:-$HOME/rpmbuild}"
STAGE="$TOPDIR/SOURCES/$NAME-$VERSION"

command -v rpmbuild >/dev/null 2>&1 || {
    echo "rpmbuild غير مثبّت. ثبّته عبر: sudo dnf install rpm-build" >&2
    exit 1
}

rm -rf "$STAGE"
mkdir -p "$STAGE" "$TOPDIR/SPECS" "$TOPDIR/SOURCES" "$TOPDIR/BUILD" \
         "$TOPDIR/BUILDROOT" "$TOPDIR/RPMS" "$TOPDIR/SRPMS"

# ملفات المشروع
install -m0644 "$SRC/wirdi_daemon.py" "$STAGE/wirdi_daemon.py"
install -m0644 "$SRC/wirdi_ctl.py" "$STAGE/wirdi_ctl.py"
install -m0644 "$SRC/reorder_panel.py" "$STAGE/reorder_panel.py"
install -m0644 "$SRC/README.md" "$STAGE/README.md"
install -m0755 "$SRC/install.sh" "$STAGE/install.sh"
install -m0644 "$SRC/../LICENSE" "$STAGE/LICENSE"
cp -a "$SRC/plasmoid" "$STAGE/plasmoid"
cp -a "$HERE" "$STAGE/packaging"
rm -rf "$STAGE/packaging/__pycache__"
# لا نضع نسخة الحزمة داخل الحزمة نفسها
rm -rf "$STAGE/packaging/$NAME-$VERSION" "$STAGE/packaging"/*.rpm

tar -C "$TOPDIR/SOURCES" -czf "$TOPDIR/SOURCES/$NAME-$VERSION.tar.gz" \
    "$NAME-$VERSION"

install -m0644 "$HERE/$NAME.spec" "$TOPDIR/SPECS/$NAME.spec"

# إزالة حزم قديمة بالاسم نفسه كي لا تختلط بالنسخة الجديدة
rm -f "$TOPDIR/RPMS/noarch/$NAME-$VERSION-"*.rpm

rpmbuild -ba --define "_topdir $TOPDIR" "$TOPDIR/SPECS/$NAME.spec"

DIST="$SRC/../dist"
mkdir -p "$DIST"
cp -f "$TOPDIR/RPMS/noarch/$NAME-$VERSION-1.noarch.rpm" "$DIST/"
cp -f "$TOPDIR/SOURCES/$NAME-$VERSION.tar.gz" "$DIST/"

echo
echo "الملفات الجاهزة:"
find "$DIST" -maxdepth 1 \( -name "$NAME-$VERSION-*.rpm" -o -name "$NAME-$VERSION.tar.gz" \) \
    -printf '  %p\n'
