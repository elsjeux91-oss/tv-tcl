package tv.zen.home;

import android.graphics.Color;
import android.service.dreams.DreamService;
import android.view.View;

/** Écran de veille : écran entièrement noir, rétroéclairage au minimum. N'importe quelle touche réveille. */
public class BlackDream extends DreamService {
    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);   // une touche quitte l'écran de veille
        setFullscreen(true);
        setScreenBright(false);  // rétroéclairage atténué
        View v = new View(this);
        v.setBackgroundColor(Color.BLACK);
        v.setKeepScreenOn(false);
        setContentView(v);
    }
}
