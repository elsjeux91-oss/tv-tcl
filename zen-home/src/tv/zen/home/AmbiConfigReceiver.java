package tv.zen.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * Réglage de l'Ambilight depuis un PC, sans toucher à l'écran :
 *   adb shell am broadcast -a tv.zen.home.AMBI -n tv.zen.home/.AmbiConfigReceiver \
 *       --ez enabled true --es host IP_DU_WLED --ei top 86 --ei right 48 --ei bottom 86 --ei left 48 \
 *       --ei start 0 --ez clockwise true --ei offset 0 --ei brightness 80
 * Protégé par la permission DUMP : seuls adb (shell) et le système peuvent l'envoyer.
 */
public class AmbiConfigReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Ambi a = Ambi.load(c);
        if (i.hasExtra("enabled")) a.enabled = i.getBooleanExtra("enabled", a.enabled);
        if (i.hasExtra("host")) a.host = i.getStringExtra("host");
        if (i.hasExtra("top")) a.top = i.getIntExtra("top", a.top);
        if (i.hasExtra("right")) a.right = i.getIntExtra("right", a.right);
        if (i.hasExtra("bottom")) a.bottom = i.getIntExtra("bottom", a.bottom);
        if (i.hasExtra("left")) a.left = i.getIntExtra("left", a.left);
        if (i.hasExtra("start")) a.start = i.getIntExtra("start", a.start);
        if (i.hasExtra("clockwise")) a.clockwise = i.getBooleanExtra("clockwise", a.clockwise);
        if (i.hasExtra("offset")) a.offset = i.getIntExtra("offset", a.offset);
        if (i.hasExtra("brightness")) a.brightness = i.getIntExtra("brightness", a.brightness);
        if (i.hasExtra("depth")) a.depth = i.getIntExtra("depth", a.depth);
        if (i.hasExtra("smoothing")) a.smoothing = i.getIntExtra("smoothing", a.smoothing);
        a.save(c);
        // nouveaux réglages : on arrête la capture ; l'accueil la relance au prochain passage
        c.stopService(new Intent(c, AmbilightService.class));
        String msg = "enabled=" + a.enabled + " host=" + a.host + " leds=" + a.top + "/" + a.right + "/"
                + a.bottom + "/" + a.left + " start=" + Ambi.STARTS[a.start] + " cw=" + a.clockwise
                + " status=" + AmbilightService.status;
        Log.i(AmbilightService.TAG, "config: " + msg);
        setResultData(msg);
    }
}
