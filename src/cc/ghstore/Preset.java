package cc.ghstore;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** 推荐仓库池（每次打开换一批）+ 描述。 */
public class Preset {

    public static final Map<String, String> DESC = new LinkedHashMap<String, String>();
    private static final Map<String, Long> STARS = new HashMap<String, Long>();
    private static final List<String> POOL = new ArrayList<String>();

    private static void add(String full, String desc, long stars) {
        POOL.add(full);
        DESC.put(full, desc);
        if (stars > 0) STARS.put(full, stars);
    }

    static {
        add("2dust/v2rayNG", "Xray 内核代理客户端", 67640L);
        add("MetaCubeX/ClashMetaForAndroid", "Clash Meta 图形客户端", 51326L);
        add("TeamNewPipe/NewPipe", "轻量 YouTube 客户端", 41388L);
        add("libre-tube/LibreTube", "Material 风格 YouTube 客户端", 13174L);
        add("termux/termux-app", "Android 终端模拟器", 66911L);
        add("RikkaApps/Shizuku", "免 Root 授权桥", 36439L);
        add("gedoor/legado", "开源阅读器", 47388L);
        add("maotoumao/MusicFree", "插件化音乐播放器", 29698L);
        add("zhanghai/MaterialFiles", "Material Design 文件管理器", 0L);
        add("ReVanced/revanced-manager", "ReVanced 补丁管理器", 0L);
        add("yuliskov/SmartTube", "智能电视 / 手机 YouTube 客户端", 0L);
        add("FongMi/TV", "影视聚合播放器", 0L);
        add("organicmaps/organicmaps", "离线地图导航", 0L);
        add("osmandapp/OsmAnd", "离线地图与导航", 0L);
        add("signalapp/Signal-Android", "端到端加密聊天", 0L);
        add("thunderbird/thunderbird-android", "Thunderbird 邮件客户端", 0L);
        add("nextcloud/android", "Nextcloud 网盘客户端", 0L);
        add("owncloud/android", "ownCloud 网盘客户端", 0L);
        add("videolan/vlc-android", "VLC 播放器 Android 版", 0L);
        add("mpv-android/mpv-android", "mpv 播放器 Android 版", 0L);
        add("ankidroid/Anki-Android", "Anki 记忆卡片", 0L);
        add("syncthing/syncthing-android", "Syncthing 文件同步", 0L);
        add("bitwarden/android", "Bitwarden 密码管理器", 0L);
        add("k9mail/k-9", "开源邮件客户端", 0L);
        add("duckduckgo/Android", "DuckDuckGo 浏览器", 0L);
        add("wikimedia/apps-android-wikipedia", "维基百科客户端", 0L);
        add("wordpress-mobile/WordPress-Android", "WordPress 客户端", 0L);
        add("yairm210/Unciv", "开源文明类策略游戏", 0L);
        add("lichess-org/mobile", "Lichess 国际象棋", 0L);
        add("florisboard/florisboard", "开源输入法", 0L);
        add("NeoApplications/Neo-Store", "F-Droid 兼容应用商店", 0L);
        add("FossifyOrg/Gallery", "开源相册", 0L);
        add("FossifyOrg/Calendar", "开源日历", 0L);
        add("FossifyOrg/File-Manager", "开源文件管理器", 0L);
        add("Kunzisoft/KeePassDX", "KeePass 密码库客户端", 0L);
        add("mattermost/mattermost-mobile", "Mattermost 客户端", 0L);
        add("element-hq/element-android", "Matrix 聊天客户端", 0L);
        add("termux/termux-api", "Termux 扩展 API", 0L);
        add("termux/termux-widget", "Termux 桌面小部件", 0L);
        add("termux/termux-x11", "Termux X11 显示支持", 0L);
    }

    public static void put(String full, String desc) {
        if (desc != null && desc.length() > 0 && !DESC.containsKey(full)) DESC.put(full, desc);
    }

    public static String descOf(String full) {
        String d = DESC.get(full);
        return d == null ? "" : d;
    }

    public static long stars(String full) {
        Long v = STARS.get(full);
        return v == null ? -1 : v.longValue();
    }

    /** 换一批：避开上一批，随机挑 8 个。 */
    public static List<String> recommended(Context c) {
        List<String> prev = new ArrayList<String>();
        String last = Prefs.lastBatch(c);
        if (!last.isEmpty()) {
            for (String s : last.split(",")) if (!s.isEmpty()) prev.add(s);
        }
        Set<String> avoid = new HashSet<String>(prev);
        List<String> pool = new ArrayList<String>(POOL);
        Collections.shuffle(pool, new Random());
        List<String> out = new ArrayList<String>();
        for (String f : pool) {
            if (out.size() >= 8) break;
            if (avoid.contains(f)) continue;
            out.add(f);
        }
        for (String f : pool) {
            if (out.size() >= 8) break;
            if (!out.contains(f)) out.add(f);
        }
        StringBuilder sb = new StringBuilder();
        for (String f : out) {
            if (sb.length() > 0) sb.append(',');
            sb.append(f);
        }
        Prefs.setLastBatch(c, sb.toString());
        Prefs.setLastRotate(c, System.currentTimeMillis());
        return out;
    }

    public static List<String> all() {
        return new ArrayList<String>(POOL);
    }
}
