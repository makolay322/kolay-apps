package app.kolay.panel;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Arka plan güncellemesi: GitHub Releases üzerinden 6 saatte bir denetim + uygulamadan
 * çıkıldıktan 1 dk sonra tek seferlik kurulum. Uygulama ekrandayken kurmaz.
 */
public class UpdJob extends JobService {
    static final int ID = 5711, INSTALL_ID = 5712;
    static final long INSTALL_DELAY_MS = 60_000L;

    static void schedule(Context c) {
        try {
            JobScheduler js = c.getSystemService(JobScheduler.class);
            if (js == null || js.getPendingJob(ID) != null) return;
            js.schedule(new JobInfo.Builder(ID, new ComponentName(c, UpdJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(6L * 3600 * 1000)
                .setPersisted(true).build());
        } catch (Throwable ignored) {}
    }

    static void scheduleInstall(Context c, long delayMs) {
        try {
            JobScheduler js = c.getSystemService(JobScheduler.class);
            if (js == null) return;
            js.schedule(new JobInfo.Builder(INSTALL_ID, new ComponentName(c, UpdJob.class))
                .setMinimumLatency(delayMs)
                .setPersisted(true).build());
        } catch (Throwable ignored) {}
    }

    static void installIfIdle(Context c) {
        if (!Upd.ready(c) || MainActivity.foreground || Upd.asked(c)) return;
        if (android.os.Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
            Upd.markAsked(c);
            Upd.notify(c, Upd.N_READY, "Portal güncellemesi hazır (" + Upd.stagedName(c) + ")", "Açın ve kurulum iznini bir kez verin.", Upd.openApp(c));
            return;
        }
        try { Upd.install(c, true); } catch (Exception ignored) {}
    }

    @Override public boolean onStartJob(final JobParameters p) {
        new Thread(() -> {
            try {
                Context c = getApplicationContext();
                if (p.getJobId() == ID) Upd.run(c, false);
                installIfIdle(c);
            } catch (Throwable ignored) {}
            jobFinished(p, false);
        }, "upd-job").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }
}
