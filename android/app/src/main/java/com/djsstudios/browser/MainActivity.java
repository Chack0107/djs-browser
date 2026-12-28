package com.djsstudios.browser;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.ContentBlocking;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.MediaSession;
import org.mozilla.geckoview.StorageController;
import org.mozilla.geckoview.WebExtension;
import org.mozilla.geckoview.WebRequestError;
import org.mozilla.geckoview.WebResponse;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

public final class MainActivity extends Activity {
    private static final int ARCHIVOS = 1, PERMISOS = 3;
    private static final int DESPIERTAS = 3; // pestañas de fondo que siguen cargadas
    private static final ExecutorService disco = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Datos datos;
    private final List<Tab> tabs = new ArrayList<>();
    private Tab actual;

    private FrameLayout raiz, marco, web;
    private View avance, barra;
    private final List<ImageView> iconos = new ArrayList<>();
    private View pildora;
    private GeckoView gecko;
    private ScrollView inicio;
    private LinearLayout inicioL, buscarEn;
    private FrameLayout capa; // pantallas encima: buscar, pestañas, listas
    private Runnable alCerrarCapa;
    private TextView direccion, cuenta;
    private ImageView candado, recargar;
    private View avisoV;
    private boolean completa;
    // El inicio: una sola sesión para todas las pestañas en inicio, con la misma página que el PC.
    private WebExtension ext;
    private GeckoSession casa;
    private WebExtension.Port puerto;
    private final List<JSONObject> cola = new ArrayList<>();
    private boolean casaLista, casaAbierta, casaEdita, casaInclina, paletaSolo, migrado;
    private LinearLayout navegacion, edicion;
    private JSONObject paleta;
    private int tecladoDicho, bloqueados;
    private Insets bordes = Insets.NONE;
    private int teclado;

    private GeckoSession.PromptDelegate.FilePrompt archivos;
    private GeckoResult<GeckoSession.PromptDelegate.PromptResponse> archivosR;
    private GeckoSession.PermissionDelegate.Callback permisos;

    private int dp(float v) { return Ui.dp(this, v); }

