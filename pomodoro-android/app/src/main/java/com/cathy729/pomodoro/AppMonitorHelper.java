package com.cathy729.pomodoro;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;

/**
 * 前台 App 监听器 — 使用 UsageStatsManager 检测当前前台应用
 * 用于管控期间的白名单/黑名单判断
 */
public class AppMonitorHelper {
    private static final String TAG = "AppMonitor";
    private static final long CHECK_WINDOW = 5000; // 检查最近 5 秒

    // 系统设置黑名单（管控期间必须拦截）
    private static final String[] SETTINGS_BLACKLIST = {
        "com.android.settings",
        "com.android.settings.intelligence",
        "com.huawei.systemmanager",        // 华为手机管家
        "com.huawei.android.hwouc",        // 华为系统更新
        "com.huawei.privatespace",         // 华为隐私空间
        "com.huawei.android.clone",        // 华为应用分身
        "com.huawei.pcassistant",          // 华为手机助手
        "com.huawei.hidisk",               // 华为文件管理
        "com.huawei.hwdetectrepair",       // 华为智能检测
        "com.android.packageinstaller",     // 包安装器
        "com.google.android.packageinstaller",
        "com.android.vending",             // Google Play
        "com.huawei.appmarket",            // 华为应用市场
        "com.huawei.hwid",                 // 华为帐号
        "com.android.permissioncontroller", // 权限控制器
    };

    /**
     * 获取当前最可能的前台应用包名
     */
    public static String getForegroundPackage(Context context) {
        try {
            UsageStatsManager usm = (UsageStatsManager)
                context.getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return null;

            long now = System.currentTimeMillis();
            List<UsageStats> stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, now - CHECK_WINDOW, now);

            if (stats == null || stats.isEmpty()) return null;

            // 取最后使用时间最新的那个
            UsageStats top = null;
            for (UsageStats s : stats) {
                if (top == null || s.getLastTimeUsed() > top.getLastTimeUsed()) {
                    top = s;
                }
            }
            return top != null ? top.getPackageName() : null;
        } catch (Exception e) {
            Log.w(TAG, "获取前台App失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 检查指定包名是否在白名单中
     */
    public static boolean isInWhitelist(String packageName, String whitelistJson) {
        if (packageName == null) return false;
        try {
            JSONArray arr = new JSONArray(whitelistJson);
            for (int i = 0; i < arr.length(); i++) {
                if (packageName.equals(arr.getString(i))) return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    /**
     * 检查指定包名是否在系统设置黑名单中
     */
    public static boolean isSettingsBlacklist(String packageName) {
        if (packageName == null) return false;
        for (String s : SETTINGS_BLACKLIST) {
            if (packageName.equals(s)) return true;
        }
        return false;
    }

    /**
     * 检查指定包名是否为本 App（自己不被锁定）
     */
    public static boolean isSelf(String packageName) {
        return "com.cathy729.pomodoro".equals(packageName);
    }

    /**
     * 获取设备上已安装应用列表（供白名单选择）
     * 返回 JSON 格式：[{pkg, name}, ...]
     */
    public static String getInstalledApps(Context context) {
        try {
            android.content.pm.PackageManager pm = context.getPackageManager();
            List<android.content.pm.ApplicationInfo> apps =
                pm.getInstalledApplications(android.content.pm.PackageManager.GET_META_DATA);

            JSONArray result = new JSONArray();
            for (android.content.pm.ApplicationInfo info : apps) {
                // 只返回有启动 Intent 的 App（可启动的）
                if (pm.getLaunchIntentForPackage(info.packageName) != null
                        && !info.packageName.equals("com.cathy729.pomodoro")) {
                    JSONObject obj = new JSONObject();
                    obj.put("pkg", info.packageName);
                    obj.put("name", pm.getApplicationLabel(info).toString());
                    result.put(obj);
                }
            }
            return result.toString();
        } catch (Exception e) {
            return "[]";
        }
    }
}
