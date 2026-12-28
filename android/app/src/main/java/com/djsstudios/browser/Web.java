package com.djsstudios.browser;

import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;

import org.mozilla.geckoview.WebRequestError;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Direcciones y página de error. */
final class Web {
    private static final Pattern LOCAL = Pattern.compile("(?i)(localhost|\\d{1,3}(\\.\\d{1,3}){3}|\\[[0-9a-f:]+\\])(:\\d+)?([/?#].*)?");
    private static final Pattern SITIO = Pattern.compile("(?i)[\\p{L}\\p{N}]([\\p{L}\\p{N}-]*\\.)+\\p{L}[\\p{L}\\p{N}-]+\\.?(:\\d+)?([/?#].*)?");

    private Web() {}

    /** Lo que se escribe en la barra: dirección o búsqueda. */
    static String destino(String s, String buscador) {
        s = s.trim();
        if (s.matches("(?i)https?://\\S+") || s.matches("(?i)about:\\S+")) return s;
        if (LOCAL.matcher(s).matches()) return "http://" + s;
        if (SITIO.matcher(s).matches()) return "https://" + s;
        return buscador + Uri.encode(s);
    }
    static String host(String url) {
        String h = Uri.parse(url).getHost();
        if (h == null) return url.startsWith("data:") ? "Página" : url;
        return h.startsWith("www.") ? h.substring(4) : h;
    }
    static boolean deRed(String url) { return url != null && url.matches("(?is)https?://.+"); }

    static String error(String url, WebRequestError e) {
        String t, m;
        switch (e.code) {
            case WebRequestError.ERROR_OFFLINE: t = "No hay conexión"; m = "Revisa el wifi o los datos y vuelve a intentarlo."; break;
            case WebRequestError.ERROR_UNKNOWN_HOST: t = "No encontramos ese sitio"; m = "Revisa que la dirección esté bien escrita y que tengas conexión."; break;
            case WebRequestError.ERROR_NET_TIMEOUT: t = "El sitio tardó demasiado"; m = "Puede estar ocupado. Prueba de nuevo en un momento."; break;
            default:
                if (e.category == WebRequestError.ERROR_CATEGORY_SECURITY) { t = "La conexión no es segura"; m = "El certificado de este sitio no es válido. Alguien podría estar haciéndose pasar por él, así que no lo abrimos."; }
                else if (e.category == WebRequestError.ERROR_CATEGORY_SAFEBROWSING) { t = "Este sitio es peligroso"; m = "Está en la lista de sitios que roban datos o instalan programas dañinos."; }
                else { t = "No se pudo abrir la página"; m = "Prueba de nuevo. Si sigue igual, el problema puede ser del sitio."; }
        }
        String h = "<!DOCTYPE html><html lang=es><meta charset=utf-8><meta name=viewport content='width=device-width'><title>" + t + "</title><style>body{margin:0;min-height:100vh;display:flex;flex-direction:column;justify-content:center;padding:0 28px;box-sizing:border-box;background:#080A14;color:#F4F9FC;font:17px/1.5 sans-serif}h1{font-size:26px;margin:0 0 10px}p{margin:0 0 8px;color:#B4BCD0;overflow-wrap:anywhere}</style><h1>"
            + t + "</h1><p>" + m + "</p><p>" + TextUtils.htmlEncode(host(url == null ? "" : url)) + "</p></html>";
        return "data:text/html;charset=utf-8;base64," + Base64.encodeToString(h.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }
}
