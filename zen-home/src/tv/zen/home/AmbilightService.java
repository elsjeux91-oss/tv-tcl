package tv.zen.home;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.ByteBuffer;

/**
 * Ambilight : capture l'écran en très petit (64x36), calcule la couleur de chaque LED du bord et l'envoie
 * à WLED en UDP (protocole temps réel DNRGB, port 21324). Rien ne sort du réseau local.
 */
public class AmbilightService extends Service {
    static final String TAG = "ZenAmbi";
    static final String EXTRA_CODE = "code", EXTRA_DATA = "data";
    static volatile boolean running;
    static volatile String status = "Arrêté";
    /** Adresse WLED trouvée par l'accueil (mDNS) quand aucune adresse fixe n'est réglée. */
    static volatile String foundHost;

    private static final int CW = 64, CH = 36;          // résolution de capture
    private static final long FRAME_MS = 33;            // ~30 images/s max
    private static final long KEEPALIVE_MS = 1000;      // renvoi même si l'image ne change pas
    private static final int WLED_TIMEOUT_S = 2;        // WLED reprend son état normal 2 s après la fin

    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private HandlerThread thread;
    private Handler bg;
    private DatagramSocket socket;
    private volatile InetAddress target;
    private NsdManager nsd;
    private NsdManager.DiscoveryListener discovery;

