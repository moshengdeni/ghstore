package cc.ghstore;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.LayoutTransition;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 交互动效实验室：卡片堆叠、弹性刷新、标题收缩、骨架屏、浮动标签、拖拽排序、滑动删除、侧滑视差返回。 */
public class MotionLabActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, ONACC, OK, ERR;

    FrameLayout outer, contentHolder;
    ImageView prevView;
    ScrollView sv;
    TextView bigTitle, smallTitle;
    FrameLayout navBar;
    LinearLayout column;
    final Handler ui = new Handler(Looper.getMainLooper());
    static Bitmap prevShot;

    // 卡片堆叠
    final List<LinearLayout> stackCards = new ArrayList<LinearLayout>();
    FrameLayout stackBox;
    float stackThreshold;

    // 拖拽排序
    LinearLayout reorderList;
    final List<TextView> reorderRows = new ArrayList<TextView>();
    String[] reorderLabels = {"Alpha · 条目 1", "Beta · 条目 2", "Gamma · 条目 3", "Delta · 条目 4", "Epsilon · 条目 5"};
    TextView dragRow;
    int dragFrom = -1, dragTo = -1, dragStep = 0;
    float dragTouchDownY = 0, dragStartRawY = 0;
    boolean dragActive = false;

    // 滑动删除 + 撤销
    LinearLayout swipeList;
    LinearLayout undoBar;
    TextView undoText;
    View lastDeletedSlot;
    int lastDeletedIndex = -1;
    String lastDeletedName = "";
    Runnable hideUndo;

    // 侧滑返回视差
    boolean edgeTrack = false, edgeActive = false;
    float edgeDownX, edgeDownY, edgeLastX, edgeLastTime, edgeVx;

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    android.graphics.drawable.Drawable round(int fill, int stroke, int radius) {
        return Glass.flat(fill, stroke, radius, getResources().getDisplayMetrics().density);
    }

    android.graphics.drawable.Drawable pill(int fill, int stroke) {
        return Glass.flat(fill, stroke, 999, getResources().getDisplayMetrics().density);
    }

    /** 从某个页面打开实验室，同时抓取该页面快照用于侧滑返回视差。 */
    public static void open(Activity act, View previous) {
        prevShot = null;
        try {
            if (previous != null && previous.getWidth() > 0 && previous.getHeight() > 0) {
                Bitmap b = Bitmap.createBitmap(previous.getWidth(), previous.getHeight(), Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(b);
                previous.draw(c);
                prevShot = b;
            }
        } catch (Exception ignore) {
        }
        act.startActivity(new Intent(act, MotionLabActivity.class));
        act.overridePendingTransition(0, 0);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent; ONACC = p.onAccent; OK = p.ok; ERR = p.err;

        outer = new FrameLayout(this);
        outer.setBackgroundColor(BG);

        prevView = new ImageView(this);
        if (prevShot != null) prevView.setImageBitmap(prevShot);
        prevView.setScaleType(ImageView.ScaleType.FIT_XY);
        prevView.setVisibility(View.GONE);
        outer.addView(prevView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        contentHolder = new FrameLayout(this);
        contentHolder.setBackgroundColor(BG);
        outer.addView(contentHolder, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 顶部导航（滚动时背景由透明渐变到卡片色）
        navBar = new FrameLayout(this);
        navBar.setBackgroundColor(0x00000000);
        LinearLayout navRow = new LinearLayout(this);
        navRow.setOrientation(LinearLayout.HORIZONTAL);
        navRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("‹", 26, TXT, false);
        back.setPadding(dp(14), 0, dp(10), dp(2));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finishAnimated(); }
        });
        navRow.addView(back);
        smallTitle = tv("交互动效实验室", 16, TXT, true);
        smallTitle.setAlpha(0f);
        navRow.addView(smallTitle);
        navBar.addView(navRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT));
        final View hair = new View(this);
        hair.setBackgroundColor(LINE);
        FrameLayout.LayoutParams hairLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1)));
        hairLp.gravity = Gravity.BOTTOM;
        navBar.addView(hair, hairLp);
        hair.setAlpha(0f);
        final View navHair = hair;
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(56));
        navLp.gravity = Gravity.TOP;
        contentHolder.addView(navBar, navLp);

        sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(16), dp(16), dp(16), dp(40));
        sv.addView(column, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams svLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        svLp.topMargin = dp(56);
        contentHolder.addView(sv, svLp);

        bigTitle = tv("交互动效实验室", 30, TXT, true);
        column.addView(bigTitle);
        TextView sub = tv("GSAP 风格：手势 · 弹簧 · 遮罩 · 视差", 12, SUB, false);
        sub.setPadding(0, dp(6), 0, dp(18));
        column.addView(sub);

        buildCardStack();
        buildElasticRefresh();
        buildSkeleton();
        buildInputDemo();
        buildReorderDemo();
        buildSwipeDeleteDemo();

        // 大标题滚动收缩 + 导航栏背景渐变
        View.OnScrollChangeListener l = new View.OnScrollChangeListener() {
            public void onScrollChange(View v, int sx, int sy, int ox, int oy) {
                float f = Math.min(1f, Math.max(0f, sy / (float) dp(90)));
                bigTitle.setAlpha(1f - f);
                bigTitle.setTranslationY(-sy * 0.38f);
                smallTitle.setAlpha(f);
                int alpha = (int) (255 * f);
                navBar.setBackgroundColor((CARD & 0x00FFFFFF) | (alpha << 24));
                navHair.setAlpha(f);
            }
        };
        if (Build.VERSION.SDK_INT >= 23) {
            sv.setOnScrollChangeListener(l);
        } else {
            sv.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
                public void onScrollChanged() {
                    // 低版本兜底
                }
            });
        }

        setContentView(outer);
        Bars.full(this, outer);
        Bars.applyIconFlags(this);

        // 撤销提示条，浮在底部
        undoBar = new LinearLayout(this);
        undoBar.setOrientation(LinearLayout.HORIZONTAL);
        undoBar.setGravity(Gravity.CENTER_VERTICAL);
        undoBar.setPadding(dp(14), dp(10), dp(10), dp(10));
        undoBar.setBackground(round(CARD, LINE, 999));
        undoBar.setElevation(dp(6));
        undoText = tv("", 12, TXT, false);
        undoBar.addView(undoText, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView undoBtn = tv("撤销", 13, ACC, true);
        undoBtn.setPadding(dp(14), dp(6), dp(10), dp(6));
        undoBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { doUndo(); }
        });
        undoBar.addView(undoBtn);
        FrameLayout.LayoutParams ulp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        ulp.gravity = Gravity.BOTTOM;
        ulp.leftMargin = dp(16);
        ulp.rightMargin = dp(16);
        ulp.bottomMargin = dp(16);
        undoBar.setVisibility(View.GONE);
        contentHolder.addView(undoBar, ulp);
    }

    void finishAnimated() {
        if (isFinishing()) return;
        ui.removeCallbacksAndMessages(null);
        finish();
        overridePendingTransition(0, 0);
    }

    LinearLayout addSection(String title, String sub) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(round(CARD, LINE, 18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        column.addView(c, lp);
        c.addView(tv(title, 15, TXT, true));
        if (sub != null && !sub.isEmpty()) {
            TextView s = tv(sub, 12, SUB, false);
            s.setPadding(0, dp(4), 0, dp(10));
            c.addView(s);
        } else {
            View gap = new View(this);
            c.addView(gap, new LinearLayout.LayoutParams(1, dp(10)));
        }
        return c;
    }

    // ============================================================= 1. 卡片堆叠甩动
    void buildCardStack() {
        final LinearLayout sec = addSection("01 · 卡片堆叠甩动",
                "横向拖拽顶卡倾斜跟随；超阈值松手飞出，下一张 0.95 放大补位，否则弹回");
        stackBox = new FrameLayout(this);
        sec.addView(stackBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(172)));
        stackThreshold = getResources().getDisplayMetrics().widthPixels * 0.30f;
        String[] names = {"开源项目 · Alpha", "实用工具 · Beta", "新上线 · Gamma"};
        String[] descs = {"拖拽我：左滑或右滑可以甩出这张卡片", "下一张卡片会放大补位", "甩出的卡片会循环排到最底层"};
        for (int i = 0; i < 3; i++) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(18), dp(16), dp(18), dp(16));
            card.setBackground(round(i == 0 ? Glass.wash(ACC) : (p.light ? 0xFFF6F8FA : 0xFF0D1117), LINE, 18));
            card.setElevation(dp(2));
            card.addView(tv(names[i], 19, TXT, true));
            TextView d = tv(descs[i], 12, SUB, false);
            d.setPadding(0, dp(6), 0, 0);
            card.addView(d);
            stackBox.addView(card, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, dp(146)));
            stackCards.add(card);
        }
        layoutStack(false);
    }

    void layoutStack(final boolean animate) {
        for (int i = stackCards.size() - 1; i >= 0; i--) {
            final LinearLayout c = stackCards.get(i);
            c.bringToFront();
            float sc = i == 0 ? 1f : (i == 1 ? 0.95f : 0.90f);
            float ty = i * dp(10);
            c.animate().cancel();
            if (animate) {
                c.animate().scaleX(sc).scaleY(sc).translationY(ty)
                        .translationX(0).rotation(0).alpha(i == 0 ? 1f : 0.92f)
                        .setDuration(i == 0 ? 260 : 220)
                        .setInterpolator(i == 0 ? new OvershootInterpolator(1.15f) : new DecelerateInterpolator())
                        .start();
            } else {
                c.setScaleX(sc); c.setScaleY(sc); c.setTranslationY(ty);
                c.setTranslationX(0); c.setRotation(0); c.setAlpha(i == 0 ? 1f : 0.92f);
            }
        }
        bindTopStackCard();
    }

    void bindTopStackCard() {
        if (stackCards.isEmpty()) return;
        final LinearLayout top = stackCards.get(0);
        for (LinearLayout c : stackCards) c.setOnTouchListener(null);
        top.setOnTouchListener(new View.OnTouchListener() {
            float downX, lastX, vx = 0;
            long lastT = 0;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        lastX = downX;
                        lastT = SystemClock.uptimeMillis();
                        vx = 0;
                        v.animate().cancel();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        long now = SystemClock.uptimeMillis();
                        vx = (e.getRawX() - lastX) / Math.max(1f, (float) (now - lastT)) * 1000f;
                        lastX = e.getRawX(); lastT = now;
                        float dx = e.getRawX() - downX;
                        v.setTranslationX(dx);
                        v.setRotation(dx / Math.max(1f, (float) v.getWidth()) * 16f);
                        if (stackCards.size() > 1) {
                            float f = Math.min(1f, Math.abs(dx) / stackThreshold);
                            LinearLayout next = stackCards.get(1);
                            float sc = 0.95f + 0.05f * f;
                            next.setScaleX(sc); next.setScaleY(sc);
                            next.setTranslationX(-dx * 0.06f);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        final float dxu = e.getRawX() - downX;
                        if (Math.abs(dxu) > stackThreshold || Math.abs(vx) > 900f) {
                            int dir = dxu >= 0 ? 1 : -1;
                            v.animate().translationX(dir * getResources().getDisplayMetrics().widthPixels * 1.25f)
                                    .rotation(dir * 22f).alpha(0f).setDuration(220)
                                    .setInterpolator(new DecelerateInterpolator())
                                    .withEndAction(new Runnable() {
                                        public void run() {
                                            stackCards.remove(v);
                                            v.setTranslationX(0); v.setTranslationY(0);
                                            v.setRotation(0); v.setAlpha(1f);
                                            v.setScaleX(0.90f); v.setScaleY(0.90f);
                                            stackCards.add((LinearLayout) v);
                                            layoutStack(true);
                                        }
                                    }).start();
                        } else {
                            v.animate().translationX(0).rotation(0).setDuration(360)
                                    .setInterpolator(new OvershootInterpolator(1.2f))
                                    .withEndAction(new Runnable() {
                                        public void run() {
                                            if (stackCards.size() > 1) {
                                                stackCards.get(1).animate().scaleX(0.95f).scaleY(0.95f)
                                                        .translationX(0).setDuration(200).start();
                                            }
                                        }
                                    }).start();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    // ============================================================= 2. 弹性下拉刷新
    void buildElasticRefresh() {
        LinearLayout sec = addSection("02 · 弹性下拉刷新",
                "下拉阻尼衰减；箭头旋转跟随进度；超过阈值松手触发加载，完成弹簧回弹");
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        final TextView indicator = tv("↓  下拉刷新", 12, SUB, false);
        indicator.setGravity(Gravity.CENTER);
        indicator.setPadding(0, dp(4), 0, dp(8));
        box.addView(indicator);
        for (int i = 1; i <= 3; i++) {
            TextView row = tv("示例内容 " + i + "  ·  下拉框内区域试试", 13, TXT, false);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackground(round(p.light ? 0xFFF6F8FA : 0xFF0D1117, LINE, 14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = i == 3 ? 0 : dp(8);
            box.addView(row, lp);
        }
        sec.addView(box);
        final float thresh = dp(72);
        box.setOnTouchListener(new View.OnTouchListener() {
            float downY = 0;
            boolean refreshing = false;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (refreshing) return true;
                        float raw = Math.max(0f, e.getRawY() - downY);
                        // 阻尼衰减：越往后越难拉，上限约 130dp
                        float d = (float) (dp(130) * (1 - Math.exp(-raw / (dp(105)))));
                        box.setTranslationY(d);
                        float f = Math.min(1f, d / thresh);
                        indicator.setRotation(f * 180f);
                        indicator.setText(d >= thresh ? "松手刷新" : "↓  下拉刷新");
                        indicator.setTextColor(d >= thresh ? ACC : SUB);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        if (refreshing) return true;
                        if (box.getTranslationY() >= thresh) {
                            refreshing = true;
                            indicator.setText("正在刷新…");
                            indicator.setTextColor(ACC);
                            box.animate().translationY(dp(46)).setDuration(200)
                                    .setInterpolator(new DecelerateInterpolator()).start();
                            box.postDelayed(new Runnable() {
                                public void run() {
                                    indicator.setText("刷新完成");
                                    refreshing = false;
                                    box.animate().translationY(0).setDuration(560)
                                            .setInterpolator(new OvershootInterpolator(1.5f))
                                            .withEndAction(new Runnable() {
                                                public void run() {
                                                    indicator.setText("↓  下拉刷新");
                                                    indicator.setTextColor(SUB);
                                                    indicator.setRotation(0);
                                                }
                                            }).start();
                                }
                            }, 1100);
                        } else {
                            indicator.setText("↓  下拉刷新");
                            indicator.setTextColor(SUB);
                            box.animate().translationY(0).setDuration(420)
                                    .setInterpolator(new OvershootInterpolator(1.35f))
                                    .withEndAction(new Runnable() {
                                        public void run() { indicator.setRotation(0); }
                                    }).start();
                        }
                        return true;
                }
                return false;
            }
        });
    }

    // ============================================================= 3. 骨架屏 + 扫光
    static class ShimmerView extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int base, hi;
        final float rad;
        float phase = 0f;

        ShimmerView(android.content.Context c, int base, int hi, float rad) {
            super(c);
            this.base = base; this.hi = hi; this.rad = rad;
        }
        void setPhase(float ph) { phase = ph; invalidate(); }
        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            float bw = Math.max(w * 0.5f, 80f);
            float start = -bw + (w + bw) * phase;
            LinearGradient g = new LinearGradient(start, 0, start + bw, 0,
                    new int[]{base, hi, base}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            paint.setShader(g);
            cv.drawRoundRect(0, 0, w, h, rad, rad, paint);
        }
    }

    void buildSkeleton() {
        final LinearLayout sec = addSection("03 · 骨架屏扫光",
                "加载显示同布局骨架 + 左到右扫光，数据返回后交叉淡入，高度不跳动");
        final FrameLayout stage = new FrameLayout(this);
        sec.addView(stage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(174)));
        final int base = p.light ? 0xFFE7ECF1 : 0xFF202733;
        final int hi = p.light ? 0xFFFFFFFF : 0xFF323C4A;
        final List<ShimmerView> shimmers = new ArrayList<ShimmerView>();
        LinearLayout skel = new LinearLayout(this);
        skel.setOrientation(LinearLayout.VERTICAL);
        skel.setPadding(dp(16), dp(12), dp(16), dp(12));
        skel.setBackground(round(p.light ? 0xFFF1F4F8 : 0xFF11161E, LINE, 18));
        ShimmerView t = new ShimmerView(this, base, hi, dp(6));
        skel.addView(t, new LinearLayout.LayoutParams(dp(150), dp(16))); shimmers.add(t);
        ShimmerView r = new ShimmerView(this, base, hi, dp(4));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(96), dp(10));
        rlp.topMargin = dp(8); skel.addView(r, rlp); shimmers.add(r);
        ShimmerView d1 = new ShimmerView(this, base, hi, dp(4));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(10));
        dlp.topMargin = dp(14); skel.addView(d1, dlp); shimmers.add(d1);
        ShimmerView d2 = new ShimmerView(this, base, hi, dp(4));
        LinearLayout.LayoutParams d2lp = new LinearLayout.LayoutParams(dp(210), dp(10));
        d2lp.topMargin = dp(7); skel.addView(d2, d2lp); shimmers.add(d2);
        ShimmerView btn = new ShimmerView(this, base, hi, dp(14));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(38));
        blp.topMargin = dp(14); skel.addView(btn, blp); shimmers.add(btn);

        final LinearLayout real = new LinearLayout(this);
        real.setOrientation(LinearLayout.VERTICAL);
        real.setPadding(dp(16), dp(12), dp(16), dp(12));
        real.setBackground(round(CARD, LINE, 18));
        real.addView(tv("示例项目 · Notes", 15, TXT, true));
        TextView rr = tv("demo-org / notes", 12, DIM, false);
        rr.setPadding(0, dp(4), 0, 0);
        real.addView(rr);
        TextView rd = tv("开源笔记应用，本地优先，真实数据返回后的内容。", 12, SUB, false);
        rd.setPadding(0, dp(6), 0, 0);
        real.addView(rd);
        TextView rb = tv("↓  下载", 14, ACC, true);
        rb.setGravity(Gravity.CENTER);
        rb.setPadding(dp(10), dp(10), dp(10), dp(10));
        rb.setBackground(round(Glass.wash(ACC), 0, 16));
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rblp.topMargin = dp(12);
        real.addView(rb, rblp);
        real.setAlpha(0f);

        stage.addView(skel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(166)));
        stage.addView(real, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(166)));

        final ValueAnimator shimmer = ValueAnimator.ofFloat(0f, 1f);
        shimmer.setDuration(1300);
        shimmer.setRepeatCount(ValueAnimator.INFINITE);
        shimmer.setInterpolator(new android.view.animation.LinearInterpolator());
        shimmer.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator va) {
                float f = (Float) va.getAnimatedValue();
                for (ShimmerView s : shimmers) s.setPhase(f);
            }
        });
        final Runnable[] finish = new Runnable[1];
        final Runnable[] begin = new Runnable[1];
        begin[0] = new Runnable() {
            public void run() {
                skel.setVisibility(View.VISIBLE); skel.setAlpha(1f);
                real.setVisibility(View.VISIBLE); real.setAlpha(0f);
                if (!shimmer.isStarted()) shimmer.start(); else shimmer.resume();
                ui.postDelayed(finish[0], 1600);
            }
        };
        finish[0] = new Runnable() {
            public void run() {
                real.animate().alpha(1f).setDuration(320).start();
                skel.animate().alpha(0f).setDuration(320)
                        .withEndAction(new Runnable() {
                            public void run() {
                                skel.setVisibility(View.GONE);
                                shimmer.pause();
                            }
                        }).start();
            }
        };
        TextView replay = tv("重新加载", 12, ACC, true);
        replay.setPadding(0, dp(10), 0, 0);
        replay.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                ui.removeCallbacks(finish[0]);
                begin[0].run();
            }
        });
        sec.addView(replay);
        begin[0].run();
    }

    // ============================================================= 4. 浮动标签 + 错误抖动
    void buildInputDemo() {
        final LinearLayout sec = addSection("04 · 浮动标签与错误抖动",
                "聚焦时占位符上移；校验失败时输入框抖动 2–3 次、边框变红，错误提示从下方滑出");
        final FrameLayout box = new FrameLayout(this);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(62));
        boxLp.topMargin = dp(6);
        sec.addView(box, boxLp);
        final EditText et = new EditText(this);
        et.setSingleLine(true);
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        et.setTextColor(TXT);
        et.setBackground(round(CARD, LINE, 14));
        et.setPadding(dp(14), dp(18), dp(14), dp(8));
        FrameLayout.LayoutParams etLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(48));
        etLp.gravity = Gravity.BOTTOM;
        box.addView(et, etLp);
        final TextView label = tv("GitHub Token", 14, SUB, false);
        label.setPadding(dp(4), 0, dp(4), 0);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        llp.leftMargin = dp(12);
        llp.topMargin = dp(22);
        box.addView(label, llp);
        final TextView err = tv("", 12, ERR, false);
        err.setAlpha(0f);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(20));
        elp.topMargin = dp(2);
        sec.addView(err, elp);

        final android.text.TextWatcher tw = new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(android.text.Editable s) {
                if (s.length() > 0 && !et.hasFocus()) {
                    label.animate().translationY(-dp(22)).scaleX(0.84f).scaleY(0.84f)
                            .setDuration(160).start();
                }
            }
        };
        et.addTextChangedListener(tw);
        et.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    et.setBackground(round(CARD, ACC, 14));
                    label.animate().translationY(-dp(22)).scaleX(0.84f).scaleY(0.84f)
                            .setDuration(180).setInterpolator(new DecelerateInterpolator()).start();
                    label.setTextColor(ACC);
                } else if (et.getText().length() == 0) {
                    et.setBackground(round(CARD, LINE, 14));
                    label.animate().translationY(0).scaleX(1f).scaleY(1f).setDuration(180).start();
                    label.setTextColor(SUB);
                }
            }
        });

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setPadding(0, dp(6), 0, 0);
        final TextView check = tv("校验 Token", 13, ACC, true);
        check.setPadding(dp(16), dp(9), dp(16), dp(9));
        check.setBackground(pill(Glass.wash(ACC), 0));
        PressFx.attach(check);
        btnRow.addView(check);
        sec.addView(btnRow);
        check.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String s = et.getText().toString().trim();
                if (s.length() < 11) {
                    et.setBackground(round(CARD, ERR, 14));
                    err.setText("Token 格式不正确，请检查后重试");
                    err.setTextColor(ERR);
                    err.setAlpha(0f);
                    err.setTranslationY(-dp(6));
                    err.animate().alpha(1f).translationY(0).setDuration(200).start();
                    ObjectAnimator.ofFloat(box, "translationX",
                            0, -dp(10), dp(10), -dp(7), dp(7), -dp(3), 0)
                            .setDuration(380).start();
                    label.setTextColor(ERR);
                } else {
                    et.setBackground(round(CARD, OK, 14));
                    err.setText("格式校验通过");
                    err.setTextColor(OK);
                    err.setAlpha(0f);
                    err.setTranslationY(-dp(6));
                    err.animate().alpha(1f).translationY(0).setDuration(200).start();
                    label.setTextColor(OK);
                }
            }
        });
    }

    // ============================================================= 5. 长按拖拽排序
    void buildReorderDemo() {
        LinearLayout sec = addSection("05 · 长按拖拽排序",
                "长按条目放大加深阴影；拖动时其他条目弹簧让位；松手吸附落位");
        reorderList = new LinearLayout(this);
        reorderList.setOrientation(LinearLayout.VERTICAL);
        sec.addView(reorderList, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        dragStep = dp(52 + 8);
        buildReorderRows();
    }

    void buildReorderRows() {
        reorderList.removeAllViews();
        reorderRows.clear();
        for (int i = 0; i < reorderLabels.length; i++) {
            final TextView row = tv(reorderLabels[i], 13, TXT, false);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), 0, dp(14), 0);
            row.setBackground(round(p.light ? 0xFFF6F8FA : 0xFF0D1117, LINE, 14));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(52));
            lp.bottomMargin = dp(8);
            reorderList.addView(row, lp);
            reorderRows.add(row);
            bindReorderTouch(row);
        }
    }

    void bindReorderTouch(final TextView row) {
        row.setOnTouchListener(new View.OnTouchListener() {
            float downY; boolean moved; Runnable lp;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        moved = false;
                        dragTouchDownY = downY;
                        dragStartRawY = e.getRawY();
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        lp = new Runnable() {
                            public void run() {
                                if (!moved) startReorder(row);
                            }
                        };
                        v.postDelayed(lp, 420);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!dragActive) {
                            if (Math.abs(e.getRawY() - downY) > dp(10)) {
                                moved = true; v.removeCallbacks(lp);
                            }
                        } else if (dragRow == row) {
                            moveReorder(e.getRawY());
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(lp);
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        if (dragActive) endReorder();
                        return true;
                }
                return false;
            }
        });
    }

    void startReorder(TextView row) {
        dragActive = true;
        dragRow = row;
        dragFrom = reorderRows.indexOf(row);
        dragTo = dragFrom;
        dragStartRawY = dragTouchDownY;
        row.setScaleX(1.04f); row.setScaleY(1.04f);
        row.setElevation(dp(8));
        row.setAlpha(0.96f);
        row.bringToFront();
    }

    void moveReorder(float rawY) {
        if (!dragActive || dragRow == null) return;
        float dy = rawY - dragStartRawY;
        dragRow.setTranslationY(dy);
        int n = reorderRows.size();
        int target = Math.round((dragFrom * dragStep + dy) / (float) dragStep);
        if (target < 0) target = 0;
        if (target > n - 1) target = n - 1;
        dragTo = target;
        for (int i = 0; i < n; i++) {
            TextView r = reorderRows.get(i);
            if (r == dragRow) continue;
            float ty = 0;
            if (dragFrom < target && i > dragFrom && i <= target) ty = -dragStep;
            else if (dragFrom > target && i >= target && i < dragFrom) ty = dragStep;
            r.animate().translationY(ty).setDuration(190)
                    .setInterpolator(new OvershootInterpolator(1.15f)).start();
        }
    }

    void endReorder() {
        final TextView row = dragRow;
        final int from = dragFrom, to = dragTo;
        if (row == null) { dragActive = false; return; }
        dragActive = false;
        float finalTy = (to - from) * (float) dragStep;
        row.animate().translationY(finalTy).setDuration(170)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(new Runnable() {
                    public void run() {
                        if (to != from) {
                            String moved = reorderLabels[from];
                            if (to > from) {
                                for (int i = from; i < to; i++) reorderLabels[i] = reorderLabels[i + 1];
                            } else {
                                for (int i = from; i > to; i--) reorderLabels[i] = reorderLabels[i - 1];
                            }
                            reorderLabels[to] = moved;
                        }
                        dragRow = null;
                        dragFrom = -1; dragTo = -1;
                        buildReorderRows();
                    }
                }).start();
    }

    // ============================================================= 6. 左滑删除 + 撤销
    void buildSwipeDeleteDemo() {
        LinearLayout sec = addSection("06 · 左滑删除与撤销",
                "条目左滑过半自动删除、其余条目平滑补位；底部撤销提示条 5 秒后消失");
        swipeList = new LinearLayout(this);
        swipeList.setOrientation(LinearLayout.VERTICAL);
        LayoutTransition lt = new LayoutTransition();
        lt.enableTransitionType(LayoutTransition.APPEARING);
        lt.enableTransitionType(LayoutTransition.DISAPPEARING);
        lt.enableTransitionType(LayoutTransition.CHANGING);
        lt.setDuration(220);
        swipeList.setLayoutTransition(lt);
        sec.addView(swipeList, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 1; i <= 4; i++) {
            swipeList.addView(makeSwipeSlot("待删除项 " + i), new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        }
    }

    View makeSwipeSlot(final String text) {
        final FrameLayout slot = new FrameLayout(this);
        slot.setBackground(round(Glass.wash(ERR), 0, 14));
        TextView del = tv("删除", 12, ERR, true);
        del.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT);
        dlp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        dlp.rightMargin = dp(16);
        slot.addView(del, dlp);
        final TextView row = tv(text, 13, TXT, false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), 0, dp(14), 0);
        row.setBackground(round(p.light ? 0xFFF6F8FA : 0xFF0D1117, LINE, 14));
        slot.addView(row, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        row.setOnTouchListener(new View.OnTouchListener() {
            float downX = 0, startTx = 0;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        startTx = row.getTranslationX();
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX + startTx;
                        if (dx > 0) dx = 0;
                        row.setTranslationX(dx);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.getParent().requestDisallowInterceptTouchEvent(false);
                        int w = slot.getWidth() > 0 ? slot.getWidth()
                                : getResources().getDisplayMetrics().widthPixels - dp(64);
                        if (row.getTranslationX() < -w * 0.5f) {
                            final int idx = swipeList.indexOfChild(slot);
                            final String name = row.getText().toString();
                            row.animate().translationX(-w).setDuration(180)
                                    .setInterpolator(new DecelerateInterpolator())
                                    .withEndAction(new Runnable() {
                                        public void run() {
                                            swipeList.removeView(slot);
                                            lastDeletedSlot = slot;
                                            lastDeletedIndex = idx;
                                            lastDeletedName = name;
                                            row.setTranslationX(0);
                                            showUndo("已删除：" + name);
                                        }
                                    }).start();
                        } else {
                            row.animate().translationX(0).setDuration(320)
                                    .setInterpolator(new OvershootInterpolator(1.3f)).start();
                        }
                        return true;
                }
                return false;
            }
        });
        return slot;
    }

    void showUndo(String text) {
        if (hideUndo != null) ui.removeCallbacks(hideUndo);
        undoText.setText(text);
        undoBar.setVisibility(View.VISIBLE);
        undoBar.setAlpha(0f);
        undoBar.setTranslationY(dp(60));
        undoBar.animate().alpha(1f).translationY(0).setDuration(220)
                .setInterpolator(new DecelerateInterpolator()).start();
        hideUndo = new Runnable() {
            public void run() {
                undoBar.animate().alpha(0f).translationY(dp(60)).setDuration(220)
                        .withEndAction(new Runnable() {
                            public void run() { undoBar.setVisibility(View.GONE); }
                        }).start();
            }
        };
        ui.postDelayed(hideUndo, 5000);
    }

    void doUndo() {
        if (hideUndo != null) ui.removeCallbacks(hideUndo);
        if (lastDeletedSlot != null && lastDeletedIndex >= 0) {
            if (lastDeletedSlot.getParent() != null)
                ((ViewGroup) lastDeletedSlot.getParent()).removeView(lastDeletedSlot);
            int idx = Math.min(lastDeletedIndex, swipeList.getChildCount());
            swipeList.addView(lastDeletedSlot, idx);
            lastDeletedSlot = null;
            lastDeletedIndex = -1;
        }
        undoBar.animate().alpha(0f).translationY(dp(60)).setDuration(180)
                .withEndAction(new Runnable() {
                    public void run() { undoBar.setVisibility(View.GONE); }
                }).start();
    }

    // ============================================================= 7. 侧滑返回视差
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int action = ev.getActionMasked();
        int w = getResources().getDisplayMetrics().widthPixels;
        if (action == MotionEvent.ACTION_DOWN) {
            edgeTrack = ev.getX() <= dp(30);
            edgeDownX = ev.getX(); edgeDownY = ev.getY();
            edgeLastX = edgeDownX; edgeLastTime = SystemClock.uptimeMillis(); edgeVx = 0;
            edgeActive = false;
        }
        if (edgeTrack) {
            if (action == MotionEvent.ACTION_MOVE) {
                float x = ev.getX(), y = ev.getY();
                long now = SystemClock.uptimeMillis();
                edgeVx = (x - edgeLastX) / Math.max(1f, (float) (now - edgeLastTime)) * 1000f;
                edgeLastX = x; edgeLastTime = now;
                float dx = Math.max(0f, x - edgeDownX);
                if (dx > dp(12) && dx > Math.abs(y - edgeDownY) * 1.1f) {
                    edgeActive = true;
                    contentHolder.setTranslationX(dx);
                    if (prevShot != null) {
                        prevView.setVisibility(View.VISIBLE);
                        prevView.setTranslationX(-w / 3f + dx / 3f);
                    }
                }
                if (edgeActive) return true;
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (edgeActive) {
                    edgeActive = false;
                    float dx = contentHolder.getTranslationX();
                    if (dx > w * 0.32f || edgeVx > 800f) {
                        contentHolder.animate().translationX(w).setDuration(190)
                                .setInterpolator(new DecelerateInterpolator())
                                .withEndAction(new Runnable() {
                                    public void run() { finishAnimated(); }
                                }).start();
                        if (prevShot != null) prevView.animate().translationX(0).setDuration(190).start();
                    } else {
                        contentHolder.animate().translationX(0).setDuration(260)
                                .setInterpolator(new OvershootInterpolator(1.25f)).start();
                        if (prevShot != null) {
                            prevView.animate().translationX(-w / 3f).setDuration(260)
                                    .withEndAction(new Runnable() {
                                        public void run() { prevView.setVisibility(View.GONE); }
                                    }).start();
                        }
                    }
                    edgeTrack = false;
                    return true;
                }
            }
        }
        return super.dispatchTouchEvent(ev);
    }
}
