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

## Contenido

- [Instalación](#instalación)
- [Actualizaciones automáticas](#actualizaciones-automáticas)
- [La página de inicio](#la-página-de-inicio)
- [Uso del lanzador y perfiles](#uso-del-lanzador-y-perfiles)
- [Versión para Android](#versión-para-android)
- [Atajos de teclado](#atajos-de-teclado)
- [RAM y CPU](#optimización-de-ram-y-cpu)
- [Privacidad](#privacidad-y-bloqueo-de-anuncios)
- [Desarrollo](#desarrollo)

## Instalación

Requisitos: Linux x86_64, `git`, `curl`, `tar`, `xz`, `python3` y las bibliotecas de GTK 3.

### 1. Descargar el código y el motor

El motor Gecko no está en el repositorio. Hay que descargarlo de Mozilla y ponerlo en `runtime/gecko/`:

```bash
git clone https://github.com/Chack0107/djs-browser.git
cd djs-browser
V=162.0.2
curl -fLO https://archive.mozilla.org/pub/firefox/releases/$V/linux-x86_64/es-MX/firefox-$V.tar.xz
curl -fsSL https://archive.mozilla.org/pub/firefox/releases/$V/SHA256SUMS \
  | grep " linux-x86_64/es-MX/firefox-$V.tar.xz$" | sed 's|linux-x86_64/es-MX/||' | sha256sum -c -
mkdir -p runtime && tar -xJf firefox-$V.tar.xz -C runtime && mv runtime/firefox runtime/gecko
rm firefox-$V.tar.xz
python3 scripts/marca.py
```

Sigue solo si la suma de verificación dice que coincide. El repositorio es privado: para clonarlo hace falta una cuenta con acceso.

### 2. Instalar para tu usuario (sin root)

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

Para desinstalar: `./install.sh --uninstall` (tus perfiles se conservan).

Para hacer de DJS Browser el navegador predeterminado:

```bash
xdg-settings set default-web-browser djs-browser.desktop
```

### Paquetes para otras distribuciones

Con el motor ya puesto, `bash scripts/package.sh` genera los paquetes en `dist/` (el de `.deb` necesita `dpkg-deb` y el de `.rpm`, `rpmbuild`):

```bash
sudo dnf install ./dist/djs-browser-0.2.0-1.x86_64.rpm   # Fedora
sudo apt install ./dist/djs-browser_0.2.0_amd64.deb      # Debian / Ubuntu
```

Instalan en `/opt/djs-browser` con el comando `/usr/bin/djs-browser`.

### Sin instalar

```bash
bin/djs-browser
```

## Actualizaciones automáticas

Si instalaste con `./install.sh` desde un clon de git, cada vez que abres el navegador se consulta en segundo
plano la rama `main`. Lo nuevo se instala **en el siguiente arranque**, con el navegador cerrado.

- No borres la carpeta del clon: de ahí se actualiza.
- Si el clon tiene cambios sin guardar o está en otra rama, no se toca.
- Todo lo que llegue a `main` se ejecuta en tu equipo: cuida quién puede escribir en el repositorio.
- El motor Gecko no se actualiza solo, y los paquetes `.deb` y `.rpm` tampoco se actualizan.
- Para desactivarlo: `touch ~/.config/djs-browser/sin-actualizar`.

## La página de inicio

La primera vez se abre una **bienvenida** de cinco pasos para elegir buscador, asistente, widgets, colores y
accesibilidad, con un repaso de los atajos. Se puede saltar y volver a ver desde **Personalizar**.

Todo se configura con el botón **Personalizar** y se guarda solo en el perfil.

| Widget | Qué hace | Al empezar |
|---|---|---|
| Logo y frase | La frase se puede cambiar; `{saludo}` cambia con la hora | Visibles |
| Reloj | Siete estilos: compacto, futurista, cristal, apilado, digital, en palabras y de agujas | Compacto |
| Calendario | El mes actual | Oculto |
| Temporizador | 5, 15, 25 o 50 minutos | Oculto |
| Buscador | DuckDuckGo, Google, Brave o Kagi; también abre direcciones | Visible |
| Preguntar a la IA | Resumir, traducir, explicar o generar código con Claude, ChatGPT o Perplexity | Visible |
| Accesos directos | En fila, en órbita o sueltos | Visible |
| Protección | Resumen del bloqueo y del ahorro de memoria | Visible |
| Fondo | Cambia entre fondos | Visible |
| Flujos | Abren varias páginas de un clic | Oculto |
| Notas | Un bloc rápido | Oculto |
| Clima | Ciudad que elijas, con datos de Open-Meteo | Oculto |

- **Reloj:** cada estilo guarda sus ajustes (tamaño, proporciones, color o degradado, resplandor, formato de hora y fecha, idioma).
- **Ajustes por widget:** el engranaje cambia tamaño, opacidad, color del texto y si lleva tarjeta.
- **Estilo:** transparencia, desenfoque, esquinas y borde de las tarjetas, letra, forma de los accesos y ajustes del fondo.
- **Modo edición:** los widgets se mueven libremente. Lados para estirar, esquinas para agrandar, círculo para girar, `Ctrl` + lado para inclinar y doble clic para volver a la forma normal. Hay guías, deshacer y «Diseño original».
- **Fondos:** «Noche DJS», «Planeta», «Mar de nubes», «Volcán» y «Noche estrellada», más tus fotos, GIF o videos. La animación se puede apagar.
- **Colores:** paleta DJS, automática (sale del fondo) o propia, aplicada a todo el navegador o solo al inicio.

## Uso del lanzador y perfiles

```
djs-browser [--perfil <id> | --profile <dir>] [--seed-only] [opciones de Gecko] [URL...]
```

- **Perfil:** por defecto `~/.config/djs-browser/profile`. Se puede cambiar
  con `--profile <dir>` o la variable `DJS_PROFILE_DIR`.
- **Varios perfiles:** el botón redondo de la barra abre el selector (`newtab/perfiles.html`) para
  crear, abrir, editar y eliminar perfiles, cada uno con nombre, descripción, color, ícono o foto.
  Ahí mismo se puede pedir que el selector salga al abrir. Cada perfil vive en
  `~/.config/djs-browser/perfiles/<id>` con sus propias sesiones, historial, marcadores y
  contraseñas, y también se abre con `djs-browser --perfil <id>`. El de siempre es `principal`.
- El perfil principal y el que estás usando no se pueden eliminar desde el selector, ni tampoco uno abierto.
- En cada arranque el lanzador actualiza **solo** `chrome/userChrome.css`,
  `chrome/userContent.css` y `user.js` del perfil. Nunca toca tus datos
  (`places.sqlite`, `cookies.sqlite`, `logins.json`, etc.).
- `--seed-only` prepara el perfil y sale sin abrir el navegador.
- Wayland se activa automáticamente si `WAYLAND_DISPLAY` está definida; si no,
  se usa X11. El sandbox de contenido de Gecko permanece activo.

## Versión para Android

Está en `android/`: Java y vistas nativas sobre GeckoView 162, el mismo motor que en escritorio. Android 8 o superior.

Incluye pestañas normales y privadas, historial, favoritos, descargas, búsqueda en la página,
borrado de datos, protección estricta contra rastreo y uBlock Origin (se instala la primera vez que hay red).

La página de inicio es la misma del escritorio: al compilar, la tarea `armarInicio` empaqueta `newtab/` como extensión interna y le suma `movil.css` y `movil.js` (`android/app/src/main/inicio/`). Un cambio en `newtab/index.html` llega a los dos; lo propio del teléfono va tras `PHONE`.

```sh
cd android
export JAVA_HOME=<jdk 21>          # y sdk.dir en local.properties (plataforma android-37.2)
./gradlew :app:assembleCelularRelease     # teléfono (arm64)
./gradlew :app:assembleEmuladorRelease    # emulador (x86_64)
```

La firma se lee de `~/.config/djs-browser-android/firma.properties` (fuera de git). Sin esa llave no se puede actualizar una app ya instalada. En el emulador usa `-gpu host`: con gráficos por software Gecko se bloquea.

## Atajos de teclado

En la página de inicio:

| Atajo | Acción |
|---|---|
| `Ctrl + K` o `/` | Enfocar el buscador |
| `Enter` | Buscar, o abrir directamente si escribiste una URL |
| `Esc` | Borrar el buscador, o salir de Personalizar |

En modo edición, con un widget seleccionado: flechas para moverlo (con `Shift`, de 10 en 10),
`+` y `-` para el tamaño, `R` para girar (`Shift+R` al revés) y `Supr` para quitarlo.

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
- **Accesibilidad apagada por defecto:** para usar lectores de pantalla u otras herramientas, se enciende en
  **Personalizar → Accesibilidad** y se reinicia el navegador.
- **Sin procesos de reserva:** Gecko no prearranca procesos de contenido.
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

### Qué sale de tu equipo

- **Clima:** si lo activas, Open-Meteo recibe la ciudad y sus coordenadas.
- **Preguntar a la IA:** el texto del buscador se envía al servicio elegido.
- **Extensiones y Widevine:** se descargan de Mozilla y de Google.
- **Búsquedas:** van al motor que elijas.

## Estructura

```
bin/djs-browser        Lanzador
chrome/                  userChrome.css y userContent.css (interfaz DJS Browser)
config/                  Preferencias, políticas y AutoConfig
config/actores/          Puente entre la página de inicio, los perfiles y el motor
android/                 App para Android (GeckoView)
docs/screenshots/        Capturas de este README
newtab/                  Página de nueva pestaña y fondos incluidos
assets/                  Icono y entrada .desktop
install.sh               Instalador para el usuario
scripts/package.sh       Genera el tarball, el .deb y el .rpm en dist/
tests/verify.sh          Suite de verificación
runtime/gecko/           Runtime Gecko (no versionado)
```

## Desarrollo

Las pruebas necesitan el motor en `runtime/gecko/`.

```bash
bash tests/verify.sh       # verificación completa
bash scripts/package.sh    # genera .tar.gz, .deb y .rpm en dist/ (o solo uno: package.sh rpm)
```

El directorio `runtime/gecko/` no se incluye en git; debe contener el runtime
Gecko 162 extraído. Después de ponerlo, `python3 scripts/marca.py` le aplica el
nombre, los logos y los textos de DJS (repítelo al actualizar el motor). El lanzador, `install.sh` y `scripts/package.sh` copian
`config/policies.json`, `config/autoconfig.js` y `config/djs.cfg` dentro del
runtime.

## Licencia

El código propio está bajo licencia MIT ([LICENSE](LICENSE)). El motor Gecko es de Mozilla y conserva sus licencias (MPL 2.0).
