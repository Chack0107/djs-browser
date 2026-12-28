package com.djsstudios.browser;

import android.app.AlertDialog;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.format.Formatter;
import android.util.Log;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;

import org.mozilla.geckoview.WebResponse;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Guarda en la carpeta Descargas del teléfono lo que la página ofrece. */
final class Descargas {
    private static final ExecutorService hilos = Executors.newFixedThreadPool(3);
    private static final Handler ui = new Handler(Looper.getMainLooper());

    private Descargas() {}

    private static String cabecera(WebResponse w, String k) {
        for (Map.Entry<String, String> e : w.headers.entrySet()) if (k.equalsIgnoreCase(e.getKey())) return e.getValue();
        return null;
    }
    static void pedir(MainActivity a, WebResponse w) {
        if (w.body == null) return;
        String tipo = cabecera(w, "content-type");
        if (tipo != null) tipo = tipo.split(";")[0].trim();
        String nombre = URLUtil.guessFileName(w.uri, cabecera(w, "content-disposition"), tipo).replaceAll("[/\\\\\\p{Cntrl}]", "_");
        long n = -1;
        try { n = Long.parseLong(cabecera(w, "content-length")); } catch (NumberFormatException e) { /* sin tamaño */ }
        final String t = tipo;
        final long total = n;
        boolean apk = nombre.toLowerCase().endsWith(".apk");
        AlertDialog d = new AlertDialog.Builder(a).setTitle("¿Descargar este archivo?")
            .setMessage(nombre + (n > 0 ? "\n" + Formatter.formatShortFileSize(a, n) : "") + (apk ? "\n\nEs una app. Instálala solo si confías en el sitio." : ""))
            .setPositiveButton("Descargar", (x, y) -> bajar(a, w, nombre, t, total))
            .setNegativeButton("Cancelar", (x, y) -> soltar(w.body)).create();
        d.setOnCancelListener(x -> soltar(w.body));
        d.show();
    }
    private static void soltar(InputStream i) { hilos.execute(() -> { try { i.close(); } catch (IOException e) { /* ya cerrado */ } }); }

    private static void bajar(MainActivity a, WebResponse w, String nombre, String tipo, long total) {
        ContentResolver cr = a.getApplicationContext().getContentResolver();
        a.aviso("Descargando " + nombre, null, null);
        w.setReadTimeoutMillis(60000);
        hilos.execute(() -> {
            Uri u = null;
            File f = null;
            try (InputStream in = w.body) {
                String ext = MimeTypeMap.getFileExtensionFromUrl(nombre), porNombre = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext == null ? "" : ext.toLowerCase());
                String mime = porNombre != null ? porNombre : tipo != null ? tipo : "application/octet-stream";
                OutputStream out;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, nombre);
                    v.put(MediaStore.Downloads.MIME_TYPE, mime);
                    v.put(MediaStore.Downloads.IS_PENDING, 1);
                    u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    if (u == null) throw new IOException("sin lugar donde guardar");
                    out = cr.openOutputStream(u);
                } else {
                    f = new File(a.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), nombre);
                    out = new FileOutputStream(f);
                }
                long n = 0;
                try (OutputStream o = out) {
                    byte[] b = new byte[65536];
                    for (int k; (k = in.read(b)) > 0; n += k) o.write(b, 0, k);
                }
                if (total > 0 && n < total && cabecera(w, "content-encoding") == null) throw new IOException("incompleto: " + n + " de " + total);
                if (u != null) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.IS_PENDING, 0);
                    cr.update(u, v, null, null);
                }
                final Uri listo = u;
                ui.post(() -> a.aviso("Descargado: " + nombre, listo == null ? null : "Abrir", () -> {
                    try { a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(listo, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)); }
                    catch (RuntimeException e) { a.aviso("No hay una app para abrir este archivo", null, null); }
                }));
            } catch (IOException | RuntimeException e) {
                Log.w("DJS", "descarga", e);
                if (u != null) cr.delete(u, null, null);
                if (f != null) f.delete();
                ui.post(() -> a.aviso("No se pudo descargar " + nombre + ". Prueba otra vez.", null, null));
            }
        });
    }
}
