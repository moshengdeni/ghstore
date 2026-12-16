package cc.ghstore;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Map;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 设置：外观（亮/暗/强调色）、Token、AI 翻译、打赏、缓存。 */
public class SettingsActivity extends Activity implements Dock.Host {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, WARN, ERR, GOLD, DIM, ONACC;
    String sig = "";

    LinearLayout box, root;
    ScrollView sv;
    boolean linksOpen = false;
    boolean modelsOpen = false;
    String loginShown = "";
    static final String[] AI_MODELS = {
            "openai/gpt-4o-mini", "openai/gpt-4.1-mini",
            "meta/Llama-3.3-70B-Instruct", "deepseek-chat", "deepseek-reasoner"
    };

    String modelLabel(String m) {
        return m + (m.startsWith("deepseek") ? "  DeepSeek" : "  GitHub Models");
    }

    void showModelPicker() {
        final String[] items = new String[AI_MODELS.length];
        int checked = -1;
        String cur = Prefs.aiModel(this);
        for (int i = 0; i < AI_MODELS.length; i++) {
            items[i] = modelLabel(AI_MODELS[i]);
            if (AI_MODELS[i].equals(cur)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("选择模型")
                .setSingleChoiceItems(items, checked, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int which) {
                        Prefs.setAiModel(SettingsActivity.this, AI_MODELS[which]);
                        d.dismiss();
                        rebuildKeepScroll();
                    }
                })
                .setNegativeButton("取消", null)
                .show();
    }
    EditText tokenView;
    TextView tokenState, cacheState;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        reloadPalette();
        buildUi();
    }

    public View content() {
        return root;
    }

    void playEnter() {
        int d = Nav.pendingEnterDir;
        if (d != 0) {
            Nav.pendingEnterDir = 0;
            if (root != null) {
                float w = getResources().getDisplayMetrics().widthPixels;
                root.setTranslationX(d * w);
                root.animate().translationX(0).setDuration(200).start();
            }
        }
    }

    void reloadPalette() {
        p = Palette.of(this);
        BG = p.bg;
        CARD = p.card;
        LINE = p.line;
        TXT = p.text;
        SUB = p.sub;
        ACC = p.accent;
        OK = p.ok;
        WARN = p.warn;
        ERR = p.err;
        GOLD = p.gold;
        DIM = p.dim;
        ONACC = p.onAccent;
        sig = Palette.sig(this);
    }

    void rebuildKeepScroll() {
        int y = sv != null ? sv.getScrollY() : 0;
        reloadPalette();
        buildUi();
        Bars.applyIconFlags(this);
        // 亮/暗、毛玻璃、强调色变化后立刻刷新其它已打开页面，不等切过去才刷新
        ThemeSync.refreshOthers(this);
        if (sv != null) {
            final int fy = y;
            // 在布局完成、首帧绘制前恢复滚动位置，避免重建时先闪一下顶部
            sv.getViewTreeObserver().addOnPreDrawListener(
                    new android.view.ViewTreeObserver.OnPreDrawListener() {
                        public boolean onPreDraw() {
                            sv.getViewTreeObserver().removeOnPreDrawListener(this);
                            sv.scrollTo(0, fy);
                            return true;
                        }
                    });
        }
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    Drawable round(int fill, int stroke, int radius) {
        return Glass.make(this, fill, stroke, radius, false);
    }

    Drawable cardBg() {
        return Glass.make(this, CARD, LINE, 18, true);
    }

    Drawable pill(int fill, int stroke) {
        return Glass.make(this, fill, stroke, 20, false);
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setPadding(dp(16), dp(14), dp(16), dp(6));
        TextView title = tv("我的", 19, TXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(title, tlp);
        root.addView(top);

        sv = new ScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(4), dp(16), dp(104));
        sv.addView(box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        FrameLayout contentWrap = new FrameLayout(this);
        contentWrap.addView(sv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(contentWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        FrameLayout shell = new FrameLayout(this);
        shell.setBackground(Glass.bg(this));
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        Dock.overlay(shell, this, Dock.SETTINGS);
        setContentView(shell);
        Bars.full(this, shell);

        // ---------- GitHub 账号（整张卡片可点击） ----------
        LinearLayout accCard = card();
        accCard.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Nav.enterForward = true;
                Nav.pendingEnterDir = 1;
                startActivity(new Intent(SettingsActivity.this, LoginActivity.class));
                overridePendingTransition(0, 0);
            }
        });
        PressFx.attach(accCard);
        boolean logged = Prefs.loggedIn(this);
        TextView accBadge = header(accCard, "GitHub 账号", logged ? "已登录" : "未登录");
        if (accBadge != null) {
            accBadge.setTextColor(((logged ? OK : ERR) & 0x00FFFFFF) | 0xB3000000);
        }
        accCard.addView(row("账号", logged ? "@" + Prefs.ghUser(this) + "  ›" : "登录 GitHub  ›"));
        accCard.addView(note("点此登录或管理账号；登录后收藏与 GitHub 星标同步，可在 Issue 下评论。"));

        // ---------- 外观 ----------
        LinearLayout look = card();
        header(look, "外观", "");
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setPadding(0, dp(4), 0, dp(10));
        addChoice(modeRow, "亮色模式", Prefs.themeMode(this) == 0, new Runnable() {
            public void run() {
                Prefs.setThemeMode(SettingsActivity.this, 0);
                rebuildKeepScroll();
            }
        });
        addChoice(modeRow, "暗色模式", Prefs.themeMode(this) == 1, new Runnable() {
            public void run() {
                Prefs.setThemeMode(SettingsActivity.this, 1);
                rebuildKeepScroll();
            }
        });
        look.addView(modeRow);
        look.addView(toggleRow("毛玻璃", Prefs.frosted(this), new Runnable() {
            public void run() {
                Prefs.setFrosted(SettingsActivity.this, !Prefs.frosted(SettingsActivity.this));
                rebuildKeepScroll();
            }
        }));
        look.addView(tv("主题颜色", 12, SUB, false));
        LinearLayout colors = new LinearLayout(this);
        colors.setOrientation(LinearLayout.HORIZONTAL);
        colors.setPadding(0, dp(8), 0, dp(10));
        int curAccent = Prefs.accentColor(this);
        for (int i = 0; i < Palette.ACCENTS.length; i++) {
            final int color = Palette.ACCENTS[i];
            final boolean on = color == curAccent;
            TextView dot = tv(on ? "●" : "○", 20, color, false);
            dot.setPadding(dp(4), 0, dp(4), 0);
            dot.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Prefs.setAccentColor(SettingsActivity.this, color);
                    rebuildKeepScroll();
                }
            });
            colors.addView(dot);
        }
        look.addView(colors);

        // ---------- 开屏动画（独立卡片显示） ----------
        LinearLayout splashCard = card();
        final LinearLayout[] splashRef = new LinearLayout[1];
        LinearLayout splashToggle = toggleRow("开屏动画", Prefs.splashOn(this), new Runnable() {
            public void run() {
                boolean now = !Prefs.splashOn(SettingsActivity.this);
                Prefs.setSplashOn(SettingsActivity.this, now);
                setToggle(splashRef[0], now);
            }
        });
        splashRef[0] = splashToggle;
        splashCard.addView(splashToggle);

        // ---------- Token ----------
        LinearLayout tokenCard = card();
        header(tokenCard, "GitHub Token", "可选");
        TextView d = tv("匿名访问每小时 60 次请求，搜多了会提示配额用尽。填一个只读 Token 可提到 5000 次/小时；AI 翻译也复用这个 Token。需要收藏同步和评论请到页面底部“GitHub 账号”登录。",
                11, SUB, false);
        d.setPadding(0, dp(2), 0, dp(10));
        tokenCard.addView(d);

        tokenView = new EditText(this);
        tokenView.setHint("ghp_... 或 github_pat_...");
        tokenView.setHintTextColor(DIM);
        tokenView.setTextColor(TXT);
        tokenView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tokenView.setSingleLine(true);
        tokenView.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        tokenView.setPadding(dp(12), dp(11), dp(12), dp(11));
        tokenView.setBackground(round(BG, LINE, 12));
        tokenView.setText(Prefs.token(this));
        tokenCard.addView(tokenView);

        LinearLayout trow = new LinearLayout(this);
        trow.setOrientation(LinearLayout.HORIZONTAL);
        trow.setGravity(Gravity.CENTER_VERTICAL);
        trow.setPadding(0, dp(10), 0, 0);

        TextView saveBtn = tv("保存 Token", 13, ONACC, true);
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        saveBtn.setBackground(round(ACC, 0, 12));
        saveBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String oldTok = Prefs.token(SettingsActivity.this);
                Prefs.setToken(SettingsActivity.this, tokenView.getText().toString());
                if (!oldTok.equals(Prefs.token(SettingsActivity.this))) Prefs.setGhUser(SettingsActivity.this, "");
                Net.token = Prefs.token(SettingsActivity.this);
                Net.setApiIdx(0);
                Prefs.setApiIdx(SettingsActivity.this, 0);
                refreshTokenState();
                toast(Net.token.length() > 10 ? "Token 已保存" : "已清空 Token");
            }
        });
        trow.addView(saveBtn);

        TextView clear = tv("清除", 13, SUB, false);
        clear.setGravity(Gravity.CENTER);
        clear.setPadding(dp(16), dp(10), dp(16), dp(10));
        clear.setBackground(round(0x00000000, LINE, 12));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.leftMargin = dp(8);
        trow.addView(clear, clp);
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                tokenView.setText("");
                Prefs.setToken(SettingsActivity.this, "");
                Prefs.setGhUser(SettingsActivity.this, "");
                Net.token = "";
                refreshTokenState();
                toast("已清除 Token");
            }
        });

        tokenState = tv("", 11, DIM, false);
        tokenState.setPadding(dp(4), 0, 0, 0);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(6);
        trow.addView(tokenState, slp);
        tokenCard.addView(trow);
        refreshTokenState();

        // ---------- AI 翻译 ----------
        LinearLayout ai = card();
        header(ai, "AI 翻译", "花费 Token");
        final boolean aiOn = Prefs.aiTranslate(this);
        final LinearLayout[] aiRef = new LinearLayout[1];
        LinearLayout aiToggle = toggleRow("开启 AI 翻译", aiOn, new Runnable() {
            public void run() {
                boolean now = !Prefs.aiTranslate(SettingsActivity.this);
                if (now && Prefs.token(SettingsActivity.this).length() < 11
                        && Prefs.deepseekKey(SettingsActivity.this).length() < 11) {
                    toast("先填好 GitHub Token 或 DeepSeek API Key");
                    return;
                }
                Prefs.setAiTranslate(SettingsActivity.this, now);
                setToggle(aiRef[0], now);
            }
        });
        aiRef[0] = aiToggle;
        ai.addView(aiToggle);

        // DeepSeek Key 区块：按所选模型即时显隐，不做整页重建
        final String curModel = Prefs.aiModel(this);
        final LinearLayout dsWrap = new LinearLayout(this);
        dsWrap.setOrientation(LinearLayout.VERTICAL);
        dsWrap.setVisibility(curModel.startsWith("deepseek") ? View.VISIBLE : View.GONE);
        dsWrap.addView(tv("DeepSeek API Key", 12, SUB, false));
        final EditText dsKey = new EditText(this);
        dsKey.setHint("sk-...");
        dsKey.setHintTextColor(DIM);
        dsKey.setTextColor(TXT);
        dsKey.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        dsKey.setSingleLine(true);
        dsKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        dsKey.setPadding(dp(12), dp(9), dp(12), dp(9));
        dsKey.setBackground(round(BG, LINE, 12));
        dsKey.setText(Prefs.deepseekKey(this));
        LinearLayout.LayoutParams dslp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dslp.topMargin = dp(6);
        dsWrap.addView(dsKey, dslp);
        LinearLayout dsRow = new LinearLayout(this);
        dsRow.setOrientation(LinearLayout.HORIZONTAL);
        dsRow.setGravity(Gravity.CENTER_VERTICAL);
        dsRow.setPadding(0, dp(6), 0, dp(2));
        TextView dsSave = tv("保存 Key", 12, ONACC, true);
        dsSave.setPadding(dp(14), dp(7), dp(14), dp(7));
        dsSave.setBackground(round(ACC, 0, 12));
        dsSave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.setDeepseekKey(SettingsActivity.this, dsKey.getText().toString());
                toast(Prefs.deepseekKey(SettingsActivity.this).length() > 10
                        ? "DeepSeek Key 已保存" : "已清空 DeepSeek Key");
            }
        });
        dsRow.addView(dsSave);
        dsWrap.addView(dsRow);

        // 模型选择：折叠列表（和充值入口一样，默认收起）
        final int foldColor = Prefs.light(this) ? TXT : 0xFFFFFFFF;
        final TextView modelHeader = tv("模型：" + modelLabel(curModel) + "  " + (modelsOpen ? "▾" : "▸"), 12, foldColor, false);
        modelHeader.setPadding(0, dp(8), 0, dp(4));
        final LinearLayout modelList = new LinearLayout(this);
        modelList.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < AI_MODELS.length; i++) {
            final String m = AI_MODELS[i];
            LinearLayout mrow = row(modelLabel(m), m.equals(curModel) ? "● 已选" : "○");
            mrow.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (m.equals(Prefs.aiModel(SettingsActivity.this))) return;
                    Prefs.setAiModel(SettingsActivity.this, m);
                    modelsOpen = false;
                    modelList.setVisibility(View.GONE);
                    modelHeader.setText("模型：" + modelLabel(m) + "  ▸");
                    for (int j = 0; j < modelList.getChildCount(); j++) {
                        View rv = modelList.getChildAt(j);
                        if (rv instanceof LinearLayout && ((LinearLayout) rv).getChildCount() > 1) {
                            TextView val = (TextView) ((LinearLayout) rv).getChildAt(1);
                            val.setText(AI_MODELS[j].equals(m) ? "● 已选" : "○");
                        }
                    }
                    dsWrap.setVisibility(m.startsWith("deepseek") ? View.VISIBLE : View.GONE);
                }
            });
            modelList.addView(mrow);
        }
        modelList.setVisibility(modelsOpen ? View.VISIBLE : View.GONE);
        modelHeader.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                modelsOpen = !modelsOpen;
                modelList.setVisibility(modelsOpen ? View.VISIBLE : View.GONE);
                modelHeader.setText("模型：" + modelLabel(Prefs.aiModel(SettingsActivity.this))
                        + "  " + (modelsOpen ? "▾" : "▸"));
            }
        });
        ai.addView(modelHeader);
        ai.addView(modelList);

        // 充值入口：默认折叠
        final LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.VERTICAL);
        links.setPadding(0, dp(2), 0, 0);
        addLink(links, "GitHub Models", "https://github.com/features/models");
        addLink(links, "GitHub Token 页面", "https://github.com/settings/tokens");
        addLink(links, "OpenAI 充值", "https://platform.openai.com/settings/organization/billing/overview");
        addLink(links, "DeepSeek API Key 页面", "https://platform.deepseek.com/api_keys");
        addLink(links, "DeepSeek 充值", "https://platform.deepseek.com/top_up");
        addLink(links, "通义千问（阿里云百炼）", "https://bailian.console.aliyun.com/");
        addLink(links, "智谱清言（BigModel）", "https://open.bigmodel.cn/usercenter/apikeys");
        addLink(links, "Moonshot / Kimi", "https://platform.moonshot.cn/console/account");
        addLink(links, "硅基流动（SiliconFlow）", "https://cloud.siliconflow.cn/account/ak");
        final TextView lk = tv("Token 充值 / 获取官网  " + (linksOpen ? "▾" : "▸"), 12, foldColor, false);
        lk.setPadding(0, dp(8), 0, dp(4));
        lk.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                linksOpen = !linksOpen;
                links.setVisibility(linksOpen ? View.VISIBLE : View.GONE);
                lk.setText("Token 充值 / 获取官网  " + (linksOpen ? "▾" : "▸"));
            }
        });
        links.setVisibility(linksOpen ? View.VISIBLE : View.GONE);
        ai.addView(lk);
        ai.addView(links);
        ai.addView(dsWrap);
        ai.addView(note("实测约 1,350 tokens/项目 ≈ ¥0.0035（按 gpt-4o-mini / deepseek-chat 估算），AI 失败自动回退免费翻译。"));

        // ---------- 打赏 ----------
        LinearLayout donate = card();
        header(donate, "打赏", "");
        LinearLayout dr = row("打赏作者", "进去看看 ›");
        dr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Nav.enterForward = true;
                Nav.pendingEnterDir = 1;
                startActivity(new android.content.Intent(SettingsActivity.this, DonateActivity.class));
                overridePendingTransition(0, 0);
            }
        });
        donate.addView(dr);

        // ---------- 缓存 ----------
        LinearLayout cacheCard = card();
        header(cacheCard, "缓存", "");
        LinearLayout crow = new LinearLayout(this);
        crow.setOrientation(LinearLayout.HORIZONTAL);
        crow.setGravity(Gravity.CENTER_VERTICAL);
        cacheState = tv("", 12, SUB, false);
        crow.addView(cacheState, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView clr = tv("清空缓存", 12, 0xFFFFFFFF, true);
        clr.setPadding(dp(14), dp(9), dp(14), dp(9));
        clr.setBackground(round(0xFF30363D, 0, 12));
        clr.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                clearCache();
                refreshCacheState();
                toast("缓存已清空");
            }
        });
        crow.addView(clr);
        cacheCard.addView(crow);
        refreshCacheState();

        // ---------- 关于 ----------
        LinearLayout aboutCard = card();
        header(aboutCard, "关于", "");
        String verName = "7.4";
        try {
            verName = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignore) {
        }
        aboutCard.addView(row("版本", verName));
        final LinearLayout upRow = new LinearLayout(this);
        upRow.setOrientation(LinearLayout.HORIZONTAL);
        upRow.setGravity(Gravity.CENTER_VERTICAL);
        upRow.setPadding(0, dp(9), 0, dp(9));
        upRow.addView(tv("检查更新", 12, TXT, false), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final FrameLayout upRight = new FrameLayout(this);
        final TextView updateVal = tv("当前 " + verName + "  ›", 12, SUB, false);
        updateVal.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        upRight.addView(updateVal, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.END | Gravity.CENTER_VERTICAL));
        final android.widget.ProgressBar updateSpin = new android.widget.ProgressBar(
                this, null, android.R.attr.progressBarStyleSmall);
        updateSpin.setIndeterminate(true);
        try {
            updateSpin.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ACC));
        } catch (Exception ignore) {
        }
        float density = getResources().getDisplayMetrics().density;
        int spinSize = (int) (18 * density);
        FrameLayout.LayoutParams spinLp = new FrameLayout.LayoutParams(spinSize, spinSize,
                Gravity.END | Gravity.CENTER_VERTICAL);
        upRight.addView(updateSpin, spinLp);
        updateSpin.setVisibility(View.GONE);
        upRow.addView(upRight);
        upRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (updateSpin.getVisibility() == View.VISIBLE) return;
                updateVal.setVisibility(View.INVISIBLE);
                updateSpin.setVisibility(View.VISIBLE);
                final long startMs = android.os.SystemClock.uptimeMillis();
                final android.os.Handler uiHandler = new android.os.Handler(android.os.Looper.getMainLooper());
                boolean accepted = UpdateChecker.checkManual(SettingsActivity.this, new Runnable() {
                    public void run() {
                        // 加载动画至少展示 3 秒，即使检查结果更早返回
                        long elapsed = android.os.SystemClock.uptimeMillis() - startMs;
                        long remain = 3000L - elapsed;
                        Runnable showDone = new Runnable() {
                            public void run() {
                                if (isFinishing() || isDestroyed()) return;
                                updateSpin.setVisibility(View.GONE);
                                updateVal.setVisibility(View.VISIBLE);
                            }
                        };
                        if (remain > 0) uiHandler.postDelayed(showDone, remain);
                        else showDone.run();
                    }
                });
                if (!accepted) {
                    // 已有请求在途：恢复按钮显示，不重复提交
                    updateSpin.setVisibility(View.GONE);
                    updateVal.setVisibility(View.VISIBLE);
                }
            }
        });
        PressFx.attach(upRow);
        aboutCard.addView(upRow);
        LinearLayout repoRow = row("开源仓库", "moshengdeni/ghstore  ›");
        repoRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openUrl("https://github.com/moshengdeni/ghstore"); }
        });
        aboutCard.addView(repoRow);
        LinearLayout issueRow = row("问题反馈", "GitHub Issues  ›");
        issueRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openUrl("https://github.com/moshengdeni/ghstore/issues"); }
        });
        aboutCard.addView(issueRow);
        aboutCard.addView(row("开发者", "jjm"));
        aboutCard.addView(row("数据来源", "GitHub REST API"));
        aboutCard.addView(row("翻译", "Google / MyMemory / GitHub Models"));
        aboutCard.addView(note("本应用为非官方客户端，与 GitHub 无关；项目信息与文件来自 GitHub 公开接口。AI 翻译内容由第三方模型生成，使用前需自备 Token 或 API Key，并按服务商规则计费。"));

        loginShown = Prefs.ghUser(this);
    }

    // ---- 小部件 ----

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(12), dp(16), dp(12));
        c.setBackground(cardBg());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        box.addView(c, lp);
        return c;
    }

    TextView header(LinearLayout parent, String title, String badge) {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(tv(title, 14, TXT, true), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView found = null;
        if (!badge.isEmpty()) {
            TextView b = tv(badge, 10, DIM, false);
            b.setPadding(dp(8), dp(2), dp(8), dp(2));
            b.setBackground(pill(CARD, LINE));
            h.addView(b);
            found = b;
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(6);
        parent.addView(h, lp);
        return found;
    }

    void setToggle(LinearLayout row, boolean on) {
        if (row == null || row.getChildCount() < 2) return;
        TextView sw = (TextView) row.getChildAt(1);
        sw.setText(on ? "开" : "关");
        sw.setTextColor(on ? ONACC : SUB);
        sw.setBackground(on ? pill(ACC, 0) : pill(CARD, LINE));
    }

    void addChoice(LinearLayout row, String label, boolean on, final Runnable click) {
        TextView c = tv(label, 13, on ? ONACC : SUB, on);
        c.setGravity(Gravity.CENTER);
        c.setPadding(dp(14), dp(8), dp(14), dp(8));
        c.setBackground(on ? pill(ACC, 0) : pill(CARD, LINE));
        PressFx.attach(c);
        c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                click.run();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        row.addView(c, lp);
    }

    LinearLayout toggleRow(String label, boolean on, final Runnable click) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(10), 0, dp(10));
        r.addView(tv(label, 13, TXT, false), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView sw = tv(on ? "开" : "关", 12, on ? ONACC : SUB, true);
        sw.setPadding(dp(16), dp(6), dp(16), dp(6));
        sw.setBackground(on ? pill(ACC, 0) : pill(CARD, LINE));
        PressFx.attach(sw);
        r.addView(sw);
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                click.run();
            }
        });
        return r;
    }

    TextView note(String s) {
        TextView t = tv(s, 11, DIM, false);
        t.setLineSpacing(dp(2), 1f);
        t.setPadding(0, dp(6), 0, dp(6));
        return t;
    }

    LinearLayout choiceRow(String label, boolean on, final Runnable click, int idx) {
        LinearLayout r = row(label, on ? "● 已选" : "○");
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                click.run();
            }
        });
        return r;
    }

    void addLink(LinearLayout parent, String label, final String url) {
        LinearLayout r = row(label, "去官网 ↗");
        r.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                } catch (Exception e) {
                    toast("无法打开浏览器");
                }
            }
        });
        parent.addView(r);
    }

    LinearLayout row(String k, String v) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(9), 0, dp(9));
        r.addView(tv(k, 12, TXT, false), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(tv(v, 12, SUB, false));
        return r;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sig.equals(Palette.sig(this))) {
            rebuildKeepScroll();
        } else if (!loginShown.equals(Prefs.ghUser(this))) {
            rebuildKeepScroll();
        }
        playEnter();
    }

    void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception e) {
            toast("打开浏览器失败");
        }
    }

    void refreshTokenState() {
        String t = Prefs.token(this);
        if (t.length() > 10) {
            tokenState.setText("已设置  5000 次/小时");
            tokenState.setTextColor(OK);
        } else {
            tokenState.setText("未设置  60 次/小时");
            tokenState.setTextColor(DIM);
        }
    }

    void refreshCacheState() {
        try {
            SharedPreferences sp = getSharedPreferences("ghstore", MODE_PRIVATE);
            Map<String, ?> all = sp.getAll();
            int n = 0;
            for (String k : all.keySet()) {
                if (k.startsWith("c:") || k.startsWith("rc2:") || k.startsWith("rj:")
                        || k.startsWith("tr_") || k.equals("sj")) n++;
            }
            int dc = DiskCache.count(this);
            long sz = DiskCache.size(this);
            int total = n + dc;
            cacheState.setText(total == 0 ? "没有缓存数据"
                    : "已缓存 " + total + " 项（详情 / 列表 / 搜索 / 翻译）  " + (sz / 1024) + " KB");
        } catch (Exception e) {
            cacheState.setText("—");
        }
    }

    void clearCache() {
        try {
            SharedPreferences sp = getSharedPreferences("ghstore", MODE_PRIVATE);
            Map<String, ?> all = sp.getAll();
            SharedPreferences.Editor e = sp.edit();
            for (String k : all.keySet()) {
                if (k.startsWith("c:") || k.startsWith("t:") || k.startsWith("rc2:")
                        || k.startsWith("rt2:") || k.startsWith("tr_") || k.startsWith("rj_")
                        || k.startsWith("rd_") || k.startsWith("dcv_") || k.startsWith("dcd_")
                        || k.equals("sj") || k.equals("sd") || k.equals("pfd_set")
                        || k.equals("rank_json") || k.equals("rank_date")) {
                    e.remove(k);
                }
            }
            e.apply();
            DiskCache.clear(this);
        } catch (Exception ignore) {
        }
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    boolean leaving = false;

    public void finish() {
        View c = content();
        if (leaving || c == null || c.getWidth() == 0) {
            doFinish();
            return;
        }
        leaving = true;
        int ret = Nav.enterForward ? -1 : 1;
        Nav.pendingEnterDir = ret;
        float w = c.getWidth();
        c.animate().translationX(-ret * w).setDuration(180).withEndAction(new Runnable() {
            public void run() {
                doFinish();
            }
        }).start();
    }

    void doFinish() {
        super.finish();
        overridePendingTransition(0, 0);
    }
}
