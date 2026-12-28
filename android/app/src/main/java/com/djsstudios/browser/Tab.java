package com.djsstudios.browser;

import android.graphics.Bitmap;

import org.mozilla.geckoview.GeckoSession;

/** Una pestaña. Sin sesión está dormida (o en el inicio, si no tiene url). */
final class Tab {
    private static long siguiente = 1;
    final long id = siguiente++;
    final boolean privada;
    String url = "", titulo = "";
    GeckoSession sesion;
    GeckoSession.SessionState estado;
    Tab padre;
    boolean escritorio, atras, adelante, segura, sonando, cargando, caida;
    int progreso;
    Bitmap mini;
    long usada = System.currentTimeMillis();

    Tab(boolean privada) { this.privada = privada; }
    boolean inicio() { return url.isEmpty(); }
    String nombre() { return inicio() ? (privada ? "Pestaña privada" : "Inicio") : titulo.isEmpty() ? Web.host(url) : titulo; }
}
