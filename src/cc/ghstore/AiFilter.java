package cc.ghstore;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.net.URLEncoder;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** AI 项目筛选对话：理解自然语言、自动搜索 GitHub、评分推荐；支持本地规则兜底。 */
public class AiFilter {

    public static class Pick {
        public Gh.Repo repo;
        public int score;
        public String reason = "";
        public String risk = "";
    }

    public static class ChatMessage {
        public String role;
        public String content;
        public ChatMessage(String role, String content) {
            this.role = role;
            this.content = content;
        }
    }

    public static class ChatReply {
        public String text = "";
        public List<Pick> picks = new ArrayList<Pick>();
        public String note = "";
    }

    /** 对话入口：每条用户消息先让模型判断是聊天还是搜索，搜索时再评分候选项目。 */
    public static ChatReply converse(Context c, List<ChatMessage> history) throws Exception {
        if (history == null || history.isEmpty()) throw new Exception("没有对话内容");
        ChatMessage last = history.get(history.size() - 1);
        ChatReply out = new ChatReply();
        String decisionText;
        try {
            decisionText = chatHistory(c, decisionPrompt(), history, 700);
        } catch (Exception e) {
            return localFallback(c, history, e);
        }
        String action = "chat";
        String query = "";
        String webQuery = "";
        String reply = "";
        try {
            String s = decisionText.trim();
            int a = s.indexOf('{');
            int b = s.lastIndexOf('}');
            if (a >= 0 && b > a) s = s.substring(a, b + 1);
            JSONObject o = new JSONObject(s);
            action = o.optString("action", "chat");
            query = o.optString("query", "").trim();
            webQuery = o.optString("web_query", "").trim();
            reply = o.optString("reply", "").trim();
        } catch (Exception e) {
            action = "search";
            query = last.content;
            reply = "我先按你的需求搜索并筛选相关项目。";
        }
        if (!"search".equals(action)) {
            out.text = reply.isEmpty() ? "我在。你可以继续描述想找的项目。" : reply;
            if (Gh.containsBlockWord(out.text)) out.text = "无结果";
            return out;
        }
        if (Gh.containsBlockWord(query) || Gh.containsBlockWord(webQuery)
                || Gh.containsBlockWord(reply)) {
            out.text = "无结果";
            return out;
        }
        if (query.isEmpty()) query = last.content.trim();
        List<Gh.Repo> candidates = candidates(c, query);
        if (candidates.isEmpty()) {
            out.text = (reply.isEmpty() ? "" : reply + "\n") + "暂时没有找到候选项目，可以换个说法或补充关键词。";
            return out;
        }
        String requirement = buildRequirement(history);
        String wq = webQuery.isEmpty() ? last.content : webQuery;
        java.util.List<String[]> webHits = new java.util.ArrayList<String[]>();
        try {
            webHits = webSearch(wq);
        } catch (Exception ignore) {
        }
        List<Pick> picks;
        try {
            String ranked = chat(c, systemPrompt(), userPrompt(requirement, query, candidates, webHits), 3600);
            picks = parse(ranked, candidates);
            if (picks.isEmpty()) throw new Exception("AI 返回结果格式异常");
        } catch (Exception e) {
            picks = localPicks(requirement + " " + query, candidates);
            out.note = "AI 评分暂不可用，已用本地规则评分：" + shortError(e);
        }
        out.picks = finalizePicks(picks);
        out.text = reply.isEmpty() ? "根据你的需求，我筛选了这些项目：" : reply;
        if (blockedOutput(out)) {
            out.text = "无结果";
            out.picks.clear();
            out.note = "";
        }
        return out;
    }

    static boolean blockedOutput(ChatReply out) {
        if (out == null) return true;
        if (Gh.containsBlockWord(out.text)) return true;
        for (Pick p : out.picks) {
            if (p == null || p.repo == null) continue;
            if (Gh.isJunk(p.repo)) return true;
            if (Gh.containsBlockWord(p.reason) || Gh.containsBlockWord(p.risk)) return true;
        }
        return false;
    }

