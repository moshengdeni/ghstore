package cc.ghstore;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 后台版：只显示简单的两项统计，每 60 秒自动更新。 */
public class StatsActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC;

    TextView usersView, timeView;
    final Handler ui = new Handler(Looper.getMainLooper());
    boolean active = true;
    boolean loading = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent;
        buildUi();
        long cached = Prefs.statsUsers(this);
        if (cached >= 0) {
            usersView.setText(String.valueOf(cached));
            long ts = Prefs.statsUsersTs(this);
            if (ts > 0) {
                timeView.setText("更新于 " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(ts)));
            }
        }
        refresh();
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(20));

        TextView title = tv("统计后台", 19, TXT, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(30), 0, dp(20));
        root.addView(title);

        TextView[] ref = new TextView[1];
        LinearLayout c1 = metric("累计使用人数", ref, 0);
        usersView = ref[0];
        root.addView(c1, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        timeView = tv("更新于 --:--:--", 11, DIM, false);
        timeView.setGravity(Gravity.CENTER);
        timeView.setPadding(0, dp(16), 0, 0);
        root.addView(timeView);

        setContentView(root);
        Bars.full(this, root);
    }

    LinearLayout metric(String label, TextView[] out, int topMargin) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(16), dp(20), dp(16), dp(22));
        card.setBackground(Glass.make(this, CARD, LINE, 18, true));
        if (topMargin > 0) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = topMargin;
            card.setLayoutParams(lp);
        }
        TextView l = tv(label, 13, SUB, false);
        l.setGravity(Gravity.CENTER);
        card.addView(l);
        TextView v = tv("—", 34, TXT, true);
        v.setGravity(Gravity.CENTER);
        v.setPadding(0, dp(8), 0, 0);
        card.addView(v);
        if (out != null) out[0] = v;
        return card;
    }

    void refresh() {
        if (loading) return;
        loading = true;
        new Thread(new Runnable() {
            public void run() {
                final long users = StatsClient.hitGet("all_u");
                ui.post(new Runnable() {
                    public void run() {
                        loading = false;
                        if (!active) return;
                        if (users >= 0) {
                            Prefs.setStatsUsers(StatsActivity.this, users);
                            usersView.setText(String.valueOf(users));
                            timeView.setText("更新于 " + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()));
                        } else if (Prefs.statsUsers(StatsActivity.this) < 0) {
                            usersView.setText("—");
                        }
                    }
                });
            }
        }).start();
    }

    final Runnable tick = new Runnable() {
        public void run() {
            if (!active) return;
            refresh();
            ui.postDelayed(this, 60000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        active = true;
        ui.removeCallbacks(tick);
        ui.postDelayed(tick, 60000);
        refresh();
    }

    @Override
    protected void onPause() {
        super.onPause();
        active = false;
        ui.removeCallbacks(tick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
    }
}
