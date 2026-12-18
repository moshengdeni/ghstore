package cc.ghstore;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;

/** 后台更新检查调度：JobScheduler 周期检查 + 事件触发的立即检查。 */
public class UpdateScheduler {
    static final int JOB_PERIODIC = 7301;
    static final int JOB_SOON = 7302;
    static final long PERIOD_MS = 12L * 60 * 60 * 1000; // 12 小时

    public static void schedule(Context c) {
        try {
            if (Build.VERSION.SDK_INT < 21) return;
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            JobInfo.Builder b = new JobInfo.Builder(JOB_PERIODIC,
                    new ComponentName(c, UpdateJobService.class))
                    .setPeriodic(PERIOD_MS)
                    .setPersisted(true)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
            js.schedule(b.build());
        } catch (Exception ignore) {
        }
    }

    public static void scheduleSoon(Context c) {
        try {
            if (Build.VERSION.SDK_INT < 21) return;
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            JobInfo.Builder b = new JobInfo.Builder(JOB_SOON,
                    new ComponentName(c, UpdateJobService.class))
                    .setMinimumLatency(1000)
                    .setOverrideDeadline(15000)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
            js.schedule(b.build());
        } catch (Exception ignore) {
        }
    }
}
