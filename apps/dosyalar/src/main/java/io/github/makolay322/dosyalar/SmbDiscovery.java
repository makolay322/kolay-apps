package io.github.makolay322.dosyalar;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import java.net.InetAddress;
import java.util.ArrayDeque;
import java.util.function.BiConsumer;

/** User-initiated discovery of SMB services advertised via Android NSD. */
final class SmbDiscovery {
    private final Ctx c;
    private final BiConsumer<String, String> found;
    private final Runnable done;
    private final NsdManager nsd;
    private NsdManager.DiscoveryListener listener;
    private final ArrayDeque<NsdServiceInfo> queue = new ArrayDeque<>();
    private boolean resolving;
    private volatile boolean stopped;

    SmbDiscovery(Ctx c, BiConsumer<String, String> found, Runnable done) {
        this.c = c; this.found = found; this.done = done;
        nsd = (NsdManager) c.a.getSystemService(Context.NSD_SERVICE);
    }

    void start() {
        if (nsd != null) {
            listener = new NsdManager.DiscoveryListener() {
                @Override public void onStartDiscoveryFailed(String t, int e) { }
                @Override public void onStopDiscoveryFailed(String t, int e) { }
                @Override public void onDiscoveryStarted(String t) { }
                @Override public void onDiscoveryStopped(String t) { }
                @Override public void onServiceFound(NsdServiceInfo si) { c.ui.post(() -> { if (!stopped) { queue.add(si); pump(); } }); }
                @Override public void onServiceLost(NsdServiceInfo si) { }
            };
            try { nsd.discoverServices("_smb._tcp", NsdManager.PROTOCOL_DNS_SD, listener); } catch (RuntimeException e) { listener = null; }
        }
        c.ui.postDelayed(() -> { if (!stopped) { stop(); done.run(); } }, 6000);
    }

    void stop() {
        stopped = true;
        if (listener != null) {
            try { nsd.stopServiceDiscovery(listener); } catch (RuntimeException ignored) { }
            listener = null;
        }
        queue.clear();
    }

    @SuppressWarnings("deprecation")   // resolveService: deprecated in API 34, the replacement is 34+ only
    private void pump() {
        if (resolving || stopped || queue.isEmpty()) return;
        resolving = true;
        NsdServiceInfo si = queue.poll();
        try {
            nsd.resolveService(si, new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo info, int err) { c.ui.post(() -> { resolving = false; pump(); }); }
                @Override public void onServiceResolved(NsdServiceInfo info) {
                    InetAddress a = info.getHost();
                    c.ui.post(() -> {
                        resolving = false;
                        if (!stopped && a != null && Lan.isLan(a)) found.accept(info.getServiceName(), a.getHostAddress());
                        pump();
                    });
                }
            });
        } catch (RuntimeException e) { resolving = false; }
    }
}
