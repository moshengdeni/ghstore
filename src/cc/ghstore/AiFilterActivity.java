package cc.ghstore;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** AI 项目筛选对话页。 */
public class AiFilterActivity extends Activity {

    static class Msg {
        String role;
        String text;
        List<AiFilter.Pick> picks = new ArrayList<AiFilter.Pick>();
        Msg(String r, String t) { role = r; text = t; }
    }

    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, OK, WARN, ONACC;
    LinearLayout msgBox;
    ScrollView scroll;
    EditText input;
    TextView sendBtn, typingView;
    final List<Msg> messages = new ArrayList<Msg>();
    boolean busy = false;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newSingleThreadExecutor();

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD);
        return t;
    }

    android.graphics.drawable.Drawable pill(int fill, int stroke) {
        return Glass.make(this, fill, stroke, 999, false);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent; OK = p.ok; WARN = p.warn; ONACC = p.onAccent;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(Glass.bg(this));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(10), dp(16), dp(6));
        TextView back = tv("‹", 28, TXT, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(dp(6), 0, dp(12), dp(4));
        back.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finish(); }
        });
        top.addView(back);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(tv("AI 筛选", 17, TXT, true));
        titles.addView(tv("用自然语言描述需求，帮你在 GitHub 找项目", 11, DIM, false));
        top.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = tv("新对话", 12, SUB, false);
        clear.setPadding(dp(12), dp(7), dp(12), dp(7));
        clear.setBackground(pill(CARD, LINE));
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy) return;
                messages.clear();
                saveMessages();
                msgBox.removeAllViews();
                addWelcome();
            }
        });
        top.addView(clear);
        root.addView(top);

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        msgBox = new LinearLayout(this);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(16), dp(8), dp(16), dp(18));
        scroll.addView(msgBox, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(dp(12), dp(8), dp(12), dp(10));
        input = new EditText(this);
        input.setHint("描述你想找的项目……");
        input.setHintTextColor(DIM);
        input.setTextColor(TXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setMaxLines(4);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setBackground(pill(CARD, LINE));
        inputRow.addView(input, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    send();
                    return true;
                }
                return false;
            }
        });
        sendBtn = tv("发送", 14, ONACC, true);
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        sendBtn.setBackground(pill(ACC, 0));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(8);
        inputRow.addView(sendBtn, blp);
        sendBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { send(); }
        });
        root.addView(inputRow);

        setContentView(root);
        Bars.full(this, root);
        typingView = tv("正在思考…", 13, SUB, false);
        typingView.setPadding(dp(4), dp(10), dp(4), dp(10));

        if (!loadMessages()) {
            addWelcome();
        } else {
            for (Msg m : messages) renderMsg(m, false);
            scrollBottom();
        }
        prefillInput();
    }

    void prefillInput() {
        if (input == null) return;
        if (input != null && input.getText().toString().trim().isEmpty()
                && getIntent() != null) {
            String draft = getIntent().getStringExtra("draft");
            if (draft != null && !draft.trim().isEmpty()) input.setText(draft.trim());
        }
        input.requestFocus();
        input.postDelayed(new Runnable() {
            public void run() {
                android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
                if (im != null) im.hideSoftInputFromWindow(input.getWindowToken(), 0);
            }
        }, 200);
    }

    void addWelcome() {
        Msg m = new Msg("assistant", "你想找什么项目？直接描述需求即可，例如「找适合安卓的漫画阅读器，界面简洁、近半年有更新」。");
        messages.add(m);
        renderMsg(m, true);
        saveMessages();
    }

    void send() {
        if (busy) return;
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        hideIme();
        Msg um = new Msg("user", text);
        messages.add(um);
        renderMsg(um, true);
        if (isAuthorSonQuestion(text)) {
            Msg egg = new Msg("assistant", "当然是张传忠呀");
            messages.add(egg);
            renderMsg(egg, true);
            saveMessages();
            return;
        }
        if (Gh.containsBlockWord(text)) {
            Msg no = new Msg("assistant", "无结果");
            messages.add(no);
            renderMsg(no, true);
            saveMessages();
            return;
        }
        saveMessages();
        busy = true;
        setSendEnabled(false);
        showTyping(true);
        final List<AiFilter.ChatMessage> hist = new ArrayList<AiFilter.ChatMessage>();
        int start = Math.max(0, messages.size() - 12);
        for (int i = start; i < messages.size(); i++) {
            Msg m = messages.get(i);
            StringBuilder c = new StringBuilder(m.text == null ? "" : m.text);
            if (m.picks != null && !m.picks.isEmpty()) {
                c.append("\n推荐项目：");
                for (AiFilter.Pick p : m.picks) c.append(p.repo.full).append("；");
            }
            hist.add(new AiFilter.ChatMessage(m.role, c.toString()));
        }
        pool.execute(new Runnable() {
            public void run() {
                try {
                    final AiFilter.ChatReply reply = AiFilter.converse(AiFilterActivity.this, hist);
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing()) return;
                            showTyping(false);
                            Msg am = new Msg("assistant", reply.text);
                            if (reply.picks != null) am.picks = reply.picks;
                            if (reply.note != null && !reply.note.isEmpty()) {
                                am.text = (am.text == null ? "" : am.text + "\n\n") + reply.note;
                            }
                            messages.add(am);
                            renderMsg(am, true);
                            saveMessages();
                            busy = false;
                            setSendEnabled(true);
                        }
                    });
                } catch (final Exception e) {
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing()) return;
                            showTyping(false);
                            Msg em = new Msg("assistant", "请求失败：" + AiFilter.shortError(e));
                            messages.add(em);
                            renderMsg(em, true);
                            saveMessages();
                            busy = false;
                            setSendEnabled(true);
                        }
                    });
                }
            }
        });
    }

    boolean isAuthorSonQuestion(String text) {
        if (text == null) return false;
        String s = text.replaceAll("\\s+", "")
                .replace("？", "").replace("?", "").replace("，", "")
                .replace(",", "").replace("。", "").replace("！", "").replace("!", "");
        boolean aboutAuthor = s.contains("作者") || s.contains("开发者") || s.contains("软件作者");
        boolean aboutSon = s.contains("儿子");
        boolean asking = s.contains("谁") || s.contains("叫什么") || s.contains("名字") || s.contains("哪位");
        return aboutAuthor && aboutSon && asking;
    }

    void setSendEnabled(boolean enabled) {
        sendBtn.setEnabled(enabled);
        sendBtn.setAlpha(enabled ? 1f : 0.45f);
    }

    void showTyping(boolean show) {
        if (typingView == null) return;
        if (typingView.getParent() != null) msgBox.removeView(typingView);
        if (show) {
            msgBox.addView(typingView);
            scrollBottom();
        }
    }

    void hideIme() {
        try {
            android.view.inputmethod.InputMethodManager im = (android.view.inputmethod.InputMethodManager)
                    getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Exception ignore) {
        }
    }

    void renderMsg(Msg m, boolean animate) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, dp(4), 0, dp(10));
        boolean user = "user".equals(m.role);
        wrap.setGravity(user ? Gravity.END : Gravity.START);
        TextView bubble = tv(m.text == null ? "" : m.text, 14, user ? ONACC : TXT, false);
        bubble.setLineSpacing(0, 1.08f);
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
        bubble.setBackground(user ? pill(ACC, 0) : Glass.make(this, CARD, LINE, 16, true));
        bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.84f));
        wrap.addView(bubble, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        msgBox.addView(wrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        if (m.picks != null && !m.picks.isEmpty()) {
            int rank = 1;
            for (AiFilter.Pick pick : m.picks) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(4);
                wrap.addView(buildCard(pick, rank++), lp);
            }
        }
        scrollBottom();
    }

    LinearLayout buildCard(final AiFilter.Pick pick, int rank) {
        final Gh.Repo r = pick.repo;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        card.setBackground(Glass.make(this, CARD, LINE, 14, true));
        PressFx.attach(card);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView no = tv("#" + rank, 11, DIM, false);
        no.setPadding(0, 0, dp(6), 0);
        head.addView(no);
        String shortName = r.full.contains("/") ? r.full.substring(r.full.indexOf('/') + 1) : r.full;
        TextView title = tv(shortName, 15, TXT, true);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        head.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        int sc = pick.score >= 75 ? OK : (pick.score >= 60 ? ACC : WARN);
        TextView score = tv(pick.score + " 分", 11, sc, true);
        score.setPadding(dp(7), dp(3), dp(7), dp(3));
        score.setBackground(pill(Glass.wash(sc), 0));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(6);
        head.addView(score, slp);
        card.addView(head);

        TextView repo = tv(r.full, 11, DIM, false);
        repo.setSingleLine(true);
        repo.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        repo.setPadding(0, dp(3), 0, 0);
        card.addView(repo);

        String ds = r.desc == null ? "" : r.desc.trim();
        TextView desc = tv(ds.isEmpty() ? "（没有简介）" : ds, 12, SUB, false);
        desc.setMaxLines(2);
        desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
        desc.setPadding(0, dp(6), 0, 0);
        card.addView(desc);

        StringBuilder meta = new StringBuilder();
        meta.append("★ ").append(Gh.starText(r.stars));
        if (r.language != null && !r.language.isEmpty()) meta.append("   ").append(r.language);
        if (r.pushedAt != null && r.pushedAt.length() >= 10) {
            meta.append("   更新 ").append(r.pushedAt.substring(0, 10));
        }
        TextView mv = tv(meta.toString(), 11, DIM, false);
        mv.setPadding(0, dp(6), 0, 0);
        card.addView(mv);

        if (pick.reason != null && !pick.reason.isEmpty()) {
            TextView reason = tv("推荐：" + pick.reason, 12, TXT, false);
            reason.setPadding(0, dp(6), 0, 0);
            card.addView(reason);
        }
        card.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                Nav.enterForward = true;
                Nav.pendingEnterDir = 1;
                Intent i = new Intent(AiFilterActivity.this, DetailActivity.class);
                i.putExtra("repo", r.full);
                startActivity(i);
                overridePendingTransition(0, 0);
            }
        });
        return card;
    }

    void scrollBottom() {
        scroll.post(new Runnable() {
            public void run() {
                scroll.fullScroll(View.FOCUS_DOWN);
            }
        });
    }

    void saveMessages() {
        try {
            JSONArray arr = new JSONArray();
            int start = Math.max(0, messages.size() - 40);
            for (int i = start; i < messages.size(); i++) {
                Msg m = messages.get(i);
                JSONObject o = new JSONObject();
                o.put("role", m.role);
                o.put("text", m.text == null ? "" : m.text);
                if (m.picks != null && !m.picks.isEmpty()) {
                    JSONArray ps = new JSONArray();
                    for (AiFilter.Pick p : m.picks) {
                        JSONObject po = new JSONObject();
                        po.put("full", p.repo.full);
                        po.put("desc", p.repo.desc == null ? "" : p.repo.desc);
                        po.put("stars", p.repo.stars);
                        po.put("language", p.repo.language == null ? "" : p.repo.language);
                        po.put("pushedAt", p.repo.pushedAt == null ? "" : p.repo.pushedAt);
                        po.put("score", p.score);
                        po.put("reason", p.reason == null ? "" : p.reason);
                        po.put("risk", p.risk == null ? "" : p.risk);
                        ps.put(po);
                    }
                    o.put("picks", ps);
                }
                arr.put(o);
            }
            Prefs.setAiChatJson(this, arr.toString());
        } catch (Exception ignore) {
        }
    }

    boolean loadMessages() {
        String raw = Prefs.aiChatJson(this);
        if (raw == null || raw.isEmpty()) return false;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Msg m = new Msg(o.optString("role", "assistant"), o.optString("text", ""));
                JSONArray ps = o.optJSONArray("picks");
                if (ps != null) {
                    for (int j = 0; j < ps.length(); j++) {
                        JSONObject po = ps.getJSONObject(j);
                        Gh.Repo r = new Gh.Repo();
                        r.full = po.optString("full", "");
                        r.desc = po.optString("desc", "");
                        r.stars = po.optLong("stars", -1);
                        r.language = po.optString("language", "");
                        r.pushedAt = po.optString("pushedAt", "");
                        AiFilter.Pick p = new AiFilter.Pick();
                        p.repo = r;
                        p.score = po.optInt("score", 0);
                        p.reason = po.optString("reason", "");
                        p.risk = po.optString("risk", "");
                        m.picks.add(p);
                    }
                }
                messages.add(m);
            }
            return !messages.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        pool.shutdownNow();
    }
}
