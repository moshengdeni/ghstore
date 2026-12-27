package cc.ghstore;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** 用户消息页：查看管理员通知并回复。 */
public class MessagesActivity extends Activity {
    Palette p;
    LinearLayout root, list;
    EditText reply;
    long lastAdminId;
    TextView send;
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); p = Palette.of(this);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(12), dp(16), dp(8));
        TextView back = tv("‹ 返回", 15, p.text, false);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(back); top.addView(tv("消息", 20, p.text, true)); root.addView(top);
        ScrollView sv = new NoScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), 0, dp(16), dp(12));
        sv.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), dp(10));
        reply = new EditText(this); reply.setHint("回复管理员"); reply.setHintTextColor(p.dim);
        reply.setTextColor(p.text); reply.setTextSize(14); reply.setSingleLine(true);
        reply.setInputType(InputType.TYPE_CLASS_TEXT); reply.setPadding(dp(12), dp(9), dp(12), dp(9));
        reply.setBackground(Glass.make(this, p.card, p.line, 14, false));
        bar.addView(reply, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        send = tv("发送", 13, p.onAccent, true); send.setGravity(Gravity.CENTER);
        send.setPadding(dp(16), dp(10), dp(16), dp(10));
        send.setBackground(Glass.make(this, p.accent, 0, 15, false));
        send.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { doReply(); } });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8); bar.addView(send, slp); root.addView(bar);
        setContentView(root); Bars.full(this, root);
        MessageNotifier.markAllReadAsync(this);
        refresh();
    }
    void refresh() {
        new Thread(new Runnable() {
            public void run() {
                JSONArray arr = null; String err = null;
                try { arr = Backend.fetchMessages(MessagesActivity.this, 4000); }
                catch (Exception e) { err = e.getMessage(); }
                final JSONArray fa = arr; final String fe = err;
                runOnUiThread(new Runnable() { public void run() {
                    if (isFinishing()) return;
                    if (fe != null) { list.removeAllViews(); list.addView(tv("加载失败：" + fe, 13, p.err, false)); return; }
                    render(fa);
                }});
            }
        }).start();
    }
    void render(JSONArray arr) {
        list.removeAllViews(); lastAdminId = 0; long maxId = Prefs.messageLastId(this);
        if (arr == null || arr.length() == 0) {
            list.addView(tv("暂无消息", 14, p.dim, false));
        }
        for (int i = 0; i < (arr == null ? 0 : arr.length()); i++) {
            JSONObject m = arr.optJSONObject(i); if (m == null) continue;
            long id = m.optLong("id", 0); if (id > maxId) maxId = id;
            boolean admin = "admin".equals(m.optString("sender", ""));
            if (admin) lastAdminId = id;
            LinearLayout card = new LinearLayout(this); card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(13), dp(10), dp(13), dp(10));
            card.setBackground(Glass.make(this, admin ? p.card : p.chip, p.line, 15, false));
            String when = m.optString("created_at", "");
            if (when.length() >= 16) when = when.substring(5, 16).replace('T', ' ');
            card.addView(tv((admin ? "管理员通知" : "我的回复") + (when.isEmpty() ? "" : "  ·  " + when),
                    11, admin ? p.accent : p.dim, true));
            TextView body = tv(m.optString("body", ""), 14, p.text, false);
            body.setPadding(0, dp(5), 0, 0); body.setLineSpacing(dp(2), 1.1f); card.addView(body);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(8); list.addView(card, lp);
        }
        Prefs.setMessageReadId(this, maxId);
        Prefs.setMessageLastId(this, maxId);
        Prefs.setMessageUnread(this, 0);
        DockHostActivity h = DockHostActivity.hostFor(this);
        if (h != null) Dock.refresh(h);
        try { NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(3017); } catch (Exception ignore) {}
    }
    void doReply() {
        String text = reply.getText().toString().trim();
        if (text.isEmpty()) return;
        if (lastAdminId <= 0) { toast("没有可回复的通知"); return; }
        send.setEnabled(false); final String t = text;
        new Thread(new Runnable() { public void run() {
            String err = null;
            try { Backend.replyMessage(MessagesActivity.this, lastAdminId, t, 4000); }
            catch (Exception e) { err = e.getMessage() == null ? "发送失败" : e.getMessage(); }
            final String fe = err;
            runOnUiThread(new Runnable() { public void run() {
                send.setEnabled(true);
                if (fe != null) { toast("回复失败：" + fe); return; }
                reply.setText(""); toast("已回复"); refresh();
            }});
        }}).start();
    }
    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD); return t;
    }
    void toast(String s) { android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_SHORT).show(); }
    @Override public void finish() { super.finish(); overridePendingTransition(0, 0); }
}
