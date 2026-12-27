package cc.ghstore;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 应用内 WebView 打开 GitHub 生成 Token 页面（不跳出 App）。 */
public class WebTokenActivity extends Activity {

    WebView web;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Palette p = Palette.of(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setPadding(dp(14), dp(14), dp(14), dp(6));
        TextView back = new TextView(this);
        back.setText("‹ 返回");
        back.setTextSize(15);
        back.setTextColor(p.text);
        back.setPadding(dp(4), dp(6), dp(12), dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(back, blp);
        TextView title = new TextView(this);
        title.setText("授权 GitHub（应用内）");
        title.setTextSize(16);
        title.setTextColor(p.text);
        title.setTypeface(null, Typeface.BOLD);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.CENTER;
        top.addView(title, tlp);
        root.addView(top);

        web = new WebView(this);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        try {
            ws.setUserAgentString(ws.getUserAgentString().replace("; wv", ""));
        } catch (Exception ignore) {
        }
        try {
            CookieManager cm = CookieManager.getInstance();
            cm.setAcceptCookie(true);
            cm.setAcceptThirdPartyCookies(web, true);
        } catch (Exception ignore) {
        }
        web.setWebViewClient(new WebViewClient());
        root.addView(web, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        Bars.full(this, root);
        java.util.HashMap<String, String> headers = new java.util.HashMap<String, String>();
        headers.put("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
        web.loadUrl("https://github.com/settings/tokens/new?scopes=public_repo&description=GitHub%E5%95%86%E5%BA%97", headers);
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) {
            web.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
