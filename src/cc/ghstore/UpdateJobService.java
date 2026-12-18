package cc.ghstore;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/** 后台周期检查更新，有可用更新时发通知。 */
public class UpdateJobService extends JobService {

    @Override
    public boolean onStartJob(final JobParameters params) {
        try {
            InstalledProjects.scan(getApplicationContext(), new InstalledProjects.Cb() {
                public void progress(int done, int total) { }
                public void done(List<InstalledProjects.App> matched, int scanned, int candidates) {
                    try {
                        List<InstalledProjects.App> ups = new ArrayList<InstalledProjects.App>();
                        if (matched != null) {
                            for (InstalledProjects.App a : matched) if (a.hasUpdate) ups.add(a);
                        }
                        if (!ups.isEmpty()) notifyUpdates(ups);
                    } catch (Exception ignore) {}
                    jobFinished(params, false);
                }
            });
        } catch (Exception e) {
            jobFinished(params, false);
            return false;
        }
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    void notifyUpdates(List<InstalledProjects.App> ups) {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                return;
            }
            String ch = "update_check";
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel nc = new NotificationChannel(ch, "更新检测", NotificationManager.IMPORTANCE_DEFAULT);
                nc.setDescription("检测到已安装项目有新版本时提醒");
                nm.createNotificationChannel(nc);
            }
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < Math.min(ups.size(), 3); i++) {
                if (i > 0) text.append("、");
                text.append(ups.get(i).label);
            }
            if (ups.size() > 3) text.append(" 等");
            PendingIntent pi = PendingIntent.getActivity(this, 0,
                    new Intent(this, SettingsActivity.class),
                    Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            Notification.Builder b;
            if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, ch);
            else b = new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.stat_notify_sync)
                    .setContentTitle(ups.size() + " 个项目有更新")
                    .setContentText(text.toString())
                    .setContentIntent(pi)
                    .setAutoCancel(true);
            nm.notify(7301, b.build());
        } catch (Exception ignore) {
        }
    }
}
