package com.djsstudios.browser;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Colores, letras y piezas del manual de identidad DJS. */
final class Ui {
    static final int NOCHE = 0xFF080A14, OBSIDIANA = 0xFF1A1E2E, LAMPARA = 0xFFFFC93D, SOBRE_LAMPARA = 0xFF2B1C05,
        PAPEL = 0xFFF4F9FC, INDIGO = 0xFF282C68, GRIS = 0xFFB4BCD0, LINEA = 0x1FF4F9FC;
    private static Typeface texto, fuerte, titulo;

    private Ui() {}

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static Typeface texto(Context c) {
        if (texto == null) texto = letra(c, "hanken.ttf", "'wght' 450");
        return texto;
    }
    static Typeface fuerte(Context c) {
        if (fuerte == null) fuerte = letra(c, "hanken.ttf", "'wght' 700");
        return fuerte;
    }
    static Typeface titulo(Context c) {
        if (titulo == null) titulo = letra(c, "anybody.ttf", "'wght' 800, 'wdth' 118");
        return titulo;
    }
    private static Typeface letra(Context c, String archivo, String ejes) {
        Typeface t = new Typeface.Builder(c.getAssets(), archivo).setFontVariationSettings(ejes).build();
        return t != null ? t : Typeface.DEFAULT;
    }

    static GradientDrawable caja(Context c, int color, float radio, int borde) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radio));
        if (borde != 0) g.setStroke(Math.max(1, dp(c, 1)), borde);
        return g;
    }
    static Drawable tocable(Context c, int color, float radio, int borde) {
        return new RippleDrawable(ColorStateList.valueOf(0x33F4F9FC), caja(c, color, radio, borde), caja(c, Color.WHITE, radio, 0));
    }

    static TextView texto(Context c, String s, float sp, int color, boolean fuerte) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(fuerte ? fuerte(c) : texto(c));
        return t;
    }

    static ImageView icono(Context c, int res, String nombre, View.OnClickListener al) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        i.setScaleType(ImageView.ScaleType.CENTER);
        i.setContentDescription(nombre);
        i.setBackground(tocable(c, Color.TRANSPARENT, 24, 0));
        i.setOnClickListener(al);
        return i;
    }

    static TextView boton(Context c, String s, boolean principal, View.OnClickListener al) {
        TextView b = texto(c, s, 15, principal ? SOBRE_LAMPARA : PAPEL, true);
        b.setGravity(Gravity.CENTER);
        b.setMinHeight(dp(c, 44));
        b.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        b.setBackground(tocable(c, principal ? LAMPARA : INDIGO, 6, 0));
        b.setOnClickListener(al);
        return b;
    }

    static LinearLayout pila(Context c, boolean vertical) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        l.setGravity(vertical ? Gravity.NO_GRAVITY : Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams lp(int w, int h, float peso) { return new LinearLayout.LayoutParams(w, h, peso); }

    /** Panel que sube desde abajo. */
    static final class Hoja {
        final Dialog d;
        final LinearLayout l;
        private final Context c;

        Hoja(Context c, String titulo) {
            this.c = c;
            d = new Dialog(c, android.R.style.Theme_Material_NoActionBar);
            l = pila(c, true);
            GradientDrawable g = new GradientDrawable();
            float r = dp(c, 18);
            g.setColor(OBSIDIANA);
            g.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
            l.setPadding(dp(c, 8), dp(c, 14), dp(c, 8), dp(c, 14));
            ScrollView s = new ScrollView(c);
            s.setBackground(g);
            s.addView(l);
            s.setOnApplyWindowInsetsListener((v, i) -> { v.setPadding(0, 0, 0, i.getSystemWindowInsetBottom()); return i.consumeSystemWindowInsets(); });
            if (titulo != null) {
                TextView t = texto(c, titulo, 18, PAPEL, true);
                t.setPadding(dp(c, 14), dp(c, 4), dp(c, 14), dp(c, 10));
                l.addView(t);
            }
            d.setContentView(s);
            Window w = d.getWindow();
            w.setBackgroundDrawable(null);
            w.setBackgroundDrawableResource(android.R.color.transparent);
            w.setGravity(Gravity.BOTTOM);
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false);
            if (android.os.Build.VERSION.SDK_INT >= 29) w.setNavigationBarContrastEnforced(false);
            w.setNavigationBarColor(OBSIDIANA);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.55f);
            w.setWindowAnimations(android.R.style.Animation_InputMethod);
            d.setCanceledOnTouchOutside(true);
        }
        TextView fila(int icono, String texto, String detalle, Runnable al) {
            LinearLayout f = pila(c, false);
            f.setMinimumHeight(dp(c, 50));
            f.setPadding(dp(c, 14), 0, dp(c, 14), 0);
            f.setBackground(tocable(c, Color.TRANSPARENT, 8, 0));
            if (icono != 0) {
                ImageView i = new ImageView(c);
                i.setImageResource(icono);
                f.addView(i, lp(dp(c, 22), dp(c, 22), 0));
            }
            TextView t = Ui.texto(c, texto, 16, PAPEL, false);
            t.setPadding(icono != 0 ? dp(c, 16) : 0, dp(c, 10), dp(c, 8), dp(c, 10));
            f.addView(t, lp(0, -2, 1));
            TextView e = Ui.texto(c, detalle == null ? "" : detalle, 14, GRIS, false);
            f.addView(e);
            f.setOnClickListener(v -> { d.dismiss(); al.run(); });
            l.addView(f, lp(-1, -2, 0));
            return e;
        }
        void ver() { d.show(); }
    }
}
