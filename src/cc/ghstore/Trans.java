package cc.ghstore;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;

/**
 * 自动翻译：把英文描述 / README 转成中文。
 * 通道顺序：translate.googleapis.com → translate.google.com → MyMemory。
 * 结果按原文哈希缓存到本地，同一段文字不重复请求。
 */
public class Trans {

    static final int CHUNK = 450;      // MyMemory 单次上限约 500 字符
    static final int MAX_CHUNKS = 30;

    public interface Cb {
        void done(String zh, String err);
    }

    /** 本次进程内 AI 翻译实时用量。 */
    public static long sessionTokens = 0;
    public static long sessionCalls = 0;
    public static double sessionCostUsd = 0;

    public static boolean aiOn(Context c) {
        if (!Prefs.aiTranslate(c)) return false;
        String m = Prefs.aiModel(c);
        if ("custom".equals(m)) {
            return !Prefs.customAiBase(c).isEmpty()
                    && !Prefs.customAiModel(c).isEmpty()
                    && Prefs.customAiKey(c).length() > 3;
        }
        if (m.startsWith("deepseek")) return Prefs.deepseekKey(c).length() > 10;
        return Prefs.token(c).length() > 10;
    }

    public static String customChatUrl(String base) {
        String u = base == null ? "" : base.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        if (u.contains("/chat/completions")) return u;
        return u + "/chat/completions";
    }

    public static String endpoint(Context c, String model) {
        if ("custom".equals(model)) return customChatUrl(Prefs.customAiBase(c));
        return model.startsWith("deepseek")
                ? "https://api.deepseek.com/chat/completions"
                : "https://models.github.ai/inference/chat/completions";
    }

    public static String apiKey(Context c, String model) {
        if ("custom".equals(model)) return Prefs.customAiKey(c);
        return model.startsWith("deepseek") ? Prefs.deepseekKey(c) : Prefs.token(c);
    }

    /** 粗略 token 估算：英文约 4 字符 1 token。 */
    public static long estTokens(String s) {
        if (s == null) return 0;
        return Math.max(1, s.length() / 4L);
    }

    /**
     * 用 GitHub Models 翻译（复用同一个 GitHub Token）。
     * 接口：models.github.ai / inference / chat / completions
     */
    public static String aiTranslate(Context c, String text) throws Exception {
        String model = Prefs.aiModel(c);
        boolean custom = "custom".equals(model);
        boolean ds = model.startsWith("deepseek");
        String realModel = custom ? Prefs.customAiModel(c) : model;
        String in = text.length() > 12000 ? text.substring(0, 12000) : text;
        org.json.JSONObject body = new org.json.JSONObject();
        body.put("model", model);
        org.json.JSONArray msgs = new org.json.JSONArray();
        org.json.JSONObject sys = new org.json.JSONObject();
        sys.put("role", "system");
        sys.put("content", "You are a translation engine. Translate the user's text into Simplified Chinese. Keep line breaks, output only the translation, no explanation.");
        org.json.JSONObject usr = new org.json.JSONObject();
        usr.put("role", "user");
        usr.put("content", in);
        msgs.put(sys);
        msgs.put(usr);
        body.put("messages", msgs);
        body.put("temperature", 0.2);
        body.put("max_tokens", 8000);
        String url = endpoint(c, model);
        String key = apiKey(c, model);
        String resp = Net.post(url, body.toString(), key);
        org.json.JSONObject o = new org.json.JSONObject(resp);
        String out = o.optJSONArray("choices").getJSONObject(0).optJSONObject("message").optString("content", "");
        if (out.trim().isEmpty()) throw new Exception("AI 未返回内容");
        long pt = 0, ct = 0;
        org.json.JSONObject u = o.optJSONObject("usage");
        if (u != null) {
            pt = u.optLong("prompt_tokens", 0);
            ct = u.optLong("completion_tokens", 0);
        }
        if (pt == 0 && ct == 0) {
            pt = estTokens(in);
            ct = estTokens(out);
        }
        double cost = pt / 1e6 * rateIn(model) + ct / 1e6 * rateOut(model);
        sessionTokens += pt + ct;
        sessionCalls++;
        sessionCostUsd += cost;
        Prefs.addAiUsage(c, pt + ct, cost);
        return out.trim();
    }

