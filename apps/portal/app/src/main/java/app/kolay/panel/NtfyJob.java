package app.kolay.panel;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

/** Kalıcı periyodik iş ve ağ tekrar kullanılabilir olduğunda tek seferlik sorgu. */
public final class NtfyJob extends JobService {
    private static final int PERIODIC = 11, CATCH_UP = 12;
    private JobParameters running;
    private NtfySync sync;

    static void schedule(Context c, boolean catchUp) {
        JobScheduler jobs = c.getSystemService(JobScheduler.class);
        if (jobs == null) return;
        if (!Store.ntfyReady(c)) {
            jobs.cancel(PERIODIC);
            jobs.cancel(CATCH_UP);
            return;
        }
        ComponentName service = new ComponentName(c, NtfyJob.class);
        if (jobs.getPendingJob(PERIODIC) == null)
            jobs.schedule(new JobInfo.Builder(PERIODIC, service)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15 * 60 * 1000L).setPersisted(true).build());
        if (catchUp && jobs.getPendingJob(CATCH_UP) == null)
            jobs.schedule(new JobInfo.Builder(CATCH_UP, service)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (running != null || NtfySync.streaming()) return false;
        running = params;
        NtfySync task = sync = new NtfySync(this);
        new Thread(() -> {
            boolean retry = !task.poll();
            new Handler(Looper.getMainLooper()).post(() -> {
                if (running != params) return;
                running = null;
                sync = null;
                jobFinished(params, retry);
            });
        }, "ntfy-poll").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (running == null || running.getJobId() != params.getJobId()) return false;
        running = null;
        sync.cancel();
        sync = null;
        return true;
    }
}
