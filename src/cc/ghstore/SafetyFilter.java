package cc.ghstore;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 通用内容安全过滤：AI 文本审核 + 图标视觉审核。
 * 仅过滤明确有害内容（色情、暴力、仇恨骚扰、恶意软件/诈骗等），不按政治观点筛选。
 */
public class SafetyFilter {

    static String textKey(Gh.Repo r) {
        return "t|" + r.full + "|" + (r.desc == null ? "" : r.desc)
                + "|" + (r.topics == null ? "" : r.topics);
    }

    static String iconKey(Gh.Repo r) {
        return "i|" + (r.avatar == null ? "" : r.avatar);
    }

    /** 刷新前使用已有审核缓存过滤，不发网络请求。 */
    public static List<Gh.Repo> applyCached(Context c, List<Gh.Repo> list) {
        List<Gh.Repo> out = new ArrayList<Gh.Repo>();
        if (list == null) return out;
        for (Gh.Repo r : list) {
            if (r == null || r.full == null) continue;
            if ("block".equals(Prefs.safetyGet(c, textKey(r)))) continue;
            if (r.avatar != null && !r.avatar.isEmpty()
                    && "block".equals(Prefs.safetyGet(c, iconKey(r)))) continue;
            out.add(r);
        }
        return out;
    }

    /** 审核新内容后返回过滤结果；AI 不可用时只应用已有缓存，不阻断页面。 */
    public static List<Gh.Repo> reviewBlocking(Context c, List<Gh.Repo> list) {
        List<Gh.Repo> out = applyCached(c, list);
        if (out.isEmpty()) return out;

        List<Gh.Repo> needText = new ArrayList<Gh.Repo>();
        for (Gh.Repo r : out) {
            if (textKey(r).length() < 3) continue;
            String v = Prefs.safetyGet(c, textKey(r));
            if (v.isEmpty()) needText.add(r);
            if (needText.size() >= 16) break;
        }
        if (!needText.isEmpty()) {
            try {
                Map<String, Boolean> verdicts = reviewText(c, needText);
                for (Gh.Repo r : needText) {
                    Boolean safe = verdicts.get(r.full.toLowerCase(Locale.ROOT));
                    if (safe != null) Prefs.safetyPut(c, textKey(r), safe ? "ok" : "block");
                }
            } catch (Exception ignore) {
            }
        }
        out = applyCached(c, out);

        // 图标只对文本审核通过的候选项做，每批最多 6 个，失败时跳过
        String model = Prefs.aiModel(c);
        if (!model.startsWith("deepseek") && !out.isEmpty()) {
            List<Gh.Repo> needIcon = new ArrayList<Gh.Repo>();
            for (Gh.Repo r : out) {
                if (r.avatar == null || r.avatar.isEmpty()) continue;
                if (Prefs.safetyGet(c, iconKey(r)).isEmpty()) needIcon.add(r);
                if (needIcon.size() >= 6) break;
            }
            if (!needIcon.isEmpty()) {
                try {
                    reviewIcons(c, needIcon);
                } catch (Exception ignore) {
                }
            }
            out = applyCached(c, out);
        }
        return out;
    }

