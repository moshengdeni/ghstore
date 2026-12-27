package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;

/** 收藏页：只显示本地收藏的项目，样式同下载页。 */
public class FavoritesActivity extends Activity implements Dock.Host {

    Palette p;
    int BG, CARD, LINE, TXT, SUB, ACC, OK, WARN, ERR, GOLD, DIM, ONACC;
    String sig = "";

    LinearLayout root, listBox;
    int cardAnim = 0;
    View contentView;
    TextView syncView, favChip0, favChip1;
    boolean syncing = false;
    int favTab = 0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        loadPalette();
        buildUi();
    }

    void loadPalette() {
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        ACC = p.accent; OK = p.ok; WARN = p.warn; ERR = p.err; GOLD = p.gold; DIM = p.dim;
        ONACC = p.onAccent;
        sig = Palette.sig(this);
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    Drawable round(int fill, int stroke, float r) {
        return Glass.make(this, fill, stroke, r, true);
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
        top.setBackgroundColor(0x00000000);
        top.setPadding(dp(16), dp(14), dp(16), dp(6));
        TextView title = tv("收藏", 19, TXT, true);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        top.addView(title, tlp);
        root.addView(top);

        // 收藏分类：项目收藏 / 模块收藏（模块收藏仅保存在本机）
        LinearLayout catRow = new LinearLayout(this);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        catRow.setGravity(Gravity.CENTER_VERTICAL);
        catRow.setPadding(dp(16), 0, dp(16), 6);
        favChip0 = tv("项目收藏", 12, ONACC, true);
        favChip1 = tv("模块收藏", 12, SUB, true);
        for (int i = 0; i < 2; i++) {
            final int idx = i;
            TextView chip = i == 0 ? favChip0 : favChip1;
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            PressFx.attach(chip);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    favTab = idx;
                    styleFavChips();
                    render();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            catRow.addView(chip, lp);
        }
        root.addView(catRow);
        styleFavChips();

        syncView = tv("", 11, DIM, false);
        syncView.setGravity(Gravity.START);
        syncView.setPadding(dp(16), 0, dp(16), dp(6));
        root.addView(syncView);

        final TopFadeLayout content = new TopFadeLayout(this);
        content.setFadeHeight(dp(20));
        contentView = content;
        ScrollView sv = new NoScrollView(this);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        listBox.setPadding(dp(16), dp(4), dp(16), dp(104));
        sv.addView(listBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        content.addView(sv, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (Build.VERSION.SDK_INT >= 23) {
            sv.setOnScrollChangeListener(new View.OnScrollChangeListener() {
                public void onScrollChange(View v, int sx, int sy, int oldx, int oldy) {
                    content.setFadeActive(sy > 0);
                }
            });
        }
        root.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        FrameLayout shell = new FrameLayout(this);
        shell.setBackgroundColor(0x00000000);
        shell.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (!Dock.isEmbedded(this)) Dock.overlay(shell, this, Dock.FAVORITE);
        setContentView(shell);
        if (Dock.isEmbedded(this)) Bars.embedded(this); else Bars.full(this, root);
        render();
        fetchMissingStars();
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

    @Override
    protected void onResume() {
        super.onResume();
        if (!sig.equals(Palette.sig(this))) {
            recreate();
            return;
        }
        if (favTab == 1) {
            if (listBox != null) render();
            playEnter();
            return;
        }
        if (listBox != null) render();
        fetchMissingStars();
        if (Prefs.loggedIn(this)) syncFromGithub();
        playEnter();
    }

    void fetchMissingStars() {
        final java.util.List<String> missing = new java.util.ArrayList<String>();
        for (String f : Prefs.favList(this)) {
            if (Prefs.starGet(this, f) < 0) missing.add(f);
        }
        if (missing.isEmpty()) return;
        new Thread(new Runnable() {
            public void run() {
                try {
                    Gh.starsOf(FavoritesActivity.this, missing, false);
                } catch (Exception ignore) {
                }
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (listBox != null && !isFinishing()) render();
                    }
                });
            }
        }).start();
    }

    void syncFromGithub() {
        if (syncing) return;
        syncing = true;
        final String tok = Prefs.token(this);
        new Thread(new Runnable() {
            public void run() {
                try {
                    Gh.syncStarred(FavoritesActivity.this, tok);
                } catch (Exception ignore) {
                }
                syncing = false;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (!isFinishing() && listBox != null) {
                            render();
                            fetchMissingStars();
                        }
                    }
                });
            }
        }).start();
    }

    void render() {
        listBox.removeAllViews();
        cardAnim = 0;
        if (syncView != null) {
            if (favTab == 1) {
                syncView.setText("模块收藏仅保存在本机，不参与 GitHub 同步");
            } else if (Prefs.loggedIn(this)) {
                syncView.setText("已与 GitHub @" + Prefs.ghUser(this) + " 的星标同步");
            } else {
                syncView.setText("本地收藏  登录 GitHub 后可多设备同步");
            }
        }
        if (favTab == 1) { renderModules(); return; }
        List<String> favs = Prefs.favList(this);
        if (favs.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(90), 0, 0);
            TextView ic = tv("☆", 40, LINE, true);
            ic.setGravity(Gravity.CENTER);
            empty.addView(ic);
            TextView t = tv("还没有收藏", 15, SUB, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, 0);
            empty.addView(t);
            TextView h = tv("在首页或详情页点右上角的 ☆ 即可收藏", 12, DIM, false);
            h.setGravity(Gravity.CENTER);
            h.setPadding(0, dp(6), 0, 0);
            empty.addView(h);
            listBox.addView(empty);
            return;
        }
        for (String full : favs) addCard(full);
    }

    void addCard(final String full) {
        long stars = Prefs.starGet(this, full);
        if (stars < 0) stars = Preset.stars(full);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        box.setBackground(round(CARD, LINE, 18));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        String owner = full.contains("/") ? full.substring(0, full.indexOf('/')) : "";
        String avUrl = owner.isEmpty() ? "" : "https://avatars.githubusercontent.com/" + owner + "?s=96";
        ImageView avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(Glass.make(this, CARD, LINE, 8, false));
        avatar.setClipToOutline(true);
        ImageLoader.load(avatar, avUrl, dp(Design.SIZE_32), dp(Design.SIZE_32));
        LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(dp(Design.SIZE_32), dp(Design.SIZE_32));
        avlp.rightMargin = dp(Design.SPACE_8);
        head.addView(avatar, avlp);
        String shortName = full.contains("/") ? full.substring(full.indexOf('/') + 1) : full;
        TextView title = tv(shortName, 15, TXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView star = tv(stars >= 0 ? ("★ " + Gh.starText(stars)) : "★ …", 11, GOLD, false);
        star.setPadding(dp(4), dp(3), 0, dp(3));
        star.setVisibility(View.VISIBLE);
        head.addView(star);
        box.addView(head);

        TextView repoLine = tv(full, 11, DIM, false);
        repoLine.setSingleLine(true);
        repoLine.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        repoLine.setPadding(0, dp(2), 0, 0);
        box.addView(repoLine);

        String d = Prefs.descGet(this, full);
        if (d == null || d.isEmpty()) d = Preset.descOf(full);
        TextView desc = tv(d == null || d.isEmpty() ? "（没有简介）" : d, 12, SUB, false);
        desc.setPadding(0, dp(6), 0, 0);
        desc.setSingleLine(false);
        desc.setMinLines(2);
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(desc);

        final TextView dl = tv("下载文件", 14, ACC, true);
        dl.setGravity(Gravity.CENTER);
        dl.setPadding(dp(10), dp(11), dp(10), dp(11));
        dl.setBackground(round(Glass.wash(ACC), 0, 16));
        PressFx.attach(dl);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(12);
        box.addView(dl, dlp);

        final TextView status = tv("", 11, SUB, false);
        status.setPadding(0, dp(7), 0, 0);
        status.setVisibility(View.GONE);
        box.addView(status);

        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Downloader.pick(FavoritesActivity.this, full, new Downloader.OnPick() {
                    public void onPick(final Gh.Asset a, final String version) {
                        status.setVisibility(View.VISIBLE);
                        status.setTextColor(SUB);
                        status.setText("检测最快通道…");
                        Downloader.start(FavoritesActivity.this, full, version, a, new Downloader.StartCb() {
                            public void onStart(long id, int channel) {
                                status.setText("已加入下载：" + a.name + "  " + Net.DL_NAMES[channel]
                                       );
                                status.setTextColor(OK);
                            }

                            public void onErr(String msg) {
                                status.setText("下载失败：" + msg);
                                status.setTextColor(ERR);
                            }
                        });
                    }
                });
            }
        });
        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Intent i = new Intent(FavoritesActivity.this, DetailActivity.class);
                i.putExtra("repo", full);
                Nav.enterForward = true;
                Nav.pendingEnterDir = 1;
                startActivity(i);
                overridePendingTransition(0, 0);
            }
        });
        LinearLayout wrap = new LinearLayout(this);
        wrap.addView(box, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = dp(12);
        int idx = cardAnim++;
        float f = Math.min(1f, idx / 8f);
        f = f * f * (3f - 2f * f);
        if (f > 0.02f) {
            long delay = 60L + Math.min(idx, 9) * 80L;
            Springs.y(wrap, dp(34) * f, 0, delay, 260f, 22f, null);
            Springs.scale(wrap, 1f - 0.06f * f, 1f, delay, 240f, 22f, null);
        }
        listBox.addView(wrap, wlp);
    }

    void styleFavChips() {
        if (favChip0 == null || favChip1 == null) return;
        TextView[] chips = {favChip0, favChip1};
        for (int i = 0; i < 2; i++) {
            boolean on = i == favTab;
            chips[i].setTextColor(on ? ONACC : SUB);
            chips[i].setBackground(on ? Glass.make(this, ACC, 0, 999, false)
                    : Glass.make(this, 0, LINE, 999, false));
        }
    }

    void renderModules() {
        List<RootModule> favs = RootModule.favorites(this);
        if (favs.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(90), 0, 0);
            TextView ic = tv("☆", 40, LINE, true);
            ic.setGravity(Gravity.CENTER);
            empty.addView(ic);
            TextView t = tv("还没有收藏模块", 15, SUB, false);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, dp(10), 0, 0);
            empty.addView(t);
            TextView h = tv("在 Root 模块页点 ☆ 即可收藏", 12, DIM, false);
            h.setGravity(Gravity.CENTER);
            h.setPadding(0, dp(6), 0, 0);
            empty.addView(h);
            listBox.addView(empty);
            return;
        }
        for (RootModule m : favs) addModuleCard(m);
    }

    void addModuleCard(final RootModule m) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        box.setBackground(round(CARD, LINE, 18));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        View icon = RootModuleIcon.make(this, m, 32);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(32), dp(32));
        ilp.rightMargin = dp(8);
        head.addView(icon, ilp);
        TextView title = tv(m.name, 15, TXT, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        final TextView fav = tv("★", 18, GOLD, false);
        fav.setPadding(dp(8), dp(2), 0, dp(2));
        PressFx.attach(fav);
        fav.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                RootModule.toggleFavorite(FavoritesActivity.this, m);
                toast("已取消收藏");
                render();
            }
        });
        head.addView(fav);
        box.addView(head);

        TextView line = tv(m.id + "  ·  " + m.source, 11, DIM, false);
        line.setSingleLine(true);
        line.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        line.setPadding(0, dp(3), 0, 0);
        box.addView(line);

        TextView desc = tv(m.summary == null || m.summary.isEmpty() ? "（没有简介）" : m.summary,
                12, SUB, false);
        desc.setPadding(0, dp(6), 0, 0);
        desc.setMinLines(2);
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(desc);

        LinearLayout ops = new LinearLayout(this);
        ops.setOrientation(LinearLayout.HORIZONTAL);
        ops.setPadding(0, dp(10), 0, 0);
        boolean isApk = "LSPosed".equals(m.source);
        TextView dl = tv(isApk ? "下载 APK" : "下载 ZIP", 14, ACC, true);
        if (m.githubModule) dl.setVisibility(View.GONE);
        dl.setGravity(Gravity.CENTER);
        dl.setPadding(dp(10), dp(10), dp(10), dp(10));
        dl.setBackground(round(Glass.wash(ACC), 0, 16));
        PressFx.attach(dl);
        dl.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                RootModule.download(FavoritesActivity.this, m.downloadUrl,
                        m.id + "-" + m.version + ("LSPosed".equals(m.source) ? ".apk" : ".zip"), m.name);
            }
        });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        ops.addView(dl, dlp);
        TextView detail = tv("详情", 14, ACC, true);
        detail.setGravity(Gravity.CENTER);
        detail.setPadding(dp(10), dp(10), dp(10), dp(10));
        detail.setBackground(round(0, LINE, 16));
        PressFx.attach(detail);
        detail.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openModuleDetail(m); }
        });
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        vlp.leftMargin = dp(8);
        ops.addView(detail, vlp);
        box.addView(ops);

        box.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openModuleDetail(m); }
        });
        PressFx.attach(box);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        listBox.addView(box, lp);
    }

    void openModuleDetail(RootModule m) {
        if (m.githubModule) {
            Intent gi = new Intent(this, DetailActivity.class);
            gi.putExtra("repo", m.id);
            startActivity(gi);
            return;
        }
        Intent i = new Intent(this, RootModuleDetailActivity.class);
        i.putExtra("source", m.source);
        i.putExtra("id", m.id);
        i.putExtra("name", m.name);
        i.putExtra("summary", m.summary);
        i.putExtra("author", m.author);
        i.putExtra("version", m.version);
        i.putExtra("downloadUrl", m.downloadUrl);
        i.putExtra("sourceUrl", m.sourceUrl);
        i.putExtra("readmeUrl", m.readmeUrl);
        i.putExtra("detailUrl", m.detailUrl);
        i.putExtra("license", m.license);
        i.putExtra("metamodule", m.metamodule);
        i.putExtra("zygisk", m.zygisk);
        i.putExtra("verified", m.verified);
        i.putExtra("stars", m.stars);
        startActivity(i);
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
