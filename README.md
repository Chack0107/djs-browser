# DJS Browser

**Navegación más rápida, privada y tuya.**

DJS Browser es un navegador web independiente y ultraligero para Linux, construido
sobre un runtime Gecko 162 empaquetado. No necesita ningún otro navegador
instalado: trae su propio motor, una interfaz oscura de cristal esmerilado
propia, ajustes agresivos de RAM y CPU, bloqueo estricto de rastreadores y DRM
Widevine listo para Netflix, Spotify Web, Disney+ y Prime Video.

## Capturas de pantalla

### Nueva pestaña (vidrio esmerilado y fondos locales)

![DJS Browser — Nueva pestaña](docs/screenshots/newtab.png)

### Navegación web (interfaz oscura minimalista + uBlock Origin)

![DJS Browser — Navegación web](docs/screenshots/browsing.png)

## Instalación

### Desde el repositorio o el tarball (usuario actual, sin root)

```bash
./install.sh
```

Instala en:

| Ruta | Contenido |
|---|---|
| `~/.local/share/djs-browser/` | Aplicación + runtime Gecko |
| `~/.local/bin/djs-browser` | Enlace simbólico al lanzador |
| `~/.local/share/icons/hicolor/scalable/apps/djs-browser.svg` | Icono |
| `~/.local/share/applications/djs-browser.desktop` | Entrada del menú de aplicaciones |

Para desinstalar: `./install.sh --uninstall` (tu perfil se conserva).

Para hacer de DJS Browser el navegador predeterminado:

```bash
xdg-settings set default-web-browser djs-browser.desktop
```

### Paquete .rpm (Fedora)

```sh
sudo dnf install ./dist/djs-browser-0.2.0-1.x86_64.rpm
```

### Paquete .deb (Debian / Ubuntu)

```bash
sudo apt install ./dist/djs-browser_0.2.0_amd64.deb
```

Instala en `/opt/djs-browser` con el comando `/usr/bin/djs-browser`.

### Sin instalar

```bash
bin/djs-browser
```

## Uso del lanzador

```
djs-browser [--perfil <id> | --profile <dir>] [--seed-only] [opciones de Gecko] [URL...]
```

- **Perfil:** por defecto `~/.config/djs-browser/profile`. Se puede cambiar
  con `--profile <dir>` o la variable `DJS_PROFILE_DIR`.
- **Varios perfiles:** el botón redondo de la barra abre el selector (`newtab/perfiles.html`) para
  crear, abrir, editar y eliminar perfiles; ahí mismo se puede pedir que salga al abrir. Cada uno vive en `~/.config/djs-browser/perfiles/<id>` con
  sus propias sesiones, historial, marcadores y contraseñas, y se abre también con
  `djs-browser --perfil <id>`. El de siempre es `principal`.
- En cada arranque el lanzador actualiza **solo** `chrome/userChrome.css`,
  `chrome/userContent.css` y `user.js` del perfil. Nunca toca tus datos
  (`places.sqlite`, `cookies.sqlite`, `logins.json`, etc.).
- `--seed-only` prepara el perfil y sale sin abrir el navegador.
- Wayland se activa automáticamente si `WAYLAND_DISPLAY` está definida; si no,
  se usa X11. El sandbox de contenido de Gecko permanece activo.

## Versión para Android

Está en `android/`: Java y vistas nativas sobre GeckoView 162, el mismo motor que en escritorio. Android 8 o superior.

La página de inicio es la misma del escritorio: al compilar, la tarea `armarInicio` empaqueta `newtab/` como extensión interna y le suma `movil.css` y `movil.js` (`android/app/src/main/inicio/`). Un cambio en `newtab/index.html` llega a los dos; lo propio del teléfono va tras `PHONE`.

```sh
cd android
export JAVA_HOME=<jdk 21>          # y sdk.dir en local.properties (plataforma android-37.2)
./gradlew :app:assembleCelularRelease     # teléfono (arm64)
./gradlew :app:assembleEmuladorRelease    # emulador (x86_64)
```

La firma se lee de `~/.config/djs-browser-android/firma.properties` (fuera de git). Sin esa llave no se puede actualizar una app ya instalada. En el emulador usa `-gpu host`: con gráficos por software Gecko se bloquea.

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

Las preferencias están en [`config/djs-perf.js`](config/djs-perf.js), que
se copia como `user.js` en el perfil. Lo más relevante:

- **Menos procesos:** `dom.ipc.processCount = 2` y aislamiento de sitios
  reducido (`fission.webContentIsolationStrategy = 1`).
- **Suspensión de pestañas:** a los 15 minutos sin uso se duermen y se recargan al volver
  (pref `djs.dormir.segundos`; `0` = nunca). No se duermen las fijadas, las que suenan, las que
  tienen algo sin guardar ni los sitios con permiso para enviar notificaciones.
- **Limpieza automática:** 45 segundos después de arrancar, y al dejar la ventana (como mucho
  cada 10 minutos), se devuelve la memoria sobrante (pref `djs.limpiar.segundos`; `0` = nunca).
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
bin/djs-browser        Lanzador
chrome/                  userChrome.css y userContent.css (interfaz DJS Browser)
config/                  Preferencias, políticas y AutoConfig
newtab/                  Página de nueva pestaña y fondos incluidos
assets/                  Icono y entrada .desktop
install.sh               Instalador para el usuario
scripts/package.sh       Genera el tarball, el .deb y el .rpm en dist/
tests/verify.sh          Suite de verificación
runtime/gecko/           Runtime Gecko (no versionado)
```

## Desarrollo

```bash
bash tests/verify.sh       # verificación completa
bash scripts/package.sh    # genera .tar.gz, .deb y .rpm en dist/ (o solo uno: package.sh rpm)
```

El directorio `runtime/gecko/` no se incluye en git; debe contener el runtime
Gecko 162 extraído. Después de ponerlo, `python3 scripts/marca.py` le aplica el
nombre, los logos y los textos de DJS (repítelo al actualizar el motor). El lanzador, `install.sh` y `scripts/package.sh` copian
`config/policies.json`, `config/autoconfig.js` y `config/djs.cfg` dentro del
runtime.