    /* ───────────── Arranque ───────────── */
    @Override protected void onCreate(Bundle b) {
        super.onCreate(null);
        datos = new Datos(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        armar();
        Motor.de(this);
        leerTabs();
        disco.execute(() -> borrar(new File(getCacheDir(), "subidas")));
        leerPaleta(datos.p.getString("paleta", ""));
        Motor.inicio(this, e -> { ext = e; if (actual != null && enCasa()) { enganchar(); pintar(); } });
        if (!abrirIntent(getIntent())) mostrar(tabs.isEmpty() ? nueva(false) : actual);
        ui.postDelayed(() -> Motor.bloqueador(datos, () -> {}), 1500);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::volver);
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); abrirIntent(i); }
    @Override public void onBackPressed() { volver(); }
    @Override protected void onStart() { super.onStart(); GeckoSession s = gecko.getSession(); if (s != null) s.setActive(true); }
    @Override protected void onStop() {
        super.onStop();
        guardarTabs();
        contar();
        GeckoSession s = gecko.getSession();
        if (s != null) s.setActive(false);
    }
    @Override protected void onDestroy() {
        super.onDestroy();
        gecko.releaseSession();
        for (Tab t : tabs) if (t.sesion != null) t.sesion.close();
        if (casa != null) casa.close();
    }
    @Override public void onTrimMemory(int nivel) {
        super.onTrimMemory(nivel);
        if (nivel >= TRIM_MEMORY_BACKGROUND || nivel == TRIM_MEMORY_RUNNING_CRITICAL || nivel == TRIM_MEMORY_RUNNING_LOW) { dormir(0); soltarCasa.run(); }
    }

    private boolean abrirIntent(Intent i) {
        if (i == null || i.getAction() == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return false;
        String s = null;
        if (Intent.ACTION_VIEW.equals(i.getAction())) { s = i.getDataString(); if (!Web.deRed(s)) return false; }
        else if (Intent.ACTION_WEB_SEARCH.equals(i.getAction())) s = i.getStringExtra("query");
        else if (Intent.ACTION_SEND.equals(i.getAction())) {
            s = i.getStringExtra(Intent.EXTRA_TEXT);
            if (s != null) for (String x : s.split("\\s+")) if (Web.deRed(x)) { s = x; break; }
        }
        if (s == null || s.trim().isEmpty()) return false;
        cerrarCapa();
        Tab t = actual != null && actual.inicio() && !actual.privada ? actual : nueva(false);
        mostrar(t);
        ir(t, Web.destino(s, datos.buscador()[2]));
        return true;
    }

    private void leerTabs() {
        try {
            JSONObject o = new JSONObject(new String(leer(new File(getFilesDir(), "pestanas.json")), StandardCharsets.UTF_8));
            JSONArray l = o.getJSONArray("l");
            for (int i = 0; i < l.length(); i++) {
                JSONObject j = l.getJSONObject(i);
                Tab t = new Tab(false);
                t.url = j.getString("u");
                t.titulo = j.optString("t");
                t.escritorio = j.optBoolean("e");
                String e = j.optString("s");
                if (!e.isEmpty()) t.estado = GeckoSession.SessionState.fromString(e);
                tabs.add(t);
            }
            if (!tabs.isEmpty()) actual = tabs.get(Math.max(0, Math.min(o.optInt("a"), tabs.size() - 1)));
        } catch (IOException | JSONException e) { /* primera vez */ }
    }
    private void guardarTabs() {
        try {
            JSONArray l = new JSONArray();
            int a = 0;
            for (Tab t : tabs) {
                if (t.privada) continue;
                if (t == actual) a = l.length();
                l.put(new JSONObject().put("u", t.url).put("t", t.titulo).put("e", t.escritorio).put("s", t.estado == null ? "" : t.estado.toString()));
            }
            byte[] d = new JSONObject().put("l", l).put("a", a).toString().getBytes(StandardCharsets.UTF_8);
            File f = new File(getFilesDir(), "pestanas.json");
            disco.execute(() -> {
                File n = new File(f.getPath() + ".n");
                try (FileOutputStream o = new FileOutputStream(n)) { o.write(d); } catch (IOException e) { Log.w("DJS", "pestañas", e); return; }
                n.renameTo(f);
            });
        } catch (JSONException e) { Log.w("DJS", "pestañas", e); }
    }
    private static byte[] leer(File f) throws IOException {
        try (FileInputStream i = new FileInputStream(f)) {
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            copiar(i, o);
            return o.toByteArray();
        }
    }
    private static void copiar(InputStream i, java.io.OutputStream o) throws IOException { byte[] b = new byte[65536]; for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n); }
    private static void borrar(File f) { File[] l = f.listFiles(); if (l != null) for (File x : l) borrar(x); f.delete(); }

    /* ───────────── Pantalla ───────────── */
    private void armar() {
        raiz = new FrameLayout(this);
        raiz.setBackgroundColor(Ui.NOCHE);
        marco = new FrameLayout(this);
        raiz.addView(marco, -1, -1);

        LinearLayout col = Ui.pila(this, true);
        marco.addView(col, -1, -1);
        web = new FrameLayout(this);
        col.addView(web, Ui.lp(-1, 0, 1));
        gecko = new GeckoView(this);
        gecko.coverUntilFirstPaint(Ui.NOCHE);
        gecko.setActivityContextDelegate(() -> this);
        web.addView(gecko, -1, -1);
        inicio = new ScrollView(this);
        inicio.setFillViewport(true);
        inicio.setBackgroundColor(Ui.NOCHE);
        inicioL = Ui.pila(this, true);
        inicioL.setGravity(Gravity.CENTER_HORIZONTAL);
        inicio.addView(inicioL, -1, -1);
        web.addView(inicio, -1, -1);

        buscarEn = Ui.pila(this, false);
        buscarEn.setBackgroundColor(Ui.OBSIDIANA);
        buscarEn.setVisibility(View.GONE);
        col.addView(buscarEn, Ui.lp(-1, dp(52), 0));
        barra = barra();
        col.addView(barra, Ui.lp(-1, dp(60), 0));

        capa = new FrameLayout(this);
        capa.setBackgroundColor(Ui.NOCHE);
        capa.setClickable(true);
        capa.setVisibility(View.GONE);
        raiz.addView(capa, -1, -1);
        setContentView(raiz);
        raiz.setOnApplyWindowInsetsListener((v, i) -> {
            WindowInsetsCompat w = WindowInsetsCompat.toWindowInsetsCompat(i, v);
            bordes = w.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            teclado = w.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            acomodar();
            return WindowInsetsCompat.CONSUMED.toWindowInsets();
        });
    }
    private void acomodar() {
        int abajo = Math.max(bordes.bottom, teclado);
        boolean encima = capa.getVisibility() == View.VISIBLE, casaV = actual != null && enCasa() && casaLista;
        if (completa) marco.setPadding(0, 0, 0, teclado);
        else if (casaV) marco.setPadding(bordes.left, 0, bordes.right, bordes.bottom); // el fondo llega hasta arriba y el teclado no mueve los widgets
        else marco.setPadding(bordes.left, bordes.top, bordes.right, abajo);
        capa.setPadding(bordes.left, bordes.top, bordes.right, abajo);
        barra.setVisibility(completa || teclado > 0 && !encima && !casaV ? View.GONE : View.VISIBLE);
        int alto = casaV && !encima ? Math.round(Math.max(0, teclado - bordes.bottom - dp(60)) / getResources().getDisplayMetrics().density) : 0;
        if (alto != tecladoDicho && puerto != null) { tecladoDicho = alto; mandar("teclado", "alto", alto); }
    }

    private View barra() {
        FrameLayout f = new FrameLayout(this);
        LinearLayout l = Ui.pila(this, false);
        l.setPadding(dp(4), 0, dp(4), 0);
        ImageView ini = Ui.icono(this, R.drawable.i_inicio, "Inicio", v -> alInicio()), men = Ui.icono(this, R.drawable.i_menu, "Menú", v -> menu());
        l.addView(ini, Ui.lp(dp(46), dp(48), 0));
        LinearLayout p = Ui.pila(this, false);
        pildora = p;
        candado = new ImageView(this);
        candado.setPadding(dp(14), 0, 0, 0);
        p.addView(candado, Ui.lp(dp(32), dp(18), 0));
        direccion = Ui.texto(this, "", 15.5f, Ui.PAPEL, false);
        direccion.setSingleLine();
        direccion.setEllipsize(TextUtils.TruncateAt.END);
        direccion.setPadding(dp(10), 0, 0, 0);
        p.addView(direccion, Ui.lp(0, -2, 1));
        recargar = Ui.icono(this, R.drawable.i_recargar, "Recargar", v -> { if (actual.sesion == null) return; if (actual.cargando) actual.sesion.stop(); else actual.sesion.reload(); });
        recargar.setScaleX(0.85f);
        recargar.setScaleY(0.85f);
        p.addView(recargar, Ui.lp(dp(42), dp(42), 0));
        p.setOnClickListener(v -> escribir(actual.inicio() ? "" : actual.url));
        p.setOnLongClickListener(v -> { if (!actual.inicio()) copiarTexto(actual.url); return true; });
        p.setContentDescription("Buscar o escribir dirección");
        l.addView(p, Ui.lp(0, dp(44), 1));
        cuenta = Ui.texto(this, "1", 13, Ui.PAPEL, true);
        cuenta.setGravity(Gravity.CENTER);
        FrameLayout c = new FrameLayout(this);
        c.addView(cuenta, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        c.setBackground(Ui.tocable(this, Color.TRANSPARENT, 24, 0));
        c.setContentDescription("Pestañas");
        c.setOnClickListener(v -> verTabs());
        l.addView(c, Ui.lp(dp(48), dp(48), 0));
        l.addView(men, Ui.lp(dp(42), dp(48), 0));
        iconos.addAll(List.of(ini, men, candado, recargar));
        navegacion = l;
        f.addView(l, -1, -1);
        edicion = Ui.pila(this, false);
        edicion.setPadding(dp(10), 0, dp(10), 0);
        String[][] bs = {{"Widgets", "widgets"}, {"Inclinar", "inclinar"}, {"Deshacer", "deshacer"}, {"Listo", "listo"}};
        for (String[] b : bs) {
            TextView v = Ui.boton(this, b[0], b[1].equals("listo"), x -> mandar("boton", "cual", b[1]));
            v.setPadding(dp(6), 0, dp(6), 0);
            LinearLayout.LayoutParams q = Ui.lp(0, dp(44), 1);
            q.setMargins(dp(4), 0, dp(4), 0);
            edicion.addView(v, q);
        }
        f.addView(edicion, -1, -1);
        avance = new View(this);
        avance.setPivotX(0);
        f.addView(avance, new FrameLayout.LayoutParams(-1, dp(2), Gravity.TOP));
        return f;
    }

    private void pintar() {
        boolean ini = actual.inicio();
        boolean propia = ini && (actual.privada || !casaLista); // privada, o la portada mientras carga el inicio
        inicio.setVisibility(propia ? View.VISIBLE : View.GONE);
        gecko.setVisibility(ini && actual.privada ? View.GONE : View.VISIBLE);
        boolean edita = enCasa() && casaEdita;
        navegacion.setVisibility(edita ? View.GONE : View.VISIBLE);
        edicion.setVisibility(edita ? View.VISIBLE : View.GONE);
        colores();
        // Los widgets se acomodan en vertical: en teléfonos, el inicio no gira.
        int giro = ini && getResources().getConfiguration().smallestScreenWidthDp < 600 ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        if (getRequestedOrientation() != giro) setRequestedOrientation(giro);
        acomodar();
        direccion.setText(ini ? "Busca o escribe una dirección" : Web.host(actual.url));
        candado.setImageResource(actual.privada ? R.drawable.i_privada : ini ? R.drawable.i_buscar : actual.segura ? R.drawable.i_candado : R.drawable.i_aviso);
        candado.setContentDescription(actual.privada ? "Privada" : ini ? "" : actual.segura ? "Conexión segura" : "Conexión no segura");
        recargar.setVisibility(ini ? View.GONE : View.VISIBLE);
        recargar.setImageResource(actual.cargando ? R.drawable.i_cerrar : R.drawable.i_recargar);
        recargar.setContentDescription(actual.cargando ? "Detener" : "Recargar");
        avance.setVisibility(!ini && actual.cargando ? View.VISIBLE : View.GONE);
        avance.setScaleX(Math.max(5, actual.progreso) / 100f);
        int n = 0;
        for (Tab t : tabs) if (t.privada == actual.privada) n++;
        cuenta.setText(n > 99 ? "∞" : String.valueOf(n));
        // Lo privado no sale en la vista de apps recientes ni en capturas.
        if (actual.privada) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }

    /** Colores de la paleta del inicio en la barra; lo privado va siempre con los de la casa. */
    private int color(String k, int casaDjs) {
        String v = paleta == null || actual.privada || paletaSolo && !actual.inicio() ? "" : paleta.optString(k);
        return v.matches("#[0-9a-fA-F]{6}") ? Color.parseColor(v) : casaDjs;
    }
    private void colores() {
        int texto = color("text", Ui.PAPEL), fondoB = color("toolbar", Ui.NOCHE);
        barra.setBackgroundColor(fondoB);
        raiz.setBackgroundColor(fondoB);
        pildora.setBackground(Ui.tocable(this, color("field", Ui.OBSIDIANA), 22, Ui.LINEA));
        direccion.setTextColor(actual.inicio() ? color("muted", Ui.GRIS) : texto);
        for (ImageView i : iconos) i.setColorFilter(texto);
        cuenta.setTextColor(texto);
        android.graphics.drawable.GradientDrawable g = Ui.caja(this, Color.TRANSPARENT, 6, 0);
        g.setStroke(dp(1.8f), texto);
        cuenta.setBackground(g);
        avance.setBackgroundColor(color("accent", Ui.LAMPARA));
        for (int i = 0; i < 4; i++) {
            boolean listo = i == 3;
            TextView b = (TextView) edicion.getChildAt(i);
            b.setTextColor(listo ? color("on-accent", Ui.SOBRE_LAMPARA) : texto);
            b.setBackground(Ui.tocable(this, listo ? color("accent", Ui.LAMPARA) : color("pill-strong", Ui.INDIGO), 6, i == 1 && casaInclina ? color("accent", Ui.LAMPARA) : 0));
        }
    }
    private void leerPaleta(String s) {
        paleta = null;
        paletaSolo = false;
        try { JSONObject o = new JSONObject(s); paleta = o.optJSONObject("colores"); paletaSolo = o.optBoolean("solo"); } catch (JSONException e) { /* la de la casa */ }
    }

    /* ───────────── Inicio (newtab/index.html) ───────────── */
    private boolean enCasa() { return actual.inicio() && !actual.privada; }
    private final Runnable soltarCasa = () -> {
        if (casa == null || gecko.getSession() == casa) return;
        casa.close();
        casa = null;
        puerto = null;
        casaLista = casaAbierta = casaEdita = casaInclina = false;
    };
    private GeckoSession casa() {
        if (casa != null || ext == null) return casa;
        GeckoSession s = casa = new GeckoSession();
        s.getWebExtensionController().setMessageDelegate(ext, new Mensajes(), "djs");
        s.setPromptDelegate(new Avisos(this));
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onCrash(GeckoSession x) { otra(x); }
            @Override public void onKill(GeckoSession x) { otra(x); }
            private void otra(GeckoSession x) {
                if (x != casa) return;
                if (gecko.getSession() == casa) gecko.releaseSession();
                soltarCasa.run();
                if (enCasa()) ui.postDelayed(() -> { if (enCasa()) { pintarInicio(); enganchar(); pintar(); } }, 600);
            }
        });
        s.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            // Los enlaces del inicio se abren en la pestaña, nunca dentro de él.
            @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession x, LoadRequest q) {
                if (q.uri.startsWith("moz-extension:") || q.uri.startsWith("about:") || q.uri.startsWith("blob:")) return GeckoResult.allow();
                if (Web.deRed(q.uri)) ui.post(() -> { if (enCasa()) ir(actual, q.uri); });
                return GeckoResult.deny();
            }
        });
        s.open(Motor.de(this));
        s.loadUri(ext.metaData.baseUrl + "inicio.html");
        return s;
    }
    private void mandar(String tipo, Object... kv) {
        try {
            JSONObject o = new JSONObject().put("tipo", tipo);
            for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]);
            if (casaLista && puerto != null) puerto.postMessage(o); else { cola.add(o); casa(); }
        } catch (JSONException e) { Log.w("DJS", "inicio", e); }
    }
    /** Suma lo bloqueado desde la última vez. */
    private void contar() { if (bloqueados > 0) { datos.bloqueado(bloqueados); bloqueados = 0; } }

    private final class Mensajes implements WebExtension.MessageDelegate, WebExtension.PortDelegate {
        @Override public void onConnect(WebExtension.Port p) { puerto = p; tecladoDicho = 0; p.setDelegate(this); }
        @Override public void onDisconnect(WebExtension.Port p) { if (p == puerto) { puerto = null; casaLista = false; } }
        @Override public void onPortMessage(Object m, WebExtension.Port p) {
            if (p != puerto || !(m instanceof JSONObject)) return;
            JSONObject o = (JSONObject) m;
            switch (o.optString("tipo")) {
                case "hola": hola(); break;
                case "datos": {
                    contar();
                    long[] n = datos.bloqueados();
                    try { p.postMessage(new JSONObject().put("tipo", "datos").put("total", n[0]).put("semana", n[1])); } catch (JSONException e) { /* imposible */ }
                    break;
                }
                case "paleta": {
                    String s = o.optString("paleta");
                    if (!s.equals(datos.p.getString("paleta", ""))) datos.p.edit().putString("paleta", s).apply();
                    leerPaleta(s);
                    colores();
                    break;
                }
                case "estado":
                    casaAbierta = o.optBoolean("abierto");
                    casaEdita = o.optBoolean("editando");
                    edicion.getChildAt(0).setAlpha(o.optBoolean("hoja") ? 0.45f : 1);
                    edicion.getChildAt(2).setVisibility(o.optBoolean("deshacer") ? View.VISIBLE : View.GONE);
                    if (o.optBoolean("inclinar") && !casaInclina) aviso("Toca un widget y arrastra el tirador de un lado", null, null);
                    casaInclina = o.optBoolean("inclinar");
                    pintar();
                    break;
                case "buscar": if (enCasa()) escribir(""); break;
                case "aviso": aviso(o.optString("texto"), null, null); break;
                case "migrado": datos.p.edit().remove("accesos").remove("frase").commit(); break;
                case "fondoListo": new File(getFilesDir(), "fondo").delete(); break;
                case "miniatura": { String n = o.optString("nombre"); disco.execute(() -> { String j = miniatura(n); ui.post(() -> mandar("miniatura", "nombre", n, "jpg", j)); }); break; }
                case "abrir": flujo(o.optJSONArray("urls")); break;
                default:
            }
        }
        private void hola() {
            String as = datos.p.getString("accesos", null), fr = datos.p.getString("frase", null);
            if ((as != null || fr != null) && !migrado) { // pasa al inicio nuevo lo de la versión 0.1; se borra al confirmarlo la página
                migrado = true;
                try { puerto.postMessage(new JSONObject().put("tipo", "migrar").put("accesos", as == null ? "" : as).put("frase", fr == null ? "" : fr)); return; }
                catch (JSONException e) { Log.w("DJS", "migrar", e); }
            }
            casaLista = true;
            for (JSONObject x : cola) puerto.postMessage(x);
            cola.clear();
            pintar();
            File f = new File(getFilesDir(), "fondo");
            if (f.exists()) disco.execute(() -> { try { String b = android.util.Base64.encodeToString(leer(f), android.util.Base64.NO_WRAP); ui.post(() -> mandar("fondo", "jpg", b)); } catch (IOException e) { Log.w("DJS", "fondo", e); } });
        }
    }
    /** Un cuadro del video que se acaba de elegir como fondo (ver elegirArchivos). */
    private String miniatura(String nombre) {
        File v = null;
        File[] ds = new File(getCacheDir(), "subidas").listFiles();
        if (ds != null) for (File d : ds) { File f = new File(d, new File(nombre).getName()); if (f.isFile() && (v == null || f.lastModified() >= v.lastModified())) v = f; }
        if (v == null) return "";
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(v.getPath());
            String dur = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            Bitmap b = r.getFrameAtTime(Math.min(1000, dur == null ? 0 : Long.parseLong(dur) / 2) * 1000);
            if (b == null) return "";
            float k = Math.min(1, 320f / Math.max(b.getWidth(), b.getHeight()));
            java.io.ByteArrayOutputStream s = new java.io.ByteArrayOutputStream();
            Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)), Math.max(1, Math.round(b.getHeight() * k)), true).compress(Bitmap.CompressFormat.JPEG, 75, s);
            return android.util.Base64.encodeToString(s.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (RuntimeException e) { Log.w("DJS", "miniatura", e); return ""; }
        finally { try { r.release(); } catch (IOException | RuntimeException e) { /* nada que soltar */ } }
    }
    /** Un flujo abre varias páginas: la primera a la vista y las demás dormidas hasta que entres. */
    private void flujo(JSONArray us) {
        Tab primera = null;
        for (int i = 0; us != null && i < Math.min(us.length(), 10); i++) {
            String u = us.optString(i);
            if (!Web.deRed(u)) continue;
            Tab t = nueva(false);
            t.url = u;
            t.segura = u.startsWith("https:");
            if (primera == null) primera = t;
        }
        if (primera != null) mostrar(primera);
    }

    /* ───────────── Pestañas ───────────── */
    Tab de(GeckoSession s) { for (Tab t : tabs) if (t.sesion == s) return t; return null; }
    private Tab nueva(boolean privada) {
        Tab t = new Tab(privada);
        t.escritorio = datos.si("escritorio", false);
        tabs.add(t);
        return t;
    }
    void abrirNueva(String url, Tab padre) {
        Tab t = nueva(padre != null && padre.privada);
        t.padre = padre;
        mostrar(t);
        ir(t, url);
    }
    private GeckoSession sesion(Tab t) {
        GeckoSessionSettings.Builder b = new GeckoSessionSettings.Builder().usePrivateMode(t.privada).useTrackingProtection(true).suspendMediaWhenInactive(false);
        GeckoSession s = new GeckoSession(b.build());
        modo(s, t.escritorio);
        Pagina d = new Pagina(t);
        s.setContentDelegate(d);
        s.setNavigationDelegate(d);
        s.setProgressDelegate(d);
        s.setPermissionDelegate(d);
        s.setHistoryDelegate(d);
        s.setMediaSessionDelegate(d);
        if (!t.privada) s.setContentBlockingDelegate(new ContentBlocking.Delegate() { @Override public void onContentBlocked(GeckoSession x, ContentBlocking.BlockEvent e) { bloqueados++; } });
        s.setPromptDelegate(new Avisos(this));
        t.sesion = s;
        return s;
    }
    private static void modo(GeckoSession s, boolean escritorio) {
        s.getSettings().setUserAgentMode(escritorio ? GeckoSessionSettings.USER_AGENT_MODE_DESKTOP : GeckoSessionSettings.USER_AGENT_MODE_MOBILE);
        s.getSettings().setViewportMode(escritorio ? GeckoSessionSettings.VIEWPORT_MODE_DESKTOP : GeckoSessionSettings.VIEWPORT_MODE_MOBILE);
    }
    private void despertar(Tab t) {
        if (t.sesion != null || t.inicio()) return;
        GeckoSession s = sesion(t);
        s.open(Motor.de(this));
        if (t.estado != null) s.restoreState(t.estado); else s.loadUri(t.url);
    }
    private void mostrar(Tab t) {
        if (actual != null && actual != t && actual.sesion != null) { actual.sesion.setActive(false); actual.usada = System.currentTimeMillis(); }
        salirCompleta();
        cerrarBuscarEn();
        actual = t;
        t.usada = System.currentTimeMillis();
        despertar(t);
        enganchar();
        if (t.inicio()) pintarInicio();
        pintar();
        dormir(DESPIERTAS);
    }
    private void enganchar() {
        GeckoSession s = enCasa() ? casa() : actual.sesion, antes = gecko.getSession();
        if (antes == s) return;
        gecko.releaseSession();
        ui.removeCallbacks(soltarCasa);
        if (antes == casa && casa != null) { casa.setActive(false); ui.postDelayed(soltarCasa, 120000); } // fuera de la vista se pausa; a los 2 min se suelta
        if (s != null) { gecko.coverUntilFirstPaint(Ui.NOCHE); gecko.setSession(s); s.setActive(true); }
    }
    private void ir(Tab t, String url) {
        if (t.sesion == null) { sesion(t).open(Motor.de(this)); }
        t.url = url;
        t.titulo = "";
        t.cargando = true;
        t.progreso = 5;
        t.segura = url.startsWith("https:");
        if (t == actual) { enganchar(); pintar(); }
        t.sesion.loadUri(url);
    }
    private void soltar(Tab t) {
        if (t.sesion == null) return;
        if (gecko.getSession() == t.sesion) gecko.releaseSession();
        t.sesion.close();
        t.sesion = null;
        t.cargando = t.sonando = false;
    }
    /** Duerme las pestañas de fondo menos usadas; conservan su historial y se recargan al volver. */
    private void dormir(int dejar) {
        List<Tab> l = new ArrayList<>();
        for (Tab t : tabs) if (t != actual && t.sesion != null && !t.sonando && (t.estado != null || !t.cargando)) l.add(t);
        l.sort((a, b) -> Long.compare(b.usada, a.usada));
        for (int i = dejar; i < l.size(); i++) soltar(l.get(i));
    }
    private void cerrar(Tab t) {
        int i = tabs.indexOf(t);
        soltar(t);
        tabs.remove(t);
        for (Tab x : tabs) if (x.padre == t) x.padre = null;
        if (t != actual) { pintar(); return; }
        Tab sig = t.padre != null && tabs.contains(t.padre) ? t.padre : null;
        for (int d = 0; sig == null && d <= tabs.size(); d++) for (int k : new int[] {i - 1 - d, i + d}) if (sig == null && k >= 0 && k < tabs.size() && tabs.get(k).privada == t.privada) sig = tabs.get(k);
        if (sig == null && !tabs.isEmpty()) sig = tabs.get(tabs.size() - 1);
        actual = null;
        mostrar(sig != null ? sig : nueva(false));
    }
    private void alInicio() {
        if (actual.inicio()) { if (casaAbierta) mandar("atras"); return; }
        for (Tab t : tabs) if (t.inicio() && t.privada == actual.privada) { mini(() -> mostrar(t)); return; }
        mini(() -> mostrar(nueva(actual.privada)));
    }
    /** Guarda la miniatura de lo que se ve y sigue. */
    private void mini(Runnable luego) {
        Tab t = actual;
        if (gecko.getSession() == null || gecko.getWidth() == 0 || t.inicio() && !casaLista) { luego.run(); return; }
        boolean[] ya = {false};
        Runnable una = () -> { if (!ya[0]) { ya[0] = true; luego.run(); } };
        ui.postDelayed(una, 350);
        gecko.capturePixels().accept(b -> {
            if (b != null) {
                int w = dp(170), h = Math.min(b.getHeight() * w / b.getWidth(), dp(220));
                Bitmap m = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
                android.graphics.Canvas c = new android.graphics.Canvas(m);
                float k = (float) w / b.getWidth();
                c.scale(k, k);
                Bitmap soft = b.getConfig() == Bitmap.Config.HARDWARE ? b.copy(Bitmap.Config.ARGB_8888, false) : b;
                c.drawBitmap(soft, 0, 0, new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG));
                t.mini = m;
            }
            una.run();
        }, x -> una.run());
    }

    private void volver() {
        if (capa.getVisibility() == View.VISIBLE) { cerrarCapa(); return; }
        if (completa && actual.sesion != null) { actual.sesion.exitFullScreen(); return; }
        if (buscarEn.getVisibility() == View.VISIBLE) { cerrarBuscarEn(); return; }
        if (enCasa() && casaAbierta) { mandar("atras"); return; }
        if (!actual.inicio()) {
            if (actual.atras && actual.sesion != null) { actual.sesion.goBack(); return; }
            if (actual.padre != null) { cerrar(actual); return; }
            soltar(actual);
            actual.url = actual.titulo = "";
            actual.estado = null;
            actual.atras = actual.adelante = false;
            mostrar(actual);
            return;
        }
        moveTaskToBack(true);
    }

    /* ───────────── Lo que cuenta cada página ───────────── */
    private final class Pagina implements GeckoSession.ContentDelegate, GeckoSession.NavigationDelegate, GeckoSession.ProgressDelegate, GeckoSession.PermissionDelegate, GeckoSession.HistoryDelegate, MediaSession.Delegate {
        private final Tab t;
        Pagina(Tab t) { this.t = t; }
        private void ver() { if (t == actual) pintar(); }

        @Override public void onTitleChange(GeckoSession s, String x) {
            t.titulo = x == null ? "" : x;
            if (!t.privada && Web.deRed(t.url) && !t.titulo.isEmpty()) datos.titulo(t.url, t.titulo);
        }
        @Override public void onCloseRequest(GeckoSession s) { if (tabs.contains(t) && t.padre != null) cerrar(t); }
        @Override public void onFullScreen(GeckoSession s, boolean si) { if (t == actual) { if (si) entrarCompleta(); else salirCompleta(); } }
        @Override public void onContextMenu(GeckoSession s, int x, int y, ContextElement e) { if (t == actual) menuEnlace(e); }
        @Override public void onExternalResponse(GeckoSession s, WebResponse r) { Descargas.pedir(MainActivity.this, r); }
        @Override public void onCrash(GeckoSession s) { caida(s); }
        @Override public void onKill(GeckoSession s) { caida(s); }
        private void caida(GeckoSession s) {
            if (t.sesion != s) return;
            soltar(t);
            if (t != actual) return; // se recarga al volver a ella
            if (t.caida) { t.estado = null; t.url = ""; aviso("Esa página se cierra sola. Te llevamos al inicio.", null, null); }
            t.caida = true;
            ui.postDelayed(() -> t.caida = false, 20000);
            mostrar(t);
        }

        @Override public void onLocationChange(GeckoSession s, String url, List<ContentPermission> p, Boolean gesto) {
            if (url == null || url.equals("about:blank") || url.startsWith("data:text/html;charset=utf-8;base64,")) return;
            t.url = url;
            ver();
        }
        @Override public void onCanGoBack(GeckoSession s, boolean si) { t.atras = si; }
        @Override public void onCanGoForward(GeckoSession s, boolean si) { t.adelante = si; }
        @Override public GeckoResult<AllowOrDeny> onLoadRequest(GeckoSession s, LoadRequest r) {
            String e = Uri.parse(r.uri).getScheme();
            if (e == null) return GeckoResult.allow();
            switch (e.toLowerCase()) {
                case "http": case "https": case "about": case "data": case "blob": case "javascript": case "moz-extension": case "resource": case "view-source": return GeckoResult.allow();
                default: if (t == actual) otraApp(r.uri, t); return GeckoResult.deny();
            }
        }
        @Override public GeckoResult<GeckoSession> onNewSession(GeckoSession s, String url) {
            Tab n = nueva(t.privada);
            n.padre = t;
            n.escritorio = t.escritorio;
            n.url = url == null || url.isEmpty() ? "about:blank" : url;
            GeckoSession x = sesion(n);
            ui.post(() -> { if (tabs.contains(n)) mostrar(n); }); // Gecko la abre al recibirla
            return GeckoResult.fromValue(x);
        }
        @Override public GeckoResult<String> onLoadError(GeckoSession s, String url, WebRequestError e) {
            if (url != null) t.url = url;
            t.segura = false;
            return GeckoResult.fromValue(Web.error(url, e));
        }

        @Override public void onPageStart(GeckoSession s, String url) { t.cargando = true; t.progreso = 5; ver(); }
        @Override public void onPageStop(GeckoSession s, boolean bien) { t.cargando = false; ver(); }
        @Override public void onProgressChange(GeckoSession s, int n) { t.progreso = n; if (t == actual) avance.setScaleX(Math.max(5, n) / 100f); }
        @Override public void onSecurityChange(GeckoSession s, SecurityInformation i) { t.segura = i.isSecure; ver(); }
        @Override public void onSessionStateChange(GeckoSession s, GeckoSession.SessionState e) { t.estado = e; }

        @Override public GeckoResult<Boolean> onVisited(GeckoSession s, String url, String antes, int f) {
            if (!t.privada && (f & VISIT_TOP_LEVEL) != 0 && (f & (VISIT_UNRECOVERABLE_ERROR | VISIT_REDIRECT_SOURCE | VISIT_REDIRECT_SOURCE_PERMANENT)) == 0 && Web.deRed(url)) datos.visita(url);
            return GeckoResult.fromValue(true);
        }

        @Override public void onPlay(GeckoSession s, MediaSession m) { t.sonando = true; }
        @Override public void onPause(GeckoSession s, MediaSession m) { t.sonando = false; }
        @Override public void onStop(GeckoSession s, MediaSession m) { t.sonando = false; }
        @Override public void onDeactivated(GeckoSession s, MediaSession m) { t.sonando = false; }

        @Override public void onAndroidPermissionsRequest(GeckoSession s, String[] p, Callback c) {
            List<String> faltan = new ArrayList<>();
            for (String x : p) if (checkSelfPermission(x) != PackageManager.PERMISSION_GRANTED) faltan.add(x);
            if (faltan.isEmpty()) { c.grant(); return; }
            if (permisos != null) { c.reject(); return; }
            permisos = c;
            requestPermissions(faltan.toArray(new String[0]), PERMISOS);
        }
        @Override public GeckoResult<Integer> onContentPermissionRequest(GeckoSession s, ContentPermission p) {
            String que;
            switch (p.permission) {
                case PERMISSION_AUTOPLAY_INAUDIBLE: case PERMISSION_MEDIA_KEY_SYSTEM_ACCESS: return GeckoResult.fromValue(ContentPermission.VALUE_ALLOW);
                case PERMISSION_GEOLOCATION: que = "saber tu ubicación"; break;
                case PERMISSION_PERSISTENT_STORAGE: que = "guardar datos en tu teléfono"; break;
                case PERMISSION_STORAGE_ACCESS: que = "usar sus cookies dentro de este sitio"; break;
                case PERMISSION_LOCAL_DEVICE_ACCESS: case PERMISSION_LOCAL_NETWORK_ACCESS: que = "conectarse a aparatos de tu red"; break;
                default: return GeckoResult.fromValue(ContentPermission.VALUE_DENY); // avisos, sonido automático, realidad virtual
            }
            if (t != actual) return GeckoResult.fromValue(ContentPermission.VALUE_DENY);
            String quien = p.permission == PERMISSION_STORAGE_ACCESS && p.thirdPartyOrigin != null ? p.thirdPartyOrigin : p.uri;
            GeckoResult<Integer> r = new GeckoResult<>();
            preguntar(Web.host(quien) + " quiere " + que, si -> { r.complete(si ? ContentPermission.VALUE_ALLOW : ContentPermission.VALUE_DENY); return null; });
            return r;
        }
        @Override public void onMediaPermissionRequest(GeckoSession s, String url, MediaSource[] v, MediaSource[] a, MediaCallback c) {
            if (t != actual) { c.reject(); return; }
            MediaSource cam = null, mic = null;
            if (v != null) for (MediaSource x : v) if (x.source == MediaSource.SOURCE_CAMERA && (cam == null || x.name != null && x.name.toLowerCase().contains("front"))) cam = x;
            if (a != null) for (MediaSource x : a) if (mic == null && x.source == MediaSource.SOURCE_MICROPHONE) mic = x;
            if (cam == null && mic == null) { c.reject(); return; }
            final MediaSource cc = cam, mm = mic;
            preguntar(Web.host(url) + " quiere usar " + (cam != null && mic != null ? "la cámara y el micrófono" : cam != null ? "la cámara" : "el micrófono"), si -> { if (si) c.grant(cc, mm); else c.reject(); return null; });
        }
    }
    private void preguntar(String que, Function<Boolean, Void> r) {
        boolean[] ya = {false};
        AlertDialog d = new AlertDialog.Builder(this).setTitle("¿Permitir?").setMessage(que + ".")
            .setPositiveButton("Permitir", (x, y) -> { ya[0] = true; r.apply(true); }).setNegativeButton("No permitir", null).create();
        d.setOnDismissListener(x -> { if (!ya[0]) r.apply(false); });
        d.show();
    }
    @Override public void onRequestPermissionsResult(int k, String[] p, int[] r) {
        if (k != PERMISOS || permisos == null) return;
        // Con ubicación basta la aproximada.
        boolean todo = r.length > 0, ubic = false, soloUbic = p.length > 0;
        for (int i = 0; i < r.length; i++) {
            boolean si = r[i] == PackageManager.PERMISSION_GRANTED, u = p[i].equals(Manifest.permission.ACCESS_FINE_LOCATION) || p[i].equals(Manifest.permission.ACCESS_COARSE_LOCATION);
            todo &= si;
            ubic |= si && u;
            soloUbic &= u;
        }
        GeckoSession.PermissionDelegate.Callback c = permisos;
        permisos = null;
        if (todo || soloUbic && ubic) c.grant(); else c.reject();
    }

    /** Enlaces de otras apps (tel:, mailto:, intent:…): se pregunta antes de salir. */
    private void otraApp(String uri, Tab t) {
        Intent i;
        try { i = uri.startsWith("intent:") ? Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, Uri.parse(uri)); } catch (java.net.URISyntaxException e) { return; }
        String plan = i.getStringExtra("browser_fallback_url");
        // Una página no elige componentes internos ni recibe permisos sobre archivos.
        Intent x = new Intent(i.getAction() == null ? Intent.ACTION_VIEW : i.getAction(), i.getData()).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        x.setPackage(i.getPackage());
        String esq = i.getScheme();
        if ("file".equals(esq) || "content".equals(esq)) return;
        new AlertDialog.Builder(this).setTitle("¿Abrir en otra app?").setMessage(Web.host(t.url) + " quiere abrir otra app de tu teléfono.")
            .setPositiveButton("Abrir", (d, w) -> {
                try { startActivity(x); }
                catch (RuntimeException e) { if (Web.deRed(plan)) ir(t, plan); else aviso("No tienes una app para abrir ese enlace", null, null); }
            }).setNegativeButton("Quedarme aquí", null).show();
    }

    private void entrarCompleta() {
        completa = true;
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), raiz);
        c.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        c.hide(WindowInsetsCompat.Type.systemBars());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) { WindowManager.LayoutParams a = getWindow().getAttributes(); a.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES; getWindow().setAttributes(a); }
        acomodar();
    }
    private void salirCompleta() {
        if (!completa) return;
        completa = false;
        WindowCompat.getInsetsController(getWindow(), raiz).show(WindowInsetsCompat.Type.systemBars());
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        acomodar();
    }

    private void pintarInicio() {
        LinearLayout l = inicioL;
        l.removeAllViews();
        l.addView(new View(this), Ui.lp(1, 0, 1));
        if (actual.privada) {
            ImageView i = new ImageView(this);
            i.setImageResource(R.drawable.i_privada);
            l.addView(i, Ui.lp(dp(56), dp(56), 0));
            TextView t = Ui.texto(this, "Pestaña privada", 24, Ui.PAPEL, false);
            t.setTypeface(Ui.titulo(this));
            t.setPadding(0, dp(16), 0, dp(8));
            l.addView(t, Ui.lp(-2, -2, 0));
            TextView m = Ui.texto(this, "Al cerrarla no quedan historial ni cookies. Tu proveedor de internet y los sitios sí pueden ver tu visita.", 15, Ui.GRIS, false);
            m.setGravity(Gravity.CENTER);
            m.setPadding(dp(36), 0, dp(36), 0);
            l.addView(m, Ui.lp(-1, -2, 0));
            l.addView(new View(this), Ui.lp(1, 0, 1.6f));
            return;
        }
        // Portada mientras arranca el motor.
        ImageView i = new ImageView(this);
        i.setImageResource(R.drawable.logo);
        i.setContentDescription("DJS Browser");
        i.setAdjustViewBounds(true);
        l.addView(i, Ui.lp(dp(168), -2, 0));
        l.addView(new View(this), Ui.lp(1, 0, 1.3f));
    }

    /* ───────────── Archivos para subir ───────────── */
    void elegirArchivos(GeckoSession.PromptDelegate.FilePrompt p, GeckoResult<GeckoSession.PromptDelegate.PromptResponse> r) {
        if (archivos != null || p.type == GeckoSession.PromptDelegate.FilePrompt.Type.FOLDER) { r.complete(p.dismiss()); return; }
        List<String> m = new ArrayList<>();
        if (p.mimeTypes != null) for (String x : p.mimeTypes) {
            if (x.startsWith(".")) x = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(x.substring(1).toLowerCase());
            if (x != null && x.contains("/")) m.add(x);
        }
        Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType(m.size() == 1 ? m.get(0) : "*/*");
        if (m.size() > 1) i.putExtra(Intent.EXTRA_MIME_TYPES, m.toArray(new String[0]));
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE);
        archivos = p;
        archivosR = r;
        try { startActivityForResult(i, ARCHIVOS); } catch (RuntimeException e) { archivos = null; r.complete(p.dismiss()); }
    }
    @Override protected void onActivityResult(int k, int res, Intent d) {
        super.onActivityResult(k, res, d);
        if (k != ARCHIVOS || archivos == null) return;
        GeckoSession.PromptDelegate.FilePrompt p = archivos;
        GeckoResult<GeckoSession.PromptDelegate.PromptResponse> r = archivosR;
        archivos = null;
        List<Uri> us = new ArrayList<>();
        if (res == RESULT_OK && d != null) {
            ClipData c = d.getClipData();
            if (c != null) for (int i = 0; i < c.getItemCount(); i++) us.add(c.getItemAt(i).getUri()); else if (d.getData() != null) us.add(d.getData());
        }
        if (us.isEmpty()) { r.complete(p.dismiss()); return; }
        // Gecko necesita un archivo real: se copia a la caché, que se vacía al abrir la app.
        disco.execute(() -> {
            List<Uri> l = new ArrayList<>();
            for (Uri u : us) {
                try {
                    String n = "archivo";
                    try (Cursor c = getContentResolver().query(u, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) { if (c != null && c.moveToFirst() && c.getString(0) != null) n = c.getString(0); }
                    File dir = new File(getCacheDir(), "subidas/" + System.nanoTime());
                    dir.mkdirs();
                    File f = new File(dir, n.replaceAll("[/\\\\\\p{Cntrl}]", "_"));
                    if (!f.getCanonicalPath().startsWith(dir.getCanonicalPath() + "/")) f = new File(dir, "archivo");
                    try (InputStream i = getContentResolver().openInputStream(u); FileOutputStream o = new FileOutputStream(f)) { if (i == null) throw new IOException("vacío"); copiar(i, o); }
                    l.add(Uri.fromFile(f));
                } catch (IOException | RuntimeException e) { Log.w("DJS", "subir", e); }
            }
            ui.post(() -> {
                if (p.isComplete()) return;
                if (l.isEmpty()) { r.complete(p.dismiss()); aviso("No se pudo leer el archivo", null, null); }
                else r.complete(p.type == GeckoSession.PromptDelegate.FilePrompt.Type.MULTIPLE ? p.confirm(this, l.toArray(new Uri[0])) : p.confirm(this, l.get(0)));
            });
        });
    }

    /* ───────────── Pantallas encima ───────────── */
    private void abrirCapa(View v) {
        capa.removeAllViews();
        capa.addView(v, -1, -1);
        capa.setVisibility(View.VISIBLE);
        acomodar();
    }
    private void cerrarCapa() {
        if (capa.getVisibility() != View.VISIBLE) return;
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(raiz.getWindowToken(), 0);
        capa.setVisibility(View.GONE);
        capa.removeAllViews();
        acomodar();
    }
    private void teclado(EditText e) {
        e.requestFocus();
        e.post(() -> getSystemService(InputMethodManager.class).showSoftInput(e, 0));
    }
    private EditText entrada(String pista) {
        EditText e = new EditText(this);
        e.setHint(pista);
        e.setHintTextColor(Ui.GRIS);
        e.setTextColor(Ui.PAPEL);
        e.setTextSize(16.5f);
        e.setTypeface(Ui.texto(this));
        e.setSingleLine();
        e.setBackground(null);
        return e;
    }
    private interface Cambio { void va(String s); }
    private static void alCambiar(EditText e, Cambio c) {
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) { c.va(s.toString()); }
        });
    }
    private View filaPagina(int icono, String t, String d, Runnable al, Runnable largo) {
        LinearLayout f = Ui.pila(this, false);
        f.setPadding(dp(18), dp(9), dp(14), dp(9));
        f.setBackground(Ui.tocable(this, Color.TRANSPARENT, 0, 0));
        ImageView i = new ImageView(this);
        i.setImageResource(icono);
        i.setAlpha(0.7f);
        f.addView(i, Ui.lp(dp(20), dp(20), 0));
        LinearLayout x = Ui.pila(this, true);
        x.setPadding(dp(16), 0, 0, 0);
        TextView a = Ui.texto(this, t, 16, Ui.PAPEL, false);
        a.setSingleLine();
        a.setEllipsize(TextUtils.TruncateAt.END);
        x.addView(a);
        if (d != null) {
            TextView b = Ui.texto(this, d, 13, Ui.GRIS, false);
            b.setSingleLine();
            b.setEllipsize(TextUtils.TruncateAt.END);
            x.addView(b);
        }
        f.addView(x, Ui.lp(0, -2, 1));
        f.setMinimumHeight(dp(52));
        f.setOnClickListener(v -> al.run());
        if (largo != null) f.setOnLongClickListener(v -> { largo.run(); return true; });
        return f;
    }

    private void escribir(String antes) {
        LinearLayout col = Ui.pila(this, true);
        ScrollView s = new ScrollView(this);
        s.setFillViewport(true);
        LinearLayout l = Ui.pila(this, true);
        l.setGravity(Gravity.BOTTOM);
        s.addView(l, -1, -1);
        col.addView(s, Ui.lp(-1, 0, 1));
        LinearLayout p = Ui.pila(this, false);
        p.setBackground(Ui.caja(this, Ui.OBSIDIANA, 24, Ui.LAMPARA));
        EditText e = entrada("Busca o escribe una dirección");
        e.setText(antes);
        e.setSelectAllOnFocus(true);
        e.setPadding(dp(18), 0, dp(4), 0);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        e.setImeOptions(EditorInfo.IME_ACTION_GO | (actual.privada ? EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING : 0));
        p.addView(e, Ui.lp(0, -1, 1));
        p.addView(Ui.icono(this, R.drawable.i_cerrar, "Borrar", v -> { if (e.length() == 0) cerrarCapa(); else e.setText(""); }), Ui.lp(dp(46), dp(46), 0));
        LinearLayout.LayoutParams lp = Ui.lp(-1, dp(50), 0);
        lp.setMargins(dp(10), dp(6), dp(10), dp(8));
        col.addView(p, lp);
        Cambio ir = q -> { if (q.trim().isEmpty()) return; Tab t = actual; cerrarCapa(); ir(t, Web.destino(q, datos.buscador()[2])); };
        e.setOnEditorActionListener((v, a, ev) -> { ir.va(e.getText().toString()); return true; });
        Cambio lista = q -> {
            l.removeAllViews();
            String k = q.trim();
            List<Datos.Pagina> r = k.isEmpty() || k.equals(antes) ? datos.historial("") : datos.sugerir(k);
            for (int i = Math.min(r.size(), 6) - 1; i >= 0; i--) {
                Datos.Pagina x = r.get(i);
                l.addView(filaPagina(R.drawable.i_historial, x.titulo, Web.host(x.url), () -> ir.va(x.url), () -> { e.setText(x.url); e.setSelection(e.length()); }));
            }
            if (!k.isEmpty() && !k.equals(antes)) l.addView(filaPagina(R.drawable.i_buscar, k, "Buscar con " + datos.buscador()[1], () -> { Tab t = actual; cerrarCapa(); ir(t, datos.buscador()[2] + Uri.encode(k)); }, null));
            s.post(() -> s.scrollTo(0, l.getHeight())); // fullScroll robaría el foco al teclado
        };
        alCambiar(e, lista);
        abrirCapa(col);
        lista.va(antes);
        teclado(e);
        e.selectAll();
    }

    private void verTabs() { mini(() -> pintarTabs(actual.privada)); }
    private void pintarTabs(boolean priv) {
        LinearLayout col = Ui.pila(this, true);
        LinearLayout top = Ui.pila(this, false);
        top.setPadding(dp(14), dp(8), dp(6), dp(8));
        for (boolean x : new boolean[] {false, true}) {
            TextView b = Ui.texto(this, x ? "Privadas" : "Pestañas", 15, x == priv ? Ui.PAPEL : Ui.GRIS, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(16), 0, dp(16), 0);
            b.setBackground(Ui.tocable(this, x == priv ? Ui.INDIGO : Color.TRANSPARENT, 20, 0));
            b.setSelected(x == priv);
            b.setOnClickListener(v -> pintarTabs(x));
            top.addView(b, Ui.lp(-2, dp(40), 0));
        }
        top.addView(new View(this), Ui.lp(0, 1, 1));
        top.addView(Ui.icono(this, R.drawable.i_borrar, "Cerrar todas", v -> new AlertDialog.Builder(this).setTitle(priv ? "¿Cerrar las privadas?" : "¿Cerrar todas las pestañas?").setNegativeButton("Cancelar", null).setPositiveButton("Cerrar", (d, w) -> {
            for (Tab t : new ArrayList<>(tabs)) if (t.privada == priv) { soltar(t); tabs.remove(t); }
            if (!tabs.contains(actual)) { actual = null; mostrar(tabs.isEmpty() ? nueva(false) : tabs.get(tabs.size() - 1)); } else pintar();
            cerrarCapa();
        }).show()), Ui.lp(dp(46), dp(46), 0));
        col.addView(top, Ui.lp(-1, -2, 0));

        ScrollView s = new ScrollView(this);
        GridLayout g = new GridLayout(this);
        int cols = getResources().getConfiguration().screenWidthDp >= 560 ? 4 : 2, ancho = (raiz.getWidth() - bordes.left - bordes.right - dp(12)) / cols;
        g.setColumnCount(cols);
        g.setPadding(dp(6), 0, dp(6), dp(12));
        View[] ver = {null};
        for (Tab t : tabs) {
            if (t.privada != priv) continue;
            View v = tarjeta(t);
            if (t == actual) ver[0] = v;
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = ancho - dp(12);
            p.height = dp(210);
            p.setMargins(dp(6), dp(6), dp(6), dp(6));
            g.addView(v, p);
        }
        if (g.getChildCount() == 0) {
            TextView n = Ui.texto(this, priv ? "No tienes pestañas privadas abiertas." : "No tienes pestañas abiertas.", 15, Ui.GRIS, false);
            n.setPadding(dp(20), dp(40), dp(20), 0);
            g.setColumnCount(1);
            g.addView(n);
        }
        s.addView(g);
        col.addView(s, Ui.lp(-1, 0, 1));
        LinearLayout.LayoutParams p = Ui.lp(-1, dp(46), 0);
        p.setMargins(dp(14), dp(8), dp(14), dp(12));
        col.addView(Ui.boton(this, priv ? "Nueva pestaña privada" : "Nueva pestaña", true, v -> { mostrar(nueva(priv)); cerrarCapa(); }), p);
        abrirCapa(col);
        if (ver[0] != null) s.post(() -> s.scrollTo(0, Math.max(0, ver[0].getTop() - dp(60))));
    }
    private View tarjeta(Tab t) {
        LinearLayout c = Ui.pila(this, true);
        c.setBackground(Ui.caja(this, Ui.OBSIDIANA, 12, t == actual ? Ui.LAMPARA : Ui.LINEA));
        c.setPadding(dp(1.5f), dp(1.5f), dp(1.5f), dp(1.5f));
        c.setOutlineProvider(new ViewOutlineProvider() { @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(12)); } });
        c.setClipToOutline(true);
        LinearLayout top = Ui.pila(this, false);
        TextView n = Ui.texto(this, t.nombre(), 13.5f, Ui.PAPEL, true);
        n.setSingleLine();
        n.setEllipsize(TextUtils.TruncateAt.END);
        n.setPadding(dp(12), 0, 0, 0);
        top.addView(n, Ui.lp(0, -2, 1));
        ImageView x = Ui.icono(this, R.drawable.i_cerrar, "Cerrar " + t.nombre(), v -> {
            boolean ultima = true;
            for (Tab o : tabs) if (o != t && o.privada == t.privada) ultima = false;
            cerrar(t);
            if (ultima && !t.privada) cerrarCapa(); else pintarTabs(t.privada);
        });
        x.setScaleX(0.75f);
        x.setScaleY(0.75f);
        top.addView(x, Ui.lp(dp(42), dp(42), 0));
        c.addView(top, Ui.lp(-1, dp(42), 0));
        if (t.mini != null) {
            ImageView i = new ImageView(this);
            i.setImageBitmap(t.mini);
            i.setScaleType(ImageView.ScaleType.MATRIX);
            i.addOnLayoutChangeListener((v, l, a, r, b, q, w, e, y) -> { android.graphics.Matrix m = new android.graphics.Matrix(); float k = (float) (r - l) / t.mini.getWidth(); m.setScale(k, k); i.setImageMatrix(m); });
            c.addView(i, Ui.lp(-1, 0, 1));
        } else {
            TextView i = Ui.texto(this, t.inicio() ? "DJS" : Web.host(t.url).substring(0, 1).toUpperCase(), 34, 0x80F4F9FC, false);
            i.setTypeface(Ui.titulo(this));
            i.setGravity(Gravity.CENTER);
            i.setBackgroundColor(Ui.NOCHE);
            c.addView(i, Ui.lp(-1, 0, 1));
        }
        c.setContentDescription("Ir a " + t.nombre());
        c.setOnClickListener(v -> { mostrar(t); cerrarCapa(); });
        return c;
    }

    private void lista(boolean fav) {
        LinearLayout col = Ui.pila(this, true);
        LinearLayout top = Ui.pila(this, false);
        top.setPadding(dp(4), dp(4), dp(4), dp(4));
        top.addView(Ui.icono(this, R.drawable.i_atras, "Volver", v -> cerrarCapa()), Ui.lp(dp(46), dp(46), 0));
        EditText q = entrada(fav ? "Buscar en favoritos" : "Buscar en el historial");
        top.addView(q, Ui.lp(0, dp(48), 1));
        LinearLayout l = Ui.pila(this, true);
        Cambio pinta = k -> {
            l.removeAllViews();
            List<Datos.Pagina> r = fav ? datos.favoritos(k.trim()) : datos.historial(k.trim());
            if (r.isEmpty()) {
                TextView n = Ui.texto(this, !k.trim().isEmpty() ? "Nada con ese nombre." : fav ? "Guarda páginas con la estrella del menú y aparecerán aquí." : "Aún no hay historial.", 15, Ui.GRIS, false);
                n.setPadding(dp(20), dp(28), dp(20), 0);
                l.addView(n);
            }
            for (Datos.Pagina x : r.subList(0, Math.min(r.size(), 200))) {
                View[] f = {null};
                f[0] = filaPagina(fav ? R.drawable.i_estrella : R.drawable.i_historial, x.titulo, x.url, () -> { cerrarCapa(); ir(actual, x.url); }, () -> {
                    Ui.Hoja h = new Ui.Hoja(this, x.titulo);
                    h.fila(R.drawable.i_mas, "Abrir en pestaña nueva", null, () -> { cerrarCapa(); abrirNueva(x.url, null); });
                    h.fila(R.drawable.i_borrar, "Quitar de la lista", null, () -> { if (fav) datos.favorito(x.url, null, false); else datos.olvidar(x.url); l.removeView(f[0]); });
                    h.ver();
                });
                l.addView(f[0]);
            }
        };
        alCambiar(q, pinta);
        if (!fav) top.addView(Ui.icono(this, R.drawable.i_borrar, "Borrar historial", v -> new AlertDialog.Builder(this).setTitle("¿Borrar todo el historial?").setMessage("No se puede deshacer.").setNegativeButton("Cancelar", null).setPositiveButton("Borrar", (d, w) -> { datos.olvidarTodo(); pinta.va(""); }).show()), Ui.lp(dp(46), dp(46), 0));
        col.addView(top);
        ScrollView s = new ScrollView(this);
        s.addView(l);
        col.addView(s, Ui.lp(-1, 0, 1));
        abrirCapa(col);
        pinta.va("");
    }

    /* ───────────── Menús ───────────── */
    private void menu() {
        Ui.Hoja h = new Ui.Hoja(this, null);
        boolean pag = !actual.inicio();
        if (pag) {
            LinearLayout f = Ui.pila(this, false);
            boolean fav = datos.esFavorito(actual.url);
            Object[][] bs = {
                {R.drawable.i_adelante, "Adelante", (Runnable) () -> { if (actual.sesion != null) actual.sesion.goForward(); }},
                {fav ? R.drawable.i_estrella_llena : R.drawable.i_estrella, fav ? "Quitar de favoritos" : "Guardar en favoritos", (Runnable) () -> { datos.favorito(actual.url, actual.titulo, !fav); aviso(fav ? "Quitada de favoritos" : "Guardada en favoritos", null, null); }},
                {R.drawable.i_compartir, "Compartir", (Runnable) () -> compartir(actual.url)},
                {R.drawable.i_buscar, "Buscar en la página", (Runnable) this::buscarEnPagina},
            };
            for (Object[] b : bs) {
                ImageView i = Ui.icono(this, (int) b[0], (String) b[1], v -> { h.d.dismiss(); ((Runnable) b[2]).run(); });
                if (b[1].equals("Adelante") && !actual.adelante) { i.setEnabled(false); i.setAlpha(0.35f); }
                f.addView(i, Ui.lp(0, dp(52), 1));
            }
            h.l.addView(f, Ui.lp(-1, -2, 0));
        }
        h.fila(R.drawable.i_mas, "Nueva pestaña", null, () -> mini(() -> mostrar(nueva(false))));
        h.fila(R.drawable.i_privada, "Nueva pestaña privada", null, () -> mini(() -> mostrar(nueva(true))));
        h.fila(R.drawable.i_estrella, "Favoritos", null, () -> lista(true));
        h.fila(R.drawable.i_historial, "Historial", null, () -> lista(false));
        h.fila(R.drawable.i_descargar, "Descargas", null, () -> { try { startActivity(new Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS)); } catch (RuntimeException e) { aviso("Busca tus descargas en la app Archivos", null, null); } });
        if (pag) {
            h.fila(R.drawable.i_escritorio, "Versión de escritorio", actual.escritorio ? "Activada" : "", () -> {
                actual.escritorio = !actual.escritorio;
                if (actual.sesion != null) { modo(actual.sesion, actual.escritorio); actual.sesion.reload(); }
            });
            h.fila(R.drawable.i_inicio, "Añadir al inicio", null, () -> mandar("acceso", "nombre", actual.nombre(), "url", actual.url));
        }
        h.fila(R.drawable.i_ajustes, "Ajustes", null, this::ajustes);
        h.ver();
    }
    private void ajustes() {
        Ui.Hoja h = new Ui.Hoja(this, "Ajustes");
        h.fila(R.drawable.i_buscar, "Buscador", datos.buscador()[1], () -> {
            Ui.Hoja b = new Ui.Hoja(this, "Buscador");
            for (String[] x : Datos.BUSCADORES) b.fila(0, x[1], x == datos.buscador() ? "Elegido" : "", () -> { datos.p.edit().putString("buscador", x[0]).apply(); ajustes(); });
            b.ver();
        });
        boolean ubo = datos.si("ubo", true);
        h.fila(R.drawable.i_escudo, "Bloquear anuncios", !ubo ? "No" : Motor.ubo != null ? "Sí" : Motor.instalando ? "Instalando…" : "Sin instalar", () -> Motor.bloqueador(Motor.ubo == null || !ubo, datos, () -> aviso(datos.si("ubo", true) ? "Bloqueador activado. Recarga la página." : "Bloqueador desactivado. Recarga la página.", null, null)));
        boolean esc = datos.si("escritorio", false);
        h.fila(R.drawable.i_escritorio, "Siempre versión de escritorio", esc ? "Sí" : "No", () -> { datos.pon("escritorio", !esc); ajustes(); });
        h.fila(R.drawable.i_inicio, "Usar como navegador principal", null, this::predeterminado);
        h.fila(R.drawable.i_borrar, "Borrar datos de navegación", null, this::borrarDatos);
        TextView v = Ui.texto(this, "DJS Browser " + BuildConfig.VERSION_NAME + " · Gecko " + org.mozilla.geckoview.BuildConfig.MOZILLA_VERSION, 13, Ui.GRIS, false);
        v.setPadding(dp(14), dp(12), dp(14), dp(4));
        h.l.addView(v);
        h.ver();
    }
    private void predeterminado() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager r = getSystemService(RoleManager.class);
                if (r.isRoleHeld(RoleManager.ROLE_BROWSER)) { aviso("DJS Browser ya es tu navegador principal", null, null); return; }
                if (r.isRoleAvailable(RoleManager.ROLE_BROWSER)) { startActivityForResult(r.createRequestRoleIntent(RoleManager.ROLE_BROWSER), 9); return; }
            }
            startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        } catch (RuntimeException e) { aviso("Cámbialo en los ajustes de tu teléfono", null, null); }
    }
    private void borrarDatos() {
        String[] n = {"Historial", "Cookies y sesiones", "Archivos temporales"};
        boolean[] m = {true, false, true};
        new AlertDialog.Builder(this).setTitle("Borrar datos").setMultiChoiceItems(n, m, (d, i, si) -> m[i] = si).setNegativeButton("Cancelar", null).setPositiveButton("Borrar", (d, w) -> {
            if (m[0]) datos.olvidarTodo();
            long f = (m[1] ? StorageController.ClearFlags.COOKIES | StorageController.ClearFlags.DOM_STORAGES | StorageController.ClearFlags.AUTH_SESSIONS : 0) | (m[2] ? StorageController.ClearFlags.ALL_CACHES : 0);
            if (f == 0) { if (m[0]) aviso("Historial borrado", null, null); return; }
            Motor.de(this).getStorageController().clearData(f).accept(x -> aviso("Datos borrados", null, null), x -> aviso("No se pudieron borrar los datos", null, null));
        }).show();
    }
    private void compartir(String s) { startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, s), "Compartir")); }
    private void copiarTexto(String s) { getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Enlace", s)); if (Build.VERSION.SDK_INT < 33) aviso("Enlace copiado", null, null); }
    private void menuEnlace(GeckoSession.ContentDelegate.ContextElement e) {
        String u = e.linkUri, i = e.srcUri;
        boolean img = e.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE && Web.deRed(i);
        if (!Web.deRed(u) && !img) return;
        Ui.Hoja h = new Ui.Hoja(this, Web.host(Web.deRed(u) ? u : i));
        Tab t = actual;
        if (Web.deRed(u)) {
            h.fila(R.drawable.i_mas, "Abrir en pestaña nueva", null, () -> abrirNueva(u, t));
            if (!t.privada) h.fila(R.drawable.i_privada, "Abrir en pestaña privada", null, () -> { Tab n = nueva(true); mostrar(n); ir(n, u); });
            h.fila(R.drawable.i_lapiz, "Copiar enlace", null, () -> copiarTexto(u));
            h.fila(R.drawable.i_compartir, "Compartir enlace", null, () -> compartir(u));
        }
        if (img) {
            h.fila(R.drawable.i_imagen, "Abrir imagen", null, () -> abrirNueva(i, t));
            h.fila(R.drawable.i_compartir, "Compartir imagen", null, () -> compartir(i));
        }
        h.ver();
    }

    private void buscarEnPagina() {
        if (actual.sesion == null) return;
        GeckoSession s = actual.sesion;
        buscarEn.removeAllViews();
        EditText e = entrada("Buscar en la página");
        e.setPadding(dp(16), 0, 0, 0);
        TextView n = Ui.texto(this, "", 13, Ui.GRIS, false);
        s.getFinder().setDisplayFlags(GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL);
        java.util.function.BiConsumer<String, Integer> b = (q, f) -> {
            if (q != null && q.isEmpty()) { s.getFinder().clear(); n.setText(""); return; }
            s.getFinder().find(q, f).accept(r -> { if (r != null) n.setText(r.found ? r.current + " de " + r.total : "Nada"); });
        };
        alCambiar(e, q -> b.accept(q, 0));
        e.setOnEditorActionListener((v, a, k) -> { b.accept(null, 0); return true; });
        buscarEn.addView(e, Ui.lp(0, -1, 1));
        buscarEn.addView(n);
        buscarEn.addView(Ui.icono(this, R.drawable.i_arriba, "Anterior", v -> b.accept(null, GeckoSession.FINDER_FIND_BACKWARDS)), Ui.lp(dp(44), dp(46), 0));
        buscarEn.addView(Ui.icono(this, R.drawable.i_abajo, "Siguiente", v -> b.accept(null, 0)), Ui.lp(dp(44), dp(46), 0));
        buscarEn.addView(Ui.icono(this, R.drawable.i_cerrar, "Cerrar búsqueda", v -> cerrarBuscarEn()), Ui.lp(dp(44), dp(46), 0));
        buscarEn.setVisibility(View.VISIBLE);
        teclado(e);
    }
    private void cerrarBuscarEn() {
        if (buscarEn.getVisibility() != View.VISIBLE) return;
        buscarEn.setVisibility(View.GONE);
        buscarEn.removeAllViews();
        if (actual != null && actual.sesion != null) actual.sesion.getFinder().clear();
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(raiz.getWindowToken(), 0);
    }

    /** Aviso breve sobre la barra, con una acción opcional. */
    void aviso(String s, String accion, Runnable al) {
        if (isDestroyed()) return;
        if (avisoV != null) marco.removeView(avisoV);
        LinearLayout l = Ui.pila(this, false);
        l.setBackground(Ui.caja(this, Ui.INDIGO, 10, 0));
        l.setPadding(dp(16), dp(4), dp(8), dp(4));
        l.setMinimumHeight(dp(48));
        TextView t = Ui.texto(this, s, 14.5f, Ui.PAPEL, false);
        t.setMaxLines(3);
        l.addView(t, Ui.lp(0, -2, 1));
        if (accion != null) {
            TextView b = Ui.texto(this, accion, 14.5f, Ui.LAMPARA, true);
            b.setGravity(Gravity.CENTER);
            b.setPadding(dp(14), 0, dp(10), 0);
            b.setOnClickListener(v -> { marco.removeView(l); al.run(); });
            l.addView(b, Ui.lp(-2, dp(44), 0));
        }
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        p.setMargins(dp(12), 0, dp(12), dp(70));
        marco.addView(l, p);
        l.announceForAccessibility(s);
        avisoV = l;
        ui.postDelayed(() -> marco.removeView(l), accion == null ? 3000 : 7000);
    }
}
