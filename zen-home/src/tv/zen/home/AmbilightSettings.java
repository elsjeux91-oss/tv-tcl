package tv.zen.home;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Réglages Ambilight, au style de l'accueil. Ouvert par un appui long sur le bouton ⚙. */
public class AmbilightSettings extends Activity {

    private Ambi a;
    private int W;
    private TextView status;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        W = getResources().getDisplayMetrics().widthPixels;
        a = Ambi.load(this);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (W * 0.05f);
        col.setPadding(pad, (int) (W * 0.03f), pad, pad);

        TextView title = label("Ambilight", 0.026f, 0xFFFFFFFF, true);
        col.addView(title);
        status = label("", 0.011f, 0xB3FFFFFF, false);
        col.addView(status);
        spacer(col, 0.015f);

        col.addView(toggle("Activé", () -> a.enabled, v -> a.enabled = v));
        col.addView(field("Adresse WLED (vide = automatique)", a.host, false, s -> a.host = s));
        col.addView(field("LEDs en haut", "" + a.top, true, s -> a.top = num(s, a.top)));
        col.addView(field("LEDs à droite", "" + a.right, true, s -> a.right = num(s, a.right)));
        col.addView(field("LEDs en bas", "" + a.bottom, true, s -> a.bottom = num(s, a.bottom)));
        col.addView(field("LEDs à gauche", "" + a.left, true, s -> a.left = num(s, a.left)));
        col.addView(cycle("Début de la bande", () -> Ambi.STARTS[a.start],
                () -> a.start = (a.start + 1) % Ambi.STARTS.length));
        col.addView(cycle("Sens de pose (vu de face)", () -> a.clockwise ? "Horaire" : "Anti-horaire",
                () -> a.clockwise = !a.clockwise));
        col.addView(field("Décalage (LEDs)", "" + a.offset, true, s -> a.offset = num(s, a.offset)));
        col.addView(field("Luminosité (%)", "" + a.brightness, true,
                s -> a.brightness = clamp(num(s, a.brightness), 5, 100)));
        col.addView(field("Profondeur analysée (%)", "" + a.depth, true,
                s -> a.depth = clamp(num(s, a.depth), 3, 40)));
        col.addView(field("Lissage (%)", "" + a.smoothing, true,
                s -> a.smoothing = clamp(num(s, a.smoothing), 0, 90)));

        spacer(col, 0.015f);
        TextView apply = button("Appliquer");
        apply.setOnClickListener(v -> applyAndRestart());
        col.addView(apply);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        sv.setBackgroundColor(0xF2101114);
        setContentView(sv);
        refreshStatus.run();
    }

    @Override protected void onDestroy() { ui.removeCallbacks(refreshStatus); super.onDestroy(); }

    private final Runnable refreshStatus = new Runnable() {
        @Override public void run() {
            status.setText(AmbilightService.status + "   ·   " + a.total() + " LEDs");
            ui.postDelayed(this, 1000);
        }
    };

    private void applyAndRestart() {
        a.save(this);
        stopService(new Intent(this, AmbilightService.class));
        if (a.enabled) {
            ui.postDelayed(() -> startActivity(new Intent(this, AmbilightStart.class)), 400);
        }
    }

    // ---------------------------------------------------------------- widgets

    interface Str { void set(String s); }
    interface Bool { void set(boolean b); }
    interface Get { String get(); }
    interface GetB { boolean get(); }

    private static int num(String s, int def) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; } }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private TextView label(String t, float size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, W * size);
        v.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return v;
    }

    private void spacer(LinearLayout l, float h) {
        View v = new View(this);
        l.addView(v, new LinearLayout.LayoutParams(1, (int) (W * h)));
    }

    private GradientDrawable rowBg(boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(W * 0.008f);
        g.setColor(focused ? 0xFFFFFFFF : 0x1AFFFFFF);
        return g;
    }

    private LinearLayout row(String name, View value) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int p = (int) (W * 0.012f);
        r.setPadding(p, (int) (p * 0.7f), p, (int) (p * 0.7f));
        r.setBackground(rowBg(false));
        TextView n = label(name, 0.012f, 0xFFFFFFFF, false);
        r.addView(n, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(value);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (W * 0.004f);
        r.setLayoutParams(lp);
        return r;
    }

    private void focusStyle(View focusable, LinearLayout r, TextView... texts) {
        focusable.setOnFocusChangeListener((v, f) -> {
            r.setBackground(rowBg(f));
            for (int i = 0; i < r.getChildCount(); i++) {
                View c = r.getChildAt(i);
                if (c instanceof TextView) ((TextView) c).setTextColor(f ? 0xFF111114 : 0xFFFFFFFF);
            }
        });
    }

    private View toggle(String name, GetB get, Bool set) {
        TextView val = label(get.get() ? "Oui" : "Non", 0.012f, 0xFFFFFFFF, true);
        LinearLayout r = row(name, val);
        r.setFocusable(true);
        r.setOnClickListener(v -> { set.set(!get.get()); val.setText(get.get() ? "Oui" : "Non"); });
        focusStyle(r, r);
        return r;
    }

    private View cycle(String name, Get get, Runnable next) {
        TextView val = label(get.get(), 0.012f, 0xFFFFFFFF, true);
        LinearLayout r = row(name, val);
        r.setFocusable(true);
        r.setOnClickListener(v -> { next.run(); val.setText(get.get()); });
        focusStyle(r, r);
        return r;
    }

    private View field(String name, String value, boolean numeric, Str set) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setSingleLine(true);
        e.setTextColor(0xFFFFFFFF);
        e.setTextSize(TypedValue.COMPLEX_UNIT_PX, W * 0.012f);
        e.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        e.setGravity(Gravity.END);
        e.setBackground(null);
        e.setMinWidth((int) (W * 0.12f));
        LinearLayout r = row(name, e);
        focusStyle(e, r);
        e.setOnFocusChangeListener((v, f) -> {
            r.setBackground(rowBg(f));
            ((TextView) r.getChildAt(0)).setTextColor(f ? 0xFF111114 : 0xFFFFFFFF);
            e.setTextColor(f ? 0xFF111114 : 0xFFFFFFFF);
            if (!f) set.set(e.getText().toString());
        });
        e.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a1, int b1, int c1) { }
            public void onTextChanged(CharSequence s, int a1, int b1, int c1) { }
            public void afterTextChanged(android.text.Editable s) { set.set(s.toString()); }
        });
        return r;
    }

    private TextView button(String t) {
        TextView v = label(t, 0.013f, 0xFF111114, true);
        v.setGravity(Gravity.CENTER);
        int p = (int) (W * 0.01f);
        v.setPadding(p * 3, p, p * 3, p);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(W * 0.02f);
        g.setColor(0xFFFFFFFF);
        v.setBackground(g);
        v.setFocusable(true);
        v.setOnFocusChangeListener((x, f) -> x.animate().scaleX(f ? 1.08f : 1f).scaleY(f ? 1.08f : 1f).setDuration(160).start());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.START;
        v.setLayoutParams(lp);
        return v;
    }
}
