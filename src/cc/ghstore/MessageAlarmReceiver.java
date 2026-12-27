package cc.ghstore;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

/** 后台兜底轮询：AlarmManager 唤醒检查消息，避免 JobScheduler 长时间延迟。 */
public class MessageAlarmReceiver extends BroadcastReceiver {
    @Override public void onReceive(final Context context, Intent intent) {
        final PendingResult pending = goAsync();
        new Thread(new Runnable() {
            public void run() {
                PowerManager.WakeLock wl = null;
                try {
                    PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
                    if (pm != null) {
                        wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ghstore:messages");
                        wl.acquire(15000);
                    }
                    MessageNotifier.checkSync(context);
                } catch (Exception ignore) {
                } finally {
                    MessageScheduler.scheduleNext(context);
                    try { if (wl != null && wl.isHeld()) wl.release(); } catch (Exception ignore) {}
                    pending.finish();
                }
            }
        }).start();
    }
}
