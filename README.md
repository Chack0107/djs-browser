# Lumen

**Navegación más rápida, privada y tuya.**

Lumen es un navegador web independiente y ultraligero para Linux, construido
sobre un runtime Gecko 162 empaquetado. No necesita ningún otro navegador
instalado: trae su propio motor, una interfaz oscura de cristal esmerilado
propia, ajustes agresivos de RAM y CPU, bloqueo estricto de rastreadores y DRM
Widevine listo para Netflix, Spotify Web, Disney+ y Prime Video.

## Capturas de pantalla

### Nueva pestaña (vidrio esmerilado y fondos locales)

![Lumen — Nueva pestaña](docs/screenshots/newtab.png)

### Navegación web (interfaz oscura minimalista + uBlock Origin)

![Lumen — Navegación web](docs/screenshots/browsing.png)

## Instalación

### Desde el repositorio o el tarball (usuario actual, sin root)

```bash
./install.sh
```

Instala en:

| Ruta | Contenido |
|---|---|
| `~/.local/share/lumen-browser/` | Aplicación + runtime Gecko |
| `~/.local/bin/lumen-browser` | Enlace simbólico al lanzador |
| `~/.local/share/icons/hicolor/scalable/apps/lumen-browser.svg` | Icono |
| `~/.local/share/applications/lumen-browser.desktop` | Entrada del menú de aplicaciones |

Para desinstalar: `./install.sh --uninstall` (tu perfil se conserva).

Para hacer de Lumen el navegador predeterminado:

```bash
xdg-settings set default-web-browser lumen-browser.desktop
```

### Paquete .deb (Debian / Ubuntu)

```bash
sudo apt install ./dist/lumen-browser_0.1.0_amd64.deb
```

Instala en `/opt/lumen-browser` con el comando `/usr/bin/lumen-browser`.

### Sin instalar

```bash
bin/lumen-browser
```

## Uso del lanzador

```
lumen-browser [--profile <dir>] [--seed-only] [opciones de Gecko] [URL...]
```

- **Perfil:** por defecto `~/.config/lumen-browser/profile`. Se puede cambiar
  con `--profile <dir>` o la variable `LUMEN_PROFILE_DIR`.
- En cada arranque el lanzador actualiza **solo** `chrome/userChrome.css`,
  `chrome/userContent.css` y `user.js` del perfil. Nunca toca tus datos
  (`places.sqlite`, `cookies.sqlite`, `logins.json`, etc.).
- `--seed-only` prepara el perfil y sale sin abrir el navegador.
- Wayland se activa automáticamente si `WAYLAND_DISPLAY` está definida; si no,
  se usa X11. El sandbox de contenido de Gecko permanece activo.

## Atajos de teclado

En la página de nueva pestaña:

| Atajo | Acción |
|---|---|
| `Ctrl + K` o `/` | Enfocar el buscador |
| `Enter` | Buscar, o abrir directamente si escribiste una URL |

El motor de búsqueda (DuckDuckGo, Google, Brave o Kagi), los accesos directos,
el fondo de pantalla y el interruptor de protección se guardan localmente.

Los atajos habituales de Gecko siguen funcionando: `Ctrl+T` nueva pestaña,
`Ctrl+W` cerrar pestaña, `Ctrl+L` barra de direcciones, `Ctrl+Shift+T`
reabrir pestaña, `Ctrl+B` marcadores en el panel lateral, `Ctrl+H` historial,
`Ctrl+Shift+P` ventana privada.

## Optimización de RAM y CPU

Las preferencias están en [`config/lumen-perf.js`](config/lumen-perf.js), que
se copia como `user.js` en el perfil. Lo más relevante:

- **Menos procesos:** `dom.ipc.processCount = 2` y aislamiento de sitios
  reducido (`fission.webContentIsolationStrategy = 1`).
- **Suspensión de pestañas:** las pestañas inactivas durante 5 minutos pueden
  descargarse cuando falta memoria (`browser.tabs.unloadOnLowMemory`).
- **Caché acotada:** 64 MB en memoria y 256 MB en disco; sin páginas en caché
  de retroceso (`max_total_viewers = 0`) e historial de sesión limitado a 15
  entradas por pestaña.
- **Recolección de basura** incremental con umbral bajo y liberación de
  páginas sucias.
- **Restauración bajo demanda:** al reabrir la sesión solo se carga la pestaña
  visible.
- **Sin precarga especulativa:** sin prefetch de DNS ni de enlaces.
- **Aceleración por hardware:** WebRender y decodificación de vídeo por VA-API.
- **Cero telemetría:** telemetría, estudios, Pocket, informes de fallos y
  contenido patrocinado desactivados, también mediante
  [`config/policies.json`](config/policies.json).

> Nota: con `processCount = 2` y aislamiento reducido se gana memoria a costa
> de algo de aislamiento entre sitios. Es un compromiso intencionado.

## DRM Widevine

`media.eme.enabled` y el plugin `media.gmp-widevinecdm` vienen activados. En el
primer arranque Gecko descarga el módulo Widevine de Google en segundo plano
(requiere conexión a Internet; puede tardar unos minutos). Para comprobarlo,
abre `about:addons` → **Plugins**: debe aparecer *Widevine Content Decryption
Module*. Después, Netflix, Spotify Web, Disney+ y Prime Video funcionan sin más
configuración.

## Privacidad y bloqueo de anuncios

- Protección contra rastreo **estricta** (rastreadores, redes sociales,
  criptominería y huellas digitales).
- **uBlock Origin** se instala automáticamente desde addons.mozilla.org en el
  primer arranque (política `ExtensionSettings`).

## Estructura

```
bin/lumen-browser        Lanzador
chrome/                  userChrome.css y userContent.css (interfaz Lumen)
config/                  Preferencias, políticas y AutoConfig
newtab/                  Página de nueva pestaña y fondos incluidos
assets/                  Icono y entrada .desktop
install.sh               Instalador para el usuario
scripts/package.sh       Genera el tarball y el .deb en dist/
tests/verify.sh          Suite de verificación
runtime/gecko/           Runtime Gecko (no versionado)
```

## Desarrollo

```bash
bash tests/verify.sh       # verificación completa
bash scripts/package.sh    # genera dist/*.tar.gz y dist/*.deb
```

El directorio `runtime/gecko/` no se incluye en git; debe contener el runtime
Gecko 162 extraído. El lanzador, `install.sh` y `scripts/package.sh` copian
`config/policies.json`, `config/autoconfig.js` y `config/lumen.cfg` dentro del
runtime.
