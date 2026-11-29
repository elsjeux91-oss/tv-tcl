package tv.zen.home;

import android.app.Activity;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Bundle;

/**
 * Activité invisible : demande l'autorisation de capture d'écran puis lance le service.
 * Si l'autorisation « PROJECT_MEDIA » a été accordée une fois pour toutes (adb appops), aucune
 * fenêtre ne s'affiche.
 */
public class AmbilightStart extends Activity {
    private static final int REQ = 7;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (AmbilightService.running || !Ambi.load(this).enabled) { finish(); return; }
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ);
    }

    @Override
    protected void onActivityResult(int req, int code, Intent data) {
        if (req == REQ && code == RESULT_OK && data != null) {
            startForegroundService(new Intent(this, AmbilightService.class)
                    .putExtra(AmbilightService.EXTRA_CODE, code)
                    .putExtra(AmbilightService.EXTRA_DATA, data));
        } else {
            AmbilightService.status = "Capture refusée";
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
