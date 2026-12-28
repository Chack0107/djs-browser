#!/usr/bin/env bash
# DJS Browser — instalador para el usuario actual (sin root).
#
#   ~/.local/share/djs-browser/          aplicación + runtime Gecko
#   ~/.local/bin/djs-browser             symlink al lanzador
#   ~/.local/share/icons/hicolor/scalable/apps/djs-browser.svg
#   ~/.local/share/applications/djs-browser.desktop
#
# Uso: ./install.sh [--uninstall]
# El perfil del usuario (~/.config/djs-browser) nunca se toca.
set -euo pipefail

SRC="$(cd -P "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DATA_HOME="${XDG_DATA_HOME:-$HOME/.local/share}"
APP_DIR="${DJS_INSTALL_DIR:-$DATA_HOME/djs-browser}"
BIN_DIR="${DJS_BIN_DIR:-$HOME/.local/bin}"
ICON_DIR="$DATA_HOME/icons/hicolor/scalable/apps"
DESKTOP_DIR="$DATA_HOME/applications"

say() { printf '\033[38;5;141m==>\033[0m %s\n' "$*"; }
die() { printf 'install.sh: %s\n' "$*" >&2; exit 1; }

refresh_caches() {
  command -v update-desktop-database >/dev/null 2>&1 && update-desktop-database -q "$DESKTOP_DIR" 2>/dev/null || true
  command -v gtk-update-icon-cache >/dev/null 2>&1 && gtk-update-icon-cache -q -t "$DATA_HOME/icons/hicolor" 2>/dev/null || true
}

if [ "${1:-}" = "--uninstall" ]; then
  say "Desinstalando DJS Browser…"
  [ -L "$BIN_DIR/djs-browser" ] && rm -f "$BIN_DIR/djs-browser"
  rm -f "$ICON_DIR/djs-browser.svg" "$DESKTOP_DIR/djs-browser.desktop"
  [ -d "$APP_DIR" ] && rm -rf "$APP_DIR"
  refresh_caches
  say "Listo. Tu perfil en ~/.config/djs-browser se conservó."
  exit 0
fi

# ── Comprobaciones ──
for f in bin/djs-browser chrome/userChrome.css chrome/userContent.css \
         config/djs-perf.js config/policies.json config/autoconfig.js config/djs.cfg \
         newtab/index.html assets/djs-browser.svg assets/djs-browser.desktop; do
  [ -f "$SRC/$f" ] || die "falta $f en $SRC"
done
[ -x "$SRC/runtime/gecko/firefox" ] || die "no se encontró el runtime Gecko en $SRC/runtime/gecko"
case "$APP_DIR" in "$SRC"|"$SRC"/*) die "el destino no puede estar dentro del repositorio";; esac

# ── Copia en un directorio temporal y reemplazo atómico ──
say "Instalando en $APP_DIR"
mkdir -p "$(dirname "$APP_DIR")"
STAGE="$(mktemp -d "$APP_DIR.new.XXXXXX")"
trap 'rm -rf "$STAGE"' EXIT
for d in bin chrome config newtab assets runtime; do
  cp -a "$SRC/$d" "$STAGE/"
done
mkdir -p "$STAGE/runtime/gecko/distribution" "$STAGE/runtime/gecko/defaults/pref"
cp -f "$SRC/config/policies.json" "$STAGE/runtime/gecko/distribution/policies.json"
cp -f "$SRC/config/autoconfig.js" "$STAGE/runtime/gecko/defaults/pref/autoconfig.js"
cp -f "$SRC/config/djs.cfg"     "$STAGE/runtime/gecko/djs.cfg"
chmod 755 "$STAGE/bin/djs-browser" "$STAGE/bin/djs-actualizar"
# De dónde salió esta copia, para la actualización automática.
if command -v git >/dev/null 2>&1 && git -C "$SRC" rev-parse -q --verify HEAD >/dev/null 2>&1; then
  printf '%s\n' "$SRC" > "$STAGE/origen"
  git -C "$SRC" rev-parse HEAD > "$STAGE/commit"
fi

if [ -e "$APP_DIR" ]; then
  OLD="$APP_DIR.old.$$"
  mv "$APP_DIR" "$OLD"
  mv "$STAGE" "$APP_DIR"
  rm -rf "$OLD"
else
  mv "$STAGE" "$APP_DIR"
fi
trap - EXIT

# ── Lanzador, icono y entrada de escritorio ──
mkdir -p "$BIN_DIR" "$ICON_DIR" "$DESKTOP_DIR"
ln -sfn "$APP_DIR/bin/djs-browser" "$BIN_DIR/djs-browser"
install -m 644 "$SRC/assets/djs-browser.svg" "$ICON_DIR/djs-browser.svg"
# Exec con ruta absoluta: funciona aunque ~/.local/bin no esté en el PATH de la sesión gráfica.
sed "s|^Exec=djs-browser|Exec=$BIN_DIR/djs-browser|" \
  "$SRC/assets/djs-browser.desktop" > "$DESKTOP_DIR/djs-browser.desktop"
chmod 644 "$DESKTOP_DIR/djs-browser.desktop"
refresh_caches

say "DJS Browser instalado."
echo "    Lanzador: $BIN_DIR/djs-browser"
case ":$PATH:" in
  *":$BIN_DIR:"*) ;;
  *) echo "    Aviso: $BIN_DIR no está en tu PATH; añádelo a ~/.profile para usar 'djs-browser'." ;;
esac
echo "    Para hacerlo navegador predeterminado: xdg-settings set default-web-browser djs-browser.desktop"
