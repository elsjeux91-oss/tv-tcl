package tv.zen.home;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Accueil minimaliste : 5 tuiles, zéro pub, zéro pisteur. */
public class HomeActivity extends Activity {

    /** package (ou "@browser"), nom affiché */
    private static final String[][] APPS = {
            // SmartTube (YouTube sans pub) ; à défaut, l'appli YouTube officielle
            {"org.smarttube.stable|com.google.android.youtube.tv", "YouTube"},
            {"com.iptv.neox2", "NeoX"},
            {"net.oqee.androidtv.store", "Free TV"},
            {"com.spotify.tv.android", "Spotify"},
            {"@browser", "Google"},
    };

    /** Évry-Courcouronnes (préfecture de l'Essonne, 91). Aucune géolocalisation de l'appareil. */
    private static final String WEATHER_URL = "https://api.open-meteo.com/v1/forecast"
            + "?latitude=48.629&longitude=2.441"
            + "&current=temperature_2m,weather_code,is_day"
            + "&daily=temperature_2m_max,temperature_2m_min"
            + "&timezone=Europe%2FParis&forecast_days=1";
    private static final long WEATHER_TTL = 30 * 60 * 1000L;

    /** Horloge et calque montagne, en pixels de l'image 1920x1080 (voir tools/make-wallpaper.ps1). */
    private static final float CLOCK_SIZE = 270f, CLOCK_X = 70f, CLOCK_BASELINE = 330f;
    private static final float FG_W = 1100f, FG_H = 560f;

    private static final Locale FR = Locale.FRANCE;
    private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", FR);
    private final SimpleDateFormat dateFmt = new SimpleDateFormat("EEEE d MMMM", FR);

