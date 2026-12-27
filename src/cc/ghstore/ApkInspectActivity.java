package cc.ghstore;

import android.app.Activity;
import android.content.pm.ApplicationInfo;
import android.content.pm.ComponentInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** APK 检查：包信息、签名指纹、SDK、权限、组件。 */
public class ApkInspectActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC;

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
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent;
        String pkg = getIntent() == null ? "" : getIntent().getStringExtra("pkg");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(10), dp(14), dp(6));
        TextView back = tv("‹", 26, TXT, false);
        back.setPadding(dp(6), 0, dp(8), dp(2));
        back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { finish(); } });
        top.addView(back);
        top.addView(tv("APK 检查", 18, TXT, true));
        root.addView(top);

        ScrollView sv = new NoScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(4), dp(16), dp(32));
        sv.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Bars.full(this, root);
        Bars.applyIconFlags(this);
        fill(content, pkg);
    }

    void section(LinearLayout parent, String title, String body) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        card.setBackground(Glass.make(this, CARD, LINE, 18, true));
        card.addView(tv(title, 14, TXT, true));
        TextView v = tv(body, 12, SUB, false);
        v.setPadding(0, dp(6), 0, 0);
        v.setTextIsSelectable(true);
        card.addView(v);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        parent.addView(card, lp);
    }

    void fill(LinearLayout out, String pkg) {
        PackageManager pm = getPackageManager();
        PackageInfo pi = null;
        try {
            int flags = PackageManager.GET_PERMISSIONS | PackageManager.GET_ACTIVITIES
                    | PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS;
            if (Build.VERSION.SDK_INT >= 28) flags |= PackageManager.GET_SIGNING_CERTIFICATES;
            else flags |= PackageManager.GET_SIGNATURES;
            pi = pm.getPackageInfo(pkg, flags);
        } catch (Exception e) {
            section(out, "读取失败", String.valueOf(e.getMessage()));
            return;
        }
        ApplicationInfo ai = pi.applicationInfo;
        String label = pkg;
        try { if (ai != null) label = String.valueOf(ai.loadLabel(pm)); } catch (Exception ignore) {}
        long vc = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        StringBuilder sb = new StringBuilder();
        sb.append("应用名  ").append(label).append('\n');
        sb.append("包名  ").append(pi.packageName).append('\n');
        sb.append("版本  ").append(pi.versionName == null ? "?" : pi.versionName)
                .append(" (").append(vc).append(")\n");
        if (ai != null) {
            sb.append("最低 SDK  ").append(ai.minSdkVersion).append('\n');
            sb.append("目标 SDK  ").append(ai.targetSdkVersion).append('\n');
            sb.append("可调试  ").append((ai.flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0 ? "是" : "否").append('\n');
            sb.append("安装位置  ").append(ai.sourceDir == null ? "未知" : ai.sourceDir).append('\n');
            try {
                java.io.File f = new java.io.File(ai.sourceDir);
                if (f.exists()) sb.append("APK 大小  ").append(String.format("%.2f MB", f.length() / 1048576.0)).append('\n');
            } catch (Exception ignore) {}
        }
        section(out, "身份信息", sb.toString());

        // 签名指纹
        String sig = "";
        try {
            Signature[] sigs = null;
            if (Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
                SigningInfo si = pi.signingInfo;
                sigs = si.hasMultipleSigners() ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
            }
            if ((sigs == null || sigs.length == 0) && pi.signatures != null) sigs = pi.signatures;
            if (sigs != null && sigs.length > 0) {
                sig = ApkVerifier.sigOf(pi);
            }
        } catch (Exception ignore) {}
        section(out, "签名指纹", sig.isEmpty() ? "无法读取签名" : sig);

        // 权限
        StringBuilder perms = new StringBuilder();
        if (pi.requestedPermissions == null || pi.requestedPermissions.length == 0) {
            perms.append("未声明任何权限");
        } else {
            for (String name : pi.requestedPermissions) {
                String level = "";
                try {
                    PermissionInfo info = pm.getPermissionInfo(name, 0);
                    int prot = info.protectionLevel & PermissionInfo.PROTECTION_MASK_BASE;
                    if (prot == PermissionInfo.PROTECTION_DANGEROUS) level = "敏感";
                    else if (prot == PermissionInfo.PROTECTION_NORMAL) level = "普通";
                    else if (prot == PermissionInfo.PROTECTION_SIGNATURE) level = "签名";
                } catch (Exception ignore) {}
                perms.append(name);
                if (!level.isEmpty()) perms.append("  ·  ").append(level);
                perms.append('\n');
            }
        }
        section(out, "权限 (" + (pi.requestedPermissions == null ? 0 : pi.requestedPermissions.length) + ")", perms.toString().trim());

        // 组件
        StringBuilder comp = new StringBuilder();
        comp.append("Activity  ").append(pi.activities == null ? 0 : pi.activities.length).append('\n');
        if (pi.activities != null) {
            for (int i = 0; i < Math.min(pi.activities.length, 12); i++) {
                comp.append("  · ").append(pi.activities[i].name).append('\n');
            }
            if (pi.activities.length > 12) comp.append("  … 共 ").append(pi.activities.length).append(" 个\n");
        }
        comp.append("Service  ").append(pi.services == null ? 0 : pi.services.length).append('\n');
        comp.append("Receiver  ").append(pi.receivers == null ? 0 : pi.receivers.length).append('\n');
        section(out, "组件", comp.toString().trim());
    }
}
