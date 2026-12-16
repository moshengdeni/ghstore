package cc.ghstore;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/** 全屏查看收款码：双指缩放、拖动、双击放大/还原。 */
public class ImageViewerActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int res = getIntent() == null ? 0 : getIntent().getIntExtra("res", 0);
        if (res == 0) {
            finish();
            return;
        }
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);

        ZoomImageView iv = new ZoomImageView(this);
        iv.setImageResource(res);
        root.addView(iv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(0xFFFFFFFF);
        close.setTextSize(20);
        close.setPadding(dp(14), dp(8), dp(14), dp(8));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.END | Gravity.TOP;
        clp.topMargin = dp(18);
        clp.rightMargin = dp(14);
        root.addView(close, clp);
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });

        TextView hint = new TextView(this);
        hint.setText("双指缩放  拖动  双击放大/还原");
        hint.setTextColor(0x99FFFFFF);
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(8), 0, dp(16));
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM;
        root.addView(hint, hlp);

        setContentView(root);
        Bars.full(this, root);
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