    static ChatReply localFallback(Context c, List<ChatMessage> history, Exception e) throws Exception {
        ChatReply out = new ChatReply();
        ChatMessage last = history.get(history.size() - 1);
        String q = last.content == null ? "" : last.content.trim();
        if (q.length() > 60) q = q.substring(0, 60);
        List<Gh.Repo> list = candidates(c, q);
        if (list.isEmpty()) {
            out.text = "AI 接口暂时不可用，也没有找到相关候选项目。稍后再试，或换个更短的关键词。";
            out.note = "AI 请求失败：" + shortError(e);
            return out;
        }
        out.picks = finalizePicks(localPicks(buildRequirement(history) + " " + q, list));
        out.text = "AI 接口暂时不可用，先用本地规则为你筛出这些项目：";
        out.note = "AI 请求失败：" + shortError(e);
        return out;
    }

    static List<Gh.Repo> candidates(Context c, String query) throws Exception {
        List<Gh.Repo> found = Gh.search(c, query, 1, 30);
        List<Gh.Repo> list = new ArrayList<Gh.Repo>();
        if (found != null) for (Gh.Repo r : found) {
            if (r != null && r.full != null) list.add(r);
            if (list.size() >= 24) break;
        }
        return SafetyFilter.reviewBlocking(c, list);
    }

