#!/usr/bin/env python3
"""DJS Browser — pone la marca DJS en el runtime Gecko.

Uso: python3 scripts/marca.py [runtime/gecko]

Reescribe nombre, logos, ilustraciones y algunos textos dentro de los dos
omni.ja. No toca binarios ni bibliotecas (Widevine comprueba su firma). Guarda
los originales en .motor-original/ y siempre parte de ellos, así que se puede
repetir; si pones un runtime nuevo, la copia se renueva sola. Los avisos legales de Mozilla y about:license se conservan.
"""
import colorsys, hashlib, os, re, struct, sys, zipfile, zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MARCA, FONTS, ACTORS = ROOT / "assets/marca", ROOT / "newtab/fonts", ROOT / "config/actores"
GECKO = Path(sys.argv[1] if len(sys.argv) > 1 else ROOT / "runtime/gecko").resolve()
MARK = "djs-marca.txt"
NAME, SHORT = "DJS Browser", "DJS"


def read_jar(path):
    """Lee un omni.ja: Mozilla pone el índice al principio y zipfile no lo admite."""
    raw = path.read_bytes()
    end = raw.rfind(b"PK\x05\x06")
    count, _, pos = struct.unpack_from("<HII", raw, end + 10)
    files = {}
    for _ in range(count):
        assert raw[pos:pos + 4] == b"PK\x01\x02", "índice de omni.ja no reconocido"
        method, = struct.unpack_from("<H", raw, pos + 10)
        crc, csize, usize, nlen, xlen, clen = struct.unpack_from("<IIIHHH", raw, pos + 16)
        local, = struct.unpack_from("<I", raw, pos + 42)
        name = raw[pos + 46:pos + 46 + nlen].decode()
        ln, lx = struct.unpack_from("<HH", raw, local + 26)
        data = raw[local + 30 + ln + lx:local + 30 + ln + lx + csize]
        if method == 8:
            data = zlib.decompress(data, -15)
        assert len(data) == usize and zlib.crc32(data) == crc, f"{name}: dañado"
        files[name] = data
        pos += 46 + nlen + xlen + clen
    return files


def write_jar(path, files):
    tmp = path.with_name("omni.ja.nuevo")
    with zipfile.ZipFile(tmp, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as z:
        for name, data in files.items():
            z.writestr(zipfile.ZipInfo(name, (2010, 1, 1, 0, 0, 0)), data, zipfile.ZIP_DEFLATED)
    os.chmod(tmp, 0o644)
    os.replace(tmp, path)


def edit(files, name, pairs):
    text = files[name].decode()
    for pattern, new in pairs:
        text, n = re.subn(pattern, lambda _m: new, text, flags=re.M)
        if not n:
            print(f"  aviso: sin coincidencias en {name}: {pattern}", file=sys.stderr)
    files[name] = text.encode()


def brand_texts(files):
    for name in [n for n in files if n.endswith("branding/brand.ftl")]:
        text = re.sub(r"^-brand-shorter-name = .*$", f"-brand-shorter-name = {SHORT}", files[name].decode(), flags=re.M)
        for key in ("short", "shortcut", "full", "product"):
            text = re.sub(rf"^-brand-{key}-name = .*$", f"-brand-{key}-name = {NAME}", text, flags=re.M)
        files[name] = text.encode()
    for name in [n for n in files if n.endswith("branding/brand.properties")]:
        text = files[name].decode()
        text = re.sub(r"^brandShorterName\s*=.*$", f"brandShorterName = {SHORT}", text, flags=re.M)
        files[name] = re.sub(r"^(brandShortName|brandFullName)\s*=.*$", rf"\1 = {NAME}", text, flags=re.M).encode()
    for name in [n for n in files if n.endswith("toolkit/branding/brandings.ftl")]:
        text = files[name].decode()
        es = "/es-" in name
        for key, value in {
            "screenshots": "Capturas" if es else "Screenshots",
            "translations": "Traducciones" if es else "Translations",
            "firefox-suggest": "Sugerencias" if es else "Suggestions",
            "firefox-home": "Inicio" if es else "Home",
            "firefoxview": "Vista general" if es else "Overview",
            "firefoxlabs": "Laboratorio" if es else "Labs",
        }.items():
            text = re.sub(rf"^-{key}-brand-name = .*$", f"-{key}-brand-name = {value}", text, flags=re.M)
        files[name] = text.encode()


def spanish_texts(files):
    prefs = "localization/es-MX/browser/preferences/preferences.ftl"
    if prefs in files:
        edit(files, prefs, [
            (r"Cuenta y sincronización", "General"),
            (r"Psst, \{ -brand-short-name \} no es tu navegador predeterminado\.", "{ -brand-short-name } todavía no es tu navegador predeterminado."),
            (r"Soporte de \{ -brand-short-name \}", "Ayuda de Mozilla"),
        ])
    about = "localization/es-MX/browser/aboutDialog.ftl"
    if about in files:
        edit(files, about, [(
            r"^community-2 = .*$",
            'community-2 = { -brand-short-name } es de DJS Studios y usa el motor Gecko de <label data-l10n-name="community-mozillaLink">{ -vendor-short-name }</label>, '
            'hecho por una <label data-l10n-name="community-creditsLink">comunidad global</label>. No está afiliado a { -vendor-short-name }.'),
            (r"Actualizaciones deshabilitadas por su organización", "Sin actualizaciones automáticas: el motor se actualiza a mano")])
    addons = "localization/es-MX/toolkit/about/aboutAddons.ftl"
    if addons in files:
        edit(files, addons, [(r"selección que Firefox <a", "selección que Mozilla <a")])


MASCOT = re.compile(r"(^|[-/])(kit|mascot|fox-doodle|fox-ai|avatar-fox|br-[a-z-]*fox|fox-tail)([-./]|$)|firefox-mascot|firefox-motion|puzzle-fox")
ICON = (b'<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" viewBox="-20 0 190 190">'
        b'<path fill="context-fill" fill-rule="evenodd" d="%s"/></svg>')


def to_indigo(svg):
    """Pasa morados, rosas y azules al índigo de la marca, conservando la luz."""
    def swap(m):
        h = m[1] if len(m[1]) == 6 else "".join(c * 2 for c in m[1])
        hue, light, sat = colorsys.rgb_to_hls(*(int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)))
        if sat < .3 or not .55 < hue < .97:
            return m[0]
        rgb = colorsys.hls_to_rgb(.656, .22 + light * .4, .42)
        return "#" + "".join(f"{round(c * 255):02X}" for c in rgb)
    return re.sub(r"#([0-9a-fA-F]{6}|[0-9a-fA-F]{3})\b", swap, svg.decode()).encode()


