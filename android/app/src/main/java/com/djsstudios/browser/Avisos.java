package com.djsstudios.browser;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Ventanas que piden las páginas: alertas, listas, fechas, archivos… */
final class Avisos implements GeckoSession.PromptDelegate {
    private final MainActivity a;
    Avisos(MainActivity a) { this.a = a; }

    private String dice(GeckoSession s) { Tab t = a.de(s); return t == null || t.inicio() ? "La página dice" : Web.host(t.url) + " dice"; }

    /** Muestra el diálogo; si se cierra sin responder, la página recibe «cancelar». */
    private GeckoResult<PromptResponse> ver(AlertDialog.Builder b, BasePrompt p, GeckoResult<PromptResponse> r) {
        if (a.isFinishing()) return GeckoResult.fromValue(p.dismiss());
        AlertDialog d = b.create();
        cerrar(d, p, r);
        d.show();
        return r;
    }
    private void cerrar(android.app.Dialog d, BasePrompt p, GeckoResult<PromptResponse> r) {
        d.setOnDismissListener(x -> { if (!p.isComplete()) r.complete(p.dismiss()); });
        p.setDelegate(new PromptInstanceDelegate() { @Override public void onPromptDismiss(BasePrompt q) { d.dismiss(); } });
    }
    private AlertDialog.Builder base(String t, String m) { return new AlertDialog.Builder(a).setTitle(t).setMessage(m); }
    private EditText campo(String pista, String valor, int tipo) {
        EditText e = new EditText(a);
        e.setHint(pista);
        e.setText(valor);
        e.setInputType(tipo);
        return e;
    }
    private LinearLayout marco(EditText... es) {
        LinearLayout l = Ui.pila(a, true);
        l.setPadding(Ui.dp(a, 22), Ui.dp(a, 6), Ui.dp(a, 22), 0);
        for (EditText e : es) l.addView(e, Ui.lp(-1, -2, 0));
        return l;
    }

