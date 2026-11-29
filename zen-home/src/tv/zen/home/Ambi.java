package tv.zen.home;

import android.content.Context;
import android.content.SharedPreferences;

/** Réglages Ambilight (partagés entre l'accueil, l'écran de réglages et le service). */
final class Ambi {
    static final String PREFS = "ambi";
    static final int PORT = 21324;           // port « temps réel » de WLED

    /** Coins de départ de la bande, vus de face. */
    static final String[] STARTS = {"Bas gauche", "Haut gauche", "Haut droite", "Bas droite"};

    boolean enabled;
    String host;          // vide = détection automatique (mDNS _wled._tcp)
    int top, right, bottom, left;
    int start;            // index dans STARTS
    boolean clockwise;    // sens de pose, vu de face
    int offset;           // décalage en LEDs (ex. départ au milieu du bas)
    int brightness;       // 5..100 %
    int depth;            // profondeur d'échantillonnage, % de l'image (5..30)
    int smoothing;        // 0..90 % (lissage des variations)
    boolean codec;        // capture « compatibilité » (désactivée : voir AmbilightService)

    static Ambi load(Context c) {
        SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Ambi a = new Ambi();
        a.enabled = p.getBoolean("enabled", false);
        a.host = p.getString("host", "");
        // 65" 16:9 avec une bande 60 LEDs/m : ~86 en largeur, ~48 en hauteur
        a.top = p.getInt("top", 86);
        a.right = p.getInt("right", 48);
        a.bottom = p.getInt("bottom", 86);
        a.left = p.getInt("left", 48);
        a.start = p.getInt("start", 0);
        a.clockwise = p.getBoolean("clockwise", true);
        a.offset = p.getInt("offset", 0);
        a.brightness = p.getInt("brightness", 100);
        a.depth = p.getInt("depth", 12);
        a.smoothing = p.getInt("smoothing", 50);
        a.codec = p.getBoolean("codec", false);
        return a;
    }

    void save(Context c) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("enabled", enabled).putString("host", host == null ? "" : host.trim())
                .putInt("top", top).putInt("right", right).putInt("bottom", bottom).putInt("left", left)
                .putInt("start", start).putBoolean("clockwise", clockwise).putInt("offset", offset)
                .putInt("brightness", brightness).putInt("depth", depth).putInt("smoothing", smoothing)
                .putBoolean("codec", codec).apply();
    }

    int total() { return Math.max(0, top) + Math.max(0, right) + Math.max(0, bottom) + Math.max(0, left); }

    /**
     * Pour chaque LED (dans l'ordre de la bande), la zone de l'image à moyenner : {x0, y0, x1, y1}.
     * On décrit d'abord le tour dans le sens horaire depuis le coin haut gauche, puis on applique le coin
     * de départ, le sens et le décalage.
     */
    int[][] zones(int w, int h) {
        int n = total();
        int[][] cw = new int[n][];
        int dx = Math.max(1, w * depth / 100), dy = Math.max(1, h * depth / 100);
        int k = 0;
        for (int i = 0; i < top; i++)    cw[k++] = new int[]{w * i / top, 0, w * (i + 1) / top, dy};
        for (int i = 0; i < right; i++)  cw[k++] = new int[]{w - dx, h * i / right, w, h * (i + 1) / right};
        for (int i = 0; i < bottom; i++) cw[k++] = new int[]{w - w * (i + 1) / bottom, h - dy, w - w * i / bottom, h};
        for (int i = 0; i < left; i++)   cw[k++] = new int[]{0, h - h * (i + 1) / left, dx, h - h * i / left};
        if (n == 0) return cw;

        // index (dans l'ordre horaire) du coin de départ
        int s;
        switch (start) {
            case 1:  s = 0; break;                        // haut gauche
            case 2:  s = top; break;                      // haut droite
            case 3:  s = top + right; break;              // bas droite
            default: s = top + right + bottom; break;     // bas gauche
        }
        int[][] out = new int[n][];
        for (int i = 0; i < n; i++) {
            int j = clockwise ? s + i + offset : s - 1 - i - offset;
            out[i] = cw[((j % n) + n) % n];
        }
        return out;
    }
}
