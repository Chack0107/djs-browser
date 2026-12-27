#!/usr/bin/env bash
# Lumen Browser — empaquetado.
# Genera:
#   dist/lumen-browser-<ver>-linux-x86_64.tar.gz   (portable, incluye install.sh)
#   dist/lumen-browser_<ver>_amd64.deb             (/opt/lumen-browser + /usr/bin/lumen-browser)
set -euo pipefail

ROOT="$(cd -P "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="${LUMEN_VERSION:-0.1.0}"
DIST="$ROOT/dist"
NAME="lumen-browser-$VERSION-linux-x86_64"
TARBALL="$DIST/$NAME.tar.gz"
DEB="$DIST/lumen-browser_${VERSION}_amd64.deb"

say() { printf '\033[38;5;141m==>\033[0m %s\n' "$*"; }
die() { printf 'package.sh: %s\n' "$*" >&2; exit 1; }

command -v dpkg-deb >/dev/null 2>&1 || die "se necesita dpkg-deb"
[ -x "$ROOT/runtime/gecko/firefox" ] || die "no se encontró runtime/gecko/firefox"

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

# Copia el árbol de la aplicación a $1, con la configuración ya instalada en el runtime.
stage_app() {
  local dst="$1" d
  mkdir -p "$dst"
  for d in bin chrome config newtab assets runtime; do
    cp -a "$ROOT/$d" "$dst/"
  done
  mkdir -p "$dst/runtime/gecko/distribution" "$dst/runtime/gecko/defaults/pref"
  cp -f "$ROOT/config/policies.json" "$dst/runtime/gecko/distribution/policies.json"
  cp -f "$ROOT/config/autoconfig.js" "$dst/runtime/gecko/defaults/pref/autoconfig.js"
  cp -f "$ROOT/config/lumen.cfg"     "$dst/runtime/gecko/lumen.cfg"
  chmod 755 "$dst/bin/lumen-browser"
}

mkdir -p "$DIST"

# ── Tarball portable ──
say "Construyendo $(basename "$TARBALL")"
stage_app "$WORK/tar/$NAME"
cp -a "$ROOT/install.sh" "$WORK/tar/$NAME/"
[ -f "$ROOT/README.md" ] && cp -a "$ROOT/README.md" "$WORK/tar/$NAME/"
chmod 755 "$WORK/tar/$NAME/install.sh"
tar -C "$WORK/tar" --owner=0 --group=0 --numeric-owner -czf "$TARBALL" "$NAME"

# ── Paquete .deb ──
say "Construyendo $(basename "$DEB")"
PKG="$WORK/deb"
stage_app "$PKG/opt/lumen-browser"
mkdir -p "$PKG/usr/bin" "$PKG/usr/share/applications" \
         "$PKG/usr/share/icons/hicolor/scalable/apps" "$PKG/DEBIAN"
ln -s /opt/lumen-browser/bin/lumen-browser "$PKG/usr/bin/lumen-browser"
install -m 644 "$ROOT/assets/lumen-browser.desktop" "$PKG/usr/share/applications/lumen-browser.desktop"
install -m 644 "$ROOT/assets/lumen-browser.svg" "$PKG/usr/share/icons/hicolor/scalable/apps/lumen-browser.svg"

INSTALLED_KB="$(du -sk "$PKG" | cut -f1)"
cat > "$PKG/DEBIAN/control" <<EOF
Package: lumen-browser
Version: $VERSION
Section: web
Priority: optional
Architecture: amd64
Maintainer: Lumen <lumen@localhost>
Installed-Size: $INSTALLED_KB
Depends: libc6, libgtk-3-0, libasound2 | libasound2t64, libx11-xcb1
Recommends: ffmpeg | libavcodec-extra
Provides: www-browser
Description: Lumen — navegador web ultraligero para Linux (Gecko)
 Navegador independiente basado en un runtime Gecko empaquetado, con interfaz
 oscura de cristal esmerilado, ajustes agresivos de RAM/CPU, bloqueo estricto
 de rastreadores y DRM Widevine listo para usar.
EOF

cat > "$PKG/DEBIAN/postinst" <<'EOF'
#!/bin/sh
set -e
if [ "$1" = "configure" ]; then
  command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database -q /usr/share/applications || true
  command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -q -t /usr/share/icons/hicolor || true
fi
exit 0
EOF
cp "$PKG/DEBIAN/postinst" "$PKG/DEBIAN/postrm"
sed -i 's/if \[ "\$1" = "configure" \]; then/if [ "$1" = "remove" ] || [ "$1" = "purge" ]; then/' "$PKG/DEBIAN/postrm"
chmod 755 "$PKG/DEBIAN/postinst" "$PKG/DEBIAN/postrm"

dpkg-deb --root-owner-group --build "$PKG" "$DEB" >/dev/null

say "Paquetes listos:"
ls -lh "$TARBALL" "$DEB" | awk '{print "    " $5 "  " $NF}'
