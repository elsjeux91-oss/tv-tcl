package tv.zen.home;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/**
 * Garde Zen Home comme accueil même quand l'accueil Google (launcherx) est actif — il doit l'être pour
 * que le panneau Google Home fonctionne :
 *  - touche Accueil              → Zen Home
 *  - accueil Google affiché       → remplacé aussitôt par Zen Home (démarrage, sortie d'une appli…)
 *  - touche YouTube (BUTTON_3)    → SmartTube (YouTube sans pub), sinon YouTube officiel
 * La touche ⚙ garde son comportement Google TV (panneau rapide avec la tuile Google Home).
 * Le service ne lit AUCUN contenu d'écran : il ne voit que les touches et le nom de l'appli au premier plan
 * (événements limités à com.google.android.apps.tv.launcherx).
 */
public class RemoteKeyService extends AccessibilityService {

    private static final String[] YOUTUBE = {"org.smarttube.stable", "com.google.android.youtube.tv"};
    private static final String LAUNCHERX = "com.google.android.apps.tv.launcherx";
    private static final String OFFICIAL_YT = "com.google.android.youtube.tv";

    private boolean hasSmartTube() {
        return getPackageManager().getLeanbackLaunchIntentForPackage(YOUTUBE[0]) != null;
    }
    private long lastBounce;

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        int k = e.getKeyCode();
        if (e.getAction() == KeyEvent.ACTION_DOWN) android.util.Log.i("ZenKeys", "touche " + KeyEvent.keyCodeToString(k));
        if (k != KeyEvent.KEYCODE_BUTTON_3 && k != KeyEvent.KEYCODE_HOME && k != KeyEvent.KEYCODE_SETTINGS) return false;
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) {
            if (k == KeyEvent.KEYCODE_BUTTON_3) openYoutube();
            else if (k == KeyEvent.KEYCODE_SETTINGS) open(new Intent(this, QuickPanel.class)); // centre de contrôle
            else openZenHome();
        }
        return true;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent ev) {
        if (ev.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = ev.getPackageName(), cls = ev.getClassName();
        if (pkg == null || cls == null) return;
        long now = SystemClock.uptimeMillis();
        // l'accueil Google vient de s'afficher : on le remplace (pas le panneau rapide DashboardHandler)
        if (LAUNCHERX.contentEquals(pkg) && cls.toString().endsWith(".home.HomeActivity")) {
            if (now - lastBounce > 800) { lastBounce = now; openZenHome(); }
        }
        // YouTube officiel vient de s'ouvrir (touche YouTube, Cast…) : SmartTube à la place, sans pub
        if (OFFICIAL_YT.contentEquals(pkg) && hasSmartTube()) {
            if (now - lastBounce > 800) { lastBounce = now; open(getPackageManager().getLeanbackLaunchIntentForPackage(YOUTUBE[0])); }
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        openZenHome(); // au démarrage du service (boot), on s'assure d'être sur Zen Home
    }

    private void openZenHome() {
        open(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setClassName(getPackageName(), HomeActivity.class.getName()));
    }

    private void openYoutube() {
        PackageManager pm = getPackageManager();
        for (String p : YOUTUBE) {
            Intent i = pm.getLeanbackLaunchIntentForPackage(p);
            if (i == null) i = pm.getLaunchIntentForPackage(p);
            if (i != null) { open(i); return; }
        }
    }

    private void open(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Exception ignored) { }
    }

    @Override public void onInterrupt() { }
}