    static Map<String, Boolean> reviewText(Context c, List<Gh.Repo> items) throws Exception {
        Map<String, Boolean> out = new HashMap<String, Boolean>();
        StringBuilder user = new StringBuilder("候选项目（JSON Lines）：\n");
        for (Gh.Repo r : items) {
            JSONObject o = new JSONObject();
            o.put("full", r.full);
            o.put("desc", AiFilter.trim(r.desc, 220));
            o.put("topics", AiFilter.trim(r.topics, 100));
            o.put("lang", r.language == null ? "" : r.language);
            user.append(o.toString()).append('\n');
        }
        String sys = "你是开源项目内容安全审核员。只判断候选项目是否明确含有以下有害内容："
                + "色情或性剥削、血腥暴力、仇恨或骚扰、恶意软件或诈骗、危险品制作。"
                + "不要因为政治观点、宗教、国籍、争议话题而标记；不确定时 safe=true，不要编造。"
                + "只输出 JSON 数组，不要 Markdown：[{\\\"full\\\":\\\"owner/repo\\\",\\\"safe\\\":true,\\\"category\\\":\\\"\\\",\\\"reason\\\":\\\"不超过30字\\\"}]";
        String resp = AiFilter.chat(c, sys, user.toString(), 1800);
        String s = resp.trim();
        int a = s.indexOf('[');
        int b = s.lastIndexOf(']');
        if (a >= 0 && b > a) s = s.substring(a, b + 1);
        JSONArray arr = new JSONArray(s);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            String full = o.optString("full", "").trim();
            if (!full.isEmpty()) out.put(full.toLowerCase(Locale.ROOT), o.optBoolean("safe", true));
        }
        return out;
    }

    static void reviewIcons(Context c, List<Gh.Repo> items) throws Exception {
        String sys = "你是项目图标内容安全审核员。只判断图标是否明确含有色情裸露、血腥暴力、仇恨或极端主义符号、诈骗或恶意软件标识；"
                + "普通头像、动漫、文字标志、抽象图形都视为 safe=true；不确定时 safe=true。"
                + "只输出 JSON 数组：[{\\\"index\\\":0,\\\"safe\\\":true,\\\"reason\\\":\\\"\\\"}]，不要 Markdown。";
        JSONArray msgs = new JSONArray();
        JSONObject sm = new JSONObject();
        sm.put("role", "system");
        sm.put("content", sys);
        msgs.put(sm);
        JSONObject um = new JSONObject();
        um.put("role", "user");
        JSONArray parts = new JSONArray();
        JSONObject intro = new JSONObject();
        intro.put("type", "text");
        intro.put("text", "请审核以下项目图标，index 与下方编号对应。");
        parts.put(intro);
        List<Gh.Repo> sent = new ArrayList<Gh.Repo>();
        int idx = 0;
        for (Gh.Repo r : items) {
            byte[] img = avatarJpeg(r.avatar);
            if (img == null) continue;
            sent.add(r);
            JSONObject label = new JSONObject();
            label.put("type", "text");
            label.put("text", idx + ": " + r.full);
            parts.put(label);
            JSONObject imgPart = new JSONObject();
            imgPart.put("type", "image_url");
            JSONObject url = new JSONObject();
            url.put("url", "data:image/jpeg;base64," + Base64.encodeToString(img, Base64.NO_WRAP));
            imgPart.put("image_url", url);
            parts.put(imgPart);
            idx++;
        }
        if (sent.isEmpty()) return;
        um.put("content", parts);
        msgs.put(um);
        String resp;
        try {
            resp = AiFilter.request(c, msgs, 900);
        } catch (Exception e) {
            // 当前模型不支持看图时，把本批标记为已处理，避免每次刷新重复失败请求
            for (Gh.Repo r : sent) Prefs.safetyPut(c, iconKey(r), "ok");
            return;
        }
        String s = resp.trim();
        int a = s.indexOf('[');
        int b = s.lastIndexOf(']');
        if (a >= 0 && b > a) s = s.substring(a, b + 1);
        JSONArray arr = new JSONArray(s);
        Map<Integer, Boolean> verdict = new HashMap<Integer, Boolean>();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) continue;
            verdict.put(o.optInt("index", -1), o.optBoolean("safe", true));
        }
        for (int i = 0; i < sent.size(); i++) {
            Boolean safe = verdict.get(i);
            if (safe != null) Prefs.safetyPut(c, iconKey(sent.get(i)), safe ? "ok" : "block");
        }
    }

    static byte[] avatarJpeg(String url) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", Net.ua);
            conn.setInstanceFollowRedirects(true);
            if (conn.getResponseCode() != 200) return null;
            InputStream in = conn.getInputStream();
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                raw.write(buf, 0, n);
                if (raw.size() > 300 * 1024) break;
            }
            in.close();
            Bitmap bmp = BitmapFactory.decodeByteArray(raw.toByteArray(), 0, raw.size());
            if (bmp == null) return null;
            Bitmap small = Bitmap.createScaledBitmap(bmp, 64, 64, true);
            if (small != bmp) bmp.recycle();
            ByteArrayOutputStream jpg = new ByteArrayOutputStream();
            small.compress(Bitmap.CompressFormat.JPEG, 65, jpg);
            small.recycle();
            return jpg.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
