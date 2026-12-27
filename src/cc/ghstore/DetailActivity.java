package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.Locale;

/** 项目详情：作者、简介、统计、README、社区评论、收藏、AI 翻译实时用量。 */
public class DetailActivity extends Activity {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, WARN, ERR, GOLD, DIM, ONACC;

    String repo;
    String sig;
    Gh.Detail detail;
    String zhDesc, zhReadme;
    boolean showZh = true;

    LinearLayout content;
    View pageRoot;
    TextView titleView, descView, readmeTitle, stateView, toggleView, favBtn, aiBar, nameView, dlBtn, actionBtn, saveBtn;
    File pendingSaveFile, pendingActionFile;
    MarkdownView readmeView;
    ScrollView scrollSv;
    final android.os.Handler dlUi = new android.os.Handler(android.os.Looper.getMainLooper());
    boolean dlPolling = false, dlHadActive = false, startingDl = false, extPrep = false, picking = false;
    String zhName;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        repo = getIntent().getStringExtra("repo");
        if (repo == null) {
            finish();
            return;
        }
        Net.token = Prefs.token(this);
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
        buildUi();
        load();
        enterAnim();
    }

    void enterAnim() {
        int d = Nav.pendingEnterDir;
        if (d == 0) d = 1;
        else Nav.pendingEnterDir = 0;
        if (pageRoot == null) return;
        float w = getResources().getDisplayMetrics().widthPixels;
        Nav.enter(pageRoot, d * w);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!sig.equals(Palette.sig(this))) {
            recreate();
            return;
        }
        startDlPoll();
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    Drawable round(int fill, int stroke) {
        return Glass.make(this, fill, stroke, 16, true);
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
        LinearLayout root = new LinearLayout(this);
        pageRoot = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));
        root.setFitsSystemWindows(false);

        FrameLayout top = new FrameLayout(this);
        top.setBackgroundColor(0x00000000);
        top.setPadding(dp(12), dp(14), dp(12), dp(6));

        TextView back = tv("‹ 返回", 14, TXT, false);
        back.setPadding(dp(4), dp(4), dp(10), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                finish();
            }
        });
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(back, blp);

        String titleName = repo.contains("/") ? repo.substring(repo.indexOf('/') + 1) : repo;
        titleView = tv(titleName, 19, TXT, true);
        titleView.setGravity(Gravity.CENTER);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = dp(64);
        tlp.rightMargin = dp(64);
        tlp.gravity = Gravity.CENTER;
        top.addView(titleView, tlp);

        ImageView open = new ImageView(this);
        open.setImageResource(R.drawable.ic_open_link);
        open.setColorFilter(ACC);
        open.setScaleType(ImageView.ScaleType.FIT_CENTER);
        open.setPadding(dp(10), dp(10), dp(10), dp(10));
        // 顶部图标使用透明底色
        open.setBackground(null);
        PressFx.attach(open);
        open.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/" + repo)));
                } catch (Exception ignore) {
                }
            }
        });
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(dp(42), dp(42));
        olp.gravity = Gravity.END | Gravity.CENTER_VERTICAL;
        top.addView(open, olp);
        root.addView(top);

        TextView repoSub = tv(repo, 11, DIM, false);
        repoSub.setGravity(Gravity.CENTER);
        repoSub.setSingleLine(true);
        repoSub.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        repoSub.setPadding(dp(16), 0, dp(16), dp(4));
        root.addView(repoSub);

        aiBar = tv("", 11, ACC, false);
        aiBar.setPadding(dp(16), dp(2), dp(16), dp(4));
        aiBar.setVisibility(View.GONE);
        root.addView(aiBar);

        ScrollView sv = new NoScrollView(this);
        scrollSv = sv;
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(2), dp(14), dp(28));
        sv.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        final TopFadeLayout listWrap = new TopFadeLayout(this);
        listWrap.setFadeHeight(dp(20));
        listWrap.addView(sv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        sv.getViewTreeObserver().addOnScrollChangedListener(
                new android.view.ViewTreeObserver.OnScrollChangedListener() {
            public void onScrollChanged() {
                listWrap.setFadeActive(sv.getScrollY() > 0);
            }
        });
        root.addView(listWrap, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(0x00000000);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(shell);
        Bars.full(this, root);

        stateView = tv("加载中…", 13, SUB, false);
        stateView.setPadding(dp(6), dp(20), 0, 0);
        stateView.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { load(); }
        });
        content.addView(stateView);
    }

    void card(LinearLayout box) {
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        box.setBackground(round(CARD, LINE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(Design.SPACE_12);
        content.addView(box, lp);
    }

    // ------------------------------------------------------------- 加载

    void load() {
        // 缓存优先：先用磁盘缓存秒开，网络在后台刷新
        final Gh.Detail cached = Gh.cachedDetail(this, repo);
        if (cached != null) {
            detail = cached;
            buildContent(cached);
            translateAll();
        }
        new Thread(new Runnable() {
            public void run() {
                final Gh.Detail d = Gh.detail(repo);
                if (d.error == null) Gh.cacheDetail(DetailActivity.this, d);
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (d.error != null) {
                            boolean removed = d.error.contains("屏蔽") || d.error.contains("不存在");
                            if (removed) {
                                // GitHub 已删除或屏蔽：隐藏缓存内容，不再显示被屏蔽项目
                                int keepY = scrollSv != null ? scrollSv.getScrollY() : 0;
                                content.removeAllViews();
                                TextView blocked = tv("该项目已被 GitHub 屏蔽或已删除", 14, WARN, false);
                                blocked.setGravity(Gravity.CENTER);
                                blocked.setPadding(dp(16), dp(80), dp(16), dp(16));
                                content.addView(blocked);
                                if (scrollSv != null) scrollSv.scrollTo(0, 0);
                                return;
                            }
                            if (cached == null) {
                                stateView.setText("加载失败：" + d.error);
                                stateView.setTextColor(WARN);
                            } else {
                                stateView.setText("显示的是缓存内容  刷新失败：" + d.error);
                                stateView.setTextColor(WARN);
                            }
                            return;
                        }
                        Prefs.starPut(DetailActivity.this, repo, d.stars);
                        boolean sameText = cached != null
                                && sameText(cached.desc, d.desc) && sameText(cached.readme, d.readme);
                        detail = d;
                        if (cached == null) {
                            buildContent(d);
                            translateAll();
                        } else if (!Gh.detailToJson(cached).equals(Gh.detailToJson(d)) && !sameText) {
                            // 仅当简介 / README 真正变化时才重建整页；重建后恢复原滚动位置，避免闪屏与回顶
                            final int keepY = scrollSv != null ? scrollSv.getScrollY() : 0;
                            buildContent(d);
                            if (scrollSv != null) {
                                scrollSv.post(new Runnable() {
                                    public void run() { scrollSv.scrollTo(0, keepY); }
                                });
                            }
                            translateAll();
                        }
                        // 简介与 README 未变化时只更新内存中的 detail（星标/评论等），不重建页面，避免翻译后闪屏
                    }
                });
            }
        }).start();
    }

    void buildContent(Gh.Detail d) {
        if (d.desc != null && !d.desc.isEmpty()) Prefs.descPut(this, repo, d.desc);
        content.removeAllViews();
        titleView.setText(repo.contains("/") ? repo.substring(repo.indexOf('/') + 1) : repo);

        // 简介卡（作者 + 收藏）
        LinearLayout box = new LinearLayout(this);
        card(box);
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        TextView lb = tv("简介", 12, DIM, true);
        h.addView(lb, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        toggleView = tv("译文", 11, ACC, false);
        toggleView.setPadding(dp(6), dp(2), dp(2), dp(2));
        toggleView.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                showZh = !showZh;
                applyText();
            }
        });
        h.addView(toggleView);
        box.addView(h);

        // 项目名称（译名）直接显示在简介上方，同一张卡片
        String origName = repo.contains("/") ? repo.substring(repo.indexOf('/') + 1) : repo;
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        String avUrl = d.avatar;
        if (avUrl == null || avUrl.isEmpty()) {
            String ow = repo.contains("/") ? repo.substring(0, repo.indexOf('/')) : "";
            if (!ow.isEmpty()) avUrl = "https://avatars.githubusercontent.com/" + ow + "?s=96";
        }
        ImageView avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(Glass.make(this, CARD, LINE, 8, false));
        avatar.setClipToOutline(true);
        ImageLoader.load(avatar, avUrl, dp(Design.SIZE_40), dp(Design.SIZE_40));
        LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(Design.SIZE_40), dp(Design.SIZE_40));
        avlp.rightMargin = dp(Design.SPACE_8);
        nameRow.addView(avatar, avlp);
        nameView = tv(zhName != null && !zhName.isEmpty() ? zhName : origName, 17, ACC, true);
        nameView.setPadding(0, 0, 0, 0);
        nameRow.addView(nameView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams nrlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nrlp.topMargin = dp(Design.SPACE_8);
        nrlp.bottomMargin = dp(Design.SPACE_4);
        box.addView(nameRow, nrlp);

        descView = tv(d.desc.isEmpty() ? "（没有简介）" : d.desc, 13, TXT, false);
        descView.setPadding(0, dp(6), 0, 0);
        descView.setTextIsSelectable(true);
        box.addView(descView);

        // 统计 + topics 合并为一张信息卡，简化页面层级
        LinearLayout st = new LinearLayout(this);
        card(st);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(stat("★ " + Gh.starText(d.stars)), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(stat("Fork " + Gh.starText(d.forks)), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(stat(d.language.isEmpty() ? "未知语言" : d.language), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        st.addView(row);
        TextView meta = tv((d.license.isEmpty() ? "" : "许可证 " + d.license + "   ")
                + (d.updated.isEmpty() ? "" : "最近更新 " + d.updated), 11, DIM, false);
        meta.setPadding(0, dp(8), 0, 0);
        st.addView(meta);
        if (!d.topics.isEmpty()) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout chips = new LinearLayout(this);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            for (String t : d.topics) {
                TextView c = tv(t, 11, ACC, false);
                c.setPadding(dp(10), dp(5), dp(10), dp(5));
                c.setBackground(pill(CARD, LINE));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                clp.rightMargin = dp(6);
                chips.addView(c, clp);
            }
            hs.addView(chips);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = dp(8);
            st.addView(hs, tlp);
        }

        // 下载按钮 + 下载完成后的安装/保存按钮
        LinearLayout dlRow = new LinearLayout(this);
        dlRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView dl = tv("下载", 15, ONACC, true);
        dlBtn = dl;
        dl.setGravity(Gravity.CENTER);
        dl.setSingleLine(true);
        dl.setPadding(dp(12), dp(14), dp(12), dp(14));
        dl.setBackground(pill(ACC, 0));
        PressFx.attach(dl);
        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                onDownloadClick();
            }
        });
        dlRow.addView(dl, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        actionBtn = tv("安装", 15, ONACC, true);
        actionBtn.setGravity(Gravity.CENTER);
        actionBtn.setSingleLine(true);
        actionBtn.setPadding(dp(12), dp(14), dp(12), dp(14));
        actionBtn.setBackground(pill(ACC, 0));
        actionBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        alp.leftMargin = dp(8);
        dlRow.addView(actionBtn, alp);
        PressFx.attach(actionBtn);
        actionBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                String t = actionBtn.getText().toString();
                if (t.equals("安装")) {
                    File f = pendingActionFile;
                    if (f != null && f.exists()) UpdateChecker.installApk(DetailActivity.this, f);
                } else {
                    File f = pendingActionFile;
                    if (f != null && f.exists()) startSaveFile(f);
                }
            }
        });
        saveBtn = tv("保存", 14, ACC, true);
        saveBtn.setGravity(Gravity.CENTER);
        saveBtn.setSingleLine(true);
        saveBtn.setPadding(dp(12), dp(14), dp(12), dp(14));
        saveBtn.setBackground(pill(0, LINE));
        saveBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        sblp.leftMargin = dp(8);
        dlRow.addView(saveBtn, sblp);
        PressFx.attach(saveBtn);
        saveBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (pendingActionFile != null && pendingActionFile.exists()) startSaveFile(pendingActionFile);
            }
        });
        // 收藏与下载/安装放在同一行，减少详情页纵向层级
        boolean fav = Prefs.favHas(this, repo);
        favBtn = tv(fav ? "★ 已收藏" : "☆ 收藏", 14, fav ? GOLD : TXT, true);
        favBtn.setGravity(Gravity.CENTER);
        favBtn.setSingleLine(true);
        favBtn.setPadding(dp(12), dp(14), dp(12), dp(14));
        favBtn.setBackground(fav ? pill(0x22E3B341, 0) : pill(CARD, LINE));
        PressFx.attach(favBtn);
        favBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (Prefs.loggedIn(DetailActivity.this)) {
                    toggleGithubStar();
                } else {
                    Prefs.favToggle(DetailActivity.this, repo);
                    updateFavBtn();
                }
            }
        });
        LinearLayout.LayoutParams fblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fblp.leftMargin = dp(Design.SPACE_8);
        dlRow.addView(favBtn, fblp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(2);
        dlp.bottomMargin = dp(10);
        content.addView(dlRow, dlp);

        // 下载状态行（重新挂到内容里，加载完成后不会被 content.removeAllViews 移除）
        stateView = tv("", 12, SUB, false);
        stateView.setPadding(dp(2), dp(2), dp(2), dp(8));
        stateView.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { load(); }
        });
        content.addView(stateView);

        // README
        LinearLayout rb = new LinearLayout(this);
        card(rb);
        readmeTitle = tv("README", 12, DIM, true);
        rb.addView(readmeTitle);
        readmeView = new MarkdownView(this);
        readmeView.setPadding(0, dp(8), 0, 0);
        readmeView.render(d.readme);
        rb.addView(readmeView);

        // 社区评论（来自 GitHub Issues）
        if (d.comments != null && !d.comments.isEmpty()) {
            LinearLayout cb = new LinearLayout(this);
            card(cb);
            TextView ct = tv("评论  来自 GitHub Issues", 12, DIM, true);
            cb.addView(ct);
            for (final Gh.Comment cm : d.comments) {
                LinearLayout crow = new LinearLayout(this);
                crow.setOrientation(LinearLayout.VERTICAL);
                crow.setPadding(0, dp(8), 0, dp(2));
                TextView who = tv("@" + (cm.user.isEmpty() ? "匿名" : cm.user)
                        + (cm.date.isEmpty() ? "" : "  " + cm.date)
                        + (cm.replies > 0 ? "  " + cm.replies + " 条回复" : ""), 11, ACC, false);
                who.setPadding(0, dp(2), 0, dp(2));
                crow.addView(who);
                TextView title = tv(cm.title, 13, TXT, true);
                crow.addView(title);
                if (cm.body != null && !cm.body.isEmpty()) {
                    TextView body = tv(cm.body, 12, SUB, false);
                    body.setPadding(0, dp(3), 0, dp(2));
                    body.setMaxLines(3);
                    body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    crow.addView(body);
                }
                crow.setOnClickListener(new View.OnClickListener() {
                    public void onClick(View v) {
                        openComments(cm);
                    }
                });
                cb.addView(crow);
            }
            TextView more = tv("查看全部评论 ›", 12, ACC, false);
            more.setPadding(0, dp(8), 0, 0);
            more.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    Intent i = new Intent(DetailActivity.this, CommentsActivity.class);
                    i.putExtra("repo", repo);
                    i.putExtra("number", 0);
                    Nav.enterForward = true;
                    startActivity(i);
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                }
            });
            cb.addView(more);
        } else {
            LinearLayout cb = new LinearLayout(this);
            card(cb);
            TextView ct = tv("评论  来自 GitHub Issues", 12, DIM, true);
            cb.addView(ct);
            TextView none = tv("这个项目暂时没有 Issue 评论", 12, SUB, false);
            none.setPadding(0, dp(6), 0, 0);
            cb.addView(none);
        }


        // 预加载的详情可能没有评论（旧缓存），不强制刷新
    }

    TextView stat(String s) {
        TextView t = tv(s, 12, TXT, true);
        t.setGravity(Gravity.CENTER);
        t.setFontFeatureSettings("tnum");
        return t;
    }

    static boolean sameText(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    void setTextIfChanged(TextView v, String txt) {
        if (v == null) return;
        CharSequence cur = v.getText();
        if (cur != null && cur.toString().equals(txt)) return;
        v.setText(txt);
    }

    void applyText() {
        if (detail == null || descView == null) return;
        boolean hasZh = zhDesc != null && !zhDesc.isEmpty();
        setTextIfChanged(descView, showZh && hasZh ? zhDesc : detail.desc);
        boolean rz = zhReadme != null && !zhReadme.isEmpty();
        if (readmeView != null) {
            String r = showZh && rz ? zhReadme : detail.readme;
            if (readmeView.getTag() == null || !r.equals(readmeView.getTag())) {
                readmeView.setTag(r);
                readmeView.render(r);
            }
        }
        String origName = repo.contains("/") ? repo.substring(repo.indexOf('/') + 1) : repo;
        if (nameView != null) {
            setTextIfChanged(nameView, showZh && zhName != null && !zhName.isEmpty() ? zhName : origName);
        }
        setTextIfChanged(toggleView, showZh && (hasZh || rz) ? "原文" : "译文");
    }

    void openComments(Gh.Comment cm) {
        Intent i = new Intent(this, CommentsActivity.class);
        i.putExtra("repo", repo);
        i.putExtra("number", cm.number);
        i.putExtra("title", cm.title);
        i.putExtra("body", cm.body);
        i.putExtra("who", cm.user);
        i.putExtra("date", cm.date);
        Nav.enterForward = true;
        startActivity(i);
        overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
    }

    void onDownloadClick() {
        String t = dlBtn == null ? "" : dlBtn.getText().toString();
        boolean preparing = startingDl || DlProgress.isPreparing(repo) || "准备中".equals(t);
        boolean active = DlProgress.activeByRepo(this).containsKey(repo);
        if (preparing || active) {
            Downloader.cancel(this, repo);
            startingDl = false;
            extPrep = false;
            if (dlBtn != null) {
                dlBtn.setEnabled(true);
                dlBtn.setText("下载");
            }
            if (stateView != null) {
                stateView.setTextColor(SUB);
                stateView.setText("已取消下载");
            }
            return;
        }
        if (picking) return;
        picking = true;
        if (dlBtn != null) {
            dlBtn.setEnabled(false);
            dlBtn.setText("获取版本…");
        }
        pickVersion();
    }

    void pickVersion() {
        if (actionBtn != null) actionBtn.setVisibility(View.GONE);
        if (saveBtn != null) saveBtn.setVisibility(View.GONE);
        Downloader.pick(this, repo, new Downloader.OnPick() {
            public void onPick(final Gh.Asset a, final String version) {
                picking = false;
                stateView.setText("检测最快通道…");
                stateView.setTextColor(SUB);
                startingDl = true;
                if (dlBtn != null) {
                    dlBtn.setText("准备中");
                    dlBtn.setEnabled(true);
                }
                Downloader.start(DetailActivity.this, repo, version, a, new Downloader.StartCb() {
                    public void onStart(long id, int channel) {
                        startingDl = false;
                        if (dlBtn != null) {
                            dlBtn.setEnabled(true);
                            dlBtn.setText("下载中 0%");
                        }
                        stateView.setText("已加入下载：" + a.name + "  通道 " + Net.DL_NAMES[channel]
                               );
                        stateView.setTextColor(OK);
                    }

                    public void onErr(String msg) {
                        startingDl = false;
                        if (dlBtn != null) {
                            dlBtn.setEnabled(true);
                            dlBtn.setText("下载");
                        }
                        if ("已取消".equals(msg)) {
                            stateView.setText("已取消下载");
                            stateView.setTextColor(SUB);
                        } else {
                            stateView.setText("下载失败：" + msg);
                            stateView.setTextColor(WARN);
                        }
                    }
                });
            }
        }, new Runnable() {
            public void run() {
                picking = false;
                if (!startingDl && dlBtn != null) {
                    dlBtn.setEnabled(true);
                    if ("获取版本…".equals(dlBtn.getText().toString())) dlBtn.setText("下载");
                }
            }
        });
    }

    void startDlPoll() {
        if (dlPolling) return;
        dlPolling = true;
        dlUi.post(new Runnable() {
            public void run() {
                if (!dlPolling || repo == null) return;
                if (startingDl) {
                    dlUi.postDelayed(this, DlProgress.POLL_MS);
                    return;
                }
                if (DlProgress.isPreparing(repo)) {
                    extPrep = true;
                    if (dlBtn != null) dlBtn.setText("准备中");
                    if (stateView != null) {
                        stateView.setTextColor(SUB);
                        stateView.setText("检测最快通道…");
                    }
                    dlUi.postDelayed(this, DlProgress.POLL_MS);
                    return;
                }
                if (extPrep) {
                    extPrep = false;
                    if (dlBtn != null && "准备中".equals(dlBtn.getText().toString())) {
                        dlBtn.setText("下载");
                    }
                }
                DlProgress.Row r = DlProgress.latestByRepo(DetailActivity.this).get(repo);
                if (r != null && r.active()) {
                    dlHadActive = true;
                    int pct = r.pct();
                    boolean hasSize = r.total > 0;
                    if (dlBtn != null) dlBtn.setText(hasSize ? pct + "%" : "下载中");
                    if (stateView != null) {
                        stateView.setTextColor(SUB);
                        stateView.setText("下载中：" + r.title + (hasSize ? "  " + pct + "%" : ""));
                    }
                } else {
                    boolean had = dlHadActive;
                    dlHadActive = false;
                    if (dlBtn != null && dlBtn.getText().toString().startsWith("下载中")) {
                        dlBtn.setText("下载");
                    }
                    if (r != null && r.status == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                        File f = Prefs.apkFile(DetailActivity.this, r.title);
                        if (f.exists() && f.length() > 0) {
                            pendingActionFile = f;
                            boolean apk = r.title != null && r.title.toLowerCase().endsWith(".apk");
                            if (actionBtn != null) {
                                actionBtn.setText(apk ? "安装" : "保存");
                                actionBtn.setVisibility(View.VISIBLE);
                            }
                            if (saveBtn != null) {
                                saveBtn.setVisibility(apk ? View.VISIBLE : View.GONE);
                            }
                            if (dlBtn != null && !DlProgress.isPreparing(repo)) dlBtn.setText("下载");
                        }
                        if (stateView != null) {
                            String cur = stateView.getText() == null ? "" : stateView.getText().toString();
                            if (had || cur.isEmpty() || cur.startsWith("已下载") || cur.startsWith("已加入下载")) {
                                stateView.setTextColor(OK);
                                stateView.setText("已下载：" + r.title);
                            }
                        }
                    }
                }
                dlUi.postDelayed(this, DlProgress.POLL_MS);
            }
        });
    }

    void startSaveFile(File f) {
        try {
            pendingSaveFile = f;
            FolderSave.pick(this, f, 7792);
        } catch (Exception e) {
            Toast.makeText(this, "打开保存位置失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 7792) return;
        File src = pendingSaveFile;
        pendingSaveFile = null;
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        try {
            String msg = FolderSave.save(this, data, src);
            if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "保存失败：" + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        dlPolling = false;
        dlUi.removeCallbacksAndMessages(null);
    }

    boolean starBusy = false;

    void updateFavBtn() {
        if (favBtn == null) return;
        boolean fav = Prefs.favHas(this, repo);
        favBtn.setText(fav ? "★ 已收藏" : "☆ 收藏");
        favBtn.setTextColor(fav ? GOLD : TXT);
        favBtn.setBackground(fav ? pill(0x22E3B341, 0) : pill(CARD, LINE));
    }

    /** 已登录时收藏 = GitHub 星标，先请求 GitHub 成功后再更新本地。 */
    void toggleGithubStar() {
        if (starBusy) return;
        final boolean add = !Prefs.favHas(this, repo);
        final String tok = Prefs.token(this);
        starBusy = true;
        favBtn.setText(add ? "收藏中…" : "取消中…");
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                try {
                    Gh.setStar(tok, repo, add);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "同步失败" : e.getMessage();
                }
                final String fe = err;
                runOnUiThread(new Runnable() {
                    public void run() {
                        starBusy = false;
                        if (fe != null) {
                            updateFavBtn();
                            Toast.makeText(DetailActivity.this, "同步 GitHub 收藏失败：" + fe, Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (add != Prefs.favHas(DetailActivity.this, repo)) {
                            Prefs.favToggle(DetailActivity.this, repo);
                        }
                        updateFavBtn();
                        Toast.makeText(DetailActivity.this,
                                add ? "已同步到 GitHub 星标" : "已从 GitHub 星标移除", Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }).start();
    }

    // ----------------------------------------------------------- 翻译

    void translateAll() {
        if (detail == null) return;
        updateAiBar("翻译中");
        translateName();
        translateDesc();
        translateReadme();
    }

    void translateName() {
        final String nm = repo.contains("/") ? repo.substring(repo.indexOf('/') + 1) : repo;
        Trans.zh(this, nm, new Trans.Cb() {
            public void done(final String zh, final String err) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (zh != null && !zh.trim().isEmpty()) {
                            zhName = zh.trim();
                            applyText();
                        }
                    }
                });
            }
        });
    }

    void updateAiBar(String state) {
        if (!Trans.aiOn(this)) {
            aiBar.setVisibility(View.GONE);
            return;
        }
        aiBar.setVisibility(View.VISIBLE);
        aiBar.setText("AI 翻译（" + state + "）  本次已用 " + Trans.sessionTokens + " tokens  预估 ¥"
                + String.format(Locale.US, "%.4f", Trans.sessionCostUsd * 7.2));
    }

    void translateDesc() {
        Trans.zh(this, detail.desc, new Trans.Cb() {
            public void done(final String zh, final String err) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (zh != null && !zh.isEmpty()) {
                            zhDesc = zh;
                            applyText();
                        }
                        updateAiBar("已完成");
                    }
                });
            }
        });
    }

    void translateReadme() {
        if (detail.readme == null || detail.readme.isEmpty()) return;
        if (readmeTitle != null) readmeTitle.setText("README  翻译中…");
        Trans.zhMarkdown(this, detail.readme, new Trans.Cb() {
            public void done(final String zh, final String err) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (zh != null && !zh.isEmpty()) zhReadme = zh;
                        if (readmeTitle != null) {
                            readmeTitle.setText(err == null ? "README  已自动翻译" : "README  翻译不可用，显示原文");
                        }
                        applyText();
                        updateAiBar("已完成");
                    }
                });
            }
        });
    }

    boolean leaving = false;

    public void finish() {
        if (leaving || pageRoot == null || pageRoot.getWidth() == 0) {
            doFinish();
            return;
        }
        leaving = true;
        float w = getResources().getDisplayMetrics().widthPixels;
        pageRoot.animate().translationX(w).setDuration(Nav.EXIT_MS)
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
