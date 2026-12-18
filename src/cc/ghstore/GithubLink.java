package cc.ghstore;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 识别 GitHub 仓库链接或 owner/repo 输入。 */
public final class GithubLink {
    private static final Set<String> RESERVED = new HashSet<String>();
    static {
        for (String s : new String[]{"search", "explore", "settings", "marketplace", "topics",
                "login", "join", "signup", "notifications", "new", "orgs", "apps", "features",
                "pricing", "about", "collections", "trending", "sponsors", "site", "security",
                "customer-stories", "enterprise", "team", "pulls", "issues", "codespaces"}) {
            RESERVED.add(s);
        }
    }

    private GithubLink() {}

    public static String parse(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty()) return null;
        Matcher m = Pattern.compile(
                "(?i)(?:https?://)?(?:www\\.)?github\\.com/([A-Za-z0-9][A-Za-z0-9-]{0,38})/([A-Za-z0-9._-]{1,100})")
                .matcher(s);
        if (m.find()) {
            String owner = m.group(1), repo = m.group(2);
            if (repo.endsWith(".git")) repo = repo.substring(0, repo.length() - 4);
            if (!RESERVED.contains(owner.toLowerCase(Locale.US)) && !repo.isEmpty()) return owner + "/" + repo;
        }
        m = Pattern.compile("(?i)git@github\\.com:([A-Za-z0-9][A-Za-z0-9-]{0,38})/([A-Za-z0-9._-]{1,100})")
                .matcher(s);
        if (m.find()) {
            String owner = m.group(1), repo = m.group(2);
            if (repo.endsWith(".git")) repo = repo.substring(0, repo.length() - 4);
            if (!RESERVED.contains(owner.toLowerCase(Locale.US)) && !repo.isEmpty()) return owner + "/" + repo;
        }
        // 直接输入 owner/repo
        if (s.matches("[A-Za-z0-9][A-Za-z0-9_.-]{0,38}/[A-Za-z0-9._-]{1,100}")) {
            int slash = s.indexOf('/');
            String owner = s.substring(0, slash), repo = s.substring(slash + 1);
            if (repo.endsWith(".git")) repo = repo.substring(0, repo.length() - 4);
            if (!RESERVED.contains(owner.toLowerCase(Locale.US)) && !repo.isEmpty()) return owner + "/" + repo;
        }
        return null;
    }

    public static String normalize(String raw) {
        String repo = parse(raw);
        return repo == null ? raw : repo;
    }
}
