package nl.bas.receptenboek;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Tries waiting recipes again later by itself (when Gemini was busy), also when the app is closed
 * or the phone restarted. Android runs it at the planned time, as soon as there is internet.
 */
public class RetryJobService extends JobService {
    static final int JOB_ID = 4201;

    static void schedule(Context c, long atMillis) {
        try {
            JobScheduler js = c.getSystemService(JobScheduler.class);
            long delay = Math.max(0, atMillis - System.currentTimeMillis());
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, RetryJobService.class))
                    .setMinimumLatency(delay)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build());
        } catch (Throwable ignored) {}
    }

    static void cancel(Context c) {
        try { c.getSystemService(JobScheduler.class).cancel(JOB_ID); } catch (Throwable ignored) {}
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override public void run() {
                Processor p = Processor.get(getApplicationContext());
                p.retryDue();
                // Stay alive while the recipes are being read (Android allows a job about 10 minutes).
                long until = System.currentTimeMillis() + 9 * 60 * 1000L;
                try {
                    Thread.sleep(1500);
                    while (p.hasBusyJobs() && System.currentTimeMillis() < until) Thread.sleep(2000);
                } catch (InterruptedException ignored) {}
                p.scheduleNextRetry();
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) { return true; }
}
