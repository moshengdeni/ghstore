package cc.ghstore;

import android.animation.ObjectAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** App 内 GitHub 登录（Token 方式，不打开网页）；登录后收藏=GitHub Star，可发评论。 */
public class LoginActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, ERR, DIM, ONACC;

    final Handler ui = new Handler(Looper.getMainLooper());
    boolean busy = false;
    EditText tokenInput;
    FrameLayout tokenWrap;
    TextView tokenLabel, tokenErr, loginBtn;
    LinearLayout root;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        loadPalette();
        rebuild();
        playEnter();
    }

    boolean leaving = false;

    void playEnter() {
        int d = Nav.pendingEnterDir;
        if (d == 0) {
            return;
        }
        Nav.pendingEnterDir = 0;
        if (root == null) return;
        float w = getResources().getDisplayMetrics().widthPixels;
        Nav.enter(root, d * w);
    }

    void loadPalette() {
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        ACC = p.accent; OK = p.ok; ERR = p.err; DIM = p.dim; ONACC = p.onAccent;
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

    void rebuild() {
        loadPalette();
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setPadding(dp(14), dp(14), dp(14), dp(6));
        TextView back = tv("‹ 返回", 15, TXT, false);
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
        TextView title = tv("GitHub 登录", 19, TXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.CENTER;
        top.addView(title, tlp);
        root.addView(top);

        ScrollView sv = new NoScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(6), dp(16), dp(32));
        sv.addView(box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        boolean logged = Prefs.loggedIn(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        card.setBackground(Glass.make(this, CARD, LINE, 18, true));
        box.addView(card, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        if (logged) {
            card.addView(tv("已登录", 13, DIM, false));
            TextView user = tv("@" + Prefs.ghUser(this), 22, TXT, true);
            user.setPadding(0, dp(6), 0, dp(4));
            card.addView(user);
            TextView desc = tv("收藏 = GitHub 星标，可在 Issue 下评论。", 12, SUB, false);
            desc.setLineSpacing(dp(2), 1f);
            card.addView(desc);

            TextView sync = tv("立即同步 GitHub 星标", 13, ONACC, true);
            sync.setGravity(Gravity.CENTER);
            sync.setPadding(dp(12), dp(11), dp(12), dp(11));
            sync.setBackground(Glass.make(this, ACC, 0, 12, false));
            PressFx.attach(sync);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(14);
            card.addView(sync, slp);
            sync.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    syncNow(v);
                }
            });

            TextView logout = tv("退出登录", 13, ERR, false);
            logout.setGravity(Gravity.CENTER);
            logout.setPadding(dp(12), dp(11), dp(12), dp(11));
            logout.setBackground(Glass.make(this, 0x00000000, LINE, 12, false));
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            llp.topMargin = dp(8);
            card.addView(logout, llp);
            logout.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Prefs.setToken(LoginActivity.this, "");
                    Prefs.setGhUser(LoginActivity.this, "");
                    Net.token = "";
                    toast("已退出登录，收藏恢复为本地收藏");
                    rebuild();
                }
            });
        } else {
            card.addView(tv("登录 GitHub", 15, TXT, true));
            TextView tip = tv("登录后：收藏即 GitHub 星标，可在项目里评论。", 12, SUB, false);
            tip.setPadding(0, dp(8), 0, dp(10));
            card.addView(tip);

            TextView webBtn = tv("获取 Token 并登录", 14, ONACC, true);
            webBtn.setGravity(Gravity.CENTER);
            webBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
            webBtn.setBackground(Glass.make(this, ACC, 0, 12, false));
            PressFx.attach(webBtn);
            LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            wlp.bottomMargin = dp(10);
            card.addView(webBtn, wlp);
            webBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    startActivity(new Intent(LoginActivity.this, WebTokenActivity.class));
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                }
            });

            TextView manual = tv("生成并复制 Token 后返回这里，会自动登录；也可手动粘贴：", 11, DIM, false);
            manual.setPadding(0, dp(2), 0, dp(6));
            card.addView(manual);

            tokenWrap = new FrameLayout(this);
            tokenInput = new EditText(this);
            tokenInput.setTextColor(TXT);
            tokenInput.setTextSize(13);
            tokenInput.setSingleLine(true);
            tokenInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            tokenInput.setPadding(dp(12), dp(18), dp(12), dp(8));
            tokenInput.setBackground(Glass.make(this, BG, LINE, 12, false));
            FrameLayout.LayoutParams tinLp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, dp(50));
            tinLp.gravity = Gravity.BOTTOM;
            tokenWrap.addView(tokenInput, tinLp);
            tokenLabel = tv("粘贴 Token", 12, DIM, false);
            tokenLabel.setPadding(dp(4), 0, dp(4), 0);
            FrameLayout.LayoutParams tlbLp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
            tlbLp.leftMargin = dp(8);
            tlbLp.topMargin = dp(22);
            tokenWrap.addView(tokenLabel, tlbLp);
            card.addView(tokenWrap, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(58)));
            tokenErr = tv("", 12, ERR, false);
            tokenErr.setAlpha(0f);
            card.addView(tokenErr, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(20)));
            String old = Prefs.token(this);
            if (old.length() > 10) tokenInput.setText(old);
            final boolean preFilled = old.length() > 10;
            tokenInput.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                public void onFocusChange(View v, boolean hasFocus) {
                    if (hasFocus) {
                        tokenInput.setBackground(Glass.make(LoginActivity.this, BG, ACC, 12, false));
                        tokenLabel.animate().translationY(-dp(20)).scaleX(0.86f).scaleY(0.86f)
                                .setDuration(170).start();
                        tokenLabel.setTextColor(ACC);
                    } else if (tokenInput.getText().length() == 0) {
                        tokenInput.setBackground(Glass.make(LoginActivity.this, BG, LINE, 12, false));
                        tokenLabel.animate().translationY(0).scaleX(1f).scaleY(1f).setDuration(170).start();
                        tokenLabel.setTextColor(DIM);
                    }
                }
            });
            tokenInput.addTextChangedListener(new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
                public void onTextChanged(CharSequence s, int a, int b, int c) {}
                public void afterTextChanged(android.text.Editable s) {
                    if (s.length() > 0 && !tokenInput.hasFocus()) {
                        tokenLabel.animate().translationY(-dp(20)).scaleX(0.86f).scaleY(0.86f)
                                .setDuration(170).start();
                    }
                    if (tokenErr != null && tokenErr.getAlpha() > 0f && s.length() > 0) {
                        tokenErr.animate().alpha(0f).setDuration(140).start();
                        tokenInput.setBackground(Glass.make(LoginActivity.this, BG, LINE, 12, false));
                        tokenLabel.setTextColor(tokenInput.hasFocus() ? ACC : DIM);
                    }
                }
            });
            if (preFilled) {
                tokenLabel.setTranslationY(-dp(20));
                tokenLabel.setScaleX(0.86f); tokenLabel.setScaleY(0.86f);
            }

            loginBtn = tv("手动登录", 13, SUB, true);
            loginBtn.setGravity(Gravity.CENTER);
            loginBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
            loginBtn.setBackground(Glass.make(this, 0x00000000, LINE, 12, false));
            PressFx.attach(loginBtn);
            LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            blp2.topMargin = dp(12);
            card.addView(loginBtn, blp2);
            loginBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    doLogin();
                }
            });
        }

        if (!logged) {
            TextView note = tv("Token 只保存在本机。", 10, DIM, false);
            note.setPadding(0, dp(12), 0, 0);
            box.addView(note);
        }

        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(0x00000000);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(shell);
        Bars.full(this, root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!Prefs.loggedIn(this) && tokenInput != null) autoFillFromClipboard();
    }

    String lastClipTried = "";

    /** 从 GitHub 复制 Token 返回 App 后，自动识别剪贴板并登录。 */
    void autoFillFromClipboard() {
        try {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                    getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return;
            android.content.ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            CharSequence cs = clip.getItemAt(0).coerceToText(this);
            String t = cs == null ? "" : cs.toString().trim();
            if (!(t.startsWith("ghp_") || t.startsWith("github_pat_") || t.startsWith("gho_") || t.startsWith("ghu_"))) return;
            if (t.length() < 20 || t.equals(lastClipTried)) return;
            lastClipTried = t;
            tokenInput.setText(t);
            if (!busy) doLogin();
        } catch (Exception ignore) {
        }
    }

    void doLogin() {
        if (busy || tokenInput == null) return;
        final String tok = tokenInput.getText().toString().trim();
        if (tok.length() < 15) {
            toast("请粘贴完整的 GitHub Token");
            if (tokenWrap != null) {
                tokenInput.setBackground(Glass.make(LoginActivity.this, BG, ERR, 12, false));
                if (tokenLabel != null) tokenLabel.setTextColor(ERR);
                if (tokenErr != null) {
                    tokenErr.setText("请粘贴完整的 GitHub Token");
                    tokenErr.setAlpha(0f);
                    tokenErr.animate().alpha(1f).setDuration(180).start();
                }
                ObjectAnimator.ofFloat(tokenWrap, "translationX",
                        0, -dp(10), dp(10), -dp(7), dp(7), -dp(3), 0)
                        .setDuration(380).start();
            }
            return;
        }
        busy = true;
        loginBtn.setText("登录中…");
        new Thread(new Runnable() {
            public void run() {
                try {
                    final String[] u = Gh.whoami(tok);
                    Prefs.setToken(LoginActivity.this, tok);
                    Net.token = tok;
                    Prefs.setGhUser(LoginActivity.this, u[0]);
                    Backend.bindGithubAsync(LoginActivity.this, tok);
                    try {
                        Gh.syncStarred(LoginActivity.this, tok, true);
                    } catch (Exception ignore) {
                    }
                    ui.post(new Runnable() {
                        public void run() {
                            busy = false;
                            if (isFinishing()) return;
                            toast("已登录为 @" + u[0] + "，已同步 GitHub 收藏");
                            rebuild();
                        }
                    });
                } catch (Exception e) {
                    final String msg = e.getMessage() == null ? "登录失败" : e.getMessage();
                    ui.post(new Runnable() {
                        public void run() {
                            busy = false;
                            if (isFinishing()) return;
                            if (loginBtn != null) loginBtn.setText("手动登录");
                            toast("登录失败：" + msg);
                        }
                    });
                }
            }
        }).start();
    }

    void syncNow(final View btn) {
        final String tok = Prefs.token(this);
        btn.setEnabled(false);
        toast("正在同步 GitHub 星标…");
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                int cnt = 0;
                try {
                    cnt = Gh.syncStarred(LoginActivity.this, tok).size();
                } catch (Exception e) {
                    err = e.getMessage() == null ? "同步失败" : e.getMessage();
                }
                final String fe = err;
                final int fc = cnt;
                ui.post(new Runnable() {
                    public void run() {
                        btn.setEnabled(true);
                        if (isFinishing()) return;
                        toast(fe == null ? ("已同步 " + fc + " 个 GitHub 星标") : ("同步失败：" + fe));
                    }
                });
            }
        }).start();
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
    }

    @Override
    public void finish() {
        if (leaving || root == null || root.getWidth() == 0) {
            doFinish();
            return;
        }
        leaving = true;
        float w = getResources().getDisplayMetrics().widthPixels;
        root.animate().translationX(w).setDuration(Nav.EXIT_MS)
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