def images(files):
    flame = re.search(rb' d="([^"]+)"', (MARCA / "about-logo.svg").read_bytes())[1]
    art = (MARCA / "ilustracion.svg").read_bytes()
    for name in files:
        base = name.rsplit("/", 1)[-1]
        if name.startswith("chrome/browser/content/branding/"):
            own = MARCA / base
            if own.exists():
                files[name] = own.read_bytes()
            elif base.startswith("about-logo-private"):
                files[name] = (MARCA / base.replace("-private", "")).read_bytes()
            elif base == "firefox-wordmark.svg":
                files[name] = (MARCA / "about-wordmark.svg").read_bytes()
            elif base == "aboutDialog.css":
                files[name] = files[name].replace(b"#20123a", b"#080A14").replace(b"hsla(235, 43%, 10%, 0.5)", b"#1A1E2E")
        elif name.endswith("skin/classic/browser/sidebar/firefox.svg"):
            files[name] = ICON % flame
        elif "/illustrations/shield-" in name:
            files[name] = to_indigo(files[name])
        elif base.endswith(".svg") and "webcompat" not in name and "privacy-kit" not in name and MASCOT.search(base):
            files[name] = art
    if "chrome/browser/content/branding/icon16.png" in files:
        for f in FONTS.glob("*-latin-*.woff2"):
            if "latin-ext" not in f.name:
                files["chrome/browser/content/branding/" + f.name] = f.read_bytes()


def main():
    digest = hashlib.sha256(Path(__file__).read_bytes())
    for f in sorted([*MARCA.iterdir(), *FONTS.glob("*.woff2"), *ACTORS.glob("*.mjs")]):
        digest.update(f.read_bytes())
    for jar in (GECKO / "omni.ja", GECKO / "browser/omni.ja"):
        orig = ROOT / ".motor-original" / jar.relative_to(GECKO)
        files = read_jar(jar)
        if MARK not in files:
            orig.parent.mkdir(parents=True, exist_ok=True)
            orig.write_bytes(jar.read_bytes())
        files = read_jar(orig)
        files[MARK] = b"DJS Browser\n"
        if jar.parent.name == "browser":
            for mod in ACTORS.glob("*.sys.mjs"):  # resource:///actors/
                files["actors/" + mod.name] = mod.read_bytes()
        brand_texts(files); spanish_texts(files); images(files)
        write_jar(jar, files)
        digest.update(orig.read_bytes())
        print(f"  {jar.relative_to(GECKO)}: {len(files)} archivos")
    for n in (16, 32, 48, 64, 128):
        icon = GECKO / f"browser/chrome/icons/default/default{n}.png"
        if icon.exists():
            icon.write_bytes((MARCA / f"icon{n}.png").read_bytes())
    dist = GECKO / "distribution/distribution.ini"
    if dist.exists():
        dist.write_text(re.sub(r"^about=.*$", "about=DJS Browser, basado en Mozilla Firefox", dist.read_text(), flags=re.M))
    # El lanzador vacía la caché de arranque de cada perfil cuando esto cambia.
    (GECKO / "djs-marca.txt").write_text(digest.hexdigest() + "\n")
    print("Marca DJS aplicada.")


if __name__ == "__main__":
    main()
