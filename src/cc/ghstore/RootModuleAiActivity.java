package cc.ghstore;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Root 模块 AI 筛选：布局与交互复刻项目 AI 筛选对话页。 */
public class RootModuleAiActivity extends Activity {
    static class Msg {
        String role, text;
        List<RootModule> picks = new ArrayList<RootModule>();
        Msg(String r, String t) { role = r; text = t; }
    }
    Palette p;
    int BG, CARD, LINE, TXT, SUB, DIM, ACC, ONACC;
    LinearLayout msgBox;
    ScrollView scroll;
    EditText input;
    TextView sendBtn, typingView;
    final List<Msg> messages = new ArrayList<Msg>();
    boolean busy = false;
    int source = 0;
    List<RootModule> catalog;
    final Handler ui = new Handler(Looper.getMainLooper());
    final ExecutorService pool = Executors.newSingleThreadExecutor();

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s == null ? "" : s);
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
        if (getIntent() != null) source = getIntent().getIntExtra("source", 0);
        p = Palette.of(this);
        BG = p.bg; CARD = p.card; LINE = p.line; TXT = p.text; SUB = p.sub;
        DIM = p.dim; ACC = p.accent; ONACC = p.onAccent;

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
        titles.addView(tv("用自然语言描述需求，帮你筛选 Root 模块", 11, DIM, false));
        top.addView(titles, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView clear = tv("新对话", 12, SUB, false);
        clear.setPadding(dp(12), dp(7), dp(12), dp(7));
        clear.setBackground(pill(CARD, LINE));
        clear.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                if (busy) return;
                messages.clear();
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
        input.setHint("描述你想找的模块……");
        input.setHintTextColor(DIM);
        input.setTextColor(TXT);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        input.setMaxLines(4);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        input.setBackground(pill(CARD, LINE));
        inputRow.addView(input, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEND) { send(); return true; }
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
        addWelcome();
        String draft = getIntent() == null ? null : getIntent().getStringExtra("draft");
        if (draft != null && !draft.trim().isEmpty()) input.setText(draft.trim());
        input.postDelayed(new Runnable() {
            public void run() {
                try {
                    android.view.inputmethod.InputMethodManager im =
                            (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                    if (im != null) im.hideSoftInputFromWindow(input.getWindowToken(), 0);
                } catch (Exception ignore) {}
            }
        }, 200);
    }

    void addWelcome() {
        Msg m = new Msg("assistant", "你想找什么 Root 模块？直接描述需求即可，例如「找带 Zygisk、最近有更新的网络代理模块」。");
        messages.add(m);
        renderMsg(m);
    }

    void send() {
        if (busy) return;
        final String text = input.getText().toString().trim();
        if (text.isEmpty()) return;
        input.setText("");
        hideIme();
        Msg um = new Msg("user", text);
        messages.add(um);
        renderMsg(um);
        if (Gh.containsBlockWord(text)) {
            Msg no = new Msg("assistant", "无结果");
            messages.add(no);
            renderMsg(no);
            return;
        }
        busy = true;
        setSendEnabled(false);
        showTyping(true);
        pool.execute(new Runnable() {
            public void run() {
                try {
                    if (catalog == null) catalog = loadCatalog();
                    final List<RootModule> picks = runAi(text, catalog);
                    ui.post(new Runnable() {
                        public void run() {
                            if (isFinishing()) return;
                            showTyping(false);
                            Msg am = new Msg("assistant", picks.isEmpty()
                                    ? "暂时没有找到匹配的模块，可以换个说法或补充关键词。"
                                    : "按你的需求筛选出以下模块：");
                            am.picks = picks;
                            messages.add(am);
                            renderMsg(am);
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
                            renderMsg(em);
                            busy = false;
                            setSendEnabled(true);
                        }
                    });
                }
            }
        });
    }

    List<RootModule> loadCatalog() throws Exception {
        List<RootModule> shared = RootModuleActivity.sharedFor(source);
        if (shared != null && !shared.isEmpty()) return shared;
        String raw = RootModuleActivity.fetchSource(source);
        List<RootModule> list = source == 0
                ? RootModule.parseLsposed(raw) : RootModule.parseShizu(raw);
        if (source == 0) RootModuleActivity.SHARED_LSPOSED = list;
        else RootModuleActivity.SHARED_MAGISK = list;
        return list;
    }

    List<RootModule> runAi(String req, List<RootModule> all) throws Exception {
        List<RootModule> cand = new ArrayList<RootModule>();
        String q = req.toLowerCase(Locale.ROOT);
        for (RootModule m : all) {
            if (cand.size() >= 80) break;
            if ((m.name + " " + m.summary + " " + m.author).toLowerCase(Locale.ROOT).contains(q)
                    || cand.size() < 40) cand.add(m);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cand.size(); i++) {
            RootModule m = cand.get(i);
            sb.append(i + 1).append(". ").append(m.id).append(" | ").append(m.name)
                    .append(" | ").append(m.summary).append("\n");
        }
        String user = "用户需求：" + req + "\n候选 Root 模块：\n" + sb
                + "\n请按匹配度选出最多 8 个，只输出合法 JSON：{\"ids\":[\"模块id\"]}，不要输出其它文字。";
        String ans = AiFilter.chat(this, "你是 Android Root 模块筛选助手，只返回合法 JSON。", user, 1200);
        List<String> ids = new ArrayList<String>();
        int a = ans.indexOf('{'), b = ans.lastIndexOf('}');
        if (a >= 0 && b > a) {
            JSONArray arr = new JSONObject(ans.substring(a, b + 1)).optJSONArray("ids");
            if (arr != null) for (int i = 0; i < arr.length(); i++) ids.add(arr.optString(i));
        }
        List<RootModule> out = new ArrayList<RootModule>();
        for (String id : ids) {
            for (RootModule m : cand) {
                if (m.id.equals(id)) { out.add(m); break; }
            }
        }
        if (out.size() > 8) out = out.subList(0, 8);
        return out;
    }

    void setSendEnabled(boolean enabled) {
        sendBtn.setEnabled(enabled);
        sendBtn.setAlpha(enabled ? 1f : 0.45f);
    }

    void showTyping(boolean show) {
        if (typingView == null) return;
        if (typingView.getParent() != null) msgBox.removeView(typingView);
        if (show) { msgBox.addView(typingView); scrollBottom(); }
    }

    void hideIme() {
        try {
            android.view.inputmethod.InputMethodManager im =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (im != null) im.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Exception ignore) {}
    }

    void renderMsg(Msg m) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, dp(4), 0, dp(10));
        boolean user = "user".equals(m.role);
        wrap.setGravity(user ? Gravity.END : Gravity.START);
        TextView bubble = tv(m.text, 14, user ? ONACC : TXT, false);
        bubble.setLineSpacing(0, 1.08f);
        bubble.setPadding(dp(14), dp(10), dp(14), dp(10));
        bubble.setBackground(user ? pill(ACC, 0) : Glass.make(this, CARD, LINE, 16, true));
        bubble.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.84f));
        wrap.addView(bubble, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        msgBox.addView(wrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        for (final RootModule r : m.picks) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(11), dp(14), dp(11));
            card.setBackground(Glass.make(this, CARD, LINE, 16, true));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(4);
            card.addView(tv(r.name, 15, TXT, true));
            TextView d = tv(r.summary, 12, SUB, false);
            d.setMaxLines(2);
            d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            d.setPadding(0, dp(5), 0, 0);
            card.addView(d);
            card.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { openDetail(r); }
            });
            wrap.addView(card, lp);
        }
        scrollBottom();
    }

    void scrollBottom() {
        scroll.post(new Runnable() {
            public void run() { scroll.fullScroll(ScrollView.FOCUS_DOWN); }
        });
    }

    void openDetail(RootModule m) {
        android.content.Intent i = new android.content.Intent(this, RootModuleDetailActivity.class);
        i.putExtra("source", m.source); i.putExtra("id", m.id); i.putExtra("name", m.name);
        i.putExtra("summary", m.summary); i.putExtra("author", m.author);
        i.putExtra("version", m.version); i.putExtra("downloadUrl", m.downloadUrl);
        i.putExtra("sourceUrl", m.sourceUrl); i.putExtra("readmeUrl", m.readmeUrl);
        i.putExtra("detailUrl", m.detailUrl); i.putExtra("license", m.license);
        i.putExtra("metamodule", m.metamodule); i.putExtra("zygisk", m.zygisk);
        i.putExtra("verified", m.verified); i.putExtra("stars", m.stars);
        startActivity(i);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ui.removeCallbacksAndMessages(null);
        pool.shutdownNow();
    }
}
