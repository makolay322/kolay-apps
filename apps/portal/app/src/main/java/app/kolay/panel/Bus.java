package app.kolay.panel;

import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.CopyOnWriteArrayList;

/** Servis -> arayüz: yeni bildirim olayı (ana iş parçacığında). */
final class Bus {
    private Bus() {}
    private static final CopyOnWriteArrayList<Runnable> L = new CopyOnWriteArrayList<>();
    private static final Handler H = new Handler(Looper.getMainLooper());
    static void add(Runnable r) { L.addIfAbsent(r); }
    static void remove(Runnable r) { L.remove(r); }
    static void fire() { H.post(() -> { for (Runnable r : L) r.run(); }); }
}
