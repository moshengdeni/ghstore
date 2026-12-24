package cc.ghstore;

import android.content.Context;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

/** 顶部下拉刷新：下拉时箭头旋转，刷新时转圈，且至少显示 1 秒。 */
public class PullScrollView extends ScrollView {

    public interface OnRefresh {
        void onRefresh();
    }

    public interface OnScroll {
        void onScrollChanged(int l, int t, int oldl, int oldt);
    }

    private OnScroll scrollListener;

    public void setOnScrollListener(OnScroll l) {
        scrollListener = l;
    }

    @Override
    protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        if (scrollListener != null) scrollListener.onScrollChanged(l, t, oldl, oldt);
    }

    private Runnable endListener;

    public void setOnRefreshEndListener(Runnable r) {
        endListener = r;
    }

    private LinearLayout wrapper;
    private LinearLayout content;
    private LinearLayout header;
    private TextView tip, arrow;
    private ProgressBar spinner;
    private OnRefresh listener;
    private final int threshold;
    private final int maxH;
    private float downY;
    private boolean pulling;
    private boolean refreshing;
    private int touchSlop;
    private long refreshStart;
    private final Handler h = new Handler(Looper.getMainLooper());

    public PullScrollView(Context c) {
        super(c);
        setFillViewport(true);
        setOverScrollMode(View.OVER_SCROLL_NEVER);
        setVerticalScrollBarEnabled(false);
        threshold = dp(62);
        maxH = dp(100);
        touchSlop = ViewConfiguration.get(c).getScaledTouchSlop();

        wrapper = new LinearLayout(c);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        header = new LinearLayout(c);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER);
        header.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0));
        header.setVisibility(View.GONE);

        arrow = new TextView(c);
        arrow.setText("↓");
        arrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        arrow.setTextColor(0xFF8B949E);
        arrow.setPadding(0, 0, dp(6), 0);
        header.addView(arrow);

        spinner = new ProgressBar(c);
        spinner.setIndeterminate(true);
        LinearLayout.LayoutParams spl = new LinearLayout.LayoutParams(dp(16), dp(16));
        spl.rightMargin = dp(6);
        spinner.setVisibility(View.GONE);
        header.addView(spinner, spl);

        tip = new TextView(c);
        tip.setText("下拉刷新");
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tip.setTextColor(0xFF8B949E);
        header.addView(tip);
        wrapper.addView(header);

        content = new LinearLayout(c);
        content.setOrientation(LinearLayout.VERTICAL);
        wrapper.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        addView(wrapper, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    public LinearLayout getContent() {
        return content;
    }

    public void setOnRefreshListener(OnRefresh l) {
        listener = l;
    }

    /** 隐藏刷新提示文字，保留箭头和转圈动画。 */
    public void setTipVisible(boolean visible) {
        if (tip != null) tip.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    /** 至少显示 1 秒刷新动画，再收起。 */
    public void finishRefresh() {
        if (!refreshing) return;
        long elapsed = SystemClock.uptimeMillis() - refreshStart;
        if (elapsed < 1000) {
            h.postDelayed(new Runnable() {
                public void run() {
                    finishRefresh();
                }
            }, 1000 - elapsed);
            return;
        }
        refreshing = false;
        spinner.setVisibility(View.GONE);
        arrow.setVisibility(View.VISIBLE);
        arrow.setRotation(0);
        tip.setText("刷新完成");
        h.postDelayed(new Runnable() {
            public void run() {
                animateHeader(0, 180, new Runnable() {
                    public void run() {
                        header.setVisibility(View.GONE);
                        if (endListener != null) endListener.run();
                    }
                });
            }
        }, 180);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            downY = ev.getY();
            pulling = false;
        } else if (action == MotionEvent.ACTION_MOVE && !refreshing
                && getScrollY() == 0 && listener != null) {
            float dy = ev.getY() - downY;
            if (dy > touchSlop) {
                pulling = true;
                return true;
            }
        }
        if (pulling) return true;
        return super.onInterceptTouchEvent(ev);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        if (pulling && !refreshing) {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_MOVE: {
                    float dy = ev.getY() - downY;
                    int height = (int) Math.min(maxH, Math.max(0, dy * 0.45f));
                    showHeader(height);
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    int height = header.getLayoutParams().height;
                    pulling = false;
                    if (height >= threshold && ev.getActionMasked() == MotionEvent.ACTION_UP) {
                        startRefresh();
                    } else {
                        animateHeader(0, 140, new Runnable() {
                            public void run() {
                                header.setVisibility(View.GONE);
                            }
                        });
                    }
                    return true;
                }
            }
        }
        return super.onTouchEvent(ev);
    }

    private void showHeader(int height) {
        if (header.getVisibility() != View.VISIBLE) header.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) header.getLayoutParams();
        lp.height = height;
        header.setLayoutParams(lp);
        if (!refreshing) {
            spinner.setVisibility(View.GONE);
            arrow.setVisibility(View.VISIBLE);
            float ratio = Math.min(1f, height / (float) threshold);
            arrow.setRotation(180f * ratio);
            tip.setText(height >= threshold ? "松开刷新" : "下拉刷新");
        }
    }

    private void startRefresh() {
        refreshing = true;
        refreshStart = SystemClock.uptimeMillis();
        setHeaderHeight(threshold);
        header.setVisibility(View.VISIBLE);
        arrow.setVisibility(View.GONE);
        spinner.setVisibility(View.VISIBLE);
        tip.setText("正在刷新…");
        if (listener != null) listener.onRefresh();
    }

    private void setHeaderHeight(int height) {
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) header.getLayoutParams();
        lp.height = height;
        header.setLayoutParams(lp);
    }

    private void animateHeader(final int target, long dur, final Runnable end) {
        final int start = header.getLayoutParams().height;
        final long t0 = SystemClock.uptimeMillis();
        h.post(new Runnable() {
            public void run() {
                float p = Math.min(1f, (SystemClock.uptimeMillis() - t0) / (float) Math.max(1, dur));
                setHeaderHeight((int) (start + (target - start) * p));
                if (p < 1f) h.postDelayed(this, 16);
                else if (end != null) end.run();
            }
        });
    }
}
