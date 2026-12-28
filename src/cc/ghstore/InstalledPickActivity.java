package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** 手动选择要识别 GitHub 项目的已安装应用。 */
public class InstalledPickActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC;
    LinearLayout listBox;
    TextView startBtn;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub; DIM = p.dim; ACC = p.accent;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(10), dp(14), dp(6));
        TextView back = tv("‹", 26, TXT, false);
        back.setPadding(dp(6), 0, dp(8), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);
        top.addView(tv("手动选择应用", 18, TXT, true));
        root.addView(top);

        TextView hint = tv("勾选要识别 GitHub 项目的应用，然后点下方按钮开始检测。", 12, DIM, false);
        hint.setPadding(dp(16), 0, dp(16), dp(8));
        root.addView(hint);

        ScrollView sv = new NoScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), dp(4), dp(16), dp(16));
        sv.addView(listBox, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        startBtn = tv("开始识别（0）", 14, p.onAccent, true);
        startBtn.setGravity(Gravity.CENTER);
        startBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        startBtn.setBackground(Glass.make(this, ACC, 0, 16, false));
        PressFx.attach(startBtn);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.setMargins(dp(16), dp(8), dp(16), dp(16));
        root.addView(startBtn, blp);

        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);
        loadApps();
    }

    void loadApps() {
        final PackageManager pm = getPackageManager();
        List<PackageInfo> all;
        try {
            all = pm.getInstalledPackages(0);
        } catch (Exception e) {
            all = new ArrayList<PackageInfo>();
        }
        final List<PackageInfo> apps = new ArrayList<PackageInfo>();
        for (PackageInfo pi : all) {
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null) continue;
            boolean system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            boolean known = InstalledProjects.KNOWN.containsKey(pi.packageName)
                    || (pi.packageName != null && pi.packageName.toLowerCase(java.util.Locale.US).contains("shizuku"));
            if (system && !known) continue;
            if ("cc.ghstore".equals(pi.packageName)) continue;
            if (!known) {
                try {
                    if (pm.getLaunchIntentForPackage(pi.packageName) == null) continue;
                } catch (Exception ignore) {
                }
            }
            apps.add(pi);
        }
        try {
            Collections.sort(apps, new Comparator<PackageInfo>() {
                public int compare(PackageInfo a, PackageInfo b) {
                    CharSequence la = a.applicationInfo.loadLabel(pm);
                    CharSequence lb = b.applicationInfo.loadLabel(pm);
                    return String.valueOf(la).compareToIgnoreCase(String.valueOf(lb));
                }
            });
        } catch (Exception ignore) {
        }
        final List<String> selected = new ArrayList<String>();
        for (int i = 0; i < apps.size() && i < 120; i++) {
            final PackageInfo pi = apps.get(i);
            ApplicationInfo ai = pi.applicationInfo;
            final String pkg = pi.packageName;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(8), dp(8));
            final CheckBox cb = new CheckBox(this);
            cb.setClickable(false);
            row.addView(cb);
            ImageView icon = new ImageView(this);
            try { icon.setImageDrawable(ai.loadIcon(pm)); } catch (Exception ignore) {}
            row.addView(icon, new LinearLayout.LayoutParams(dp(Design.SIZE_40), dp(Design.SIZE_40)));
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(10), 0, 0, 0);
            String label;
            try { label = String.valueOf(ai.loadLabel(pm)); } catch (Exception e) { label = pkg; }
            TextView name = tv(label, 14, TXT, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(name);
            TextView sub = tv(pkg + "  v" + (pi.versionName == null ? "?" : pi.versionName), 12, DIM, false);
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(sub);
            row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            row.setBackground(Glass.make(this, CARD, LINE, 14, false));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(8);
            listBox.addView(row, rlp);
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    cb.setChecked(!cb.isChecked());
                    if (cb.isChecked()) {
                        if (!selected.contains(pkg)) selected.add(pkg);
                    } else {
                        selected.remove(pkg);
                    }
                    startBtn.setText("开始识别（" + selected.size() + "）");
                }
            });
        }
        startBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (selected.isEmpty()) {
                    android.widget.Toast.makeText(InstalledPickActivity.this, "请先勾选要识别的应用", android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent data = new Intent();
                data.putStringArrayListExtra("pkgs", new ArrayList<String>(selected));
                setResult(RESULT_OK, data);
                finish();
            }
        });
    }
}
