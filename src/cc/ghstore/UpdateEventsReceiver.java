package cc.ghstore;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机调度周期检查；应用安装、替换、卸载后触发一次检查。 */
public class UpdateEventsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            String a = intent == null ? "" : String.valueOf(intent.getAction());
            if ("android.intent.action.BOOT_COMPLETED".equals(a)) {
                UpdateScheduler.schedule(context);
            } else if ("android.intent.action.PACKAGE_ADDED".equals(a)
                    || "android.intent.action.PACKAGE_REPLACED".equals(a)
                    || "android.intent.action.PACKAGE_FULLY_REMOVED".equals(a)) {
                Prefs.setNeedInstRecheck(context, true);
                UpdateScheduler.schedule(context);
                UpdateScheduler.scheduleSoon(context);
            }
        } catch (Exception ignore) {
        }
    }
}