    private Ambi cfg;
    private int[][] zones;
    private float[] smooth;
    private byte[] packet;
    private long lastFrame, lastSend;
    private long frames;

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_SCREEN_OFF.equals(i.getAction())) { sendBlack(); stopSelf(); }
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || running) return START_NOT_STICKY;
        cfg = Ambi.load(this);
        if (!cfg.enabled || cfg.total() == 0) { stopSelf(); return START_NOT_STICKY; }

        // Android 14 : le service de premier plan doit démarrer AVANT d'obtenir la projection
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("ambi", "Ambilight", NotificationManager.IMPORTANCE_MIN));
        Notification n = new Notification.Builder(this, "ambi")
                .setContentTitle("Ambilight actif").setSmallIcon(android.R.drawable.ic_menu_view).build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);

        int code = intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED);
        Intent data = intent.getParcelableExtra(EXTRA_DATA);
        MediaProjectionManager mpm = getSystemService(MediaProjectionManager.class);
        try {
            projection = mpm.getMediaProjection(code, data);
        } catch (Exception e) { projection = null; }
        if (projection == null) { status = "Capture refusée"; stopSelf(); return START_NOT_STICKY; }

        running = true;
        thread = new HandlerThread("ambi");
        thread.start();
        bg = new Handler(thread.getLooper());
        try { socket = new DatagramSocket(); } catch (Exception e) { Log.w(TAG, e); }

        zones = cfg.zones(CW, CH);
        smooth = new float[cfg.total() * 3];
        packet = new byte[4 + cfg.total() * 3];
        packet[0] = 4;                       // DNRGB
        packet[1] = (byte) WLED_TIMEOUT_S;
        packet[2] = 0; packet[3] = 0;        // index de départ = 0

        resolveTarget();

        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() { stopSelf(); }
        }, bg);
        reader = ImageReader.newInstance(CW, CH, PixelFormat.RGBA_8888, 2);
        reader.setOnImageAvailableListener(this::onImage, bg);
        display = projection.createVirtualDisplay("zen-ambilight", CW, CH, 160,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, bg);
        bg.postDelayed(keepAlive, KEEPALIVE_MS);
        registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        status = "Actif";
        return START_NOT_STICKY;
    }

    private final Runnable keepAlive = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (SystemClock.uptimeMillis() - lastSend >= KEEPALIVE_MS) send();
            bg.postDelayed(this, KEEPALIVE_MS);
        }
    };

    private void onImage(ImageReader r) {
        Image img = r.acquireLatestImage();
        if (img == null) return;
        try {
            long now = SystemClock.uptimeMillis();
            if (now - lastFrame < FRAME_MS) return;
            lastFrame = now;
            Image.Plane p = img.getPlanes()[0];
            ByteBuffer buf = p.getBuffer();
            int stride = p.getRowStride(), ps = p.getPixelStride();
            updateLetterbox(buf, stride, ps);
            float keep = cfg.smoothing / 100f, take = 1f - keep, gain = cfg.brightness / 100f;
            long sumAll = 0;
            for (int i = 0; i < zones.length; i++) {
                int[] z = zones[i];
                long rs = 0, gs = 0, bs = 0;
                int cnt = 0;
                for (int y = z[1]; y < z[3]; y++) {
                    int row = y * stride;
                    for (int x = z[0]; x < z[2]; x++) {
                        int o = row + x * ps;
                        rs += buf.get(o) & 0xFF;
                        gs += buf.get(o + 1) & 0xFF;
                        bs += buf.get(o + 2) & 0xFF;
                        cnt++;
                    }
                }
                if (cnt == 0) cnt = 1;
                float rr = rs / (float) cnt, gg = gs / (float) cnt, bb = bs / (float) cnt;
                int k = i * 3;
                smooth[k] = smooth[k] * keep + rr * take;
                smooth[k + 1] = smooth[k + 1] * keep + gg * take;
                smooth[k + 2] = smooth[k + 2] * keep + bb * take;
                packet[4 + k] = (byte) Math.min(255, Math.round(smooth[k] * gain));
                packet[5 + k] = (byte) Math.min(255, Math.round(smooth[k + 1] * gain));
                packet[6 + k] = (byte) Math.min(255, Math.round(smooth[k + 2] * gain));
                sumAll += (long) (rr + gg + bb);
            }
            frames++;
            if (frames % 150 == 1) {
                Log.i(TAG, "image " + frames + " luminosité moyenne=" + (sumAll / Math.max(1, zones.length) / 3)
                        + " cible=" + target);
            }
            send();
        } catch (Exception e) {
            Log.w(TAG, e);
        } finally {
            img.close();
        }
    }

    // ------------------------------------------------------- bandes noires
    // Les films ont souvent des bandes noires (haut/bas, ou côtés) : on les ignore pour que les LEDs
    // prennent la couleur de l'image. Le recadrage s'élargit après ~1,5 s stable, se réduit aussitôt
    // si de l'image apparaît dans les bandes, et ne bouge pas sur un écran entièrement noir.
    private static final int BLACK = 20;
    private int cropX, cropY, candX = -1, candY = -1, candN;

    private boolean dark(ByteBuffer b, int o) {
        return (b.get(o) & 0xFF) < BLACK && (b.get(o + 1) & 0xFF) < BLACK && (b.get(o + 2) & 0xFF) < BLACK;
    }

    private boolean rowDark(ByteBuffer b, int stride, int ps, int y) {
        for (int x = 0; x < CW; x++) if (!dark(b, y * stride + x * ps)) return false;
        return true;
    }

    private boolean colDark(ByteBuffer b, int stride, int ps, int x, int y0, int y1) {
        for (int y = y0; y < y1; y++) if (!dark(b, y * stride + x * ps)) return false;
        return true;
    }

    private void updateLetterbox(ByteBuffer b, int stride, int ps) {
        int maxY = CH * 3 / 10, maxX = CW * 3 / 10;
        int by = 0;
        while (by < maxY && rowDark(b, stride, ps, by) && rowDark(b, stride, ps, CH - 1 - by)) by++;
        if (by == maxY && rowDark(b, stride, ps, CH / 2)) return;   // écran noir : on ne touche à rien
        int bx = 0;
        while (bx < maxX && colDark(b, stride, ps, bx, by, CH - by) && colDark(b, stride, ps, CW - 1 - bx, by, CH - by)) bx++;

        if (by < cropY || bx < cropX) {                 // de l'image dans les bandes : on réduit tout de suite
            applyCrop(Math.min(by, cropY), Math.min(bx, cropX));
            candN = 0;
        } else if (by != cropY || bx != cropX) {        // bandes plus larges : on attend que ce soit stable
            if (by == candY && bx == candX) candN++; else { candY = by; candX = bx; candN = 1; }
            if (candN >= 45) { applyCrop(by, bx); candN = 0; }
        } else {
            candN = 0;
        }
    }

    private void applyCrop(int cy, int cx) {
        if (cy == cropY && cx == cropX) return;
        cropY = cy;
        cropX = cx;
        int[][] z = cfg.zones(CW - 2 * cx, CH - 2 * cy);
        for (int[] r : z) { r[0] += cx; r[2] += cx; r[1] += cy; r[3] += cy; }
        zones = z;
        Log.i(TAG, "bandes noires : haut/bas=" + cy + " côtés=" + cx + " (sur " + CW + "x" + CH + ")");
    }

    private void send() {
        InetAddress t = target;
        if (t == null || socket == null) return;
        try {
            socket.send(new DatagramPacket(packet, packet.length, t, Ambi.PORT));
            lastSend = SystemClock.uptimeMillis();
        } catch (Exception e) { Log.w(TAG, "envoi: " + e); }
    }

    private void sendBlack() {
        if (packet == null) return;
        for (int i = 4; i < packet.length; i++) packet[i] = 0;
        if (bg != null) bg.post(this::send);
    }

    /** Adresse WLED : celle saisie, sinon la première trouvée sur le réseau (mDNS _wled._tcp). */
    private void resolveTarget() {
        final String h = (cfg.host != null && !cfg.host.isEmpty()) ? cfg.host : foundHost;
        if (h != null && !h.isEmpty()) {
            bg.post(() -> {
                try { target = InetAddress.getByName(h); status = "Actif → " + h; }
                catch (Exception e) { status = "Adresse WLED invalide"; }
            });
            return;
        }
        status = "Recherche de WLED…";
        // pas de WLED sur le réseau : on arrête la capture (l'accueil réessaiera à son prochain affichage)
        bg.postDelayed(() -> {
            if (target == null) { status = "Aucun WLED trouvé"; Log.i(TAG, status); stopSelf(); }
        }, 30_000);
        nsd = getSystemService(NsdManager.class);
        discovery = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo s) {
                if (target != null) return;
                nsd.resolveService(s, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo i, int e) { }
                    @Override public void onServiceResolved(NsdServiceInfo i) {
                        if (target == null) {
                            target = i.getHost();
                            status = "Actif → " + i.getServiceName() + " (" + target.getHostAddress() + ")";
                            Log.i(TAG, "WLED trouvé : " + status);
                        }
                    }
                });
            }
            @Override public void onServiceLost(NsdServiceInfo s) { }
            @Override public void onDiscoveryStarted(String t) { }
            @Override public void onDiscoveryStopped(String t) { }
            @Override public void onStartDiscoveryFailed(String t, int e) { status = "Recherche WLED impossible"; }
            @Override public void onStopDiscoveryFailed(String t, int e) { }
        };
        try { nsd.discoverServices("_wled._tcp", NsdManager.PROTOCOL_DNS_SD, discovery); }
        catch (Exception e) { Log.w(TAG, e); }
    }

    @Override
    public void onDestroy() {
        running = false;
        status = "Arrêté";
        try { unregisterReceiver(screen); } catch (Exception ignored) { }
        if (discovery != null) try { nsd.stopServiceDiscovery(discovery); } catch (Exception ignored) { }
        if (display != null) display.release();
        if (projection != null) try { projection.stop(); } catch (Exception ignored) { }
        if (reader != null) reader.close();
        if (thread != null) thread.quitSafely();
        if (socket != null) socket.close();
        super.onDestroy();
    }
}
