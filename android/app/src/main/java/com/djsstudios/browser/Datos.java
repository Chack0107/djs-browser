package com.djsstudios.browser;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Historial, favoritos, accesos y ajustes. Todo se queda en el teléfono. */
final class Datos extends SQLiteOpenHelper {
    static final class Pagina {
        final String url, titulo;
        Pagina(String url, String titulo) { this.url = url; this.titulo = titulo == null || titulo.isEmpty() ? url : titulo; }
    }

    static final String[][] BUSCADORES = {
        {"google", "Google", "https://www.google.com/search?q="},
        {"duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q="},
        {"bing", "Bing", "https://www.bing.com/search?q="},
        {"brave", "Brave", "https://search.brave.com/search?q="},
    };
    final SharedPreferences p;

    Datos(Context c) {
        super(c, "djs.db", null, 2);
        p = c.getSharedPreferences("djs", Context.MODE_PRIVATE);
    }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE hist(url TEXT PRIMARY KEY, titulo TEXT, veces INTEGER, fecha INTEGER)");
        db.execSQL("CREATE INDEX hist_fecha ON hist(fecha)");
        db.execSQL("CREATE TABLE fav(url TEXT PRIMARY KEY, titulo TEXT, fecha INTEGER)");
        onUpgrade(db, 1, 2);
    }
    @Override public void onUpgrade(SQLiteDatabase db, int a, int b) { db.execSQL("CREATE TABLE bloq(dia INTEGER PRIMARY KEY, n INTEGER)"); }

    void visita(String url) {
        SQLiteDatabase db = getWritableDatabase();
        long ahora = System.currentTimeMillis();
        ContentValues v = new ContentValues();
        v.put("url", url);
        v.put("veces", 0);
        db.insertWithOnConflict("hist", null, v, SQLiteDatabase.CONFLICT_IGNORE);
        db.execSQL("UPDATE hist SET veces=veces+1, fecha=? WHERE url=?", new Object[] {ahora, url});
        if (ahora % 50 == 0) db.execSQL("DELETE FROM hist WHERE url NOT IN (SELECT url FROM hist ORDER BY fecha DESC LIMIT 5000)");
    }
    void titulo(String url, String t) {
        ContentValues v = new ContentValues();
        v.put("titulo", t);
        getWritableDatabase().update("hist", v, "url=?", new String[] {url});
    }
    private List<Pagina> lista(String sql, String... a) {
        List<Pagina> l = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(sql, a)) { while (c.moveToNext()) l.add(new Pagina(c.getString(0), c.getString(1))); }
        return l;
    }
    private static String como(String q) { return "%" + q.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"; }
    List<Pagina> sugerir(String q) {
        String k = como(q);
        return lista("SELECT url, MAX(titulo), SUM(n) s FROM (SELECT url, titulo, veces n FROM hist WHERE url LIKE ?1 ESCAPE '\\' OR titulo LIKE ?1 ESCAPE '\\'"
            + " UNION ALL SELECT url, titulo, 20 FROM fav WHERE url LIKE ?1 ESCAPE '\\' OR titulo LIKE ?1 ESCAPE '\\') GROUP BY url ORDER BY s DESC LIMIT 8", k);
    }
    List<Pagina> historial(String q) { return lista("SELECT url, titulo FROM hist WHERE url LIKE ?1 ESCAPE '\\' OR titulo LIKE ?1 ESCAPE '\\' ORDER BY fecha DESC LIMIT 500", como(q)); }
    List<Pagina> favoritos(String q) { return lista("SELECT url, titulo FROM fav WHERE url LIKE ?1 ESCAPE '\\' OR titulo LIKE ?1 ESCAPE '\\' ORDER BY fecha DESC", como(q)); }
    boolean esFavorito(String url) { return !lista("SELECT url, titulo FROM fav WHERE url=?", url).isEmpty(); }
    void favorito(String url, String t, boolean si) {
        if (!si) { getWritableDatabase().delete("fav", "url=?", new String[] {url}); return; }
        ContentValues v = new ContentValues();
        v.put("url", url);
        v.put("titulo", t);
        v.put("fecha", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("fav", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }
    void olvidar(String url) { getWritableDatabase().delete("hist", "url=?", new String[] {url}); }
    void olvidarTodo() { getWritableDatabase().delete("hist", null, null); }

    /** Rastreadores bloqueados por día. */
    void bloqueado(int n) {
        SQLiteDatabase db = getWritableDatabase();
        long dia = System.currentTimeMillis() / 86400000L;
        db.execSQL("INSERT OR IGNORE INTO bloq VALUES(?, 0)", new Object[] {dia});
        db.execSQL("UPDATE bloq SET n = n + ? WHERE dia = ?", new Object[] {n, dia});
    }
    long[] bloqueados() {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT IFNULL(SUM(n), 0), IFNULL(SUM(CASE WHEN dia > ? THEN n END), 0) FROM bloq", new String[] {String.valueOf(System.currentTimeMillis() / 86400000L - 7)})) {
            c.moveToFirst();
            return new long[] {c.getLong(0), c.getLong(1)};
        }
    }
    String[] buscador() {
        String id = p.getString("buscador", "google");
        for (String[] b : BUSCADORES) if (b[0].equals(id)) return b;
        return BUSCADORES[0];
    }
    boolean si(String k, boolean def) { return p.getBoolean(k, def); }
    void pon(String k, boolean v) { p.edit().putBoolean(k, v).apply(); }
}
