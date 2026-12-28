package com.djsstudios.browser;

import android.content.Context;
import android.util.Log;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoRuntimeSettings;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebExtensionController;

/** El motor Gecko, uno por app, con el bloqueador de anuncios. */
final class Motor {
    static final String UBO = "uBlock0@raymondhill.net";
    private static final String UBO_URL = "https://addons.mozilla.org/firefox/downloads/latest/ublock-origin/latest.xpi";
    private static GeckoRuntime motor;
    static WebExtension ubo;
    static boolean instalando;

    private Motor() {}

    static GeckoRuntime de(Context c) {
        if (motor != null) return motor;
        ContentBlocking.Settings bloqueo = new ContentBlocking.Settings.Builder()
            .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
            .antiTracking(ContentBlocking.AntiTracking.STRICT)
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .cookiePurging(true)
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .build();
        motor = GeckoRuntime.create(c.getApplicationContext(), new GeckoRuntimeSettings.Builder()
            .contentBlocking(bloqueo)
            .preferredColorScheme(GeckoRuntimeSettings.COLOR_SCHEME_DARK)
            .aboutConfigEnabled(false)
            .remoteDebuggingEnabled(BuildConfig.DEBUG)
            .consoleOutput(BuildConfig.DEBUG)
            .build());
        motor.getWebExtensionController().setPromptDelegate(new WebExtensionController.PromptDelegate() {
            // Solo se admite el bloqueador de la casa.
            @Override public GeckoResult<WebExtension.PermissionPromptResponse> onInstallPromptRequest(WebExtension e, String[] p, String[] o, String[] d) {
                boolean si = UBO.equals(e.id);
                return GeckoResult.fromValue(new WebExtension.PermissionPromptResponse(si, si, false));
            }
            @Override public GeckoResult<AllowOrDeny> onUpdatePrompt(WebExtension e, String[] p, String[] o, String[] d) {
                return UBO.equals(e.id) ? GeckoResult.allow() : GeckoResult.deny();
            }
        });
        return motor;
    }

    /** La página de inicio, incluida en la app como extensión interna. */
    static void inicio(Context c, java.util.function.Consumer<WebExtension> listo) {
        de(c).getWebExtensionController().ensureBuiltIn("resource://android/assets/inicio/", "inicio@djs.studio")
            .accept(e -> { if (e != null) listo.accept(e); }, x -> Log.e("DJS", "inicio", x));
    }

    /** Instala uBlock Origin la primera vez; si no hay red, se reintenta al volver a abrir. */
    static void bloqueador(Datos datos, Runnable listo) {
        if (motor == null || instalando || !datos.si("ubo", true)) return;
        instalando = true;
        WebExtensionController w = motor.getWebExtensionController();
        w.list().accept(l -> {
            if (l != null) for (WebExtension e : l) if (UBO.equals(e.id)) ubo = e;
            if (ubo != null) {
                instalando = false;
                long semana = 7L * 24 * 3600 * 1000, ahora = System.currentTimeMillis();
                if (ahora - datos.p.getLong("ubo_revisado", 0) > semana) {
                    datos.p.edit().putLong("ubo_revisado", ahora).apply();
                    w.update(ubo).accept(n -> { if (n != null) ubo = n; }, x -> Log.w("DJS", "uBlock: sin actualizar", x));
                }
                listo.run();
                return;
            }
            w.install(UBO_URL).accept(e -> { ubo = e; instalando = false; listo.run(); }, x -> { instalando = false; Log.w("DJS", "uBlock: no se instaló", x); });
        }, x -> { instalando = false; Log.w("DJS", "uBlock", x); });
    }
    static void bloqueador(boolean si, Datos datos, Runnable listo) {
        datos.pon("ubo", si);
        if (ubo == null) { bloqueador(datos, listo); return; }
        WebExtensionController w = motor.getWebExtensionController();
        int f = WebExtensionController.EnableSource.USER;
        (si ? w.enable(ubo, f) : w.disable(ubo, f)).accept(e -> { if (e != null) ubo = e; listo.run(); }, x -> Log.w("DJS", "uBlock", x));
    }
}