    static String buildRequirement(List<ChatMessage> history) {
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, history.size() - 8);
        for (int i = start; i < history.size(); i++) {
            ChatMessage m = history.get(i);
            if (m == null || m.content == null || m.content.isEmpty()) continue;
            String who = "user".equals(m.role) ? "用户" : "助手";
            String s = m.content.replace('\n', ' ');
            if (s.length() > 180) s = s.substring(0, 180) + "…";
            sb.append(who).append("：").append(s).append('\n');
        }
        return sb.toString();
    }

    static String decisionPrompt() {
        return "你是代码货架 App 里的开源项目筛选助手，用简体中文和用户自然对话。\n"
                + "根据完整对话判断用户最新消息要做什么：\n"
                + "1. 若用户想找项目、推荐项目、筛选条件、比较项目，返回 action=search，并给 GitHub Search 的简短搜索关键词 query（英文优先，3到6个词，只用空格分隔），reply 用一句自然中文回应。\n"
                + "2. 若只是打招呼、提问、要求澄清、或者不需要搜索，返回 action=chat，reply 为自然回复。\n"
                + "同时给 web_query：一句用于网页搜索的查询词，帮助核实项目最近情况（可用中文）；action=chat 时可以为空。\n"
                + "只输出 JSON，不要 Markdown：{\"action\":\"search或chat\",\"query\":\"...\",\"web_query\":\"...\",\"reply\":\"...\"}";
    }

    static String systemPrompt() {
        return "你是代码货架的开源项目筛选助手。根据完整对话中的用户需求，结合提供的 GitHub 候选数据和联网搜索结果，给候选项目打分并筛选。"
                + "只能使用提供的候选数据和网页搜索结果，不要编造项目功能、版本或数据；网页信息可能过时，优先以 GitHub 元数据为准。"
                + "评分维度：需求相关度40分、维护活跃度20分、流行度15分、文档与可用性15分、许可证与风险10分。"
                + "只输出 JSON 数组，不要 Markdown 代码块，不要解释。格式："
                + "[{\"full\":\"owner/repo\",\"score\":0,\"reason\":\"不超过40字中文推荐理由\",\"risk\":\"不超过30字风险，没有则空字符串\"}]。"
                + "按 score 从高到低排列，必须使用候选列表中的 full 原值。";
    }

    static String userPrompt(String req, String kw, List<Gh.Repo> list, List<String[]> webHits) {
        StringBuilder sb = new StringBuilder();
        sb.append("对话上下文：\n").append(req).append('\n');
        sb.append("搜索关键词：").append(kw).append('\n');
        if (webHits != null && !webHits.isEmpty()) {
            sb.append("联网搜索结果（DuckDuckGo，仅作参考，可能有误）：\n");
            for (String[] h : webHits) {
                sb.append("- ").append(h[0]).append(" | ").append(h[2])
                        .append(" | ").append(h[1]).append('\n');
            }
        }
        sb.append("候选项目（JSON Lines）：\n");
        for (Gh.Repo r : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("full", r.full);
                o.put("desc", trim(r.desc, 180));
                o.put("stars", r.stars);
                o.put("lang", r.language == null ? "" : r.language);
                o.put("pushed", r.pushedAt == null ? "" : r.pushedAt);
                o.put("topics", trim(r.topics, 100));
                o.put("license", licenseOf(r));
                sb.append(o.toString()).append('\n');
            } catch (Exception ignore) {
            }
        }
        return sb.toString();
    }

    /** 网页搜索：先用 Bing，再备用 DuckDuckGo；两者都失败时由调用方继续使用 GitHub 数据。 */
    static java.util.List<String[]> webSearch(String query) throws Exception {
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        if (query == null || query.trim().isEmpty()) return out;
        if (Gh.containsBlockWord(query)) return out;
        try {
            out = bingSearch(query);
        } catch (Exception ignore) {
        }
        if (!out.isEmpty()) return out;
        return ddgSearch(query);
    }

    static java.util.List<String[]> bingSearch(String query) throws Exception {
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        String url = "https://cn.bing.com/search?q=" + URLEncoder.encode(query.trim(), "UTF-8");
        String html = Net.raw(url);
        if (html == null || html.isEmpty()) return out;
        Matcher blocks = Pattern.compile("<li class=\"b_algo\".*?</li>", Pattern.DOTALL).matcher(html);
        while (blocks.find() && out.size() < 6) {
            String block = blocks.group();
            Matcher tm = Pattern.compile("<h2[^>]*>(.*?)</h2>", Pattern.DOTALL).matcher(block);
            Matcher lm = Pattern.compile("<a[^>]+href=\"(https?://[^\"]+)\"", Pattern.DOTALL).matcher(block);
            Matcher pm = Pattern.compile("<p[^>]*>(.*?)</p>", Pattern.DOTALL).matcher(block);
            String title = tm.find() ? cleanHtml(tm.group(1)) : "";
            String link = lm.find() ? lm.group(1) : "";
            String snippet = pm.find() ? cleanHtml(pm.group(1)) : "";
            if (!title.isEmpty() && !Gh.containsBlockWord(title + " " + snippet + " " + link)) {
                out.add(new String[]{title, link, snippet});
            }
        }
        return out;
    }

    static java.util.List<String[]> ddgSearch(String query) throws Exception {
        java.util.List<String[]> out = new java.util.ArrayList<String[]>();
        String url = "https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(query.trim(), "UTF-8");
        String html = Net.raw(url);
        if (html == null || html.isEmpty()) return out;
        java.util.List<String> snippets = new java.util.ArrayList<String>();
        Matcher sm = Pattern.compile("class=\"result__snippet\"[^>]*>(.*?)</a>",
                Pattern.DOTALL).matcher(html);
        while (sm.find() && snippets.size() < 8) snippets.add(cleanHtml(sm.group(1)));
        Matcher m = Pattern.compile("class=\"result__a\"[^>]*href=\"([^\"]+)\"[^>]*>(.*?)</a>",
                Pattern.DOTALL).matcher(html);
        int i = 0;
        while (m.find() && out.size() < 6) {
            String link = decodeLink(m.group(1));
            String title = cleanHtml(m.group(2));
            String snippet = i < snippets.size() ? snippets.get(i) : "";
            if (!title.isEmpty() && !Gh.containsBlockWord(title + " " + snippet + " " + link)) {
                out.add(new String[]{title, link, snippet});
            }
            i++;
        }
        return out;
    }

    static String cleanHtml(String s) {
        if (s == null) return "";
        s = s.replaceAll("(?s)<[^>]+>", " ");
        s = s.replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#x27;", "'").replace("&#39;", "'")
                .replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ");
        s = s.replaceAll("\\s+", " ").trim();
        return s.length() > 160 ? s.substring(0, 160) + "…" : s;
    }

    static String decodeLink(String link) {
        if (link == null) return "";
        try {
            Matcher m = Pattern.compile("uddg=([^&]+)").matcher(link);
            if (m.find()) return URLDecoder.decode(m.group(1), "UTF-8");
        } catch (Exception ignore) {
        }
        if (link.startsWith("//")) return "https:" + link;
        return link;
    }

    static List<Pick> finalizePicks(List<Pick> picks) {
        Collections.sort(picks, new Comparator<Pick>() {
            public int compare(Pick a, Pick b) {
                return b.score - a.score;
            }
        });
        List<Pick> good = new ArrayList<Pick>();
        for (Pick p : picks) if (p.score >= 60) good.add(p);
        if (good.isEmpty()) {
            for (int i = 0; i < Math.min(5, picks.size()); i++) good.add(picks.get(i));
        }
        if (good.size() > 12) good = new ArrayList<Pick>(good.subList(0, 12));
        return good;
    }

    static String chat(Context c, String system, String user, int maxTokens) throws Exception {
        JSONArray msgs = new JSONArray();
        JSONObject sys = new JSONObject();
        sys.put("role", "system");
        sys.put("content", system);
        msgs.put(sys);
        JSONObject usr = new JSONObject();
        usr.put("role", "user");
        usr.put("content", user);
        msgs.put(usr);
        return request(c, msgs, maxTokens);
    }

    static String chatHistory(Context c, String system, List<ChatMessage> history, int maxTokens) throws Exception {
        JSONArray msgs = new JSONArray();
        JSONObject sys = new JSONObject();
        sys.put("role", "system");
        sys.put("content", system);
        msgs.put(sys);
        int start = Math.max(0, history.size() - 12);
        for (int i = start; i < history.size(); i++) {
            ChatMessage h = history.get(i);
            if (h == null || h.content == null || h.content.trim().isEmpty()) continue;
            JSONObject m = new JSONObject();
            m.put("role", "assistant".equals(h.role) ? "assistant" : "user");
            String txt = h.content;
            if (txt.length() > 2500) txt = txt.substring(0, 2500);
            m.put("content", txt);
            msgs.put(m);
        }
        return request(c, msgs, maxTokens);
    }

    static String request(Context c, JSONArray msgs, int maxTokens) throws Exception {
        String model = Prefs.aiModel(c);
        boolean deepseek = model.startsWith("deepseek");
        boolean custom = "custom".equals(model);
        String key = Trans.apiKey(c, model);
        if (key == null || key.trim().isEmpty()) {
            throw new Exception(custom ? "自定义供应商未配置 API Key"
                    : (deepseek ? "未配置 DeepSeek Key" : "请先在设置中登录 GitHub 或填写 Token"));
        }
        JSONObject body = new JSONObject();
        body.put("model", custom ? Prefs.customAiModel(c) : model);
        body.put("messages", msgs);
        body.put("temperature", 0.2);
        body.put("max_tokens", maxTokens);
        String url = Trans.endpoint(c, model);
        String resp = Net.post(url, body.toString(), key);
        JSONObject o = new JSONObject(resp);
        String out = o.optJSONArray("choices").getJSONObject(0)
                .optJSONObject("message").optString("content", "");
        if (out.trim().isEmpty()) throw new Exception("AI 未返回内容");
        try {
            long pt = 0, ct = 0;
            JSONObject u = o.optJSONObject("usage");
            if (u != null) {
                pt = u.optLong("prompt_tokens", 0);
                ct = u.optLong("completion_tokens", 0);
            }
            if (pt == 0 && ct == 0) {
                pt = Trans.estTokens(msgs.toString());
                ct = Trans.estTokens(out);
            }
            double cost = pt / 1e6 * Trans.rateIn(model) + ct / 1e6 * Trans.rateOut(model);
            Prefs.addAiUsage(c, pt + ct, cost);
        } catch (Exception ignore) {
        }
        return out.trim();
    }

    static List<Pick> parse(String content, List<Gh.Repo> candidates) {
        List<Pick> out = new ArrayList<Pick>();
        try {
            String s = content.trim();
            int a = s.indexOf('[');
            int b = s.lastIndexOf(']');
            if (a >= 0 && b > a) s = s.substring(a, b + 1);
            JSONArray arr = new JSONArray(s);
            Map<String, Gh.Repo> map = new HashMap<String, Gh.Repo>();
            for (Gh.Repo r : candidates) map.put(r.full.toLowerCase(Locale.ROOT), r);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String full = o.optString("full", "").trim();
                Gh.Repo r = map.get(full.toLowerCase(Locale.ROOT));
                if (r == null) continue;
                Pick p = new Pick();
                p.repo = r;
                p.score = clamp(o.optInt("score", 0));
                p.reason = trim(o.optString("reason", ""), 80);
                p.risk = trim(o.optString("risk", ""), 60);
                boolean dup = false;
                for (Pick x : out) if (x.repo.full.equalsIgnoreCase(r.full)) dup = true;
                if (!dup) out.add(p);
            }
        } catch (Exception ignore) {
        }
        return out;
    }

    static List<Pick> localPicks(String requirement, List<Gh.Repo> list) {
        List<Pick> out = new ArrayList<Pick>();
        String low = requirement == null ? "" : requirement.toLowerCase(Locale.ROOT);
        String[] tokens = low.split("[^a-zA-Z0-9\\u4e00-\\u9fff]+");
        List<String> words = new ArrayList<String>();
        for (String t : tokens) {
            if (t.length() >= 2 && !words.contains(t)) words.add(t);
            if (words.size() >= 12) break;
        }
        String year = String.valueOf(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR));
        String lastYear = String.valueOf(Integer.parseInt(year) - 1);
        for (Gh.Repo r : list) {
            Pick p = new Pick();
            p.repo = r;
            int score = 38;
            String hay = ((r.full == null ? "" : r.full) + " " + (r.desc == null ? "" : r.desc)
                    + " " + (r.topics == null ? "" : r.topics) + " " + (r.language == null ? "" : r.language))
                    .toLowerCase(Locale.ROOT);
            int hit = 0;
            for (String w : words) if (hay.contains(w)) hit++;
            score += Math.min(24, hit * 6);
            if (r.stars >= 10000) score += 15;
            else if (r.stars >= 1000) score += 10;
            else if (r.stars >= 100) score += 5;
            String pushed = r.pushedAt == null ? "" : r.pushedAt;
            if (r.desc != null && r.desc.length() >= 16) score += 4;
            if (!licenseOf(r).isEmpty() && !"NOASSERTION".equalsIgnoreCase(licenseOf(r))) score += 4;
            if (pushed.startsWith(year) || pushed.startsWith(lastYear)) score += 8;
            p.score = clamp(score);
            p.reason = "按需求关键词匹配、星标、维护时间和信息完整度综合评分";
            p.risk = r.desc == null || r.desc.trim().isEmpty() ? "项目简介缺失" : "";
            out.add(p);
        }
        return out;
    }

    static String licenseOf(Gh.Repo r) {
        if (r.raw == null) return "";
        try {
            JSONObject o = new JSONObject(r.raw).optJSONObject("license");
            if (o == null) return "";
            String id = o.optString("spdx_id", "");
            return "NOASSERTION".equalsIgnoreCase(id) ? "" : id;
        } catch (Exception e) {
            return "";
        }
    }

    static String trim(String s, int max) {
        if (s == null) return "";
        s = s.replace('\n', ' ').replace('\r', ' ').trim();
        return s.length() > max ? s.substring(0, max) + "…" : s;
    }

    public static String shortError(Exception e) {
        String m = e.getMessage();
        if (m == null || m.isEmpty()) m = e.getClass().getSimpleName();
        return m.length() > 70 ? m.substring(0, 70) + "…" : m;
    }

    static int clamp(int v) {
        return Math.max(0, Math.min(100, v));
    }
}
