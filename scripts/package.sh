#!/usr/bin/env bash
# DJS Browser — empaquetado.
# Genera:
#   dist/djs-browser-<ver>-linux-x86_64.tar.gz   (portable, incluye install.sh)
#   dist/djs-browser_<ver>_amd64.deb             (/opt/djs-browser + /usr/bin/djs-browser)
#   dist/djs-browser-<ver>-1.x86_64.rpm          (lo mismo, para Fedora)
# Uso: scripts/package.sh [tar] [deb] [rpm]      (sin argumentos: los tres)
set -euo pipefail

ROOT="$(cd -P "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION="${DJS_VERSION:-0.2.1}"
WANT=" ${*:-tar deb rpm} "
DIST="$ROOT/dist"
NAME="djs-browser-$VERSION-linux-x86_64"
TARBALL="$DIST/$NAME.tar.gz"
DEB="$DIST/djs-browser_${VERSION}_amd64.deb"
RPM="$DIST/djs-browser-$VERSION-1.x86_64.rpm"
MADE=()

say() { printf '\033[38;5;141m==>\033[0m %s\n' "$*"; }
die() { printf 'package.sh: %s\n' "$*" >&2; exit 1; }

want() { [[ "$WANT" == *" $1 "* ]]; }
want deb && { command -v dpkg-deb >/dev/null 2>&1 || die "se necesita dpkg-deb"; }
want rpm && { command -v rpmbuild >/dev/null 2>&1 || die "se necesita rpmbuild"; }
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
  cp -f "$ROOT/config/djs.cfg"     "$dst/runtime/gecko/djs.cfg"
  chmod 755 "$dst/bin/djs-browser"
}

mkdir -p "$DIST"

# ── Tarball portable ──
if want tar; then
say "Construyendo $(basename "$TARBALL")"
stage_app "$WORK/tar/$NAME"
cp -a "$ROOT/install.sh" "$WORK/tar/$NAME/"
[ -f "$ROOT/README.md" ] && cp -a "$ROOT/README.md" "$WORK/tar/$NAME/"
chmod 755 "$WORK/tar/$NAME/install.sh"
tar -C "$WORK/tar" --owner=0 --group=0 --numeric-owner -czf "$TARBALL" "$NAME"
MADE+=("$TARBALL")
fi

# Árbol común de .deb y .rpm en $1.
stage_system() {
local PKG="$1"
stage_app "$PKG/opt/djs-browser"
mkdir -p "$PKG/usr/bin" "$PKG/usr/share/applications" "$PKG/usr/share/icons/hicolor/scalable/apps"
ln -s /opt/djs-browser/bin/djs-browser "$PKG/usr/bin/djs-browser"
install -m 644 "$ROOT/assets/djs-browser.desktop" "$PKG/usr/share/applications/djs-browser.desktop"
install -m 644 "$ROOT/assets/djs-browser.svg" "$PKG/usr/share/icons/hicolor/scalable/apps/djs-browser.svg"
}

# ── Paquete .deb ──
if want deb; then
say "Construyendo $(basename "$DEB")"
PKG="$WORK/deb"
stage_system "$PKG"
mkdir -p "$PKG/DEBIAN"

INSTALLED_KB="$(du -sk "$PKG" | cut -f1)"
cat > "$PKG/DEBIAN/control" <<EOF
Package: djs-browser
Version: $VERSION
Section: web
Priority: optional
Architecture: amd64
Maintainer: DJS Studios <djs@localhost>
Installed-Size: $INSTALLED_KB
Depends: libc6, libgtk-3-0, libasound2 | libasound2t64, libx11-xcb1
Recommends: ffmpeg | libavcodec-extra
Provides: www-browser
Description: DJS Browser — navegador web ultraligero para Linux (Gecko)
 Navegador independiente basado en un runtime Gecko empaquetado, con interfaz
 oscura, lisa y de líneas finas, ajustes agresivos de RAM/CPU, bloqueo estricto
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
MADE+=("$DEB")
fi

# ── Paquete .rpm ──
if want rpm; then
say "Construyendo $(basename "$RPM")"
stage_system "$WORK/rpm"
# Sin AutoReqProv: las bibliotecas que trae Gecko (NSS, SQLite…) no deben anunciarse al sistema.
cat > "$WORK/djs.spec" <<EOF
Name: djs-browser
Version: $VERSION
Release: 1
Summary: DJS Browser, navegador web liviano (Gecko)
License: MIT AND MPL-2.0
AutoReqProv: no
Requires: bash, coreutils, glibc, libstdc++, gtk3, alsa-lib, dbus-libs, libX11, libX11-xcb, libXtst, pciutils-libs
Recommends: libavcodec-free
%description
Navegador independiente sobre un motor Gecko empaquetado, con inicio
personalizable, bloqueo de rastreadores y ajustes para gastar poca memoria.
%install
cp -a "$WORK/rpm/." "%{buildroot}/"
%files
%defattr(-,root,root,-)
/opt/djs-browser
/usr/bin/djs-browser
/usr/share/applications/djs-browser.desktop
/usr/share/icons/hicolor/scalable/apps/djs-browser.svg
EOF
rpmbuild -bb --quiet --target x86_64 --define "_topdir $WORK/rb" --define "_rpmdir $DIST" \
  --define '_rpmfilename %%{NAME}-%%{VERSION}-%%{RELEASE}.%%{ARCH}.rpm' --define '_binary_payload w12T0.zstdio' \
  --define 'debug_package %{nil}' --define '__os_install_post %{nil}' --define '_build_id_links none' "$WORK/djs.spec"
MADE+=("$RPM")
fi

say "Paquetes listos:"
ls -lh "${MADE[@]}" | awk '{print "    " $5 "  " $NF}'