    @Override public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession s, AlertPrompt p) {
        return ver(base(dice(s), p.message).setPositiveButton("Aceptar", null), p, new GeckoResult<>());
    }
    @Override public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession s, ButtonPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        return ver(base(dice(s), p.message).setPositiveButton("Aceptar", (d, w) -> r.complete(p.confirm(ButtonPrompt.Type.POSITIVE)))
            .setNegativeButton("Cancelar", (d, w) -> r.complete(p.confirm(ButtonPrompt.Type.NEGATIVE))), p, r);
    }
    @Override public GeckoResult<PromptResponse> onTextPrompt(GeckoSession s, TextPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        EditText e = campo("", p.defaultValue, InputType.TYPE_CLASS_TEXT);
        return ver(base(dice(s), p.message).setView(marco(e)).setPositiveButton("Aceptar", (d, w) -> r.complete(p.confirm(e.getText().toString()))).setNegativeButton("Cancelar", null), p, r);
    }
    @Override public GeckoResult<PromptResponse> onBeforeUnloadPrompt(GeckoSession s, BeforeUnloadPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        return ver(base("¿Salir de esta página?", "Puede que se pierda lo que no guardaste.").setPositiveButton("Salir", (d, w) -> r.complete(p.confirm(AllowOrDeny.ALLOW))).setNegativeButton("Quedarme", (d, w) -> r.complete(p.confirm(AllowOrDeny.DENY))), p, r);
    }
    @Override public GeckoResult<PromptResponse> onRepostConfirmPrompt(GeckoSession s, RepostConfirmPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        return ver(base("¿Enviar de nuevo?", "Recargar repite lo que enviaste, como una compra o un mensaje.").setPositiveButton("Enviar", (d, w) -> r.complete(p.confirm(AllowOrDeny.ALLOW))).setNegativeButton("Cancelar", (d, w) -> r.complete(p.confirm(AllowOrDeny.DENY))), p, r);
    }
    @Override public GeckoResult<PromptResponse> onPopupPrompt(GeckoSession s, PopupPrompt p) {
        String u = p.targetUri;
        if (Web.deRed(u)) a.aviso("Se bloqueó una ventana emergente", "Abrir", () -> a.abrirNueva(u, a.de(s)));
        return GeckoResult.fromValue(p.confirm(AllowOrDeny.DENY));
    }
    @Override public GeckoResult<PromptResponse> onRedirectPrompt(GeckoSession s, RedirectPrompt p) { return GeckoResult.fromValue(p.confirm(AllowOrDeny.DENY)); }

    @Override public GeckoResult<PromptResponse> onAuthPrompt(GeckoSession s, AuthPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        boolean soloClave = (p.authOptions.flags & AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0;
        EditText u = campo("Usuario", p.authOptions.username, InputType.TYPE_CLASS_TEXT);
        EditText c = campo("Contraseña", p.authOptions.password, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        String sitio = p.authOptions.uri == null ? "El sitio" : Web.host(p.authOptions.uri);
        return ver(base("Iniciar sesión", sitio + " pide usuario y contraseña.").setView(soloClave ? marco(c) : marco(u, c))
            .setPositiveButton("Entrar", (d, w) -> r.complete(soloClave ? p.confirm(c.getText().toString()) : p.confirm(u.getText().toString(), c.getText().toString()))).setNegativeButton("Cancelar", null), p, r);
    }

    private void plano(ChoicePrompt.Choice[] cs, String sangria, List<ChoicePrompt.Choice> l, List<String> n) {
        for (ChoicePrompt.Choice c : cs) {
            if (c.separator) continue;
            if (c.items != null) { l.add(null); n.add(c.label); plano(c.items, "    ", l, n); }
            else { l.add(c); n.add(sangria + c.label + (c.disabled ? " (no disponible)" : "")); }
        }
    }
    @Override public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession s, ChoicePrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        List<ChoicePrompt.Choice> l = new ArrayList<>();
        List<String> n = new ArrayList<>();
        plano(p.choices, "", l, n);
        CharSequence[] nombres = n.toArray(new CharSequence[0]);
        AlertDialog.Builder b = new AlertDialog.Builder(a);
        if (p.title != null && !p.title.isEmpty()) b.setTitle(p.title);
        if (p.type == ChoicePrompt.Type.MULTIPLE) {
            boolean[] m = new boolean[nombres.length];
            for (int i = 0; i < m.length; i++) m[i] = l.get(i) != null && l.get(i).selected;
            b.setMultiChoiceItems(nombres, m, (d, i, si) -> { if (l.get(i) == null || l.get(i).disabled) { m[i] = false; ((AlertDialog) d).getListView().setItemChecked(i, false); } else m[i] = si; });
            b.setPositiveButton("Aceptar", (d, w) -> {
                List<String> ids = new ArrayList<>();
                for (int i = 0; i < m.length; i++) if (m[i]) ids.add(l.get(i).id);
                r.complete(p.confirm(ids.toArray(new String[0])));
            }).setNegativeButton("Cancelar", null);
        } else {
            int sel = -1;
            for (int i = 0; i < l.size(); i++) if (l.get(i) != null && l.get(i).selected) sel = i;
            final int antes = sel;
            b.setSingleChoiceItems(nombres, sel, (d, i) -> {
                if (l.get(i) == null || l.get(i).disabled) { ((AlertDialog) d).getListView().setItemChecked(Math.max(antes, 0), antes >= 0); return; }
                r.complete(p.confirm(l.get(i).id));
                d.dismiss();
            });
        }
        return ver(b, p, r);
    }

    @Override public GeckoResult<PromptResponse> onColorPrompt(GeckoSession s, ColorPrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        float[] c = new float[3];
        int ini;
        try { ini = Color.parseColor(p.defaultValue); } catch (RuntimeException e) { ini = Ui.LAMPARA; }
        Color.colorToHSV(ini, c);
        View muestra = new View(a);
        EditText cod = campo("#RRGGBB", "", InputType.TYPE_CLASS_TEXT);
        LinearLayout l = marco();
        l.addView(muestra, Ui.lp(-1, Ui.dp(a, 56), 0));
        SeekBar[] bs = new SeekBar[3];
        boolean[] yo = {false};
        Runnable pinta = () -> {
            yo[0] = true;
            muestra.setBackground(Ui.caja(a, Color.HSVToColor(c), 8, Ui.LINEA));
            if (!cod.hasFocus()) cod.setText(String.format(Locale.ROOT, "#%06X", Color.HSVToColor(c) & 0xFFFFFF));
            for (int i = 0; i < 3; i++) bs[i].setProgress(Math.round(c[i] * (i == 0 ? 1 : 100)));
            int[] tonos = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
            int[][] g = {tonos, {Color.HSVToColor(new float[] {c[0], 0, c[2]}), Color.HSVToColor(new float[] {c[0], 1, c[2]})}, {Color.BLACK, Color.HSVToColor(new float[] {c[0], c[1], 1})}};
            for (int i = 0; i < 3; i++) {
                GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, g[i]);
                d.setCornerRadius(Ui.dp(a, 6));
                bs[i].setBackground(new InsetDrawable(d, Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14)));
            }
            yo[0] = false;
        };
        String[] n = {"Tono", "Intensidad", "Brillo"};
        for (int i = 0; i < 3; i++) {
            final int k = i;
            SeekBar b = bs[i] = new SeekBar(a);
            b.setMax(i == 0 ? 359 : 100);
            b.setProgressDrawable(new ColorDrawable(0));
            b.setThumbTintList(ColorStateList.valueOf(Ui.PAPEL));
            b.setContentDescription(n[i]);
            b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar s, int v, boolean usuario) { if (usuario && !yo[0]) { cod.clearFocus(); c[k] = k == 0 ? v : v / 100f; pinta.run(); } }
                @Override public void onStartTrackingTouch(SeekBar s) {}
                @Override public void onStopTrackingTouch(SeekBar s) {}
            });
            TextView t = Ui.texto(a, n[i], 13, Ui.GRIS, true);
            t.setPadding(0, Ui.dp(a, 12), 0, 0);
            l.addView(t);
            l.addView(b, Ui.lp(-1, Ui.dp(a, 46), 0));
        }
        l.addView(cod, Ui.lp(-1, -2, 0));
        cod.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s1, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s1, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable e) { if (!yo[0] && e.toString().matches("#[0-9a-fA-F]{6}")) { Color.colorToHSV(Color.parseColor(e.toString()), c); pinta.run(); } }
        });
        pinta.run();
        ScrollView sv = new ScrollView(a);
        sv.addView(l);
        return ver(new AlertDialog.Builder(a).setTitle("Elige un color").setView(sv)
            .setPositiveButton("Usar", (d, w) -> r.complete(p.confirm(String.format(Locale.ROOT, "#%06x", Color.HSVToColor(c) & 0xFFFFFF)))).setNegativeButton("Cancelar", null), p, r);
    }

    private static LocalDate fecha(String v) { try { return LocalDate.parse(v.length() == 7 ? v + "-01" : v.substring(0, 10)); } catch (RuntimeException e) { return LocalDate.now(); } }
    private static LocalTime hora(String v) { try { return LocalTime.parse(v.contains("T") ? v.substring(v.indexOf('T') + 1) : v); } catch (RuntimeException e) { return LocalTime.now(); } }
    @Override public GeckoResult<PromptResponse> onDateTimePrompt(GeckoSession s, DateTimePrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        String v = p.defaultValue == null ? "" : p.defaultValue;
        LocalTime h = hora(v);
        if (p.type == DateTimePrompt.Type.TIME) {
            TimePickerDialog d = new TimePickerDialog(a, (x, hh, mm) -> r.complete(p.confirm(String.format(Locale.ROOT, "%02d:%02d", hh, mm))), h.getHour(), h.getMinute(), true);
            cerrar(d, p, r);
            d.show();
            return r;
        }
        LocalDate f = fecha(v);
        boolean conHora = p.type == DateTimePrompt.Type.DATETIME_LOCAL;
        boolean[] sigue = {false};
        DatePickerDialog d = new DatePickerDialog(a, (x, y, m, dia) -> {
            LocalDate e = LocalDate.of(y, m + 1, dia);
            if (conHora) {
                sigue[0] = true;
                TimePickerDialog t = new TimePickerDialog(a, (z, hh, mm) -> r.complete(p.confirm(e + String.format(Locale.ROOT, "T%02d:%02d", hh, mm))), h.getHour(), h.getMinute(), true);
                cerrar(t, p, r);
                t.show();
            } else if (p.type == DateTimePrompt.Type.MONTH) r.complete(p.confirm(e.toString().substring(0, 7)));
            else if (p.type == DateTimePrompt.Type.WEEK) r.complete(p.confirm(String.format(Locale.ROOT, "%d-W%02d", e.with(DayOfWeek.THURSDAY).get(IsoFields.WEEK_BASED_YEAR), e.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))));
            else r.complete(p.confirm(e.toString()));
        }, f.getYear(), f.getMonthValue() - 1, f.getDayOfMonth());
        d.setOnDismissListener(x -> { if (!sigue[0] && !p.isComplete()) r.complete(p.dismiss()); });
        d.show();
        return r;
    }

    @Override public GeckoResult<PromptResponse> onFilePrompt(GeckoSession s, FilePrompt p) {
        GeckoResult<PromptResponse> r = new GeckoResult<>();
        a.elegirArchivos(p, r);
        return r;
    }
    @Override public GeckoResult<PromptResponse> onSharePrompt(GeckoSession s, SharePrompt p) {
        String t = ((p.text == null ? "" : p.text + " ") + (p.uri == null ? "" : p.uri)).trim();
        a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Compartir"));
        return GeckoResult.fromValue(p.confirm(SharePrompt.Result.SUCCESS));
    }
}
