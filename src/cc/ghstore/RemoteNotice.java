package cc.ghstore;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

/** 公告：优先读取仓库根目录 announcement.json；文件不存在时回退到最新 Release 公告正文。 */
public final class RemoteNotice {
    static final String API = "/repos/moshengdeni/ghstore/contents/announcement.json";
    static final String LATEST = "/repos/moshengdeni/ghstore/releases/latest";
    static boolean fetching = false;

    private RemoteNotice() {}

    static final class Notice {
        String id, badge, title, body, button;
        int closeAfterSeconds;
    }

    public static void checkAsync(final Activity act, long delayMs) {
        loadAsync(act, delayMs, false);
    }

    /** 从“我的 → 关于”手动打开公告：忽略已读记录，直接拉取并弹窗。 */
    public static void openNow(final Activity act) {
        loadAsync(act, 0, true);
    }

    static void loadAsync(final Activity act, long delayMs, final boolean manual) {
        if (act == null) return;
        if (fetching) {
            if (manual) Toast.makeText(act, "正在读取公告…", Toast.LENGTH_SHORT).show();
            return;
        }
        fetching = true;
        final Handler ui = new Handler(Looper.getMainLooper());
        ui.postDelayed(new Runnable() {
            public void run() {
                if (act.isFinishing() || act.isDestroyed()) {
                    fetching = false;
                    return;
                }
                new Thread(new Runnable() {
                    public void run() {
                        final Notice n;
                        try {
                            n = fetch();
                        } catch (Exception e) {
                            fetching = false;
                            if (manual) ui.post(new Runnable() {
                                public void run() { Toast.makeText(act, "公告读取失败", Toast.LENGTH_SHORT).show(); }
                            });
                            return;
                        }
                        ui.post(new Runnable() {
                            public void run() {
                                fetching = false;
                                if (n == null || n.id.isEmpty() || n.body.trim().isEmpty()) {
                                    if (manual) Toast.makeText(act, "暂无公告", Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                if (act.isFinishing() || act.isDestroyed()) return;
                                if (!manual && n.id.equals(Prefs.noticeSeen(act))) return;
                                showPopup(act, n);
                            }
                        });
                    }
                }).start();
            }
        }, Math.max(0, delayMs));
    }

    private static void showPopup(final Activity act, final Notice n) {
        final Palette p = Palette.of(act);
        final float d = act.getResources().getDisplayMetrics().density;
        int dp = (int) (d + 0.5f);
        // 展示后记住该公告，避免重复弹出
        Prefs.setNoticeSeen(act, n.id);

        final Dialog dlg = new Dialog(act);
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp * 20, dp * 18, dp * 20, dp * 18);
        card.setBackground(Glass.popupBg(act));

        TextView badge = text(act, n.badge == null || n.badge.trim().isEmpty() ? "公告" : n.badge,
                12, p.accent, true);
        badge.setPadding(dp * 10, dp * 4, dp * 10, dp * 4);
        badge.setBackground(Glass.make(act, Glass.wash(p.accent), 0, 999, false));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(badge, blp);

        TextView title = text(act, n.title == null || n.title.trim().isEmpty() ? "公告" : n.title,
                19, p.text, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp * 12;
        card.addView(title, tlp);

        final ScrollView sv = new NoScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        TextView body = text(act, n.body, 14, p.sub, false);
        body.setLineSpacing(0, 1.2f);
        sv.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp * 10;
        card.addView(sv, slp);

        final String buttonText = n.button == null || n.button.trim().isEmpty() ? "知道了" : n.button;
        final TextView ok = text(act, buttonText, 15, p.onAccent, true);
        ok.setGravity(Gravity.CENTER);
        ok.setPadding(dp * 12, dp * 11, dp * 12, dp * 11);
        ok.setBackground(Glass.make(act, p.accent, 0, 999, false));
        PressFx.attach(ok);
        final int holdSeconds = Math.max(0, Math.min(120, n.closeAfterSeconds));
        final boolean[] ready = {holdSeconds <= 0};
        final android.os.Handler countHandler = new android.os.Handler(Looper.getMainLooper());
        final Runnable[] tickTask = new Runnable[1];
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { if (ready[0]) Motion.dialogOut(dlg, card, null); }
        });
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = dp * 14;
        card.addView(ok, olp);

        dlg.setContentView(card);
        if (holdSeconds > 0) {
            ready[0] = false;
            ok.setEnabled(false);
            ok.setAlpha(0.55f);
            final int[] remain = {holdSeconds};
            ok.setText("请稍候 " + remain[0] + " 秒");
            tickTask[0] = new Runnable() {
                public void run() {
                    if (!dlg.isShowing()) return;
                    remain[0]--;
                    if (remain[0] > 0) {
                        ok.setText("请稍候 " + remain[0] + " 秒");
                        countHandler.postDelayed(this, 1000);
                    } else {
                        ready[0] = true;
                        ok.setEnabled(true);
                        ok.setAlpha(1f);
                        ok.setText(buttonText);
                        dlg.setCancelable(true);
                        dlg.setCanceledOnTouchOutside(true);
                    }
                }
            };
            countHandler.postDelayed(tickTask[0], 1000);
        }
        dlg.setCancelable(holdSeconds <= 0);
        dlg.setCanceledOnTouchOutside(holdSeconds <= 0);
        dlg.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface dialog) {
                countHandler.removeCallbacksAndMessages(null);
            }
        });
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.dimAmount = 0.35f;
            w.setAttributes(lp);
            w.setGravity(Gravity.CENTER);
        }
        dlg.setOnShowListener(new android.content.DialogInterface.OnShowListener() {
            public void onShow(android.content.DialogInterface dialog) {
                Window win = dlg.getWindow();
                if (win == null) return;
                int maxW = (int) (act.getResources().getDisplayMetrics().widthPixels * 0.88f);
                int maxH = (int) (act.getResources().getDisplayMetrics().heightPixels * 0.55f);
                win.setLayout(maxW, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (sv.getHeight() > maxH) {
                    ViewGroup.LayoutParams lp = sv.getLayoutParams();
                    lp.height = maxH;
                    sv.setLayoutParams(lp);
                }
            }
        });
        if (!act.isFinishing() && !act.isDestroyed()) {
            dlg.show();
            Motion.dialogIn(dlg, card);
        }
    }

    private static TextView text(Activity act, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(act);
        t.setText(s == null ? "" : s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    private static Notice fetch() throws Exception {
        // 有专属公告文件时，以文件内容为准（enabled=false 即不展示，也不回退）
        try {
            JSONObject file = new JSONObject(Net.api(API));
            String b64 = file.optString("content", "")
                    .replace("\n", "").replace("\r", "");
            JSONObject cfg = new JSONObject(new String(
                    Base64.decode(b64, Base64.DEFAULT), "UTF-8"));
            if (!cfg.optBoolean("enabled", true)) return null;
            Notice n = new Notice();
            n.badge = cfg.optString("badge", "公告");
            n.title = cfg.optString("title", "公告");
            String body = cfg.optString("body", "");
            if (body.length() > 6000) body = body.substring(0, 6000) + "…";
            n.body = body;
            n.button = cfg.optString("button", "知道了");
            n.closeAfterSeconds = cfg.optInt("close_after_seconds",
                    cfg.optInt("close_after", cfg.optInt("min_seconds", 0)));
            if (n.closeAfterSeconds < 0) n.closeAfterSeconds = 0;
            if (n.closeAfterSeconds > 120) n.closeAfterSeconds = 120;
            String id = cfg.optString("id", "");
            if (id.isEmpty()) id = "ann-" + (n.title + body).hashCode();
            n.id = id;
            return n;
        } catch (Exception missingFile) {
            // announcement.json 尚未发布时，用最新 Release 正文做一次公告测试
        }
        try {
            JSONObject rel = new JSONObject(Net.api(LATEST));
            String tag = rel.optString("tag_name", "");
            String body = rel.optString("body", "");
            if (body.trim().isEmpty()) return null;
            if (body.length() > 6000) body = body.substring(0, 6000) + "…";
            Notice n = new Notice();
            n.badge = "公告";
            n.title = "公告";
            n.body = body;
            n.button = "知道了";
            n.id = "release-" + tag + "-" + body.hashCode();
            return n;
        } catch (Exception noNet) {
            return null;
        }
    }
}
