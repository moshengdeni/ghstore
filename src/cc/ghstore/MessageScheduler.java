package cc.ghstore;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public final class MessageScheduler {
    static final int JOB_ID = 7311;
    private static final long PERIOD_MS = 15L * 60 * 1000;
    private static final long ALARM_DELAY_MS = 5L * 60 * 1000;
    private MessageScheduler() {}

    public static void schedule(Context c) {
        try {
            if (Build.VERSION.SDK_INT < 21) return;
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js != null) {
                JobInfo ji = new JobInfo.Builder(JOB_ID, new ComponentName(c, MessageJobService.class))
                        .setPeriodic(PERIOD_MS)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .build();
                js.schedule(ji);
            }
            scheduleNext(c);
        } catch (Exception ignore) {}
    }

    public static void scheduleNext(Context c) {
        try {
            AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(c, MessageAlarmReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(c, 7312, i,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            long at = System.currentTimeMillis() + ALARM_DELAY_MS;
            if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.set(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Exception ignore) {}
    }
}
