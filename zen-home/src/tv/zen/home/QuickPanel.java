package tv.zen.home;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Centre de contrôle (style Apple TV) : panneau à droite avec les réglages rapides. */
public class QuickPanel extends Activity {

    private int W, H;
    private LinearLayout panel;
    private final DecelerateInterpolator ease = new DecelerateInterpolator(2.2f);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        W = getResources().getDisplayMetrics().widthPixels;
        H = getResources().getDisplayMetrics().heightPixels;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0x73000000);
        root.setOnClickListener(v -> close());

        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) px(0.022f);
        panel.setPadding(pad, (int) px(0.028f), pad, pad);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xF01C1C1F);
        float r = px(0.018f);
        bg.setCornerRadii(new float[]{r, r, 0, 0, 0, 0, r, r});
        panel.setBackground(bg);
        panel.setClickable(true);
        panel.setElevation(px(0.02f));

        // En-tête : date + heure
        Date now = new Date();
        TextView date = text(new SimpleDateFormat("EEEE d MMMM", Locale.FRANCE).format(now), 0.011f, 0xB3FFFFFF, "sans-serif-medium");
        TextView time = text(new SimpleDateFormat("HH:mm", Locale.FRANCE).format(now), 0.03f, 0xFFFFFFFF, "sans-serif-light");
        panel.addView(date);
        panel.addView(time);
        View sp = new View(this);
        panel.addView(sp, new LinearLayout.LayoutParams(1, (int) px(0.016f)));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(2);
        int tw = (int) px(0.122f), th = (int) px(0.058f), gap = (int) px(0.007f);

        addTile(grid, Icon.NETWORK, "Réseau", networkStatus(), tw, th, gap,
                new Intent(Settings.ACTION_WIFI_SETTINGS));
        addTile(grid, Icon.BLUETOOTH, "Bluetooth", bluetoothStatus(), tw, th, gap,
                new Intent("com.android.tv.settings.ACCESSORIES_CONNECTED_DEVICES"));
        addTile(grid, Icon.INPUT, "Entrées", "HDMI, TV", tw, th, gap,
                new Intent("com.android.tv.action.VIEW_INPUTS"));
        addTile(grid, Icon.HOME, "Google Home", "Maison", tw, th, gap,
                new Intent("com.google.android.libraries.tv.smarthome.intent.action.OPEN_SMART_HOME")
                        .setPackage("com.google.android.apps.tv.dreamx"));
        addTile(grid, Icon.PICTURE, "Image", "Mode, luminosité", tw, th, gap,
                new Intent(Settings.ACTION_DISPLAY_SETTINGS));
        addTile(grid, Icon.SOUND, "Son", "Sortie, volume", tw, th, gap,
                new Intent(Settings.ACTION_SOUND_SETTINGS));
        addTile(grid, Icon.LIGHT, "Ambilight", ambiStatus(), tw, th, gap,
                new Intent(this, AmbilightSettings.class));
        addTile(grid, Icon.SETTINGS, "Paramètres", "Tous les réglages", tw, th, gap,
                new Intent(Settings.ACTION_SETTINGS));
        panel.addView(grid);

        int panelW = 2 * (tw + 2 * gap) + 2 * pad;   // largeur fixe : 2 colonnes de tuiles
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(
                panelW, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        root.addView(panel, pl);
        setContentView(root);

        // glisse depuis la droite
        panel.setTranslationX(px(0.08f));
        panel.setAlpha(0f);
        panel.post(() -> panel.animate().translationX(0).alpha(1f).setDuration(260).setInterpolator(ease)
                .withEndAction(() -> { panel.setTranslationX(0); panel.setAlpha(1f); }).start());
        // filet de sécurité si les animations sont désactivées sur la TV
        panel.postDelayed(() -> { panel.setTranslationX(0); panel.setAlpha(1f); }, 600);
        grid.getChildAt(0).requestFocus();
    }

    private float px(float f) { return W * f; }

    private TextView text(String t, float size, int color, String family) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(color);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        v.setTypeface(Typeface.create(family, Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        v.setSingleLine(true);
        return v;
    }

    private void addTile(GridLayout grid, int icon, String title, String sub, int w, int h, int gap, Intent intent) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.HORIZONTAL);
        t.setGravity(Gravity.CENTER_VERTICAL);
        int p = (int) px(0.009f);
        t.setPadding(p, 0, p, 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(px(0.011f));
        bg.setColor(0x1FFFFFFF);
        t.setBackground(bg);
        t.setFocusable(true);
        t.setClickable(true);

        Icon ic = new Icon(this, icon);
        int is = (int) px(0.016f);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(is, is);
        il.rightMargin = (int) px(0.007f);
        t.addView(ic, il);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView tt = text(title, 0.0098f, 0xFFFFFFFF, "sans-serif-medium");
        TextView ts = text(sub, 0.0078f, 0x99FFFFFF, "sans-serif");
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sl.topMargin = (int) px(0.002f);
        col.addView(tt);
        col.addView(ts, sl);
        t.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        t.setOnFocusChangeListener((v, f) -> {
            bg.setColor(f ? 0xFFFFFFFF : 0x1FFFFFFF);
            tt.setTextColor(f ? 0xFF111114 : 0xFFFFFFFF);
            ts.setTextColor(f ? 0x99111114 : 0x99FFFFFF);
            if (icon != Icon.HOME) ic.setColor(f ? 0xFF111114 : 0xFFFFFFFF);
            v.animate().scaleX(f ? 1.05f : 1f).scaleY(f ? 1.05f : 1f).setDuration(180).setInterpolator(ease).start();
        });
        t.setOnClickListener(v -> {
            try {
                startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                finish();
                overridePendingTransition(0, 0);
            } catch (Exception e) {
                ts.setText("Indisponible");
            }
        });

        GridLayout.LayoutParams gl = new GridLayout.LayoutParams();
        gl.width = w;
        gl.height = h;
        gl.setMargins(gap, gap, gap, gap);
        grid.addView(t, gl);
    }

    private String networkStatus() {
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
            if (nc == null) return "Hors ligne";
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet connecté";
            if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi connecté";
            return "Connecté";
        } catch (Exception e) { return "Wi-Fi, Ethernet"; }
    }

    private String bluetoothStatus() {
        try {
            BluetoothAdapter a = getSystemService(BluetoothManager.class).getAdapter();
            if (a == null) return "Indisponible";
            return a.isEnabled() ? "Activé" : "Désactivé";
        } catch (Exception e) { return "Accessoires"; }
    }

    private String ambiStatus() {
        Ambi a = Ambi.load(this);
        if (!a.enabled) return "Désactivé";
        return AmbilightService.running ? "Actif" : "En attente de WLED";
    }

    private void close() {
        panel.animate().translationX(px(0.3f)).alpha(0f).setDuration(200)
                .withEndAction(() -> { finish(); overridePendingTransition(0, 0); }).start();
    }

    @Override public void onBackPressed() { close(); }

    @Override
    public boolean onKeyDown(int k, KeyEvent e) {
        if (k == KeyEvent.KEYCODE_SETTINGS) { close(); return true; }
        return super.onKeyDown(k, e);
    }
}
