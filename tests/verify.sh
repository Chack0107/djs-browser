#!/usr/bin/env bash
# DJS Browser — suite de verificación.  Uso: bash tests/verify.sh
set -uo pipefail

ROOT="$(cd -P "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

PASS=0; FAIL=0
ok()   { PASS=$((PASS + 1)); printf '  \033[32m✓\033[0m %s\n' "$1"; }
bad()  { FAIL=$((FAIL + 1)); printf '  \033[31m✗\033[0m %s\n' "$1"; }
check() { local d="$1"; shift; if "$@" >/dev/null 2>&1; then ok "$d"; else bad "$d"; fi; }
section() { printf '\n\033[38;5;141m▸ %s\033[0m\n' "$1"; }

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

# ───────────────────────── 1. Preferencias ─────────────────────────
section "1. config/djs-perf.js — preferencias requeridas"
PERF="config/djs-perf.js"
# nombre|valor exacto (tal como aparece en user_pref(..., VALOR))
REQUIRED_PREFS='
toolkit.legacyUserProfileCustomizations.stylesheets|true
sidebar.revamp|true
sidebar.verticalTabs|false
sidebar.position_start|true
sidebar.visibility|"always-show"
ui.systemUsesDarkTheme|1
layout.css.prefers-color-scheme.content-override|0
extensions.activeThemeID|"firefox-compact-dark@mozilla.org"
browser.theme.content-theme|0
browser.theme.toolbar-theme|0
browser.startup.page|1
browser.startup.homepage|"__DJS_NEWTAB_URL__"
browser.startup.firstrunSkipsHomepage|false
browser.aboutwelcome.enabled|false
trailhead.firstrun.didSeeAboutWelcome|true
startup.homepage_welcome_url|""
startup.homepage_welcome_url.additional|""
startup.homepage_override_url|""
browser.shell.checkDefaultBrowser|false
browser.tabs.inTitlebar|1
browser.uidensity|1
toolkit.telemetry.enabled|false
toolkit.telemetry.unified|false
toolkit.telemetry.archive.enabled|false
datareporting.healthreport.uploadEnabled|false
datareporting.policy.dataSubmissionEnabled|false
app.normandy.enabled|false
app.shield.optoutstudies.enabled|false
extensions.pocket.enabled|false
browser.newtabpage.activity-stream.feeds.telemetry|false
browser.newtabpage.activity-stream.telemetry|false
browser.newtabpage.activity-stream.showSponsored|false
browser.newtabpage.activity-stream.showSponsoredTopSites|false
browser.ping-centre.telemetry|false
browser.urlbar.suggest.quicksuggest.sponsored|false
breakpad.reportURL|""
browser.tabs.crashReporting.sendReport|false
network.http.speculative-parallel-limit|0
network.prefetch-next|false
network.dns.disablePrefetch|true
captivedetect.canonicalURL|""
network.captive-portal-service.enabled|false
app.update.auto|false
dom.ipc.processCount|2
dom.ipc.processCount.webIsolated|1
fission.webContentIsolationStrategy|1
browser.sessionhistory.max_total_viewers|0
browser.sessionhistory.max_entries|15
browser.cache.memory.enable|true
browser.cache.memory.capacity|65536
browser.cache.disk.enable|true
browser.cache.disk.capacity|262144
javascript.options.mem.high_water_mark|64
javascript.options.mem.gc_incremental|true
memory.free_dirty_pages|true
browser.tabs.unloadOnLowMemory|true
browser.tabs.min_inactive_duration_before_unload|300000
browser.sessionstore.restore_on_demand|true
browser.sessionstore.restore_pinned_tabs_on_demand|true
gfx.webrender.all|true
media.ffmpeg.vaapi.enabled|true
media.hardware-video-decoding.enabled|true
widget.use-xdg-desktop-portal.file-picker|1
media.eme.enabled|true
media.gmp-widevinecdm.enabled|true
media.gmp-widevinecdm.visible|true
media.gmp-widevinecdm.autoupdate|true
browser.contentblocking.category|"strict"
privacy.trackingprotection.enabled|true
privacy.trackingprotection.socialtracking.enabled|true
privacy.trackingprotection.cryptomining.enabled|true
privacy.trackingprotection.fingerprinting.enabled|true
'
if [ -s "$PERF" ]; then
  n=0; missing=()
  while IFS='|' read -r name value; do
    [ -n "$name" ] || continue
    n=$((n + 1))
    # Coincidencia literal de la línea user_pref("name", value);
    if ! grep -qxF "user_pref(\"$name\", $value);" "$PERF"; then
      missing+=("$name = $value")
    fi
  done <<< "$REQUIRED_PREFS"
  if [ ${#missing[@]} -eq 0 ]; then
    ok "las $n preferencias requeridas están presentes con su valor exacto"
  else
    for m in "${missing[@]}"; do bad "falta o difiere: $m"; done
  fi
  # Cada pref debe declararse una sola vez (evita que una posterior la anule).
  dups="$(grep -oE '^user_pref\("[^"]+"' "$PERF" | sort | uniq -d)"
  if [ -z "$dups" ]; then ok "sin preferencias duplicadas"; else bad "preferencias duplicadas: $dups"; fi
  bad_lines="$(grep -vE '^\s*(//.*)?$|^user_pref\("[^"]+", .+\);(\s*//.*)?$' "$PERF")"
  if [ -z "$bad_lines" ]; then ok "sintaxis user_pref válida en todas las líneas"; else bad "líneas con sintaxis inesperada: $bad_lines"; fi
else
  bad "$PERF no existe o está vacío"
fi

# ───────────────────────── 2. policies.json ─────────────────────────
section "2. config/policies.json"
if command -v python3 >/dev/null 2>&1; then
  if python3 -I - config/policies.json > "$TMP/pol.out" 2>&1 <<'PY'
import json, sys
p = json.load(open(sys.argv[1]))["policies"]
errs = []
want = {
    "DisableTelemetry": True, "DisablePocket": True, "DisableFirefoxStudies": True,
    "DisableFirefoxAccounts": True, "DisableAppUpdate": True,
    "DontCheckDefaultBrowser": True, "NoDefaultBookmarks": True,
    "OverrideFirstRunPage": "", "OverridePostUpdatePage": "",
}
for k, v in want.items():
    if p.get(k, object()) != v:
        errs.append(f"{k} != {v!r}")
ub = p.get("ExtensionSettings", {}).get("uBlock0@raymondhill.net", {})
if ub.get("installation_mode") != "normal_installed":
    errs.append("uBlock installation_mode != normal_installed")
if ub.get("install_url") != "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi":
    errs.append("uBlock install_url incorrecta")
print("\n".join(errs))
sys.exit(1 if errs else 0)
PY
  then ok "JSON válido con DisableTelemetry, DisablePocket, uBlock Origin y demás claves"
  else bad "policies.json inválido: $(tr '\n' ';' < "$TMP/pol.out")"
  fi
else
  bad "python3 no disponible para validar JSON"
fi

# ───────────────────── 3. Config instalada en runtime ─────────────────────
section "3. AutoConfig y políticas instaladas en runtime/gecko"
# El lanzador es quien las copia: se ejecuta antes de revisarlas, así la primera corrida no falla.
seed_runtime() { HOME="$TMP/pre" bin/djs-browser --seed-only --profile "$TMP/pre/perfil" >/dev/null 2>&1; }
if [ -d runtime/gecko ]; then
  echo "// copia vieja" > runtime/gecko/djs.cfg
  seed_runtime
  check "el lanzador actualiza un djs.cfg desactualizado" cmp -s config/djs.cfg runtime/gecko/djs.cfg
fi
seed_runtime
check "config/autoconfig.js carga djs.cfg" grep -q 'pref("general.config.filename", "djs.cfg");' config/autoconfig.js
check "config/autoconfig.js desactiva obscure_value" grep -q 'pref("general.config.obscure_value", 0);' config/autoconfig.js
check "la primera línea de djs.cfg es un comentario" bash -c 'head -n1 config/djs.cfg | grep -q "^//"'
check "djs.cfg fija AboutNewTab.newTabURL" grep -q 'AboutNewTab.newTabURL' config/djs.cfg
check "djs-perf.js expone djs.newtab.url" grep -qxF 'user_pref("djs.newtab.url", "__DJS_NEWTAB_URL__");' "$PERF"
if command -v node >/dev/null 2>&1; then
  cp config/djs.cfg "$TMP/djs-cfg.js"
  check "djs.cfg es JavaScript sintácticamente válido" node --check "$TMP/djs-cfg.js"
fi
for p in "config/policies.json:runtime/gecko/distribution/policies.json" \
         "config/autoconfig.js:runtime/gecko/defaults/pref/autoconfig.js" \
         "config/djs.cfg:runtime/gecko/djs.cfg"; do
  check "${p#*:} instalado e idéntico a ${p%%:*}" cmp -s "${p%%:*}" "${p#*:}"
done

# ───────────────────────── 4. Archivos de UI y marca ─────────────────────────
section "4. UI, fondos y marca"
for f in chrome/userChrome.css chrome/userContent.css newtab/index.html newtab/perfiles.html \
         newtab/wallpapers/chirripo.jpg newtab/wallpapers/arenal.jpg newtab/wallpapers/cosmica.jpg \
         assets/djs-browser.svg assets/djs-browser.desktop; do
  check "$f existe y no está vacío" test -s "$f"
done
for w in chirripo arenal cosmica; do
  check "$w.jpg es un JPEG real" bash -c "head -c3 newtab/wallpapers/$w.jpg | od -An -tx1 | grep -q 'ff d8 ff'"
  check "newtab/index.html referencia $w.jpg" grep -q "wallpapers/$w.jpg" newtab/index.html
done
check "newtab/index.html sin dependencias de red externas (src/href http)" \
  bash -c '! grep -Eiq "(src|href)=\"https?://|@import +url\\(\"?https?:|url\\(\"?https?://" newtab/index.html'
check "newtab/perfiles.html sin red (CSP default-src none)" grep -q "default-src .none." newtab/perfiles.html
check "userChrome.css usa la paleta DJS (#080A14 / #FFC93D)" bash -c 'grep -qi "#080A14" chrome/userChrome.css && grep -qi "#FFC93D" chrome/userChrome.css'
check "userContent.css viste la ventana privada" grep -q 'url-prefix("about:privatebrowsing") {' chrome/userContent.css
check "userChrome.css estiliza el riel lateral (#sidebar-main)" grep -q 'sidebar-main' chrome/userChrome.css
if command -v python3 >/dev/null 2>&1; then
  check "djs-browser.svg es XML válido" python3 -I -c 'import sys,xml.dom.minidom as m; m.parse(sys.argv[1])' assets/djs-browser.svg
fi
check "SVG lleva el logo DJS incrustado" grep -q 'href="data:image/png;base64,' assets/djs-browser.svg
check ".desktop: Name=DJS Browser" grep -qx 'Name=DJS Browser' assets/djs-browser.desktop
check ".desktop: StartupWMClass=djs-browser" grep -qx 'StartupWMClass=djs-browser' assets/djs-browser.desktop
check ".desktop: tipos MIME HTML/HTTP/HTTPS" bash -c 'm=$(grep "^MimeType=" assets/djs-browser.desktop); for t in text/html x-scheme-handler/http x-scheme-handler/https; do case "$m" in *"$t;"*) ;; *) exit 1;; esac; done'
if command -v desktop-file-validate >/dev/null 2>&1; then
  check ".desktop pasa desktop-file-validate" desktop-file-validate assets/djs-browser.desktop
fi

# ───────────────────────── 5. Lanzador ─────────────────────────
section "5. bin/djs-browser — siembra idempotente del perfil"
check "bin/djs-browser es ejecutable" test -x bin/djs-browser
check "bin/djs-browser sin errores de sintaxis" bash -n bin/djs-browser
for s in install.sh scripts/package.sh; do
  check "$s sin errores de sintaxis" bash -n "$s"
done

PROF="$TMP/perfil con espacios"
mkdir -p "$PROF"
printf 'SQLite format 3\0djs-dummy-places' > "$PROF/places.sqlite"
printf 'cookies-dummy' > "$PROF/cookies.sqlite"
printf '{"logins":[]}' > "$PROF/logins.json"
sum_before="$(cat "$PROF/places.sqlite" "$PROF/cookies.sqlite" "$PROF/logins.json" | sha256sum)"
mtime_before="$(stat -c %Y "$PROF/places.sqlite")"

run_seed() { HOME="$TMP/home" bin/djs-browser --seed-only --profile "$PROF"; }
if run_seed > "$TMP/seed1.log" 2>&1; then ok "primera siembra (--seed-only) termina sin error"; else bad "primera siembra falló: $(cat "$TMP/seed1.log")"; fi

check "chrome/userChrome.css sembrado e idéntico" cmp -s chrome/userChrome.css "$PROF/chrome/userChrome.css"
check "chrome/userContent.css sembrado e idéntico" cmp -s chrome/userContent.css "$PROF/chrome/userContent.css"
check "user.js creado" test -s "$PROF/user.js"
check "user.js sin marcadores __DJS_NEWTAB_URL__" bash -c '! grep -q "__DJS_NEWTAB_URL__" "$1"' _ "$PROF/user.js"
EXPECTED_URL="file://$ROOT/newtab/index.html"
check "user.js: browser.startup.homepage → URL file:// de newtab" \
  grep -qF "user_pref(\"browser.startup.homepage\", \"$EXPECTED_URL\");" "$PROF/user.js"
check "user.js: djs.newtab.url → URL file:// de newtab" \
  grep -qF "user_pref(\"djs.newtab.url\", \"$EXPECTED_URL\");" "$PROF/user.js"
check "user.js conserva todas las demás preferencias" \
  bash -c 'diff <(sed "s|__DJS_NEWTAB_URL__|X|g" "$1") <(sed "s|$2|X|g" "$3")' _ "$PERF" "$EXPECTED_URL" "$PROF/user.js"

# Idempotencia: segunda ejecución no cambia nada.
snap() { find "$PROF" -type f -printf '%P %s %T@\n' | sort; }
snap_1="$(snap)"
sleep 1.1
if run_seed > "$TMP/seed2.log" 2>&1; then ok "segunda siembra termina sin error"; else bad "segunda siembra falló"; fi
check "segunda siembra no modifica ningún archivo (idempotente)" test "$snap_1" = "$(snap)"

# Actualización: si user.js quedó desactualizado se reescribe, sin tocar datos.
echo '// editado' >> "$PROF/user.js"
run_seed > /dev/null 2>&1
check "user.js desactualizado se regenera" bash -c '! grep -q "// editado" "$1"' _ "$PROF/user.js"

sum_after="$(cat "$PROF/places.sqlite" "$PROF/cookies.sqlite" "$PROF/logins.json" | sha256sum)"
check "places.sqlite, cookies.sqlite y logins.json intactos (contenido)" test "$sum_before" = "$sum_after"
check "places.sqlite intacto (mtime)" test "$mtime_before" = "$(stat -c %Y "$PROF/places.sqlite")"
check "no quedan archivos temporales en el perfil" bash -c '! ls -A "$1" | grep -qE "djs-tmp|^\.user\.js\."' _ "$PROF"

# DJS_PROFILE_DIR y symlink (simula ~/.local/bin/djs-browser).
PROF2="$TMP/perfil-env"
mkdir -p "$TMP/bin"; ln -s "$ROOT/bin/djs-browser" "$TMP/bin/djs-browser"
check "DJS_PROFILE_DIR + invocación vía symlink resuelven la raíz" \
  bash -c 'HOME="$1/home" DJS_PROFILE_DIR="$2" "$1/bin/djs-browser" --seed-only && grep -qF "$3" "$2/user.js"' _ "$TMP" "$PROF2" "$EXPECTED_URL"

# Perfiles con nombre: carpeta propia, misma interfaz e ids sin salidas de ruta.
check "--perfil siembra ~/.config/djs-browser/perfiles/<id>" \
  bash -c 'env -u XDG_CONFIG_HOME -u DJS_PROFILE_DIR HOME="$1/home" bin/djs-browser --perfil vale --seed-only && test -f "$1/home/.config/djs-browser/perfiles/vale/user.js" && cmp -s chrome/userChrome.css "$1/home/.config/djs-browser/perfiles/vale/chrome/userChrome.css"' _ "$TMP"
check "--perfil rechaza ids con rutas (../x)" bash -c '! HOME="$1/home" bin/djs-browser --perfil ../x --seed-only' _ "$TMP"

# ───────────────────────── 6. Runtime Gecko ─────────────────────────
section "6. Runtime Gecko independiente"
if [ -x runtime/gecko/firefox ]; then
  ver="$(runtime/gecko/firefox --version 2>/dev/null | head -n1)"
  if [ -n "$ver" ]; then ok "runtime/gecko/firefox --version → $ver"; else bad "runtime/gecko/firefox --version no devolvió nada"; fi
  check "el runtime lleva la marca DJS (python3 scripts/marca.py)" test -s runtime/gecko/djs-marca.txt
else
  bad "runtime/gecko/firefox no existe o no es ejecutable"
fi

# ───────────────────────── Resumen ─────────────────────────
TOTAL=$((PASS + FAIL))
printf '\n'
if [ "$FAIL" -eq 0 ]; then
  printf '\033[32m%d/%d pruebas superadas (100%%)\033[0m\n' "$PASS" "$TOTAL"
  exit 0
else
  printf '\033[31m%d/%d pruebas superadas — %d fallos\033[0m\n' "$PASS" "$TOTAL" "$FAIL"
  exit 1
fi
