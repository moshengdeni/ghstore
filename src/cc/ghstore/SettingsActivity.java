package cc.ghstore;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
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
    boolean bgOpen = false;
    int shownMessageUnread = -1;
    boolean animateInstFold = false;
    String pendingBgKey = "";
    static final int REQ_BG_IMAGE = 7912;
    String loginShown = "";
    TextView deviceCodeView;
    TextView deviceCopyBtn;
    static final String[] AI_MODELS = {
            "openai/gpt-4o-mini", "openai/gpt-4.1-mini",
            "meta/Llama-3.3-70B-Instruct", "deepseek-chat", "deepseek-reasoner", "custom"
    };

    String modelLabel(String m) {
        if ("custom".equals(m)) return "自定义供应商（OpenAI 兼容）";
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
        Net.token = Prefs.token(this);
        reloadPalette();
        buildUi();
    }

    public View content() {
        return root;
    }

    void playEnter() {
        if (Dock.isEmbedded(this)) { if (root != null) { root.animate().cancel(); root.setTranslationX(0f); root.setAlpha(1f); } return; }
        int d = Nav.pendingEnterDir;
        boolean full = Nav.pendingFullSlide;
        Nav.pendingEnterDir = 0;
        Nav.pendingFullSlide = false;
        if (root == null) return;
        if (!full || d == 0) {
            root.animate().cancel();
            root.setTranslationX(0f);
            root.setAlpha(1f);
            return;
        }
        float w = getResources().getDisplayMetrics().widthPixels;
        Nav.enter(root, d * w);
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
        if (!Dock.isEmbedded(this)) Bars.applyIconFlags(this);
        // 亮/暗、强调色或背景变化后立刻刷新其它已打开页面，不等切过去才刷新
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
        root.setBackground(Dock.isEmbedded(this) ? null : Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setPadding(dp(16), dp(14), dp(16), dp(6));
        TextView title = tv("我的", 19, TXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(title, tlp);
        root.addView(top);

        sv = new NoScrollView(this);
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
        shell.setBackgroundColor(0x00000000);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (!Dock.isEmbedded(this)) Dock.overlay(shell, this, Dock.SETTINGS);
        setContentView(shell);
        if (Dock.isEmbedded(this)) Bars.embedded(this); else Bars.full(this, root);
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED && !Prefs.notifAsked(this)) {
            Prefs.setNotifAsked(this, true);
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 9101);
        }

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

        // ---------- 通知（独立卡片，仅红色气泡提醒） ----------
        LinearLayout notifyCard = card();
        int unread = Prefs.messageUnread(this);
        shownMessageUnread = unread;
        LinearLayout notifyRow = new LinearLayout(this);
        notifyRow.setOrientation(LinearLayout.HORIZONTAL);
        notifyRow.setGravity(Gravity.CENTER_VERTICAL);
        notifyRow.setPadding(0, dp(4), 0, dp(4));
        notifyRow.addView(tv("通知", 14, TXT, true), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (unread > 0) {
            TextView bubble = tv(unread > 99 ? "99+" : String.valueOf(unread), 10, 0xFFFFFFFF, true);
            bubble.setGravity(Gravity.CENTER);
            bubble.setMinWidth(dp(20));
            bubble.setMinHeight(dp(20));
            bubble.setPadding(dp(6), 0, dp(6), 0);
            bubble.setBackground(Glass.make(this, 0xFFF85149, 0, 999, false));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp.rightMargin = dp(6);
            notifyRow.addView(bubble, blp);
        }
        notifyRow.addView(tv("›", 15, p.dim, false));
        notifyCard.addView(notifyRow);
        notifyCard.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                MessageNotifier.markAllReadAsync(SettingsActivity.this);
                Class<?> target = (Backend.isAdmin(SettingsActivity.this) && Backend.canEnterAdmin(SettingsActivity.this))
                        ? AdminRepliesActivity.class : MessagesActivity.class;
                startActivity(new Intent(SettingsActivity.this, target));
                overridePendingTransition(0, 0);
            }
        });
        PressFx.attach(notifyCard);

        // ---------- 管理员入口：仅管理员登录后显示 ----------
        if (Backend.isAdmin(this) && Backend.canEnterAdmin(this)) {
            LinearLayout adminCard = card();
            header(adminCard, "管理后台", "");
            LinearLayout adminEntry = row("进入后台", "›");
            adminCard.addView(adminEntry);
            adminCard.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    startActivity(new Intent(SettingsActivity.this, StatsActivity.class));
                    overridePendingTransition(0, 0);
                }
            });
            PressFx.attach(adminCard);
        }

        // ---------- 已安装项目（独立卡片，仅手动选择；默认折叠识别结果） ----------
        LinearLayout installedCard = card();
        header(installedCard, "检测项目更新", "");
        instStatus = tv("", 12, SUB, false);
        instStatus.setPadding(0, dp(4), 0, dp(4));
        installedCard.addView(instStatus);

        instProgress = new android.widget.ProgressBar(this, null,
                android.R.attr.progressBarStyleHorizontal);
        instProgress.setMax(100);
        instProgress.setProgress(0);
        try {
            instProgress.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC));
            instProgress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(LINE));
        } catch (Exception ignore) {
        }
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(4));
        plp.topMargin = dp(Design.SPACE_4);
        plp.bottomMargin = dp(Design.SPACE_4);
        instProgress.setVisibility(View.GONE);
        installedCard.addView(instProgress, plp);

        LinearLayout instModeRow = new LinearLayout(this);
        instModeRow.setOrientation(LinearLayout.HORIZONTAL);
        instModeRow.setPadding(0, dp(Design.SPACE_8), 0, dp(Design.SPACE_4));
        TextView autoBtn = tv("自动选择", 12, ACC, true);
        autoBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        autoBtn.setBackground(pill(CARD, LINE));
        autoBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startInstalledScan();
            }
        });
        PressFx.attach(autoBtn);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.rightMargin = dp(Design.SPACE_8);
        instModeRow.addView(autoBtn, alp);
        TextView manualBtn = tv("手动选择", 12, ACC, true);
        manualBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        manualBtn.setBackground(pill(CARD, LINE));
        manualBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivityForResult(new Intent(SettingsActivity.this, InstalledPickActivity.class),
                        REQ_INSTALLED_PICK);
                overridePendingTransition(0, 0);
            }
        });
        PressFx.attach(manualBtn);
        instModeRow.addView(manualBtn);
        updateAllBtn = tv("更新全部", 12, p.onAccent, true);
        updateAllBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        updateAllBtn.setBackground(pill(ACC, 0));
        updateAllBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams ualp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ualp.leftMargin = dp(8);
        updateAllBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { startUpdateAll(); }
        });
        PressFx.attach(updateAllBtn);
        instModeRow.addView(updateAllBtn, ualp);
        installedCard.addView(instModeRow);

        instListBox = new LinearLayout(this);
        instListBox.setOrientation(LinearLayout.VERTICAL);
        instListBox.setVisibility(View.GONE); // 识别结果默认折叠
        installedCard.addView(instListBox);

        instToggle = tv("展开全部识别结果  ▾", 12, ACC, true);
        instToggle.setGravity(Gravity.CENTER);
        instToggle.setPadding(dp(14), dp(8), dp(14), dp(8));
        instToggle.setBackground(pill(Glass.wash(ACC), 0));
        instToggle.setVisibility(View.GONE);
        instToggle.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                instExpanded = !instExpanded;
                if (!instExpanded) {
                    instShowAllUpdates = false;
                    instShowUnmatched = false;
                    instShowFound = true;
                }
                sortEnsureSelected();
                animateInstFold = true;
                if (instCache != null) renderInstalled(instCache, 0, 0);
                else if (instListBox != null) {
                    UiAnim.toggle(instListBox, instExpanded);
                    animateInstFold = false;
                }
            }
        });
        PressFx.attach(instToggle);
        LinearLayout.LayoutParams itlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        itlp.topMargin = dp(Design.SPACE_8);
        itlp.gravity = Gravity.CENTER_HORIZONTAL;
        installedCard.addView(instToggle, itlp);
        instAllUpdatesBtn = tv("只看有更新", 12, SUB, true);
        instAllUpdatesBtn.setGravity(Gravity.CENTER);
        instAllUpdatesBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        instAllUpdatesBtn.setBackground(pill(CARD, LINE));
        instAllUpdatesBtn.setVisibility(View.GONE);
        instAllUpdatesBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                instShowAllUpdates = !instShowAllUpdates;
                instExpanded = true;
                instShowFound = true;
                instShowUnmatched = false;
                if (instCache != null) renderInstalled(instCache, 0, 0);
            }
        });
        PressFx.attach(instAllUpdatesBtn);
        LinearLayout.LayoutParams ialp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ialp.topMargin = dp(Design.SPACE_8);
        ialp.gravity = Gravity.CENTER_HORIZONTAL;
        installedCard.addView(instAllUpdatesBtn, ialp);

        if (instCache == null) {
            instCache = loadInstCache();
            instCacheAt = Prefs.instCacheAt(this);
        }
        if (instCache != null) {
            renderInstalled(instCache, 0, 0);
        } else {
            instStatus.setText("点击「手动选择」勾选应用开始识别");
        }


        // ---------- 外观 ----------
        LinearLayout look = card();
        header(look, "外观", "");
        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        modeRow.setPadding(0, dp(Design.SPACE_4), 0, dp(Design.SPACE_8));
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
        LinearLayout bgRow = row("自定义背景", bgOpen ? "收起" : "展开");
        final TextView bgState = bgRow.getChildCount() > 1 && bgRow.getChildAt(1) instanceof TextView
                ? (TextView) bgRow.getChildAt(1) : null;
        final LinearLayout bgPanel = buildBgPanel();
        bgPanel.setVisibility(bgOpen ? View.VISIBLE : View.GONE);
        bgRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                bgOpen = !bgOpen;
                UiAnim.toggle(bgPanel, bgOpen);
                if (bgState != null) bgState.setText(bgOpen ? "收起" : "展开");
            }
        });
        look.addView(bgRow);
        look.addView(bgPanel);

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
        header(tokenCard, "GitHub Token", "");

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
                boolean customReady = "custom".equals(Prefs.aiModel(SettingsActivity.this))
                        && !Prefs.customAiBase(SettingsActivity.this).isEmpty()
                        && !Prefs.customAiModel(SettingsActivity.this).isEmpty()
                        && Prefs.customAiKey(SettingsActivity.this).length() > 3;
                if (now && Prefs.token(SettingsActivity.this).length() < 11
                        && Prefs.deepseekKey(SettingsActivity.this).length() < 11 && !customReady) {
                    toast("先填好 GitHub Token、DeepSeek Key 或自定义供应商配置");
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

        // 自定义供应商：OpenAI 兼容接口（接口地址 + 模型名 + API Key）
        final LinearLayout customWrap = new LinearLayout(this);
        customWrap.setOrientation(LinearLayout.VERTICAL);
        customWrap.setVisibility("custom".equals(curModel) ? View.VISIBLE : View.GONE);
        customWrap.addView(tv("自定义供应商（OpenAI 兼容）", 12, SUB, false));
        final EditText customBase = new EditText(this);
        customBase.setHint("接口地址，如 https://api.example.com/v1");
        customBase.setHintTextColor(DIM);
        customBase.setTextColor(TXT);
        customBase.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        customBase.setSingleLine(true);
        customBase.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        customBase.setPadding(dp(12), dp(9), dp(12), dp(9));
        customBase.setBackground(round(BG, LINE, 12));
        customBase.setText(Prefs.customAiBase(this));
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cblp.topMargin = dp(6);
        customWrap.addView(customBase, cblp);
        final EditText customModel = new EditText(this);
        customModel.setHint("模型名称，如 Qwen/Qwen2.5-72B-Instruct");
        customModel.setHintTextColor(DIM);
        customModel.setTextColor(TXT);
        customModel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        customModel.setSingleLine(true);
        customModel.setPadding(dp(12), dp(9), dp(12), dp(9));
        customModel.setBackground(round(BG, LINE, 12));
        customModel.setText(Prefs.customAiModel(this));
        LinearLayout.LayoutParams cmlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cmlp.topMargin = dp(6);
        customWrap.addView(customModel, cmlp);
        final EditText customKey = new EditText(this);
        customKey.setHint("API Key");
        customKey.setHintTextColor(DIM);
        customKey.setTextColor(TXT);
        customKey.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        customKey.setSingleLine(true);
        customKey.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        customKey.setPadding(dp(12), dp(9), dp(12), dp(9));
        customKey.setBackground(round(BG, LINE, 12));
        customKey.setText(Prefs.customAiKey(this));
        LinearLayout.LayoutParams cklp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cklp.topMargin = dp(6);
        customWrap.addView(customKey, cklp);
        TextView customSave = tv("保存供应商配置", 12, ONACC, true);
        customSave.setPadding(dp(14), dp(7), dp(14), dp(7));
        customSave.setBackground(round(ACC, 0, 12));
        customSave.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Prefs.setCustomAiBase(SettingsActivity.this, customBase.getText().toString());
                Prefs.setCustomAiModel(SettingsActivity.this, customModel.getText().toString());
                Prefs.setCustomAiKey(SettingsActivity.this, customKey.getText().toString());
                toast("自定义供应商配置已保存");
            }
        });
        LinearLayout customRow = new LinearLayout(this);
        customRow.setOrientation(LinearLayout.HORIZONTAL);
        customRow.setPadding(0, dp(6), 0, dp(2));
        customRow.addView(customSave);
        customWrap.addView(customRow);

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
                    UiAnim.toggle(modelList, false);
                    modelHeader.setText("模型：" + modelLabel(m) + "  ▸");
                    for (int j = 0; j < modelList.getChildCount(); j++) {
                        View rv = modelList.getChildAt(j);
                        if (rv instanceof LinearLayout && ((LinearLayout) rv).getChildCount() > 1) {
                            TextView val = (TextView) ((LinearLayout) rv).getChildAt(1);
                            val.setText(AI_MODELS[j].equals(m) ? "● 已选" : "○");
                        }
                    }
                    UiAnim.toggle(dsWrap, m.startsWith("deepseek"));
                    UiAnim.toggle(customWrap, "custom".equals(m));
                }
            });
            modelList.addView(mrow);
        }
        modelList.setVisibility(modelsOpen ? View.VISIBLE : View.GONE);
        modelHeader.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                modelsOpen = !modelsOpen;
                UiAnim.toggle(modelList, modelsOpen);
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
                UiAnim.toggle(links, linksOpen);
                lk.setText("Token 充值 / 获取官网  " + (linksOpen ? "▾" : "▸"));
            }
        });
        links.setVisibility(linksOpen ? View.VISIBLE : View.GONE);
        ai.addView(lk);
        ai.addView(links);
        ai.addView(dsWrap);
        ai.addView(customWrap);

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
        LinearLayout noticeRow = row("公告", "查看当前公告  ›");
        noticeRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { RemoteNotice.openNow(SettingsActivity.this); }
        });
        PressFx.attach(noticeRow);
        aboutCard.addView(noticeRow);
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
        aboutCard.addView(row("开发者", "陌生的ni"));
        aboutCard.addView(row("数据来源", "GitHub REST API"));
        aboutCard.addView(row("翻译", "Google / MyMemory / GitHub Models"));
        String deviceCode = Prefs.userCode(this);
        LinearLayout deviceRow = row("设备编号", deviceCode.isEmpty() ? "获取中…" : deviceCode);
        if (deviceRow.getChildCount() > 1 && deviceRow.getChildAt(1) instanceof TextView) {
            deviceCodeView = (TextView) deviceRow.getChildAt(1);
        }
        deviceRow.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String code = Prefs.userCode(SettingsActivity.this);
                if (code == null || code.isEmpty()) { toast("设备编号尚未获取"); return; }
                android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(android.content.ClipData.newPlainText("代码货架设备编号", code));
                toast("已复制 " + code);
            }
        });
        aboutCard.addView(deviceRow);
        refreshDeviceCode();
        aboutCard.addView(note("本应用为非官方客户端，与 GitHub 无关；项目信息与文件来自 GitHub 公开接口。AI 翻译内容由第三方模型生成，使用前需自备 Token 或 API Key，并按服务商规则计费。"));

        loginShown = Prefs.ghUser(this);
    }

    // ---- 小部件 ----

    void refreshDeviceCode() {
        String code = Prefs.userCode(this);
        if (code != null && !code.isEmpty()) {
            if (deviceCodeView != null) deviceCodeView.setText(code);
            return;
        }
        if (deviceCodeView != null) deviceCodeView.setText("正在获取…");
        Backend.heartbeatAsync(this, new Runnable() {
            public void run() {
                if (isFinishing() || isDestroyed()) return;
                String c = Prefs.userCode(SettingsActivity.this);
                if (deviceCodeView != null) {
                    deviceCodeView.setText(c == null || c.isEmpty() ? "暂未获取到编号" : c);
                }
            }
        });
    }

    LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(12), dp(16), dp(12));
        c.setBackground(cardBg());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(Design.SPACE_16);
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
            b.setPadding(dp(Design.SPACE_8), dp(Design.SPACE_4),
                    dp(Design.SPACE_8), dp(Design.SPACE_4));
            b.setBackground(pill(CARD, LINE));
            h.addView(b);
            found = b;
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(Design.SPACE_8);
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
        c.setPadding(dp(Design.SPACE_12), dp(Design.SPACE_8),
                dp(Design.SPACE_12), dp(Design.SPACE_8));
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
        r.setPadding(0, dp(Design.SPACE_8), 0, dp(Design.SPACE_8));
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
        t.setPadding(0, dp(Design.SPACE_8), 0, dp(Design.SPACE_8));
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

    LinearLayout buildBgPanel() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(0, dp(4), 0, dp(6));
        for (int i = 0; i < Bg.PAGE_KEYS.length; i++) {
            final String key = Bg.PAGE_KEYS[i];
            final String label = Bg.PAGE_LABELS[i];
            final boolean set = !Prefs.bgUri(this, key).isEmpty();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(9), dp(10), dp(9));
            row.setBackground(Glass.make(this, 0, LINE, 12, false));
            ImageView iv = bgPreview(key, 40, 50);
            row.addView(iv);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = dp(10);
            texts.addView(tv(label, 13, TXT, true));
            TextView state = tv(set ? "透明度 " + Prefs.bgTransparency(this, key) + "%" : "默认",
                    10, set ? ACC : DIM, false);
            state.setPadding(0, dp(3), 0, 0);
            texts.addView(state);
            row.addView(texts, tlp);
            row.addView(tv(set ? "更换 ›" : "设置 ›", 11, ACC, true));
            row.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { showBgDialog(key, label); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(6);
            panel.addView(row, lp);
        }
        {
            LinearLayout cardHead = new LinearLayout(this);
            cardHead.setOrientation(LinearLayout.HORIZONTAL);
            cardHead.setGravity(Gravity.CENTER_VERTICAL);
            cardHead.setPadding(0, dp(12), 0, dp(2));
            cardHead.addView(tv("卡片透明度", 12, SUB, false), new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            final TextView cardVal = tv(Prefs.cardTransparency(this) + "%", 12, ACC, true);
            cardHead.addView(cardVal);
            panel.addView(cardHead);
            SeekBar cardSeek = new SeekBar(this);
            cardSeek.setMax(100);
            cardSeek.setProgress(Prefs.cardTransparency(this));
            try { cardSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC)); } catch (Exception ignore) {}
            cardSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    cardVal.setText(progress + "%");
                }
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {
                    Prefs.setCardTransparency(SettingsActivity.this, bar.getProgress());
                    Bg.invalidate();
                    ThemeSync.refreshOthers(SettingsActivity.this);
                    rebuildKeepScroll();
                }
            });
            panel.addView(cardSeek, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            TextView cardHint = tv("0% 不透明 · 100% 透明", 10, DIM, false);
            cardHint.setPadding(0, 0, 0, dp(4));
            panel.addView(cardHint);

            LinearLayout blurHead = new LinearLayout(this);
            blurHead.setOrientation(LinearLayout.HORIZONTAL);
            blurHead.setGravity(Gravity.CENTER_VERTICAL);
            blurHead.setPadding(0, dp(8), 0, dp(2));
            blurHead.addView(tv("卡片模糊度", 12, SUB, false), new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            final TextView blurVal = tv(String.valueOf(Prefs.cardBlur(this)), 12, ACC, true);
            blurHead.addView(blurVal);
            panel.addView(blurHead);
            SeekBar blurSeek = new SeekBar(this);
            blurSeek.setMax(25);
            blurSeek.setProgress(Prefs.cardBlur(this));
            try { blurSeek.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC)); } catch (Exception ignore) {}
            blurSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    blurVal.setText(String.valueOf(progress));
                }
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) {
                    Prefs.setCardBlur(SettingsActivity.this, bar.getProgress());
                    Bg.invalidate();
                    ThemeSync.refreshOthers(SettingsActivity.this);
                    rebuildKeepScroll();
                }
            });
            panel.addView(blurSeek, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        return panel;
    }

    ImageView bgPreview(String key, int w, int h) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(Glass.make(this, p.chip, LINE, 9, false));
        iv.setClipToOutline(true);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(9));
            }
        });
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(w), dp(h)));
        String uri = Prefs.bgUri(this, key);
        if (!uri.isEmpty()) {
            android.graphics.Bitmap bmp = Bg.load(this, uri);
            if (bmp != null) {
                iv.setImageBitmap(bmp);
                iv.setAlpha(1f - Prefs.bgTransparency(this, key) / 100f);
            }
        }
        return iv;
    }

    void showBgDialog(final String key, final String label) {
        final boolean set = !Prefs.bgUri(this, key).isEmpty();
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(16), dp(18), dp(12));
        panel.setBackground(Glass.make(this, CARD, LINE, 22, true));
        panel.setClickable(true);
        TextView title = tv(label + " · 背景", 17, TXT, true);
        panel.addView(title);
        ImageView big = bgPreview(key, 140, 112);
        big.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(112)));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(112));
        blp.topMargin = dp(12);
        panel.addView(big, blp);
        TextView choose = tv("选择本地图片", 12, ONACC, true);
        choose.setGravity(Gravity.CENTER);
        choose.setPadding(dp(10), dp(9), dp(10), dp(9));
        choose.setBackground(Glass.make(this, ACC, 0, 15, false));
        choose.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { d.dismiss(); pickBgImage(key); }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(12);
        panel.addView(choose, clp);
        final TextView tTitle = tv("透明度  " + Prefs.bgTransparency(this, key) + "%", 12, SUB, true);
        tTitle.setPadding(0, dp(12), 0, dp(2));
        panel.addView(tTitle);
        SeekBar seek = new SeekBar(this);
        seek.setMax(100);
        seek.setProgress(Prefs.bgTransparency(this, key));
        panel.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                tTitle.setText("透明度  " + progress + "%");
                big.setAlpha(1f - progress / 100f);
            }
            public void onStartTrackingTouch(SeekBar bar) {}
            public void onStopTrackingTouch(SeekBar bar) {
                Prefs.setBgTransparency(SettingsActivity.this, key, bar.getProgress());
                Bg.invalidate();
                ThemeSync.refreshOthers(SettingsActivity.this);
            }
        });
        if (set) {
            TextView clear = tv("清除此页背景", 12, ERR, false);
            clear.setGravity(Gravity.CENTER);
            clear.setPadding(dp(8), dp(11), dp(8), dp(6));
            clear.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Prefs.setBgUri(SettingsActivity.this, key, "");
                    Prefs.setBgTransparency(SettingsActivity.this, key, 0);
                    Bg.invalidate();
                    ThemeSync.refreshOthers(SettingsActivity.this);
                    d.dismiss(); rebuildKeepScroll();
                }
            });
            panel.addView(clear);
        }
        d.setContentView(panel);
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            public void onDismiss(android.content.DialogInterface dialog) { rebuildKeepScroll(); }
        });
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
            w.setLayout((int) (getResources().getDisplayMetrics().widthPixels * 0.90f), LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        Motion.dialogIn(d, panel);
    }

    void pickBgImage(String key) {
        pendingBgKey = key;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(i, REQ_BG_IMAGE); }
        catch (Exception e) { toast("无法打开图片选择器"); }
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
        } else if (!loginShown.equals(Prefs.ghUser(this))
                || shownMessageUnread != Prefs.messageUnread(this)) {
            rebuildKeepScroll();
        }
        if (!batchLaunching && batchFiles != null && !batchFiles.isEmpty()) {
            installBatchNext();
        }
        playEnter();
    }

    static final int REQ_INSTALLED_PICK = 7801;

    @Override
    public void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_BG_IMAGE && res == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignore) {}
            if (!pendingBgKey.isEmpty()) {
                Prefs.setBgUri(this, pendingBgKey, uri.toString());
                Bg.invalidate();
                ThemeSync.refreshOthers(this);
                pendingBgKey = "";
                rebuildKeepScroll();
                toast("背景已应用");
            }
        }
        if (req == REQ_INSTALLED_PICK && res == RESULT_OK && data != null) {
            ArrayList<String> pkgs = data.getStringArrayListExtra("pkgs");
            if (pkgs != null && !pkgs.isEmpty()) {
                java.util.ArrayList<String> mergedPkgs = Prefs.instPkgs(this);
                for (String p : pkgs) if (!mergedPkgs.contains(p)) mergedPkgs.add(p);
                Prefs.setInstPkgs(this, mergedPkgs);
                startManualInstalledScan(pkgs);
            }
        }
    }

    void startManualInstalledScan(ArrayList<String> pkgs) {
        if (instStatus == null || instListBox == null) return;
        if (instScanning) return;
        final java.util.List<InstalledProjects.App> previous = instCache != null
                ? new java.util.ArrayList<InstalledProjects.App>(instCache) : loadInstCache();
        instScanning = true;
        final int gen = ++instGen;
        instStatus.setText("正在识别所选应用… 0%");
        instShowAllUpdates = false;
        instExpanded = false;
        instShowUnmatched = false;
        instShowFound = true;
        if (instAllUpdatesBtn != null) instAllUpdatesBtn.setVisibility(View.GONE);
        instListBox.setVisibility(View.GONE);
        instListBox.removeAllViews();
        instListBox.setVisibility(View.GONE);
        if (instToggle != null) instToggle.setVisibility(View.GONE);
        if (instProgress != null) {
            instProgress.setVisibility(View.VISIBLE);
            instProgress.setProgress(0);
        }
        InstalledProjects.scanSelected(getApplicationContext(), pkgs, new InstalledProjects.Cb() {
            public void progress(final int done, final int total) {
                instStatus.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || gen != instGen || instStatus == null) return;
                        int pct = total > 0 ? Math.min(100, done * 100 / total) : 0;
                        instStatus.setText("正在识别所选应用  " + pct + "%");
                        animateInstalledProgress(pct);
                    }
                });
            }

            public void done(final java.util.List<InstalledProjects.App> matched, final int scanned, final int candidates) {
                final java.util.List<InstalledProjects.App> merged = mergeInstalled(previous, matched);
                instCache = merged;
                instCacheAt = System.currentTimeMillis();
                instStatus.post(new Runnable() {
                    public void run() {
                        instScanning = false;
                        if (isFinishing() || gen != instGen) return;
                        instCacheAt = System.currentTimeMillis();
                        if (instProgress != null) {
                            animateInstalledProgress(100);
                            instProgress.setVisibility(View.GONE);
                        }
                        renderInstalled(merged, 0, 0);
                    }
                });
            }
        });
    }

    void startInstalledScan() {
        if (instStatus == null || instListBox == null) return;
        if (instScanning) return;
        final java.util.List<InstalledProjects.App> previous = instCache != null
                ? new java.util.ArrayList<InstalledProjects.App>(instCache) : loadInstCache();
        instScanning = true;
        final int gen = ++instGen;
        instStatus.setText("正在扫描已安装应用… 0%");
        instShowAllUpdates = false;
        instExpanded = false;
        instShowUnmatched = false;
        instShowFound = true;
        if (instAllUpdatesBtn != null) instAllUpdatesBtn.setVisibility(View.GONE);
        instListBox.setVisibility(View.GONE);
        instListBox.removeAllViews();
        instListBox.setVisibility(View.GONE);
        if (instToggle != null) instToggle.setVisibility(View.GONE);
        if (instProgress != null) {
            instProgress.setVisibility(View.VISIBLE);
            instProgress.setProgress(0);
        }
        InstalledProjects.scan(getApplicationContext(), new InstalledProjects.Cb() {
            public void progress(final int done, final int total) {
                instStatus.post(new Runnable() {
                    public void run() {
                        if (isFinishing() || gen != instGen || instStatus == null) return;
                        int pct = total > 0 ? Math.min(100, done * 100 / total) : 0;
                        instStatus.setText("正在识别项目  " + pct + "%");
                        animateInstalledProgress(pct);
                    }
                });
            }

            public void done(final java.util.List<InstalledProjects.App> matched, final int scanned, final int candidates) {
                final java.util.List<InstalledProjects.App> merged = mergeInstalled(previous, matched);
                instCache = merged;
                instCacheAt = System.currentTimeMillis();
                final int[] counts = {scanned, candidates};
                instStatus.post(new Runnable() {
                    public void run() {
                        instScanning = false;
                        if (isFinishing() || gen != instGen) return;
                        instCacheAt = System.currentTimeMillis();
                        if (instProgress != null) {
                            animateInstalledProgress(100);
                            instProgress.setVisibility(View.GONE);
                        }
                        renderInstalled(merged, counts[0], counts[1]);
                    }
                });
            }
        });
    }

    void animateInstalledProgress(int pct) {
        if (instProgress == null) return;
        int cur = instProgress.getProgress();
        if (pct <= cur) {
            instProgress.setProgress(pct);
            return;
        }
        android.animation.ObjectAnimator.ofInt(instProgress, "progress", cur, pct)
                .setDuration(260).start();
    }

    void sortEnsureSelected() { }

    LinearLayout buildInstalledRow(final InstalledProjects.App a) {
        android.content.pm.PackageManager pm = getPackageManager();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(Design.SPACE_12), dp(Design.SPACE_8),
                dp(Design.SPACE_12), dp(Design.SPACE_8));
        row.setBackground(Glass.make(this, 0, LINE, 12, false));

        ImageView icon = new ImageView(this);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        try {
            icon.setImageDrawable(pm.getApplicationIcon(a.pkg));
        } catch (Exception ignore) {
        }
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                dp(Design.SIZE_32), dp(Design.SIZE_32));
        ilp.rightMargin = dp(Design.SPACE_8);
        row.addView(icon, ilp);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        row.addView(col, clp);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = tv(a.label, 13, TXT, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        top.addView(name, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView ver = tv("v" + (a.installed == null || a.installed.isEmpty() ? "?" : a.installed),
                11, DIM, false);
        ver.setPadding(dp(Design.SPACE_8), 0, 0, 0);
        top.addView(ver);
        col.addView(top);

        boolean found = a.repo != null && a.repo.indexOf('/') > 0;
        String repo = a.repo == null ? "" : a.repo;
        TextView sub = tv((found ? repo + "  ·  " : "未识别  ·  ") + a.pkg, 11, DIM, false);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(Design.SPACE_4), 0, 0);
        col.addView(sub);

        String st = found ? (a.hasUpdate ? "有更新！" : "无更新") : "未找到";
        int stColor = found ? (a.hasUpdate ? ACC : DIM) : WARN;
        TextView status = tv(st, 11, stColor, true);
        status.setPadding(dp(Design.SPACE_8), dp(Design.SPACE_4),
                dp(Design.SPACE_8), dp(Design.SPACE_4));
        status.setBackground(found && a.hasUpdate ? pill(Glass.wash(ACC), 0)
                : (found ? pill(0, LINE) : pill(Glass.wash(WARN), 0)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(Design.SPACE_8);
        row.addView(status, slp);

        row.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (a.repo != null && a.repo.indexOf('/') > 0) {
                    Nav.enterForward = true;
                    Nav.pendingEnterDir = 1;
                    Intent i = new Intent(SettingsActivity.this, DetailActivity.class);
                    i.putExtra("repo", a.repo);
                    startActivity(i);
                    overridePendingTransition(0, 0);
                } else {
                    showManualRepoDialog(a);
                }
            }
        });
        PressFx.attach(row);
        if (found) {
            row.setOnLongClickListener(new View.OnLongClickListener() {
                public boolean onLongClick(View v) {
                    showAppActions(a);
                    return true;
                }
            });
        }
        return row;
    }

    /** 合并已有更新项目和本次手动/自动选择的项目，按包名去重；新结果覆盖同一应用的旧记录。 */
    java.util.List<InstalledProjects.App> mergeInstalled(java.util.List<InstalledProjects.App> base,
                                                        java.util.List<InstalledProjects.App> add) {
        java.util.LinkedHashMap<String, InstalledProjects.App> map =
                new java.util.LinkedHashMap<String, InstalledProjects.App>();
        if (base != null) for (InstalledProjects.App a : base) {
            if (a != null && a.pkg != null && !a.pkg.isEmpty()) map.put(a.pkg, a);
        }
        if (add != null) for (InstalledProjects.App a : add) {
            if (a != null && a.pkg != null && !a.pkg.isEmpty()) map.put(a.pkg, a);
        }
        return new java.util.ArrayList<InstalledProjects.App>(map.values());
    }

    void saveInstCache() {
        if (instCache == null) return;
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (InstalledProjects.App a : instCache) {
                org.json.JSONObject o = new org.json.JSONObject();
                o.put("pkg", a.pkg == null ? "" : a.pkg);
                o.put("label", a.label == null ? "" : a.label);
                o.put("installed", a.installed == null ? "" : a.installed);
                o.put("repo", a.repo == null ? "" : a.repo);
                o.put("latest", a.latest == null ? "" : a.latest);
                o.put("err", a.err == null ? "" : a.err);
                o.put("apkUrl", a.apkUrl == null ? "" : a.apkUrl);
                o.put("apkName", a.apkName == null ? "" : a.apkName);
                o.put("hasUpdate", a.hasUpdate);
                o.put("matched", a.matched);
                o.put("installedSig", a.installedSig == null ? "" : a.installedSig);
                o.put("installedVCode", a.installedVCode);
                o.put("latestVCode", a.latestVCode);
                o.put("latestDigest", a.latestDigest == null ? "" : a.latestDigest);
                o.put("verdict", a.verdict == null ? "" : a.verdict);
                o.put("apkPkg", a.apkPkg == null ? "" : a.apkPkg);
                o.put("apkSig", a.apkSig == null ? "" : a.apkSig);
                o.put("apkVersion", a.apkVersion == null ? "" : a.apkVersion);
                o.put("apkVCode", a.apkVCode);
                arr.put(o);
            }
            Prefs.instCacheSave(this, arr.toString(), instCacheAt);
        } catch (Exception ignore) {
        }
    }

    java.util.List<InstalledProjects.App> loadInstCache() {
        String raw = Prefs.instCacheJson(this);
        if (raw == null || raw.isEmpty()) return null;
        try {
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            java.util.List<InstalledProjects.App> out = new ArrayList<InstalledProjects.App>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.getJSONObject(i);
                InstalledProjects.App a = new InstalledProjects.App();
                a.pkg = o.optString("pkg", "");
                if (a.pkg.isEmpty()) continue;
                a.label = o.optString("label", a.pkg);
                a.installed = o.optString("installed", "");
                a.repo = o.optString("repo", "");
                a.latest = o.optString("latest", "");
                a.err = o.optString("err", "");
                a.apkUrl = o.optString("apkUrl", "");
                a.apkName = o.optString("apkName", "");
                a.hasUpdate = o.optBoolean("hasUpdate", false);
                a.matched = o.optBoolean("matched", false);
                a.installedSig = o.optString("installedSig", "");
                a.installedVCode = o.optLong("installedVCode", 0);
                a.latestVCode = o.optLong("latestVCode", 0);
                a.latestDigest = o.optString("latestDigest", "");
                a.verdict = o.optString("verdict", "");
                a.apkPkg = o.optString("apkPkg", "");
                a.apkSig = o.optString("apkSig", "");
                a.apkVersion = o.optString("apkVersion", "");
                a.apkVCode = o.optLong("apkVCode", 0);
                out.add(a);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    void renderInstalled(java.util.List<InstalledProjects.App> list, int scanned, int candidates) {
        if (instStatus == null || instListBox == null) return;
        if (scanned > 0) {
            instStatus.setText("已扫描 " + scanned + " 个第三方应用，筛出 " + candidates
                    + " 个候选，识别到 " + list.size() + " 个 GitHub 项目");
        } else {
            instStatus.setText("识别到 " + list.size() + " 个已安装的 GitHub 项目");
        }
        instListBox.removeAllViews();
        java.util.List<String> pkgsToSave = new ArrayList<String>();
        for (InstalledProjects.App x : list) if (x.pkg != null) pkgsToSave.add(x.pkg);
        if (!pkgsToSave.isEmpty()) Prefs.setInstPkgs(this, pkgsToSave);
        int updateCount = 0;
        for (InstalledProjects.App x : list) if (x.hasUpdate) updateCount++;
        java.util.List<InstalledProjects.App> display = list;
        if (instShowAllUpdates) {
            display = new ArrayList<InstalledProjects.App>();
            for (InstalledProjects.App x : list) if (x.hasUpdate) display.add(x);
        }
        // 排序：有更新 → 无更新 → 未找到；同组按应用名排序
        java.util.Collections.sort(display, new java.util.Comparator<InstalledProjects.App>() {
            public int compare(InstalledProjects.App a, InstalledProjects.App b) {
                int ra = rankOf(a), rb = rankOf(b);
                if (ra != rb) return ra - rb;
                String la = a.label == null ? "" : a.label;
                String lb = b.label == null ? "" : b.label;
                return la.compareToIgnoreCase(lb);
            }
            int rankOf(InstalledProjects.App x) {
                if (x.repo == null || x.repo.indexOf('/') <= 0) return 2;
                return x.hasUpdate ? 0 : 1;
            }
        });
        if (animateInstFold) {
            animateInstFold = false;
            UiAnim.toggle(instListBox, instExpanded);
        } else {
            instListBox.setVisibility(instExpanded ? View.VISIBLE : View.GONE);
        }
        if (updateAllBtn != null) updateAllBtn.setVisibility(updateCount > 0 ? View.VISIBLE : View.GONE);
        if (instToggle != null) {
            instToggle.setVisibility(list.isEmpty() ? View.GONE : View.VISIBLE);
            instToggle.setText(instExpanded ? "收起识别结果  ▴"
                    : ("展开全部识别结果（" + list.size() + "）  ▾"));
        }
        if (instAllUpdatesBtn != null) {
            boolean show = updateCount > 0 && list.size() > 0;
            instAllUpdatesBtn.setVisibility(show ? View.VISIBLE : View.GONE);
            instAllUpdatesBtn.setText(instShowAllUpdates
                    ? ("查看全部识别结果（" + list.size() + "）")
                    : ("只看有更新（" + updateCount + "）"));
        }
        java.util.List<InstalledProjects.App> ups = new ArrayList<InstalledProjects.App>();
        java.util.List<InstalledProjects.App> oks = new ArrayList<InstalledProjects.App>();
        java.util.List<InstalledProjects.App> unmatched = new ArrayList<InstalledProjects.App>();
        for (int i = 0; i < display.size(); i++) {
            InstalledProjects.App a = display.get(i);
            boolean found = a.repo != null && a.repo.indexOf('/') > 0;
            if (!found) unmatched.add(a);
            else if (a.hasUpdate) ups.add(a);
            else oks.add(a);
        }
        int foundCount = ups.size() + oks.size();
        // 两个视图互斥：当前显示的类别不再显示按钮，只保留另一个类别的切换按钮
        if (!instShowFound && !instShowUnmatched) instShowFound = true;
        if (instShowUnmatched && unmatched.isEmpty()) {
            instShowUnmatched = false;
            instShowFound = true;
        }
        if (instShowFound && foundCount == 0 && !unmatched.isEmpty()) {
            instShowFound = false;
            instShowUnmatched = true;
        }
        if (instShowFound) instShowUnmatched = false;
        if (!display.isEmpty()) {
            if (instShowFound && !unmatched.isEmpty()) {
                // 当前已找到视图：隐藏“已找到”按钮，只提供“未找到”切换按钮
                TextView switchBtn = tv("未找到（" + unmatched.size() + "）", 12, WARN, true);
                switchBtn.setGravity(Gravity.CENTER);
                switchBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
                switchBtn.setBackground(pill(Glass.wash(WARN), 0));
                switchBtn.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        instShowFound = false;
                        instShowUnmatched = true;
                        if (instCache != null) renderInstalled(instCache, 0, 0);
                    }
                });
                PressFx.attach(switchBtn);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                blp.gravity = Gravity.END;
                blp.bottomMargin = dp(Design.SPACE_8);
                instListBox.addView(switchBtn, blp);
            } else if (!instShowFound && foundCount > 0) {
                // 当前未找到视图：隐藏“未找到”按钮，只提供“已找到”切换按钮
                TextView switchBtn = tv("已找到（" + foundCount + "）", 12, ACC, true);
                switchBtn.setGravity(Gravity.CENTER);
                switchBtn.setPadding(dp(12), dp(8), dp(12), dp(8));
                switchBtn.setBackground(pill(Glass.wash(ACC), 0));
                switchBtn.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        instShowFound = true;
                        instShowUnmatched = false;
                        if (instCache != null) renderInstalled(instCache, 0, 0);
                    }
                });
                PressFx.attach(switchBtn);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);
                blp.gravity = Gravity.END;
                blp.bottomMargin = dp(Design.SPACE_8);
                instListBox.addView(switchBtn, blp);
            }
        }
        if (instShowFound) {
            if (!ups.isEmpty()) {
                TextView sh = tv("有更新（" + ups.size() + "）", 11, ACC, true);
                sh.setPadding(dp(2), dp(4), 0, dp(4));
                instListBox.addView(sh);
                for (InstalledProjects.App a : ups) {
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = dp(Design.SPACE_8);
                    instListBox.addView(buildInstalledRow(a), rlp);
                }
            }
            if (!oks.isEmpty()) {
                TextView sh = tv("无更新（" + oks.size() + "）", 11, DIM, true);
                sh.setPadding(dp(2), dp(4), 0, dp(4));
                instListBox.addView(sh);
                for (InstalledProjects.App a : oks) {
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = dp(Design.SPACE_8);
                    instListBox.addView(buildInstalledRow(a), rlp);
                }
            }
        }
        if (instShowUnmatched) {
            for (InstalledProjects.App a : unmatched) {
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(Design.SPACE_8);
                instListBox.addView(buildInstalledRow(a), rlp);
            }
        }
        if (display.isEmpty()) {
            TextView none = tv(instShowAllUpdates ? "没有需要更新的项目" : "暂未识别到对应的 GitHub 项目", 12, SUB, false);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(12), 0, dp(4));
            instListBox.addView(none);
        }
        saveInstCache();
    }

    void showManualRepoDialog(final InstalledProjects.App a) {
        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(dp(16), dp(8), dp(16), dp(16));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Glass.make(this, CARD, LINE, 22, true));
        panel.setPadding(dp(18), dp(14), dp(18), dp(14));
        wrap.addView(panel, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(tv("手动选择项目", 17, TXT, true), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = tv("取消", 13, SUB, false);
        close.setPadding(dp(12), dp(6), dp(4), dp(6));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        PressFx.attach(close);
        head.addView(close);
        panel.addView(head);

        LinearLayout appRow = new LinearLayout(this);
        appRow.setOrientation(LinearLayout.HORIZONTAL);
        appRow.setGravity(Gravity.CENTER_VERTICAL);
        appRow.setPadding(0, dp(8), 0, dp(8));
        ImageView ai = new ImageView(this);
        try { ai.setImageDrawable(getPackageManager().getApplicationIcon(a.pkg)); } catch (Exception ignore) {}
        appRow.addView(ai, new LinearLayout.LayoutParams(dp(Design.SIZE_32), dp(Design.SIZE_32)));
        LinearLayout al = new LinearLayout(this);
        al.setOrientation(LinearLayout.VERTICAL);
        al.setPadding(dp(Design.SPACE_8), 0, 0, 0);
        al.addView(tv(a.label == null ? a.pkg : a.label, 13, TXT, true));
        al.addView(tv(a.pkg, 11, DIM, false));
        appRow.addView(al, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(appRow);

        TextView hint = tv("没有在 GitHub 自动识别到它。输入关键词搜索候选项目；也可以直接填写 owner/repo 或 GitHub 链接。",
                12, SUB, false);
        hint.setLineSpacing(dp(2), 1f);
        panel.addView(hint);

        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("关键词 / owner/repo / GitHub 链接");
        input.setText(a.label == null ? "" : a.label);
        input.setSingleLine(true);
        input.setTextSize(14);
        input.setTextColor(TXT);
        input.setHintTextColor(DIM);
        input.setPadding(dp(12), dp(11), dp(12), dp(11));
        input.setBackground(Glass.make(this, 0, LINE, 12, false));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = dp(12);
        panel.addView(input, ilp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(14), 0, dp(2));
        TextView cancel = tv("取消", 13, SUB, true);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(14), dp(10), dp(14), dp(10));
        cancel.setBackground(pill(CARD, LINE));
        cancel.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        PressFx.attach(cancel);
        actions.addView(cancel, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView search = tv("搜索项目", 13, ONACC, true);
        search.setGravity(Gravity.CENTER);
        search.setPadding(dp(14), dp(10), dp(14), dp(10));
        search.setBackground(pill(ACC, 0));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        slp.leftMargin = dp(Design.SPACE_8);
        search.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String raw = input.getText().toString().trim();
                if (raw.isEmpty()) {
                    android.widget.Toast.makeText(SettingsActivity.this, "请输入关键词或仓库地址",
                            android.widget.Toast.LENGTH_SHORT).show();
                    return;
                }
                String direct = GithubLink.parse(raw);
                dlg.dismiss();
                if (direct != null) verifyManualRepo(a, direct);
                else searchManualRepos(a, raw);
            }
        });
        PressFx.attach(search);
        actions.addView(search, slp);
        panel.addView(actions);

        dlg.setContentView(wrap);
        dlg.show();
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        input.requestFocus();
    }

    void verifyManualRepo(final InstalledProjects.App a, final String repo) {
        android.widget.Toast.makeText(this, "正在验证仓库 " + repo + "…",
                android.widget.Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                Gh.Repo found = null;
                try { found = Gh.repoInfo(repo); } catch (Exception ignore) {}
                final Gh.Repo fr = found;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        if (fr != null) {
                            java.util.List<Gh.Repo> one = new java.util.ArrayList<Gh.Repo>();
                            one.add(fr);
                            showRepoPicker(a, one);
                        } else {
                            android.widget.Toast.makeText(SettingsActivity.this,
                                    "仓库不存在或链接无法识别", android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }
                });
            }
        }).start();
    }

    void searchManualRepos(final InstalledProjects.App a, final String kw) {
        android.widget.Toast.makeText(this, "正在搜索 GitHub 项目…",
                android.widget.Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                java.util.List<Gh.Repo> list = null;
                try {
                    list = Gh.search(SettingsActivity.this, kw, 1, 6, "", "desc", "", 0, 0);
                } catch (Exception ignore) {
                }
                final java.util.List<Gh.Repo> repoList = list;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        if (repoList == null) {
                            android.widget.Toast.makeText(SettingsActivity.this, "搜索失败",
                                    android.widget.Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (repoList.isEmpty()) {
                            android.widget.Toast.makeText(SettingsActivity.this, "没有找到候选项目",
                                    android.widget.Toast.LENGTH_SHORT).show();
                            return;
                        }
                        showRepoPicker(a, repoList);
                    }
                });
            }
        }).start();
    }

    void openPickerRepoDetail(String repo) {
        Nav.enterForward = true;
        Nav.pendingEnterDir = 1;
        Intent i = new Intent(SettingsActivity.this, DetailActivity.class);
        i.putExtra("repo", repo);
        startActivity(i);
        overridePendingTransition(0, 0);
    }

    void showRepoPicker(final InstalledProjects.App a, final java.util.List<Gh.Repo> repoList) {
        final android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(this);
        wrap.setPadding(dp(16), dp(8), dp(16), dp(16));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Glass.make(this, CARD, LINE, 22, true));
        panel.setPadding(dp(18), dp(14), dp(18), dp(12));
        wrap.addView(panel, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(tv("选择对应的 GitHub 项目", 17, TXT, true), new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = tv("取消", 13, SUB, false);
        close.setPadding(dp(12), dp(6), dp(4), dp(6));
        close.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { dlg.dismiss(); }
        });
        PressFx.attach(close);
        head.addView(close);
        panel.addView(head);
        TextView sub = tv("为 " + (a.label == null ? a.pkg : a.label) + " 选择项目  ·  " + a.pkg,
                11, DIM, false);
        sub.setPadding(0, dp(4), 0, dp(8));
        panel.addView(sub);

        android.widget.ScrollView sv = new NoScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                android.widget.FrameLayout.LayoutParams.WRAP_CONTENT));

        android.content.pm.PackageManager pm = getPackageManager();
        for (final Gh.Repo r : repoList) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(Design.SPACE_12), dp(Design.SPACE_12),
                    dp(Design.SPACE_12), dp(Design.SPACE_12));
            card.setBackground(Glass.make(this, 0, LINE, 14, false));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = dp(Design.SPACE_8);
            list.addView(card, clp);

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            String avUrl = r.avatar;
            if (avUrl == null || avUrl.isEmpty()) {
                String ow = r.full.contains("/") ? r.full.substring(0, r.full.indexOf('/')) : "";
                if (!ow.isEmpty()) avUrl = "https://avatars.githubusercontent.com/" + ow + "?s=96";
            }
            ImageView avatar = new ImageView(this);
            avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
            avatar.setBackground(Glass.make(this, 0, LINE, 8, false));
            avatar.setClipToOutline(true);
            ImageLoader.load(avatar, avUrl, dp(Design.SIZE_32), dp(Design.SIZE_32));
            LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(
                    dp(Design.SIZE_32), dp(Design.SIZE_32));
            avlp.rightMargin = dp(Design.SPACE_8);
            top.addView(avatar, avlp);
            TextView name = tv(r.full, 14, TXT, true);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            top.addView(name, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (r.stars >= 0) {
                TextView star = tv("★ " + Gh.starText(r.stars), 11, GOLD, false);
                star.setPadding(dp(8), dp(3), dp(8), dp(3));
                star.setBackground(pill(0x22E3B341, 0));
                top.addView(star);
            }
            card.addView(top);

            String d = r.desc == null ? "" : r.desc;
            TextView desc = tv(d.isEmpty() ? "（没有简介）" : d, 12, SUB, false);
            desc.setSingleLine(false);
            desc.setMaxLines(2);
            desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
            desc.setPadding(0, dp(Design.SPACE_8), 0, 0);
            card.addView(desc);

            LinearLayout btns = new LinearLayout(this);
            btns.setOrientation(LinearLayout.HORIZONTAL);
            btns.setGravity(Gravity.END);
            btns.setPadding(0, dp(10), 0, 0);
            TextView viewDetail = tv("查看详情", 12, ACC, true);
            viewDetail.setPadding(dp(12), dp(7), dp(12), dp(7));
            viewDetail.setBackground(pill(Glass.wash(ACC), 0));
            viewDetail.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openPickerRepoDetail(r.full); }
            });
            PressFx.attach(viewDetail);
            btns.addView(viewDetail);
            TextView confirm = tv("确认选择", 12, ONACC, true);
            confirm.setPadding(dp(12), dp(7), dp(12), dp(7));
            confirm.setBackground(pill(ACC, 0));
            LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            cblp.leftMargin = dp(Design.SPACE_8);
            confirm.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    dlg.dismiss();
                    bindManualRepo(a, r.full);
                }
            });
            PressFx.attach(confirm);
            btns.addView(confirm, cblp);
            card.addView(btns);
            card.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openPickerRepoDetail(r.full); }
            });
            PressFx.attach(card);
        }

        int maxH = (int) (getResources().getDisplayMetrics().heightPixels * 0.56f);
        int wApp = getResources().getDisplayMetrics().widthPixels - dp(32 + 36);
        list.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1, wApp), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int h = Math.min(list.getMeasuredHeight(), maxH);
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(dp(80), h));
        svlp.topMargin = dp(2);
        panel.addView(sv, svlp);
        panel.addView(tv("点击项目卡片可先查看详情，再回来确认选择。", 11, DIM, false));

        dlg.setContentView(wrap);
        dlg.show();
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0x00000000));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        }
    }

    void bindManualRepo(final InstalledProjects.App a, final String repo) {
        Prefs.setPkgRepo(this, a.pkg, repo);
        UpdateDb.setRepo(this, a.pkg, repo);
        a.repo = repo;
        a.err = null;
        a.matched = true;
        instExpanded = true;
        // 先把卡片切到已识别状态，只重新检测这一个应用，不扫描整批应用
        if (instCache != null) renderInstalled(instCache, 0, 0);
        android.widget.Toast.makeText(this, "已关联 " + repo + "，正在单独检测…",
                android.widget.Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                try {
                    InstalledProjects.checkLatest(SettingsActivity.this, a, repo);
                    UpdateDb.save(SettingsActivity.this, a);
                } catch (Exception ignore) {
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        if (instCache != null) renderInstalled(instCache, 0, 0);
                        android.widget.Toast.makeText(SettingsActivity.this,
                                "检测完成：" + (a.hasUpdate ? "有更新！" : "无更新"),
                                android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    void showAppActions(final InstalledProjects.App a) {
        String ignoreLabel = UpdateDb.checkEnabled(this, a.pkg) ? "忽略此应用更新" : "恢复此应用更新";
        final String[] items = new String[]{"APK 检查", "跳过此版本", ignoreLabel};
        new android.app.AlertDialog.Builder(this)
                .setTitle(a.label)
                .setItems(items, new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int which) {
                        if (which == 0) {
                            Intent i = new Intent(SettingsActivity.this, ApkInspectActivity.class);
                            i.putExtra("pkg", a.pkg);
                            startActivity(i);
                        } else if (which == 1) {
                            UpdateDb.setSkipTag(SettingsActivity.this, a.pkg,
                                    a.latest == null ? "" : a.latest);
                            a.hasUpdate = false;
                            if (instCache != null) renderInstalled(instCache, 0, 0);
                            android.widget.Toast.makeText(SettingsActivity.this, "已跳过此版本",
                                    android.widget.Toast.LENGTH_SHORT).show();
                        } else {
                            boolean now = !Prefs.checkEnabled(SettingsActivity.this, a.pkg);
                            UpdateDb.setCheckEnabled(SettingsActivity.this, a.pkg, now);
                            if (!now) a.hasUpdate = false;
                            if (instCache != null) renderInstalled(instCache, 0, 0);
                            android.widget.Toast.makeText(SettingsActivity.this,
                                    now ? "已恢复此应用的更新检查" : "已忽略此应用的更新",
                                    android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }
                }).show();
    }

    void startUpdateAll() {
        if (instCache == null) return;
        final java.util.List<InstalledProjects.App> targets = new ArrayList<InstalledProjects.App>();
        for (InstalledProjects.App a : instCache) {
            if (a.hasUpdate && a.apkUrl != null && !a.apkUrl.isEmpty()) targets.add(a);
        }
        if (targets.isEmpty()) {
            android.widget.Toast.makeText(this, "没有可更新的项目", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("更新全部")
                .setMessage("将依次下载并安装 " + targets.size() + " 个更新，系统安装确认会逐个出现。")
                .setPositiveButton("开始", new android.content.DialogInterface.OnClickListener() {
                    public void onClick(android.content.DialogInterface d, int w) { doUpdateAll(targets); }
                })
                .setNegativeButton("取消", null)
                .show();
    }

    void doUpdateAll(final java.util.List<InstalledProjects.App> targets) {
        android.widget.Toast.makeText(this, "正在下载 " + targets.size() + " 个更新…", android.widget.Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            public void run() {
                final java.util.List<File> files = new ArrayList<File>();
                for (InstalledProjects.App a : targets) {
                    try {
                        File f = ApkVerifier.download(SettingsActivity.this, a.apkUrl);
                        if (f != null && f.exists()) {
                            File dir = new File(getExternalFilesDir(null), "batch");
                            if (!dir.exists()) dir.mkdirs();
                            File dest = new File(dir, (a.apkName == null || a.apkName.isEmpty() ? "update.apk" : Prefs.safe(a.apkName)));
                            java.io.FileInputStream in = new java.io.FileInputStream(f);
                            java.io.FileOutputStream out = new java.io.FileOutputStream(dest);
                            byte[] buf = new byte[16384];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                            out.close(); in.close();
                            f.delete();
                            files.add(dest);
                        }
                    } catch (Exception ignore) {
                    }
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (isFinishing()) return;
                        batchFiles = new ArrayList<File>(files);
                        if (batchFiles.isEmpty()) {
                            android.widget.Toast.makeText(SettingsActivity.this, "下载更新失败", android.widget.Toast.LENGTH_SHORT).show();
                        } else {
                            installBatchNext();
                        }
                    }
                });
            }
        }).start();
    }

    void installBatchNext() {
        if (batchFiles == null || batchFiles.isEmpty()) return;
        File f = batchFiles.remove(0);
        batchLaunching = true;
        try {
            UpdateChecker.installApk(this, f);
        } catch (Exception ignore) {
        }
        // 下一次 onResume 时继续安装下一个
        batchLaunching = false;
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

    LinearLayout instListBox;
    TextView instStatus, instToggle, instAllUpdatesBtn, updateAllBtn;
    boolean instShowAllUpdates = false;
    boolean instExpanded = false;
    boolean instShowUnmatched = false;
    boolean instShowFound = true;
    boolean instScanning = false;
    android.widget.ProgressBar instProgress;
    java.util.List<File> batchFiles = new ArrayList<File>();
    boolean batchLaunching = false;
    static java.util.List<InstalledProjects.App> instCache;
    static long instCacheAt = 0L;
    static final long INST_CACHE_TTL = 12L * 60 * 60 * 1000;
    int instGen = 0;

    public void finish() {
        View c = content();
        if (leaving || c == null || c.getWidth() == 0) {
            doFinish();
            return;
        }
        leaving = true;
        int ret = Nav.enterForward ? -1 : 1;
        Nav.pendingEnterDir = 0;
        float w = c.getWidth();
        c.animate().translationX(-ret * w).setDuration(Nav.EXIT_MS)
                .setInterpolator(Nav.EASE).withEndAction(new Runnable() {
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
