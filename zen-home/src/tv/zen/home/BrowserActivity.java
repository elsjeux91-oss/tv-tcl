package tv.zen.home;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

/**
 * Navigateur minimal, page d'accueil Google.
 * Télécommande : flèches = curseur (accélère si on maintient), OK = clic, Retour = page précédente.
 * Vie privée : pas de cookies tiers, pas de Safe Browsing, pas de stats WebView, pas de
 * géolocalisation / caméra / micro, modèle de la TV masqué dans l'User-Agent.
 */
public class BrowserActivity extends Activity {

    private static final String HOME = "https://www.google.fr/?hl=fr";
    static final String EXTRA_URL = "url";

    private WebView web;
    private Cursor cursor;
    private float cx, cy;
    private int W, H;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        W = getResources().getDisplayMetrics().widthPixels;
        H = getResources().getDisplayMetrics().heightPixels;
        cx = W / 2f;
        cy = H / 2f;

        FrameLayout root = new FrameLayout(this);
        web = new WebView(this);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setSaveFormData(false);
        s.setGeolocationEnabled(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSafeBrowsingEnabled(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setSupportMultipleWindows(false);
        s.setTextZoom(100);
        // User-Agent sans le modèle de la TV ni la marque « wv » (comme Chrome le fait déjà)
        String ua = WebSettings.getDefaultUserAgent(this)
                .replaceAll("\\(Linux; Android [^)]*\\)", "(Linux; Android 10; K)")
                .replace("; wv", "")
                .replaceAll("Version/\\S+ ", "");
        s.setUserAgentString(ua);

        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(true);
        cm.setAcceptThirdPartyCookies(web, false);

        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onGeolocationPermissionsShowPrompt(String o, GeolocationPermissions.Callback cb) {
                cb.invoke(o, false, false);
            }
            @Override public void onPermissionRequest(PermissionRequest r) { r.deny(); }
        });
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        cursor = new Cursor(this, W * 0.0075f);
        root.addView(cursor, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        web.requestFocus();
        String start = getIntent().getStringExtra(EXTRA_URL);
        if (b == null) web.loadUrl(start != null && start.startsWith("https://") ? start : HOME);
        else web.restoreState(b);
        cursor.moveTo(cx, cy);
    }

    @Override protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }
    @Override protected void onPause() { super.onPause(); web.onPause(); CookieManager.getInstance().flush(); }
    @Override protected void onResume() { super.onResume(); web.onResume(); }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
        switch (k) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) move(k, e.getRepeatCount());
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                if (down && e.getRepeatCount() == 0) tap();
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (!down) {
                    if (web.canGoBack()) web.goBack(); else finish();
                }
                return true;
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_PAGE_UP:
                if (down) web.pageUp(false);
                return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                if (down) web.pageDown(false);
                return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void move(int key, int repeat) {
        float step = W * 0.012f * Math.min(1f + repeat * 0.35f, 5f);
        float dx = 0, dy = 0;
        if (key == KeyEvent.KEYCODE_DPAD_UP) dy = -step;
        if (key == KeyEvent.KEYCODE_DPAD_DOWN) dy = step;
        if (key == KeyEvent.KEYCODE_DPAD_LEFT) dx = -step;
        if (key == KeyEvent.KEYCODE_DPAD_RIGHT) dx = step;
        float margin = H * 0.04f;
        float nx = cx + dx, ny = cy + dy;
        // Au bord : on fait défiler la page au lieu de sortir le curseur
        if (ny < margin) { scrollPage(0, (int) (ny - margin)); ny = margin; }
        if (ny > H - margin) { scrollPage(0, (int) (ny - (H - margin))); ny = H - margin; }
        if (nx < margin) { scrollPage((int) (nx - margin), 0); nx = margin; }
        if (nx > W - margin) { scrollPage((int) (nx - (W - margin)), 0); nx = W - margin; }
        cx = nx;
        cy = ny;
        cursor.moveTo(cx, cy);
        hover();
    }

    private void scrollPage(int dx, int dy) {
        // Molette virtuelle : fait défiler aussi les blocs internes (résultats, menus)
        long t = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] pp = {new MotionEvent.PointerProperties()};
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_MOUSE;
        MotionEvent.PointerCoords[] pc = {new MotionEvent.PointerCoords()};
        pc[0].x = cx;
        pc[0].y = cy;
        pc[0].setAxisValue(MotionEvent.AXIS_VSCROLL, -dy / (H * 0.02f));
        pc[0].setAxisValue(MotionEvent.AXIS_HSCROLL, dx / (W * 0.02f));
        MotionEvent ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_SCROLL, 1, pp, pc, 0, 0,
                1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0);
        web.dispatchGenericMotionEvent(ev);
        ev.recycle();
    }

    private void hover() {
        long t = SystemClock.uptimeMillis();
        MotionEvent ev = MotionEvent.obtain(t, t, MotionEvent.ACTION_HOVER_MOVE, cx, cy, 0);
        ev.setSource(InputDevice.SOURCE_MOUSE);
        web.dispatchGenericMotionEvent(ev);
        ev.recycle();
    }

    private void tap() {
        cursor.pulse();
        long t = SystemClock.uptimeMillis();
        MotionEvent d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, cx, cy, 0);
        d.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        MotionEvent u = MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, cx, cy, 0);
        u.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        web.dispatchTouchEvent(d);
        web.dispatchTouchEvent(u);
        d.recycle();
        u.recycle();
    }

    /** Curseur rond, discret. */
    static class Cursor extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float r;
        private float x, y, scale = 1f;

        Cursor(Context c, float radius) {
            super(c);
            r = radius;
            fill.setColor(0xCCFFFFFF);
            ring.setColor(0xE6000000);
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(radius * 0.28f);
            setWillNotDraw(false);
        }

        void moveTo(float nx, float ny) { x = nx; y = ny; invalidate(); }

        void pulse() {
            scale = 0.7f;
            invalidate();
            postDelayed(() -> { scale = 1f; invalidate(); }, 120);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawCircle(x, y, r * scale, fill);
            c.drawCircle(x, y, r * scale, ring);
        }
    }
}
