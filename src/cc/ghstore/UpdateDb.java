package cc.ghstore;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 已安装项目更新数据的 SQLite 持久化：绑定仓库、签名指纹、版本、资产、检测结果。 */
public class UpdateDb extends SQLiteOpenHelper {
    static final String DB = "update_data.db";
    static final int VER = 1;
    static UpdateDb inst;

    public static class Rec {
        public String pkg = "", repo = "", label = "";
        public String installedVersion = "", installedSig = "";
        public long installedVCode = 0;
        public String latestTag = "", latestVersion = "", latestAsset = "", latestUrl = "", latestDigest = "";
        public long latestVCode = 0, latestSize = 0;
        public String apkPkg = "", apkSig = "", apkVersion = "";
        public long apkVCode = 0;
        public String err = "", verdict = "", skipTag = "";
        public boolean checkEnabled = true;
        public long checkedAt = 0;
    }

    public static synchronized UpdateDb get(Context c) {
        if (inst == null) inst = new UpdateDb(c.getApplicationContext());
        return inst;
    }

    private UpdateDb(Context c) {
        super(c, DB, null, VER);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS apps ("
                + "pkg TEXT PRIMARY KEY, repo TEXT, label TEXT,"
                + "installed_version TEXT, installed_vcode INTEGER, installed_sig TEXT,"
                + "latest_tag TEXT, latest_version TEXT, latest_vcode INTEGER,"
                + "latest_asset TEXT, latest_url TEXT, latest_digest TEXT, latest_size INTEGER,"
                + "apk_pkg TEXT, apk_sig TEXT, apk_version TEXT, apk_vcode INTEGER,"
                + "err TEXT, verdict TEXT, checked_at INTEGER,"
                + "skip_tag TEXT, check_enabled INTEGER DEFAULT 1)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        db.execSQL("DROP TABLE IF EXISTS apps");
        onCreate(db);
    }

    /** 迁移旧版 SharedPreferences 中的仓库映射、跳过版本、检查开关。 */
    static synchronized void migratePrefs(Context c) {
        try {
            SharedPreferences sp = c.getSharedPreferences("ghstore", Context.MODE_PRIVATE);
            if (sp.getBoolean("update_db_migrated", false)) return;
            Map<String, String> repos = Prefs.pkgRepos(c);
            for (Map.Entry<String, String> e : repos.entrySet()) {
                setRepoRaw(c, e.getKey(), e.getValue());
                setSkipRaw(c, e.getKey(), Prefs.skipTag(c, e.getKey()));
                setEnabledRaw(c, e.getKey(), Prefs.checkEnabled(c, e.getKey()));
            }
            sp.edit().putBoolean("update_db_migrated", true).apply();
        } catch (Exception ignore) {
        }
    }

    static void setRepoRaw(Context c, String pkg, String repo) {
        if (pkg == null || pkg.isEmpty()) return;
        synchronized (UpdateDb.class) {
            try {
                UpdateDb db = get(c);
                ContentValues v = new ContentValues();
                v.put("pkg", pkg);
                v.put("repo", repo == null ? "" : repo);
                db.getWritableDatabase().insertWithOnConflict("apps", null, v, SQLiteDatabase.CONFLICT_IGNORE);
                ContentValues u = new ContentValues();
                u.put("repo", repo == null ? "" : repo);
                db.getWritableDatabase().update("apps", u, "pkg=?", new String[]{pkg});
            } catch (Exception ignore) {
            }
        }
    }

    public static void setRepo(Context c, String pkg, String repo) {
        migratePrefs(c);
        setRepoRaw(c, pkg, repo);
    }

    public static Map<String, String> repoMap(Context c) {
        migratePrefs(c);
        Map<String, String> out = new LinkedHashMap<String, String>();
        Cursor cur = null;
        try {
            cur = get(c).getReadableDatabase().rawQuery(
                    "SELECT pkg, repo FROM apps WHERE repo IS NOT NULL AND repo<>''", null);
            while (cur.moveToNext()) out.put(cur.getString(0), cur.getString(1));
        } catch (Exception ignore) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    static void setSkipRaw(Context c, String pkg, String tag) {
        synchronized (UpdateDb.class) {
            try {
                UpdateDb db = get(c);
                ContentValues v = new ContentValues();
                v.put("pkg", pkg);
                v.put("skip_tag", tag == null ? "" : tag);
                db.getWritableDatabase().insertWithOnConflict("apps", null, v, SQLiteDatabase.CONFLICT_IGNORE);
                ContentValues u = new ContentValues();
                u.put("skip_tag", tag == null ? "" : tag);
                db.getWritableDatabase().update("apps", u, "pkg=?", new String[]{pkg});
            } catch (Exception ignore) {
            }
        }
    }

    public static void setSkipTag(Context c, String pkg, String tag) {
        migratePrefs(c);
        setSkipRaw(c, pkg, tag);
    }

    public static String skipTag(Context c, String pkg) {
        migratePrefs(c);
        Cursor cur = null;
        try {
            cur = get(c).getReadableDatabase().rawQuery(
                    "SELECT skip_tag FROM apps WHERE pkg=?", new String[]{pkg});
            if (cur.moveToFirst()) return cur.getString(0) == null ? "" : cur.getString(0);
        } catch (Exception ignore) {
        } finally {
            if (cur != null) cur.close();
        }
        return "";
    }

    static void setEnabledRaw(Context c, String pkg, boolean on) {
        synchronized (UpdateDb.class) {
            try {
                UpdateDb db = get(c);
                ContentValues v = new ContentValues();
                v.put("pkg", pkg);
                v.put("check_enabled", on ? 1 : 0);
                db.getWritableDatabase().insertWithOnConflict("apps", null, v, SQLiteDatabase.CONFLICT_IGNORE);
                ContentValues u = new ContentValues();
                u.put("check_enabled", on ? 1 : 0);
                db.getWritableDatabase().update("apps", u, "pkg=?", new String[]{pkg});
            } catch (Exception ignore) {
            }
        }
    }

    public static void setCheckEnabled(Context c, String pkg, boolean on) {
        migratePrefs(c);
        setEnabledRaw(c, pkg, on);
    }

    public static boolean checkEnabled(Context c, String pkg) {
        migratePrefs(c);
        Cursor cur = null;
        try {
            cur = get(c).getReadableDatabase().rawQuery(
                    "SELECT check_enabled FROM apps WHERE pkg=?", new String[]{pkg});
            if (cur.moveToFirst()) return cur.getInt(0) != 0;
        } catch (Exception ignore) {
        } finally {
            if (cur != null) cur.close();
        }
        return true;
    }

    /** 保存一次检测得到的全部持久化字段。 */
    public static void save(Context c, InstalledProjects.App a) {
        if (a == null || a.pkg == null || a.pkg.isEmpty()) return;
        migratePrefs(c);
        synchronized (UpdateDb.class) {
            try {
                UpdateDb db = get(c);
                ContentValues v = new ContentValues();
                v.put("pkg", a.pkg);
                v.put("repo", a.repo == null ? "" : a.repo);
                v.put("label", a.label == null ? "" : a.label);
                // 保留数据库里已有的安装绑定信息，避免跳过版本等提前返回时用空值覆盖
                String oldInstalledVer = null, oldInstalledSig = null;
                long oldInstalledVCode = 0;
                Cursor old = null;
                try {
                    old = db.getReadableDatabase().rawQuery(
                            "SELECT installed_version, installed_vcode, installed_sig FROM apps WHERE pkg=?",
                            new String[]{a.pkg});
                    if (old.moveToFirst()) {
                        oldInstalledVer = old.getString(0);
                        oldInstalledVCode = old.getLong(1);
                        oldInstalledSig = old.getString(2);
                    }
                } catch (Exception ignore) {
                } finally {
                    if (old != null) old.close();
                }
                v.put("installed_version", (a.installed == null || a.installed.isEmpty()) && oldInstalledVer != null
                        ? oldInstalledVer : (a.installed == null ? "" : a.installed));
                v.put("installed_vcode", a.installedVCode != 0 ? a.installedVCode : oldInstalledVCode);
                v.put("installed_sig", (a.installedSig == null || a.installedSig.isEmpty()) && oldInstalledSig != null
                        ? oldInstalledSig : (a.installedSig == null ? "" : a.installedSig));
                v.put("latest_tag", a.latest == null ? "" : a.latest);
                v.put("latest_version", a.latestVersion == null ? "" : a.latestVersion);
                v.put("latest_vcode", a.latestVCode);
                v.put("latest_asset", a.apkName == null ? "" : a.apkName);
                v.put("latest_url", a.apkUrl == null ? "" : a.apkUrl);
                v.put("latest_digest", a.latestDigest == null ? "" : a.latestDigest);
                v.put("latest_size", a.latestSize);
                v.put("apk_pkg", a.apkPkg == null ? "" : a.apkPkg);
                v.put("apk_sig", a.apkSig == null ? "" : a.apkSig);
                v.put("apk_version", a.apkVersion == null ? "" : a.apkVersion);
                v.put("apk_vcode", a.apkVCode);
                v.put("err", a.err == null ? "" : a.err);
                v.put("verdict", a.verdict == null ? "" : a.verdict);
                v.put("checked_at", System.currentTimeMillis());
                db.getWritableDatabase().insertWithOnConflict("apps", null, v, SQLiteDatabase.CONFLICT_IGNORE);
                db.getWritableDatabase().update("apps", v, "pkg=?", new String[]{a.pkg});
            } catch (Exception ignore) {
            }
        }
    }

    public static Rec get(Context c, String pkg) {
        if (pkg == null) return null;
        for (Rec r : all(c)) if (pkg.equals(r.pkg)) return r;
        return null;
    }

    public static List<Rec> all(Context c) {
        migratePrefs(c);
        List<Rec> out = new ArrayList<Rec>();
        Cursor cur = null;
        try {
            cur = get(c).getReadableDatabase().rawQuery("SELECT * FROM apps", null);
            while (cur.moveToNext()) {
                Rec r = new Rec();
                r.pkg = cur.getString(cur.getColumnIndexOrThrow("pkg"));
                r.repo = cur.getString(cur.getColumnIndexOrThrow("repo"));
                r.label = cur.getString(cur.getColumnIndexOrThrow("label"));
                r.installedVersion = cur.getString(cur.getColumnIndexOrThrow("installed_version"));
                r.installedVCode = cur.getLong(cur.getColumnIndexOrThrow("installed_vcode"));
                r.installedSig = cur.getString(cur.getColumnIndexOrThrow("installed_sig"));
                r.latestTag = cur.getString(cur.getColumnIndexOrThrow("latest_tag"));
                r.latestVersion = cur.getString(cur.getColumnIndexOrThrow("latest_version"));
                r.latestVCode = cur.getLong(cur.getColumnIndexOrThrow("latest_vcode"));
                r.latestAsset = cur.getString(cur.getColumnIndexOrThrow("latest_asset"));
                r.latestUrl = cur.getString(cur.getColumnIndexOrThrow("latest_url"));
                r.latestDigest = cur.getString(cur.getColumnIndexOrThrow("latest_digest"));
                r.latestSize = cur.getLong(cur.getColumnIndexOrThrow("latest_size"));
                r.apkPkg = cur.getString(cur.getColumnIndexOrThrow("apk_pkg"));
                r.apkSig = cur.getString(cur.getColumnIndexOrThrow("apk_sig"));
                r.apkVersion = cur.getString(cur.getColumnIndexOrThrow("apk_version"));
                r.apkVCode = cur.getLong(cur.getColumnIndexOrThrow("apk_vcode"));
                r.err = cur.getString(cur.getColumnIndexOrThrow("err"));
                r.verdict = cur.getString(cur.getColumnIndexOrThrow("verdict"));
                r.checkedAt = cur.getLong(cur.getColumnIndexOrThrow("checked_at"));
                r.skipTag = cur.getString(cur.getColumnIndexOrThrow("skip_tag"));
                r.checkEnabled = cur.getInt(cur.getColumnIndexOrThrow("check_enabled")) != 0;
                out.add(r);
            }
        } catch (Exception ignore) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }
}