    static double rateIn(String m) {
        m = m == null ? "" : m.toLowerCase();
        if (m.contains("deepseek-reasoner")) return 0.55;
        if (m.contains("deepseek")) return 0.28;
        if (m.contains("gpt-4o-mini")) return 0.15;
        if (m.contains("gpt-4.1-mini")) return 0.40;
        if (m.contains("llama")) return 0.05;
        return 0.15;
    }

    static double rateOut(String m) {
        m = m == null ? "" : m.toLowerCase();
        if (m.contains("deepseek-reasoner")) return 2.19;
        if (m.contains("deepseek")) return 0.42;
        if (m.contains("gpt-4o-mini")) return 0.60;
        if (m.contains("gpt-4.1-mini")) return 1.60;
        if (m.contains("llama")) return 0.08;
        return 0.60;
    }

    /** 已含较多中文就不翻。 */
    public static boolean isChinese(String s) {
        if (s == null || s.isEmpty()) return false;
        int cjk = 0, total = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 128) {
                if (Character.isLetterOrDigit(c)) total++;
            } else {
                if (c >= 0x4E00 && c <= 0x9FFF) cjk++;
                total++;
            }
        }
        return total > 0 && cjk * 100 / total >= 20;
    }

    /** Markdown 安全翻译：保护代码块、内联代码、图片、链接、HTML 标签，翻译后再还原。 */
    public static void zhMarkdown(final Context c, final String src, final Cb cb) {
        if (src == null || src.trim().isEmpty()) {
            cb.done(src == null ? "" : src, null);
            return;
        }
        final java.util.List<String> blocks = new java.util.ArrayList<String>();
        String masked = maskMarkdown(src, blocks);
        zh(c, masked, new Cb() {
            public void done(String zh, String err) {
                if (zh == null) { cb.done(null, err); return; }
                String restored = restoreMarkdown(zh, blocks);
                if (restored == null) cb.done(src, null);
                else cb.done(restored, err);
            }
        });
    }

    static String maskMarkdown(String s, java.util.List<String> blocks) {
        s = protect(s, "(?s)```.*?```|~~~.*?~~~", blocks);
        s = protect(s, "`[^`\n]*`", blocks);
        s = protect(s, "!\\[[^\\]]*\\]\\([^)]*\\)", blocks);
        s = protect(s, "<[^>]+>", blocks);
        s = protect(s, "\\[[^\\]]*\\]\\([^)]*\\)", blocks);
        return s;
    }

    static String protect(String s, String regex, java.util.List<String> blocks) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(s);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                int idx = blocks.size();
                blocks.add(m.group());
                m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement("[[MD" + idx + "]]"));
            }
            m.appendTail(sb);
            return sb.toString();
        } catch (Exception e) {
            return s;
        }
    }

    static String restoreMarkdown(String zh, java.util.List<String> blocks) {
        try {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\\[\\[\\s*MD\\s*(\\d+)\\s*\\]\\]",
                            java.util.regex.Pattern.CASE_INSENSITIVE).matcher(zh);
            boolean[] used = new boolean[blocks.size()];
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                int idx = Integer.parseInt(m.group(1));
                if (idx < 0 || idx >= blocks.size()) return null;
                used[idx] = true;
                m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(blocks.get(idx)));
            }
            m.appendTail(sb);
            // 占位符必须全部还原，避免翻译模型吞掉代码块或图片导致内容缺失
            for (boolean u : used) if (!u) return null;
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public static void zh(final Context c, final String src, final Cb cb) {
        if (src == null || src.trim().isEmpty()) {
            cb.done(src == null ? "" : src, null);
            return;
        }
        if (isChinese(src)) {
            cb.done(src, null);
            return;
        }
        new Thread(new Runnable() {
            public void run() {
                boolean ai = aiOn(c);
                String key = (ai ? "ai_" : "") + hash(src);
                String cached = Prefs.trGet(c, key);
                if (cached != null) {
                    cb.done(cached, null);
                    return;
                }
                if (ai) {
                    try {
                        String zh = aiTranslate(c, src);
                        Prefs.trPut(c, key, zh);
                        cb.done(zh, null);
                        return;
                    } catch (Exception ignore) {
                        // AI 失败回退到免费翻译
                    }
                }
                try {
                    String zh = translateAll(src);
                    Prefs.trPut(c, key, zh);
                    cb.done(zh, null);
                } catch (Exception e) {
                    cb.done(null, e.getMessage() == null ? "翻译失败" : e.getMessage());
                }
            }
        }).start();
    }

    static String hash(String s) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(s.hashCode());
        }
    }

    static String translateAll(String src) throws Exception {
        String[] parts = split(src);
        StringBuilder out = new StringBuilder();
        Exception last = null;
        int done = 0;
        for (String p : parts) {
            if (done++ >= MAX_CHUNKS) break;
            try {
                out.append(translateChunk(p));
                if (!p.endsWith("\n")) out.append("\n");
            } catch (Exception e) {
                last = e;
            }
        }
        String r = out.toString().trim();
        if (r.isEmpty()) throw (last != null ? last : new Exception("翻译服务不可用"));
        return r;
    }

    static String[] split(String src) {
        java.util.List<String> list = new java.util.ArrayList<String>();
        String rest = src;
        while (rest.length() > CHUNK) {
            int cut = rest.lastIndexOf('\n', CHUNK);
            if (cut < CHUNK / 2) cut = rest.lastIndexOf(". ", CHUNK);
            if (cut < CHUNK / 2) cut = rest.lastIndexOf(' ', CHUNK);
            if (cut < CHUNK / 2) cut = CHUNK;
            list.add(rest.substring(0, cut + 1));
            rest = rest.substring(cut + 1);
        }
        if (!rest.isEmpty()) list.add(rest);
        return list.toArray(new String[0]);
    }

    /** 中文关键词转英文，用于搜索。同步调用，失败抛异常。 */
    public static String toEn(String zh) throws Exception {
        if (!isChinese(zh)) return zh;
        String[] parts = split(zh);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length && i < 4; i++) {
            String t = translateChunk(parts[i], "en");
            if (t != null) sb.append(t).append(" ");
        }
        String r = sb.toString().trim();
        if (r.isEmpty()) throw new Exception("关键词翻译失败");
        return r;
    }

    static String translateChunk(String text) throws Exception {
        return translateChunk(text, "zh-CN");
    }

    static String translateChunk(String text, String tl) throws Exception {
        Exception last = null;
        String[] hosts = {
                "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=auto&tl=" + tl + "&q=",
                "https://translate.google.com/translate_a/single?client=gtx&dt=t&sl=auto&tl=" + tl + "&q="
        };
        for (String h : hosts) {
            try {
                String body = Net.raw(h + URLEncoder.encode(text, "UTF-8"));
                String r = parseGoogle(body);
                if (r != null && !r.isEmpty()) return r;
            } catch (Exception e) {
                last = e;
            }
        }
        try {
            String pair = isChinese(text) ? ("zh-CN|" + tl) : ("en|" + tl);
            String body = Net.raw("https://api.mymemory.translated.net/get?q="
                    + URLEncoder.encode(text, "UTF-8") + "&langpair=" + pair);
            String r = parseMyMemory(body);
            if (r != null && !r.isEmpty()) return r;
        } catch (Exception e) {
            last = e;
        }
        throw last != null ? last : new Exception("翻译服务不可用");
    }

    static String parseGoogle(String body) throws Exception {
        JSONArray a = new JSONArray(body);
        JSONArray segs = a.optJSONArray(0);
        if (segs == null) return null;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segs.length(); i++) {
            JSONArray seg = segs.optJSONArray(i);
            if (seg == null) continue;
            String t = seg.optString(0, "");
            sb.append(t);
        }
        return sb.toString();
    }

    static String parseMyMemory(String body) throws Exception {
        JSONObject o = new JSONObject(body);
        JSONObject d = o.optJSONObject("responseData");
        if (d == null) return null;
        String t = d.optString("translatedText", "");
        if (t.contains("MYMEMORY WARNING")) return null;
        return unescape(t);
    }

    static String unescape(String s) {
        return s.replace("&quot;", "\"").replace("&#39;", "'")
                .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
    }
}
