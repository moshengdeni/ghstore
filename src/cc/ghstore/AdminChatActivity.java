package cc.ghstore;

import android.app.Activity;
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

/** 管理员与单个用户的独立聊天界面。 */
public class AdminChatActivity extends Activity {
    Palette p;
    String code = "";
    LinearLayout root, list;
    EditText input;
    TextView send;
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); p = Palette.of(this);
        code = getIntent() == null ? "" : getIntent().getStringExtra("code");
        if (code == null) code = "";
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackground(Glass.bg(this));
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(12), dp(16), dp(8));
        TextView back = tv("‹ 返回", 15, p.text, false);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(back); top.addView(tv(code.isEmpty() ? "聊天" : code, 20, p.text, true)); root.addView(top);
        ScrollView sv = new NoScrollView(this); sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), 0, dp(16), dp(12));
        sv.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bar = new LinearLayout(this); bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), dp(10));
        input = new EditText(this); input.setHint("回复用户"); input.setHintTextColor(p.dim);
        input.setTextColor(p.text); input.setTextSize(14); input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT); input.setPadding(dp(12), dp(9), dp(12), dp(9));
        input.setBackground(Glass.make(this, p.card, p.line, 14, false));
        bar.addView(input, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        send = tv("发送", 13, p.onAccent, true); send.setGravity(Gravity.CENTER);
        send.setPadding(dp(16), dp(10), dp(16), dp(10));
        send.setBackground(Glass.make(this, p.accent, 0, 15, false));
        send.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { doSend(); } });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8); bar.addView(send, slp); root.addView(bar);
        setContentView(root); Bars.full(this, root); refresh();
    }
    void refresh() {
        new Thread(new Runnable() { public void run() {
            JSONArray a = null; String err = null;
            try { a = Backend.adminMessages(AdminChatActivity.this, code, 4000); }
            catch (Exception e) { err = e.getMessage() == null ? "加载失败" : e.getMessage(); }
            final JSONArray fa = a; final String fe = err;
            runOnUiThread(new Runnable() { public void run() {
                if (isFinishing()) return;
                list.removeAllViews();
                if (fe != null) { list.addView(tv("加载失败：" + fe, 13, p.err, false)); return; }
                long maxReply = 0, oldRead = Prefs.adminChatReadId(AdminChatActivity.this, code); int cleared = 0;
                if (fa == null || fa.length() == 0) list.addView(tv("暂无消息", 13, p.dim, false));
                else for (int i = 0; i < fa.length(); i++) {
                    JSONObject m = fa.optJSONObject(i); if (m == null) continue;
                    boolean admin = "admin".equals(m.optString("sender", ""));
                    long id = m.optLong("id", 0);
                    if (!admin) { if (id > maxReply) maxReply = id; if (id > oldRead) cleared++; }
                    LinearLayout c = new LinearLayout(AdminChatActivity.this); c.setOrientation(LinearLayout.VERTICAL);
                    c.setPadding(dp(12), dp(9), dp(12), dp(9));
                    c.setBackground(Glass.make(AdminChatActivity.this, admin ? p.card : p.chip, p.line, 14, false));
                    String when = m.optString("created_at", "");
                    if (when.length() >= 16) when = when.substring(5, 16).replace('T', ' ');
                    c.addView(tv(admin ? "我" : "用户" + (when.isEmpty() ? "" : "  ·  " + when), 10, admin ? p.accent : p.dim, true));
                    TextView b = tv(m.optString("body", ""), 14, p.text, false); b.setPadding(0, dp(4), 0, 0); c.addView(b);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = dp(8); list.addView(c, lp);
                }
                Prefs.setAdminChatReadId(AdminChatActivity.this, code, maxReply);
                if (cleared > 0) Prefs.setMessageUnread(AdminChatActivity.this, Math.max(0, Prefs.messageUnread(AdminChatActivity.this) - cleared));
                DockHostActivity h = DockHostActivity.hostFor(AdminChatActivity.this); if (h != null) Dock.refresh(h);
            }});
        }}).start();
    }
    void doSend() {
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        send.setEnabled(false);
        new Thread(new Runnable() { public void run() {
            String err = null;
            try { Backend.adminSendMessage(AdminChatActivity.this, code, text, 4000); }
            catch (Exception e) { err = e.getMessage() == null ? "发送失败" : e.getMessage(); }
            final String fe = err;
            runOnUiThread(new Runnable() { public void run() {
                send.setEnabled(true);
                if (fe != null) { toast("发送失败：" + fe); return; }
                input.setText(""); toast("已发送"); refresh();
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
