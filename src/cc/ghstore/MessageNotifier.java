package cc.ghstore;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/** 拉取管理员定向消息并发出系统通知；实时请求失败时静默重试。 */
public final class MessageNotifier {
    static final String CHANNEL = "ghstore_messages";
    private MessageNotifier() {}

    public static void checkAsync(final Context c) {
        new Thread(new Runnable() {
            public void run() { checkSync(c); }
        }).start();
    }

    /** 用户点击通知入口时立即清除未读；管理员回复的已读标记后台补记。 */
    public static void markAllReadAsync(final Context c) {
        Prefs.setMessageUnread(c, 0);
        Prefs.setMessageReadId(c, Prefs.messageLastId(c));
        refreshDock(c);
        if (Backend.isAdmin(c) && Backend.canEnterAdmin(c)) {
            new Thread(new Runnable() {
                public void run() {
                    try {
                        JSONArray replies = Backend.adminReplies(c, 3000);
                        java.util.HashMap<String, Long> max = new java.util.HashMap<String, Long>();
                        for (int i = 0; i < replies.length(); i++) {
                            JSONObject r = replies.optJSONObject(i);
                            if (r == null) continue;
                            String code = r.optString("code", "");
                            long id = r.optLong("id", 0);
                            Long old = max.get(code);
                            if (old == null || id > old) max.put(code, id);
                        }
                        for (java.util.Map.Entry<String, Long> e : max.entrySet()) {
                            Prefs.setAdminChatReadId(c, e.getKey(), e.getValue());
                        }
                        refreshDock(c);
                    } catch (Exception ignore) {}
                }
            }).start();
        }
    }

    public static void checkSync(Context c) {
        try {
            JSONArray arr = Backend.fetchMessages(c, 3000);
            long lastNotified = Prefs.messageLastId(c);
            long readId = Prefs.messageReadId(c);
            long newest = lastNotified;
            JSONObject latest = null;
            int unread = 0;
            String preview = Prefs.messagePreview(c);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject m = arr.optJSONObject(i);
                if (m == null) continue;
                long id = m.optLong("id", 0);
                if (id > newest) newest = id;
                if (!"admin".equals(m.optString("sender", ""))) continue;
                if (id > readId) unread++;
                if (id > readId) preview = m.optString("body", "");
                if (id > lastNotified) latest = m;
            }
            if (Backend.isAdmin(c) && Backend.canEnterAdmin(c)) {
                try {
                    JSONArray replies = Backend.adminReplies(c, 3000);
                    for (int i = 0; i < replies.length(); i++) {
                        JSONObject r = replies.optJSONObject(i);
                        if (r == null) continue;
                        String code = r.optString("code", "");
                        if (r.optLong("id", 0) > Prefs.adminChatReadId(c, code)) unread++;
                    }
                } catch (Exception ignore) {}
            }
            Prefs.setMessageUnread(c, unread);
            if (!preview.isEmpty()) Prefs.setMessagePreview(c, preview);
            refreshDock(c);
            if (latest != null) {
                if (post(c, latest)) Prefs.setMessageLastId(c, newest);
            } else if (newest > lastNotified) {
                Prefs.setMessageLastId(c, newest);
            }
        } catch (Exception ignore) {
        }
    }

    static void refreshDock(final Context c) {
        if (!(c instanceof android.app.Activity)) return;
        final android.app.Activity a = (android.app.Activity) c;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable() {
            public void run() {
                DockHostActivity h = DockHostActivity.hostFor(a);
                if (h != null) Dock.refresh(h);
            }
        });
    }

    static boolean post(Context c, JSONObject m) {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != PackageManager.PERMISSION_GRANTED) return false;
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return false;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "用户消息", NotificationManager.IMPORTANCE_DEFAULT);
                nm.createNotificationChannel(ch);
            }
            Intent in = new Intent(c, MessagesActivity.class);
            in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(c, 0, in, flags);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.stat_notify_chat)
                    .setContentTitle(m.optString("title", "管理员通知"))
                    .setContentText(m.optString("body", ""))
                    .setStyle(new Notification.BigTextStyle().bigText(m.optString("body", "")))
                    .setContentIntent(pi).setAutoCancel(true);
            nm.notify(3017, b.build());
            return true;
        } catch (Exception e) { return false; }
    }
}
