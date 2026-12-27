package cc.ghstore;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.LinkedHashMap;

/** 管理员联系人列表：按用户分组，点击进入独立聊天。 */
public class AdminRepliesActivity extends Activity {
    Palette p;
    LinearLayout root, list;
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b); p = Palette.of(this);
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackground(Glass.bg(this));
        LinearLayout top = new LinearLayout(this); top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(12), dp(16), dp(8));
        TextView back = tv("‹ 返回", 15, p.text, false);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(back); top.addView(tv("联系人", 20, p.text, true)); root.addView(top);
        ScrollView sv = new NoScrollView(this); sv.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(16), 0, dp(16), dp(24));
        sv.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root); Bars.full(this, root);
        MessageNotifier.markAllReadAsync(this);
    }
    @Override protected void onResume() { super.onResume(); load(); }
    void load() {
        new Thread(new Runnable() { public void run() {
            JSONArray a = null; String err = null;
            try { a = Backend.adminReplies(AdminRepliesActivity.this, 4000); }
            catch (Exception e) { err = e.getMessage() == null ? "加载失败" : e.getMessage(); }
            final JSONArray fa = a; final String fe = err;
            runOnUiThread(new Runnable() { public void run() {
                if (isFinishing()) return;
                list.removeAllViews();
                if (fe != null) { list.addView(tv("加载失败：" + fe, 13, p.err, false)); return; }
                LinkedHashMap<String, JSONObject> last = new LinkedHashMap<String, JSONObject>();
                LinkedHashMap<String, Integer> unread = new LinkedHashMap<String, Integer>();
                for (int i = 0; i < (fa == null ? 0 : fa.length()); i++) {
                    JSONObject m = fa.optJSONObject(i); if (m == null) continue;
                    String code = m.optString("code", "未知用户");
                    last.put(code, m);
                    int n = unread.containsKey(code) ? unread.get(code) : 0;
                    if (m.optLong("id", 0) > Prefs.adminChatReadId(AdminRepliesActivity.this, code)) n++;
                    unread.put(code, n);
                }
                if (last.isEmpty()) { list.addView(tv("暂无用户回复", 13, p.dim, false)); return; }
                for (String c0 : last.keySet()) {
                    JSONObject mm = last.get(c0);
                    if (mm != null) Prefs.setAdminChatReadId(AdminRepliesActivity.this, c0, mm.optLong("id", 0));
                    unread.put(c0, 0);
                }
                for (final String code : last.keySet()) {
                    JSONObject m = last.get(code);
                    LinearLayout row = new LinearLayout(AdminRepliesActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL); row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(12), dp(10), dp(12), dp(10));
                    row.setBackground(Glass.make(AdminRepliesActivity.this, p.card, p.line, 15, false));
                    TextView avatar = tv(code.substring(0, 1), 15, p.onAccent, true);
                    avatar.setGravity(Gravity.CENTER); avatar.setBackground(Glass.make(AdminRepliesActivity.this, p.accent, 0, 999, false));
                    row.addView(avatar, new LinearLayout.LayoutParams(dp(42), dp(42)));
                    LinearLayout texts = new LinearLayout(AdminRepliesActivity.this); texts.setOrientation(LinearLayout.VERTICAL);
                    LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    tlp.leftMargin = dp(12);
                    texts.addView(tv(code, 14, p.text, true));
                    TextView preview = tv(m.optString("body", ""), 12, p.sub, false);
                    preview.setPadding(0, dp(3), 0, 0); preview.setSingleLine(true);
                    preview.setEllipsize(android.text.TextUtils.TruncateAt.END); texts.addView(preview);
                    row.addView(texts, tlp);
                    int n = unread.get(code) == null ? 0 : unread.get(code);
                    if (n > 0) {
                        TextView bubble = tv(n > 99 ? "99+" : String.valueOf(n), 10, 0xFFFFFFFF, true);
                        bubble.setGravity(Gravity.CENTER); bubble.setMinWidth(dp(20)); bubble.setMinHeight(dp(20));
                        bubble.setPadding(dp(5), 0, dp(5), 0);
                        bubble.setBackground(Glass.make(AdminRepliesActivity.this, 0xFFF85149, 0, 999, false));
                        row.addView(bubble);
                    }
                    row.setOnClickListener(new View.OnClickListener() {
                        public void onClick(View v) {
                            startActivity(new android.content.Intent(AdminRepliesActivity.this, AdminChatActivity.class)
                                    .putExtra("code", code));
                            overridePendingTransition(0, 0);
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.topMargin = dp(8); list.addView(row, lp);
                }
            }});
        }}).start();
    }
    TextView tv(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD); return t;
    }
    @Override public void finish() { super.finish(); overridePendingTransition(0, 0); }
}
