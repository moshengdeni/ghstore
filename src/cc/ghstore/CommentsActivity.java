package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 评论列表（GitHub Issues）与某个 Issue 的回复（issue comments），支持分页加载更多。 */
public class CommentsActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, WARN, ERR, DIM;

    String repo;
    int number; // 0 = issues 列表；>0 = 某个 issue 的回复
    String title = "", body = "", who = "", date = "";

    LinearLayout listBox;
    ScrollView sv;
    TextView foot;
    EditText input;
    TextView sendBtn;
    boolean sending = false;
    boolean uiLogged = false;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newSingleThreadExecutor();
    int page = 0;
    boolean hasMore = true, loading = false;
    int total = 0; // 列表模式下累计 issues 数（用于翻页偏移）
    final Set<Integer> seenIssues = new HashSet<Integer>();
    final Set<Long> seenReplies = new HashSet<Long>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        repo = getIntent().getStringExtra("repo");
        if (repo == null) {
            finish();
            return;
        }
        number = getIntent().getIntExtra("number", 0);
        title = getIntent().getStringExtra("title") == null ? "" : getIntent().getStringExtra("title");
        body = getIntent().getStringExtra("body") == null ? "" : getIntent().getStringExtra("body");
        who = getIntent().getStringExtra("who") == null ? "" : getIntent().getStringExtra("who");
        date = getIntent().getStringExtra("date") == null ? "" : getIntent().getStringExtra("date");

        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        ACC = p.accent; OK = p.ok; WARN = p.warn; ERR = p.err; DIM = p.dim;
        View rootView = buildUi();
        setContentView(rootView);
        Bars.full(this, rootView);
        loadNext();
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    Drawable round(int fill, int stroke, float r) {
        return Glass.make(this, fill, stroke, r, true);
    }

    TextView tv(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp < 12 ? 12 : sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    View buildUi() {
        LinearLayout root = new LinearLayout(this);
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

        TextView t = tv(number > 0 ? ("评论  #" + number) : "评论", 19, TXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.CENTER;
        top.addView(t, tlp);
        root.addView(top);

        sv = new NoScrollView(this);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(14), dp(2), dp(14), dp(28));
        sv.addView(listBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        // 登录后评论输入栏（只在 Issue 回复页显示）
        if (number > 0) {
            LinearLayout bar = new LinearLayout(this);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setPadding(dp(14), dp(8), dp(14), dp(8));
            if (Prefs.loggedIn(this)) {
                input = new EditText(this);
                input.setHint("写评论…");
                input.setHintTextColor(DIM);
                input.setTextColor(TXT);
                input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                input.setPadding(dp(12), dp(9), dp(12), dp(9));
                input.setBackground(round(BG, LINE, 12));
                input.setMaxLines(4);
                bar.addView(input, new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                sendBtn = tv("发送", 13, p.onAccent, true);
                sendBtn.setGravity(Gravity.CENTER);
                sendBtn.setPadding(dp(14), dp(9), dp(14), dp(9));
                sendBtn.setBackground(round(ACC, 0, 12));
                PressFx.attach(sendBtn);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.leftMargin = dp(8);
                bar.addView(sendBtn, lp);
                sendBtn.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        sendComment();
                    }
                });
            } else {
                TextView loginTip = tv("登录后发表评论", 13, ACC, true);
                loginTip.setGravity(Gravity.CENTER);
                loginTip.setPadding(0, dp(10), 0, dp(10));
                loginTip.setBackground(round(CARD, LINE, 12));
                PressFx.attach(loginTip);
                bar.addView(loginTip, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
                loginTip.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        Nav.enterForward = true;
                        Nav.pendingEnterDir = 1;
                        startActivity(new Intent(CommentsActivity.this, LoginActivity.class));
                        overridePendingTransition(0, 0);
                    }
                });
            }
            root.addView(bar);
        }

        if (Build.VERSION.SDK_INT >= 23) {
            sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                public void onScrollChange(View v, int sx, int sy, int oldx, int oldy) {
                    View child = sv.getChildAt(0);
                    if (child == null) return;
                    int remain = child.getBottom() - (sv.getHeight() + sv.getScrollY());
                    if (remain < dp(240)) loadNext();
                }
            });
        }

        if (number > 0) {
            LinearLayout h = card();
            addCardBox(h);
            TextView ht = tv(title.isEmpty() ? ("#" + number) : title, 15, TXT, true);
            h.addView(ht);
            TextView meta = tv("#" + number + (who.isEmpty() ? "" : "  @" + who)
                    + (date.isEmpty() ? "" : "  " + date), 11, ACC, false);
            meta.setPadding(0, dp(4), 0, 0);
            h.addView(meta);
            if (!body.isEmpty()) {
                TextView hb = tv(body, 12, SUB, false);
                hb.setPadding(0, dp(6), 0, 0);
                hb.setLineSpacing(dp(2), 1f);
                h.addView(hb);
            }
        }

        foot = tv("", 12, DIM, false);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(0, dp(14), 0, dp(10));
        foot.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                loadNext();
            }
        });
        listBox.addView(foot);
        uiLogged = Prefs.loggedIn(this);
        return root;
    }

    LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));
        box.setBackground(round(CARD, LINE, 18));
        return box;
    }

    void addCardBox(LinearLayout box) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        box.setLayoutParams(lp);
        insertBeforeFoot(box);
    }

    void setFoot(String s) {
        if (foot != null) foot.setText(s);
    }

    void insertBeforeFoot(View v) {
        if (foot != null && foot.getParent() == listBox) {
            int idx = listBox.indexOfChild(foot);
            listBox.addView(v, idx);
        } else {
            listBox.addView(v);
        }
    }

    void loadNext() {
        if (loading || !hasMore) return;
        loading = true;
        setFoot("加载中…");
        final int next = page + 1;
        // 缓存优先：先把上次的评论立即显示出来，网络结果回来再合并去重
        try {
            if (number > 0) {
                List<Gh.Reply> cr = Gh.cachedReplies(this, repo, number, next, 30);
                if (cr != null) for (Gh.Reply r : cr) addReply(r);
            } else {
                List<Gh.Comment> ci = Gh.cachedIssues(this, repo, next, 20);
                if (ci != null) for (Gh.Comment c : ci) addIssue(c);
            }
        } catch (Exception ignore) {
        }
        pool.execute(new Runnable() {
            public void run() {
                List<Gh.Comment> issuesR = null;
                List<Gh.Reply> repliesR = null;
                String err = null;
                try {
                    if (number > 0) repliesR = Gh.issueComments(CommentsActivity.this, repo, number, next, 30);
                    else issuesR = Gh.issues(CommentsActivity.this, repo, next, 20);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "加载失败" : e.getMessage();
                }
                final List<Gh.Comment> fi = issuesR;
                final List<Gh.Reply> fr = repliesR;
                final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        loading = false;
                        if (isFinishing()) return;
                        if (fe != null) {
                            setFoot(fe + "  点我重试");
                            return;
                        }
                        page = next;
                        int added = 0;
                        if (number > 0) {
                            if (fr != null) {
                                for (Gh.Reply r : fr) {
                                    addReply(r);
                                    added++;
                                }
                                hasMore = fr.size() >= 30;
                            } else hasMore = false;
                        } else {
                            if (fi != null) {
                                for (Gh.Comment c : fi) {
                                    addIssue(c);
                                    added++;
                                }
                                hasMore = fi.size() >= 20;
                                total += added;
                            } else hasMore = false;
                        }
                        if (number > 0 && page == 1 && total == 0 && !hasMore) {
                            setFoot("还没有回复");
                        } else if (!hasMore) {
                            setFoot(added == 0 ? "没有更多了" : "— 到底了 —");
                        } else {
                            setFoot("上滑或点这里加载更多");
                        }
                    }
                });
            }
        });
    }

    void addIssue(final Gh.Comment c) {
        if (c.number > 0 && !seenIssues.add(c.number)) return;
        LinearLayout box = card();
        addCardBox(box);
        TextView t = tv(c.title, 14, TXT, true);
        box.addView(t);
        TextView meta = tv("#" + c.number + (c.user.isEmpty() ? "" : "  @" + c.user)
                + (c.date.isEmpty() ? "" : "  " + c.date)
                + (c.replies > 0 ? "  " + c.replies + " 条回复" : ""), 11, ACC, false);
        meta.setPadding(0, dp(4), 0, 0);
        box.addView(meta);
        if (c.body != null && !c.body.isEmpty()) {
            TextView b = tv(c.body, 12, SUB, false);
            b.setMaxLines(3);
            b.setEllipsize(TextUtils.TruncateAt.END);
            b.setPadding(0, dp(6), 0, 0);
            box.addView(b);
        }
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(CommentsActivity.this, CommentsActivity.class);
                i.putExtra("repo", repo);
                i.putExtra("number", c.number);
                i.putExtra("title", c.title);
                i.putExtra("body", c.body);
                i.putExtra("who", c.user);
                i.putExtra("date", c.date);
                startActivity(i);
                overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
            }
        });
    }

    void addReply(Gh.Reply r) {
        if (r.id > 0 && !seenReplies.add(r.id)) return;
        total++;
        LinearLayout box = card();
        addCardBox(box);
        TextView meta = tv("@" + (r.user.isEmpty() ? "匿名" : r.user)
                + (r.date.isEmpty() ? "" : "  " + r.date), 11, ACC, false);
        box.addView(meta);
        TextView b = tv(r.body == null || r.body.isEmpty() ? "（空）" : r.body, 13, TXT, false);
        b.setPadding(0, dp(6), 0, 0);
        b.setLineSpacing(dp(2), 1f);
        box.addView(b);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Prefs.loggedIn(this) != uiLogged) recreate();
    }

    void sendComment() {
        if (input == null || sendBtn == null || sending) return;
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            Toast.makeText(this, "先写点内容", Toast.LENGTH_SHORT).show();
            return;
        }
        sending = true;
        sendBtn.setText("发送中…");
        final String tok = Prefs.token(this);
        new Thread(new Runnable() {
            public void run() {
                Gh.Reply posted = null;
                String err = null;
                try {
                    posted = Gh.postIssueComment(tok, repo, number, text);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "发送失败" : e.getMessage();
                }
                final Gh.Reply fp = posted;
                final String fe = err;
                ui.post(new Runnable() {
                    public void run() {
                        sending = false;
                        if (isFinishing()) return;
                        sendBtn.setText("发送");
                        if (fe != null) {
                            Toast.makeText(CommentsActivity.this, "发送失败：" + fe, Toast.LENGTH_LONG).show();
                            return;
                        }
                        input.setText("");
                        hideIme();
                        if (fp != null) {
                            addReply(fp);
                            Toast.makeText(CommentsActivity.this, "评论已发送", Toast.LENGTH_SHORT).show();
                            sv.post(new Runnable() {
                                public void run() {
                                    sv.fullScroll(View.FOCUS_DOWN);
                                }
                            });
                        }
                    }
                });
            }
        }).start();
    }

    void hideIme() {
        try {
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (im != null && input != null) im.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Exception ignore) {
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
        ui.removeCallbacksAndMessages(null);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }
}
