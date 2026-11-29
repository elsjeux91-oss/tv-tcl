package tv.zen.home;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;

/** Cherche un contrôleur WLED sur le réseau local (mDNS « _wled._tcp »), sans rien capturer. */
final class WledFinder {
    interface Result { void on(String hostAddress); }   // null = aucun trouvé

    static void find(Context c, long timeoutMs, Result cb) {
        NsdManager nsd = c.getSystemService(NsdManager.class);
        Handler ui = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};
        final NsdManager.DiscoveryListener[] holder = new NsdManager.DiscoveryListener[1];
        Runnable finish = () -> { };
        NsdManager.DiscoveryListener l = new NsdManager.DiscoveryListener() {
            @Override public void onServiceFound(NsdServiceInfo s) {
                nsd.resolveService(s, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo i, int e) { }
                    @Override public void onServiceResolved(NsdServiceInfo i) {
                        ui.post(() -> deliver(i.getHost().getHostAddress()));
                    }
                });
            }
            void deliver(String addr) {
                if (done[0]) return;
                done[0] = true;
                try { nsd.stopServiceDiscovery(this); } catch (Exception ignored) { }
                cb.on(addr);
            }
            @Override public void onServiceLost(NsdServiceInfo s) { }
            @Override public void onDiscoveryStarted(String t) { }
            @Override public void onDiscoveryStopped(String t) { }
            @Override public void onStartDiscoveryFailed(String t, int e) { ui.post(() -> deliver(null)); }
            @Override public void onStopDiscoveryFailed(String t, int e) { }
        };
        holder[0] = l;
        try { nsd.discoverServices("_wled._tcp", NsdManager.PROTOCOL_DNS_SD, l); }
        catch (Exception e) { cb.on(null); return; }
        ui.postDelayed(() -> {
            if (done[0]) return;
            done[0] = true;
            try { nsd.stopServiceDiscovery(holder[0]); } catch (Exception ignored) { }
            cb.on(null);
        }, timeoutMs);
    }
}
