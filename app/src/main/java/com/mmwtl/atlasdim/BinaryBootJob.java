package com.mmwtl.atlasdim;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/** Однократный запуск после загрузки, независимо от сцены DIM. */
public final class BinaryBootJob extends JobService {
    private static final int JOB_ID = 501;
    private Thread worker;

    static void schedule(Context context) {
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        if (jobs.getPendingJob(JOB_ID) != null) return;
        for (int i = 1; i <= CustomBinary.SLOTS; i++) {
            if (new CustomBinary(context, i).pending()) {
                jobs.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(context, BinaryBootJob.class))
                        .setOverrideDeadline(0).build());
                return;
            }
        }
    }

    @Override public boolean onStartJob(JobParameters params) {
        worker = new Thread(() -> {
            try {
                launch();
            } catch (InterruptedException stopped) {
                return;
            }
            if (!Thread.currentThread().isInterrupted()) jobFinished(params, false);
        }, "QnxBoot");
        worker.start();
        return true;
    }

    private void launch() throws InterruptedException {
        SharedPreferences prefs = SceneService.prefs(this);
        String host = prefs.getString("host", BuildConfig.QNX_HOST);
        String password = prefs.getString("password", "");
        if (password.isEmpty()) password = BuildConfig.QNX_PASSWORD;
        long deadline = android.os.SystemClock.elapsedRealtime() + 120_000;
        do {
            boolean retry = false;
            for (int i = 1; i <= CustomBinary.SLOTS; i++) {
                if (Thread.interrupted()) throw new InterruptedException();
                CustomBinary binary = new CustomBinary(this, i);
                if (!binary.pending()) continue;
                try {
                    String result = binary.perform(this, host, password, CustomBinary.Action.BOOT, null);
                    Log.i("QnxBoot", "Слот " + i + " — " + result);
                } catch (Exception e) {
                    Log.w("QnxBoot", "Слот " + i, e);
                    retry |= binary.pending();
                }
            }
            if (!retry) return;
            Thread.sleep(5000);
        } while (android.os.SystemClock.elapsedRealtime() < deadline);
    }

    @Override public boolean onStopJob(JobParameters params) {
        worker.interrupt();
        return true;
    }
}
