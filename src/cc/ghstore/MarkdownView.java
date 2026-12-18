package cc.ghstore;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.BackgroundColorSpan;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 轻量 Markdown 渲染：标题、段落、列表、引用、行内代码、代码块、图片和链接。 */
public class MarkdownView extends LinearLayout {
    final Context ctx;
    final Palette p;
    final int density, screenW;

    public MarkdownView(Context c) {
        super(c);
        ctx = c;
        setOrientation(VERTICAL);
        p = Palette.of(c);
        density = c.getResources().getDisplayMetrics().densityDpi / 160;
        screenW = c.getResources().getDisplayMetrics().widthPixels;
    }

    int dp(int v) { return (int) (v * density); }

    public void render(String md) {
        removeAllViews();
        if (md == null || md.trim().isEmpty()) {
            TextView t = paragraph("（没有 README）", p.sub);
            addView(t);
            return;
        }
        String[] lines = md.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int i = 0;
        while (i < lines.length) {
            String raw = lines[i];
            String t = raw.trim();
            if (t.startsWith("```") || t.startsWith("~~~")) {
                String fence = t.substring(0, 3);
                String lang = t.substring(3).trim();
                StringBuilder code = new StringBuilder();
                i++;
                while (i < lines.length && !lines[i].trim().startsWith(fence)) {
                    if (code.length() > 0) code.append('\n');
                    code.append(lines[i]);
                    i++;
                }
                if (i < lines.length) i++;
                addCodeBlock(lang, code.toString());
                continue;
            }
            if (t.isEmpty()) {
                addSpacer(6);
                i++;
                continue;
            }
            if (t.matches("^(-{3,}|\\*{3,}|_{3,})$")) {
                View div = new View(ctx);
                div.setBackgroundColor(p.line);
                addView(div, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, dp(1))));
                addSpacer(6);
                i++;
                continue;
            }
            Matcher h = Pattern.compile("^(#{1,6})\\s+(.*)$").matcher(t);
            if (h.matches()) {
                addHeading(h.group(1).length(), h.group(2));
                i++;
                continue;
            }
            if (t.startsWith(">")) {
                addQuote(t.substring(1).trim());
                i++;
                continue;
            }
            Matcher li = Pattern.compile("^(\\s*)([-*+]|\\d+\\.)\\s+(.*)$").matcher(raw);
            if (li.matches()) {
                String mark = li.group(2);
                String prefix = mark.matches("\\d+\\.") ? mark + " " : "•  ";
                int depth = li.group(1).length() / 2;
                addListItem(prefix, li.group(3), depth);
                i++;
                continue;
            }
            // 纯图片行直接渲染图片
            if (t.matches("^(!\\[[^\\]]*\\]\\([^)]+\\)\\s*)+$")) {
                Matcher im = Pattern.compile("!\\[[^\\]]*\\]\\(([^)\\s]+)[^)]*\\)").matcher(t);
                while (im.find()) addImage(im.group(1));
                i++;
                continue;
            }
            addParagraph(raw);
            i++;
        }
    }

    void addSpacer(int h) {
        View v = new View(ctx);
        addView(v, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(h)));
    }

    void addHeading(int level, String text) {
        int sp = level == 1 ? 18 : level == 2 ? 16 : level == 3 ? 14 : 13;
        SpannableStringBuilder sb = new SpannableStringBuilder(inline(stripHtml(text)));
        TextView tv = new TextView(ctx);
        tv.setText(sb);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setTextColor(p.text);
        tv.setPadding(0, dp(10), 0, dp(4));
        tv.setLineSpacing(dp(2), 1f);
        addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    void addParagraph(String text) {
        List<String> imgs = new ArrayList<String>();
        String clean = stripHtml(text);
        SpannableStringBuilder sb = new SpannableStringBuilder(inline(clean, imgs));
        if (sb.length() > 0) {
            TextView tv = paragraph(sb, p.text);
            addView(tv, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        for (String u : imgs) addImage(u);
    }

    void addQuote(String text) {
        SpannableStringBuilder sb = new SpannableStringBuilder(inline(stripHtml(text)));
        sb.setSpan(new StyleSpan(Typeface.ITALIC), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView tv = paragraph(sb, p.sub);
        tv.setPadding(dp(10), dp(4), 0, dp(4));
        addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    void addListItem(String prefix, String text, int depth) {
        SpannableStringBuilder sb = new SpannableStringBuilder(prefix + inline(stripHtml(text)));
        TextView tv = paragraph(sb, p.text);
        tv.setPadding(dp(8 + depth * 12), dp(2), 0, dp(2));
        addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    TextView paragraph(String text, int color) {
        return paragraph(new SpannableStringBuilder(text), color);
    }

    TextView paragraph(CharSequence text, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTextColor(color);
        tv.setLineSpacing(dp(3), 1f);
        tv.setMovementMethod(LinkMovementMethod.getInstance());
        tv.setPadding(0, dp(3), 0, dp(3));
        return tv;
    }

    void addCodeBlock(String lang, String code) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.chip);
        bg.setCornerRadius(dp(10));
        bg.setStroke(Math.max(1, dp(1)), p.line);
        LinearLayout block = new LinearLayout(ctx);
        block.setOrientation(VERTICAL);
        block.setBackground(bg);
        block.setPadding(dp(10), dp(8), dp(10), dp(8));
        if (lang != null && !lang.isEmpty()) {
            TextView lt = new TextView(ctx);
            lt.setText(lang);
            lt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            lt.setTextColor(p.dim);
            block.addView(lt);
        }
        TextView tv = new TextView(ctx);
        tv.setText(code);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTextColor(p.text);
        tv.setTypeface(Typeface.MONOSPACE);
        tv.setLineSpacing(dp(2), 1f);
        tv.setHorizontallyScrolling(true);
        HorizontalScrollView hs = new HorizontalScrollView(ctx);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(tv, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        block.addView(hs, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        lp.bottomMargin = dp(8);
        addView(block, lp);
    }

    void addImage(String url) {
        if (url == null) return;
        String u = url.trim();
        if (u.isEmpty() || u.startsWith("data:")) return;
        String low = u.toLowerCase();
        if (low.contains("shields.io") || low.contains("badgen") || low.contains("travis-ci")
                || low.contains("codecov") || low.contains("badge") || low.endsWith(".svg")) return;
        final ImageView iv = new ImageView(ctx);
        iv.setAdjustViewBounds(true);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setMaxHeight(dp(430));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(p.chip);
        bg.setCornerRadius(dp(10));
        bg.setStroke(Math.max(1, dp(1)), p.line);
        iv.setBackground(bg);
        iv.setClipToOutline(true);
        ImageLoader.load(iv, u, Math.max(1, screenW), dp(430), new Runnable() {
            public void run() {
                iv.post(new Runnable() {
                    public void run() {
                        if (iv.getDrawable() == null) return;
                        int w = iv.getDrawable().getIntrinsicWidth();
                        int h = iv.getDrawable().getIntrinsicHeight();
                        if (w <= 0 || h <= 0) return;
                        int vw = Math.max(dp(120), screenW - dp(64));
                        int hh = (int) Math.min((long) dp(430), Math.max((long) dp(90), (long) vw * h / w));
                        ViewGroup.LayoutParams lp = iv.getLayoutParams();
                        if (lp != null) {
                            lp.height = hh;
                            iv.setLayoutParams(lp);
                        }
                    }
                });
            }
        });
        iv.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                try {
                    Intent it = new Intent(ctx, ImageViewerActivity.class);
                    it.putExtra("url", u);
                    ctx.startActivity(it);
                } catch (Exception ignore) {
                }
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(180));
        lp.topMargin = dp(6);
        lp.bottomMargin = dp(8);
        addView(iv, lp);
    }

    String stripHtml(String s) {
        if (s == null) return "";
        String x = s.replaceAll("(?i)<br\\s*/?>", "\n");
        Matcher im = Pattern.compile("(?i)<img[^>]+src=[\"']([^\"']+)[\"'][^>]*>").matcher(x);
        StringBuffer sb = new StringBuffer();
        List<String> tags = new ArrayList<String>();
        while (im.find()) {
            tags.add(im.group(1));
            im.appendReplacement(sb, "");
        }
        im.appendTail(sb);
        x = sb.toString();
        x = x.replaceAll("(?i)</?[a-zA-Z][^>]*>", "");
        x = x.replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'");
        // 行内 html 图片（非整行图片）通过段落旁的图片列表展示
        if (!tags.isEmpty()) {
            for (String t : tags) {
                // 用 markdown 图片语法插到段落末尾，让 addParagraph 解析
                x = x + "\n![](" + t + ")";
            }
        }
        return x;
    }

    CharSequence inline(String s) {
        return inline(s, new ArrayList<String>());
    }

    CharSequence inline(String s, List<String> images) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        if (s == null) return out;
        int i = 0;
        while (i < s.length()) {
            if (s.startsWith("![", i)) {
                int ae = s.indexOf("](", i + 2);
                int ue = ae >= 0 ? s.indexOf(')', ae + 2) : -1;
                if (ae > 0 && ue > ae) {
                    images.add(s.substring(ae + 2, ue).trim());
                    i = ue + 1;
                    continue;
                }
            }
            if (s.charAt(i) == '[') {
                int te = s.indexOf("](", i + 1);
                int ue = te >= 0 ? s.indexOf(')', te + 2) : -1;
                if (te > i && ue > te) {
                    final String label = s.substring(i + 1, te);
                    final String url = s.substring(te + 2, ue);
                    int st = out.length();
                    out.append(label);
                    if (url.startsWith("http")) {
                        out.setSpan(new ClickableSpan() {
                            public void onClick(View widget) {
                                try {
                                    ctx.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
                                } catch (Exception ignore) {
                                }
                            }
                            public void updateDrawState(TextPaint ds) {
                                ds.setColor(p.accent);
                                ds.setUnderlineText(true);
                            }
                        }, st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    i = ue + 1;
                    continue;
                }
            }
            if (s.startsWith("**", i) || s.startsWith("__", i)) {
                String mark = s.substring(i, i + 2);
                int e = s.indexOf(mark, i + 2);
                if (e > i + 2) {
                    int st = out.length();
                    out.append(s.substring(i + 2, e));
                    out.setSpan(new StyleSpan(Typeface.BOLD), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = e + 2;
                    continue;
                }
            }
            if (s.charAt(i) == '`') {
                int e = s.indexOf('`', i + 1);
                if (e > i + 1) {
                    int st = out.length();
                    out.append(s.substring(i + 1, e));
                    out.setSpan(new TypefaceSpan("monospace"), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    out.setSpan(new BackgroundColorSpan(p.chip), st, out.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    i = e + 1;
                    continue;
                }
            }
            out.append(s.charAt(i));
            i++;
        }
        return out;
    }
}