    private int W, H;
    private LinearLayout row;
    private GearButton gear;
    private HomeButton homeBtn;
    private TextView clock, date, weather;
    private final List<View> tiles = new ArrayList<>();
    private int lastFocused = 0;
    private final DecelerateInterpolator ease = new DecelerateInterpolator(2.2f);
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private volatile boolean fetching;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            Date now = new Date();
            clock.setText(timeFmt.format(now));
            date.setText(dateFmt.format(now));
            long ms = System.currentTimeMillis();
            ui.postDelayed(this, 60_000 - (ms % 60_000) + 50); // aligné sur la minute
        }
    };

    private final Runnable weatherLoop = new Runnable() {
        @Override public void run() {
            refreshWeather(false);
            ui.postDelayed(this, WEATHER_TTL);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        W = getResources().getDisplayMetrics().widthPixels;
        H = getResources().getDisplayMetrics().heightPixels;
        prefs = getSharedPreferences("zen", MODE_PRIVATE);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTiles();
        if (!tiles.isEmpty()) {
            final View t = tiles.get(Math.min(lastFocused, tiles.size() - 1));
            t.post(t::requestFocus);
        }
        ui.removeCallbacks(tick);
        tick.run();
        showCachedWeather();
        ui.removeCallbacks(weatherLoop);
        ui.postDelayed(weatherLoop, 1500); // après la première image : ne ralentit pas l'affichage
        // Ambilight : relance la capture si elle est activée (après démarrage ou sortie de veille)
        // Sans adresse fixe, on cherche d'abord WLED sur le réseau : la capture d'écran (et son icône)
        // ne démarre que si un contrôleur répond.
        ui.postDelayed(() -> {
            Ambi a = Ambi.load(this);
            if (AmbilightService.running || !a.enabled) return;
            if (a.host != null && !a.host.isEmpty()) {
                startActivity(new Intent(this, AmbilightStart.class));
            } else {
                WledFinder.find(this, 8000, addr -> {
                    if (addr != null && !AmbilightService.running && hasWindowFocus()) {
                        AmbilightService.foundHost = addr;
                        startActivity(new Intent(this, AmbilightStart.class));
                    }
                });
            }
        }, 2500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
        ui.removeCallbacks(weatherLoop);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        lastFocused = 0;
    }

    @Override
    public void onBackPressed() { /* l'accueil ne se ferme pas */ }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_SETTINGS) { openPanel(); return true; }
        return super.onKeyDown(keyCode, event);
    }

    // ------------------------------------------------------------------ UI

    private float px(float fractionOfWidth) { return W * fractionOfWidth; }

    private TextView text(float size, int color, String family) {
        TextView t = new TextView(this);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(family, Typeface.NORMAL));
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        t.setShadowLayer(px(0.006f), 0, px(0.0008f), 0x99000000);
        t.setIncludeFontPadding(false);
        return t;
    }

    private void build() {
        // Le fond (photo + dégradé) est le fond de fenêtre du thème : rien à dessiner ici.
        FrameLayout root = new FrameLayout(this);
        root.setClipChildren(false);

        // Grande horloge « derrière la montagne » : horloge puis calque montagne par-dessus.
        // Coordonnées exprimées dans l'image 1920x1080 (s = échelle écran).
        final float s = W / 1920f;
        Typeface heavy = Typeface.create(Typeface.DEFAULT, 600, false);
        float clockSize = CLOCK_SIZE * s;
        clock = new TextView(this);
        clock.setTypeface(heavy);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, clockSize);
        clock.setTextColor(0xEBFFFFFF);
        clock.setIncludeFontPadding(false);
        clock.setLetterSpacing(-0.02f);
        clock.setShadowLayer(px(0.01f), 0, 0, 0x33000000);
        Paint fp = new Paint();
        fp.setTypeface(heavy);
        fp.setTextSize(clockSize);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        cl.leftMargin = (int) (CLOCK_X * s);
        cl.topMargin = (int) (CLOCK_BASELINE * s + fp.ascent());
        root.addView(clock, cl);

        ImageView fg = new ImageView(this);
        fg.setImageResource(R.drawable.foreground);
        fg.setScaleType(ImageView.ScaleType.FIT_XY);
        root.addView(fg, new FrameLayout.LayoutParams((int) (FG_W * s), (int) (FG_H * s),
                Gravity.TOP | Gravity.START));

        // Date et météo, discrètes, en haut à droite
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.END);
        date = text(px(0.0125f), 0xF2FFFFFF, "sans-serif-medium");
        weather = text(px(0.0115f), 0xD9FFFFFF, "sans-serif");
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wl.topMargin = (int) px(0.005f);
        info.addView(date);
        info.addView(weather, wl);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        il.topMargin = (int) px(0.03f);
        il.rightMargin = (int) px(0.036f) + 2 * (int) px(0.026f) + (int) px(0.01f) + (int) px(0.014f);
        root.addView(info, il);

        // Bouton réglages, tout en haut à droite
        gear = new GearButton(this);
        gear.setId(View.generateViewId());
        int gs = (int) px(0.026f);
        FrameLayout.LayoutParams gl = new FrameLayout.LayoutParams(gs, gs, Gravity.TOP | Gravity.END);
        gl.topMargin = (int) px(0.031f);
        gl.rightMargin = (int) px(0.036f);
        gear.setFocusable(true);
        gear.setOnClickListener(v -> openPanel());
        gear.setOnLongClickListener(v -> {   // appui long : réglages Ambilight
            startActivity(new Intent(this, AmbilightSettings.class));
            return true;
        });
        gear.setOnFocusChangeListener((v, f) -> {
            gear.setFocusedState(f);
            v.animate().scaleX(f ? 1.18f : 1f).scaleY(f ? 1.18f : 1f)
                    .setDuration(220).setInterpolator(ease).start();
        });
        root.addView(gear, gl);

        // Bouton Google Home, à gauche du ⚙ : appui = Assistant (pilote les appareils de la maison),
        // appui long = home.google.com (caméras, automatisations) dans le navigateur
        homeBtn = new HomeButton(this);
        homeBtn.setId(View.generateViewId());
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(gs, gs, Gravity.TOP | Gravity.END);
        hl.topMargin = gl.topMargin;
        hl.rightMargin = gl.rightMargin + gs + (int) px(0.01f);
        homeBtn.setFocusable(true);
        // Google Home de la TV (panneau « Maison » de Google TV, fourni par dreamx ; il a besoin que
        // l'accueil Google soit actif). À défaut : Google Home Web dans le navigateur.
        homeBtn.setOnClickListener(v -> {
            try {
                startActivity(new Intent("com.google.android.libraries.tv.smarthome.intent.action.OPEN_SMART_HOME")
                        .setPackage("com.google.android.apps.tv.dreamx")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(this, BrowserActivity.class)
                        .putExtra(BrowserActivity.EXTRA_URL, "https://home.google.com/u/0/home"));
            }
        });
        homeBtn.setOnFocusChangeListener((v, f) -> {
            homeBtn.setFocusedState(f);
            v.animate().scaleX(f ? 1.18f : 1f).scaleY(f ? 1.18f : 1f)
                    .setDuration(220).setInterpolator(ease).start();
        });
        root.addView(homeBtn, hl);
        gear.setNextFocusLeftId(homeBtn.getId());
        homeBtn.setNextFocusRightId(gear.getId());

        // Rangée d'applis
        row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        FrameLayout.LayoutParams rl = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        rl.topMargin = (int) (H * 0.64f);
        root.addView(row, rl);

        setContentView(root);
    }

    private FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private void refreshTiles() {
        row.removeAllViews();
        tiles.clear();
        PackageManager pm = getPackageManager();
        int tileW = (int) px(0.148f);
        int tileH = tileW * 9 / 16;
        int gap = (int) px(0.0135f);
        final float radius = tileW * 0.065f;

        for (String[] app : APPS) {
            final boolean isBrowser = "@browser".equals(app[0]);
            String chosen = app[0];
            Intent li = null;
            if (!isBrowser) {
                for (String cand : app[0].split("\\|")) {
                    li = launchIntent(pm, cand);
                    if (li != null) { chosen = cand; break; }
                }
            }
            final String pkg = chosen;
            final Intent launch = isBrowser ? new Intent(this, BrowserActivity.class) : li;
            if (launch == null) continue; // appli absente

            Drawable banner = isBrowser ? null : cachedBanner(pm, pkg, launch);

            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setClipChildren(false);

            final FrameLayout card = new FrameLayout(this);
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(isBrowser ? 0xFFFFFFFF : 0xFF1F2128);
            cardBg.setCornerRadius(radius);
            card.setBackground(cardBg);
            card.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
                }
            });
            card.setClipToOutline(true);
            card.setOutlineAmbientShadowColor(Color.BLACK);
            card.setOutlineSpotShadowColor(Color.BLACK);

            if (isBrowser) {
                TextView g = new TextView(this);
                SpannableString s = new SpannableString("Google");
                int[] colors = {0xFF4285F4, 0xFFEA4335, 0xFFFBBC05, 0xFF4285F4, 0xFF34A853, 0xFFEA4335};
                for (int i = 0; i < 6; i++)
                    s.setSpan(new ForegroundColorSpan(colors[i]), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                g.setText(s);
                g.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                g.setTextSize(TypedValue.COMPLEX_UNIT_PX, tileH * 0.30f);
                g.setLetterSpacing(-0.02f);
                g.setGravity(Gravity.CENTER);
                card.addView(g, match());
            } else if (banner != null) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setImageDrawable(banner);
                card.addView(iv, match());
            } else {
                ImageView iv = new ImageView(this);
                try { iv.setImageDrawable(pm.getApplicationIcon(pkg)); } catch (Exception ignored) { }
                int is = (int) (tileH * 0.5f);
                card.addView(iv, new FrameLayout.LayoutParams(is, is, Gravity.CENTER));
            }

            final View sheen = new View(this);
            sheen.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0x40FFFFFF, 0x0AFFFFFF, 0x00FFFFFF}));
            sheen.setAlpha(0f);
            card.addView(sheen, match());

            final TextView label = text(px(0.0105f), 0xF2FFFFFF, "sans-serif-medium");
            label.setText(app[1]);
            label.setGravity(Gravity.CENTER);
            label.setAlpha(0f);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ll.topMargin = (int) (tileH * 0.17f);

            cell.addView(card, new LinearLayout.LayoutParams(tileW, tileH));
            cell.addView(label, ll);

            final int index = tiles.size();
            card.setId(View.generateViewId());
            card.setFocusable(true);
            card.setNextFocusUpId(gear.getId());
            card.setOnFocusChangeListener((v, f) -> {
                float s = f ? 1.13f : 1f;
                v.animate().scaleX(s).scaleY(s).translationZ(f ? px(0.014f) : 0f)
                        .setDuration(260).setInterpolator(ease).start();
                sheen.animate().alpha(f ? 1f : 0f).setDuration(260).start();
                label.animate().alpha(f ? 1f : 0f).translationY(f ? 0 : -px(0.004f))
                        .setDuration(260).setInterpolator(ease).start();
                if (f) {
                    lastFocused = index;
                    gear.setNextFocusDownId(v.getId());
                    homeBtn.setNextFocusDownId(v.getId());
                }
            });
            card.setOnClickListener(v -> v.animate().scaleX(1.05f).scaleY(1.05f).setDuration(90)
                    .withEndAction(() -> {
                        v.animate().scaleX(1.13f).scaleY(1.13f).setDuration(120).start();
                        try { startActivity(launch); } catch (ActivityNotFoundException ignored) { }
                    }).start());

            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.leftMargin = gap;
            cp.rightMargin = gap;
            row.addView(cell, cp);
            tiles.add(card);
        }
        cacheRefreshed = true;
        if (!tiles.isEmpty()) {
            tiles.get(0).setNextFocusLeftId(tiles.get(0).getId());
            View last = tiles.get(tiles.size() - 1);
            last.setNextFocusRightId(last.getId());
        }
    }

    /**
     * Logos gardés en cache (PNG dans le dossier privé de l'appli) : au démarrage on évite d'ouvrir
     * les APK des autres applis. Le cache est rafraîchi en arrière-plan une fois par lancement.
     */
    private boolean cacheRefreshed;

    private Drawable cachedBanner(PackageManager pm, String pkg, Intent launch) {
        java.io.File f = new java.io.File(getCacheDir(), pkg + ".png");
        if (f.exists()) {
            android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeFile(f.getPath());
            if (bm != null) {
                if (!cacheRefreshed) ui.postDelayed(() -> new Thread(() -> saveBanner(pm, pkg, launch, f)).start(), 4000);
                return new android.graphics.drawable.BitmapDrawable(getResources(), bm);
            }
        }
        Drawable d = loadBanner(pm, pkg, launch);
        if (d != null) new Thread(() -> saveBanner(pm, pkg, launch, f)).start();
        return d;
    }

    private static Drawable loadBanner(PackageManager pm, String pkg, Intent launch) {
        Drawable d = null;
        try { d = pm.getActivityBanner(launch); } catch (Exception ignored) { }
        if (d == null) try { d = pm.getApplicationBanner(pkg); } catch (Exception ignored) { }
        return d;
    }

    private static void saveBanner(PackageManager pm, String pkg, Intent launch, java.io.File f) {
        Drawable d = loadBanner(pm, pkg, launch);
        if (d == null) return;
        int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
        if (w <= 1 || h <= 1) { w = 640; h = 360; }
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(tmp)) {
            bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
        } catch (Exception e) { return; }
        tmp.renameTo(f);
    }

    private static Intent launchIntent(PackageManager pm, String pkg) {
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = pm.getLaunchIntentForPackage(pkg);
        if (i != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        return i;
    }

    private void openPanel() {
        startActivity(new Intent(this, QuickPanel.class));
        overridePendingTransition(0, 0);
    }

    private void openSettings() {
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException ignored) { }
    }

    // ---------------------------------------------------------------- Météo

    private void showCachedWeather() {
        weather.setText(prefs.getString("w", ""));
    }

    /** Une seule requête HTTPS vers Open-Meteo, sans cookie ni identifiant. */
    private void refreshWeather(boolean force) {
        if (fetching) return;
        if (!force && System.currentTimeMillis() - prefs.getLong("wt", 0) < WEATHER_TTL) return;
        fetching = true;
        new Thread(() -> {
            String line = null;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL(WEATHER_URL).openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(6000);
                c.setUseCaches(false);
                c.setRequestProperty("User-Agent", "ZenHome");
                try (InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                    JSONObject j = new JSONObject(bo.toString("UTF-8"));
                    JSONObject cur = j.getJSONObject("current");
                    JSONObject day = j.getJSONObject("daily");
                    int t = (int) Math.round(cur.getDouble("temperature_2m"));
                    int code = cur.getInt("weather_code");
                    boolean isDay = cur.optInt("is_day", 1) == 1;
                    int lo = (int) Math.round(day.getJSONArray("temperature_2m_min").getDouble(0));
                    int hi = (int) Math.round(day.getJSONArray("temperature_2m_max").getDouble(0));
                    line = glyph(code, isDay) + "  " + t + "°  " + label(code, isDay)
                            + "   ·   " + lo + "° / " + hi + "°";
                }
            } catch (Exception ignored) {
            } finally {
                if (c != null) c.disconnect();
                fetching = false;
            }
            if (line != null) {
                final String l = line;
                prefs.edit().putString("w", l).putLong("wt", System.currentTimeMillis()).apply();
                ui.post(() -> weather.setText(l));
            }
        }, "weather").start();
    }

    private static String glyph(int c, boolean day) {
        String g;
        if (c <= 1) g = day ? "☀" : "☾";      // ☀ ☾
        else if (c <= 3) g = "☁";                   // ☁
        else if (c <= 48) g = "≡";                  // ≡ brouillard
        else if (c <= 67 || (c >= 80 && c <= 82)) g = "☂"; // ☂
        else if (c <= 77 || c == 85 || c == 86) g = "❄";   // ❄
        else g = "ϟ";                               // ϟ orage
        return g + "︎";
    }

    private static String label(int c, boolean day) {
        switch (c) {
            case 0: return day ? "Ensoleillé" : "Dégagé";
            case 1: return day ? "Plutôt ensoleillé" : "Plutôt dégagé";
            case 2: return "Éclaircies";
            case 3: return "Couvert";
            case 45: case 48: return "Brouillard";
            case 51: case 53: case 55: case 56: case 57: return "Bruine";
            case 61: case 63: case 65: case 66: case 67: return "Pluie";
            case 71: case 73: case 75: case 77: return "Neige";
            case 80: case 81: case 82: return "Averses";
            case 85: case 86: return "Averses de neige";
            default: return c >= 95 ? "Orage" : "";
        }
    }

    /** Petit bouton rond avec la maison Google Home dessinée aux couleurs Google. */
    static class HomeButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean focused;

        HomeButton(Context c) {
            super(c);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        void setFocusedState(boolean f) { focused = f; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f;
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(focused ? 0xFFFFFFFF : 0x40000000);
            c.drawCircle(cx, cy, r, bg);
            p.setStrokeWidth(r * 0.15f);
            // maison : toit en chevron + murs, en 4 segments de couleur (rouge, jaune, vert, bleu)
            float L = cx - r * 0.42f, R = cx + r * 0.42f, T = cy - r * 0.46f, B = cy + r * 0.42f, E = cy - r * 0.05f;
            p.setColor(0xFFEA4335); c.drawLine(L, E, cx, T, p);   // toit gauche
            p.setColor(0xFFFBBC05); c.drawLine(cx, T, R, E, p);   // toit droit
            p.setColor(0xFF34A853); c.drawLine(R, E, R, B, p);    // mur droit
            c.drawLine(R, B, cx + r * 0.08f, B, p);               // sol droit
            p.setColor(0xFF4285F4); c.drawLine(L, E, L, B, p);    // mur gauche
            c.drawLine(L, B, cx - r * 0.08f, B, p);               // sol gauche
        }
    }

    // ------------------------------------------------------------ Engrenage

    static class GearButton extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        private boolean focused;

        GearButton(Context c) {
            super(c);
            clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        }

        void setFocusedState(boolean f) { focused = f; invalidate(); }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, r = Math.min(w, h) / 2f;
            p.setColor(focused ? 0xFFFFFFFF : 0x40000000);
            c.drawCircle(cx, cy, r, p);
            int save = c.saveLayer(0, 0, w, h, null);
            p.setColor(focused ? 0xFF111114 : 0xE6FFFFFF);
            float gr = r * 0.40f, tooth = r * 0.17f;
            RectF t = new RectF(cx - tooth / 2f, cy - gr - tooth * 0.75f, cx + tooth / 2f, cy);
            for (int i = 0; i < 8; i++) {
                c.save();
                c.rotate(i * 45f, cx, cy);
                c.drawRoundRect(t, tooth * 0.25f, tooth * 0.25f, p);
                c.restore();
            }
            c.drawCircle(cx, cy, gr, p);
            c.drawCircle(cx, cy, gr * 0.45f, clear);
            c.restoreToCount(save);
        }
    }
}
