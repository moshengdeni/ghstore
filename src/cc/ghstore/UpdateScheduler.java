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
        cancelAll(c);
    }

    public static void cancelAll(Context c) {
        try {
            if (Build.VERSION.SDK_INT < 21) return;
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js != null) {
                js.cancel(JOB_PERIODIC);
                js.cancel(JOB_SOON);
            }
        } catch (Exception ignore) {
        }
    }

    public static void scheduleSoon(Context c) {
        cancelAll(c);
    }
}
