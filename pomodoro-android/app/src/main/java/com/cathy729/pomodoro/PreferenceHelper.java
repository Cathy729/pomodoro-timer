package com.cathy729.pomodoro;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.UUID;

/**
 * SharedPreferences 封装 — 统一管理所有持久化数据
 */
public class PreferenceHelper {
    private static final String PREFS_NAME = "pomodoro_parental";
    private final SharedPreferences prefs;

    public PreferenceHelper(Context context) {
        prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    // ---- 管控状态 ----
    public boolean isParentalControlActive() {
        return prefs.getBoolean("control_active", false);
    }
    public void setParentalControlActive(boolean active) {
        prefs.edit().putBoolean("control_active", active).apply();
    }

    // ---- 管控类型 ----
    public String getControlType() {
        return prefs.getString("control_type", "none");
    }
    public void setControlType(String type) {
        prefs.edit().putString("control_type", type).apply();
    }

    // ---- 时长模式 ----
    public long getDurationEndTime() {
        return prefs.getLong("duration_end_time", 0);
    }
    public void setDurationEndTime(long endTime) {
        prefs.edit().putLong("duration_end_time", endTime).apply();
    }

    // ---- 时段模式 ----
    public String getWindowStart() {
        return prefs.getString("window_start", "");
    }
    public void setWindowStart(String start) {
        prefs.edit().putString("window_start", start).apply();
    }
    public String getWindowEnd() {
        return prefs.getString("window_end", "");
    }
    public void setWindowEnd(String end) {
        prefs.edit().putString("window_end", end).apply();
    }

    // ---- PIN 密码 ----
    public String getPinHash() {
        return prefs.getString("pin_hash", "");
    }
    public void setPinHash(String hash) {
        prefs.edit().putString("pin_hash", hash).apply();
    }

    // ---- 白名单 ----
    public String getWhitelistJson() {
        return prefs.getString("whitelist", "[]");
    }
    public void setWhitelistJson(String json) {
        prefs.edit().putString("whitelist", json).apply();
    }

    // ---- 设备 ID ----
    public String getDeviceId() {
        String id = prefs.getString("device_id", "");
        if (id.isEmpty()) {
            id = UUID.randomUUID().toString().substring(0, 8);
            prefs.edit().putString("device_id", id).apply();
        }
        return id;
    }

    // ---- 家长账号绑定 ----
    public String getParentAccountId() {
        return prefs.getString("parent_account_id", "");
    }
    public void setParentAccountId(String id) {
        prefs.edit().putString("parent_account_id", id).apply();
    }

    // ---- 家长邮箱 ----
    public String getParentEmail() {
        return prefs.getString("parent_email", "");
    }
    public void setParentEmail(String email) {
        prefs.edit().putString("parent_email", email).apply();
    }

    // ---- 心跳 ----
    public long getLastHeartbeatTime() {
        return prefs.getLong("last_heartbeat", 0);
    }
    public void setLastHeartbeatTime(long time) {
        prefs.edit().putLong("last_heartbeat", time).apply();
    }

    // ---- 关机标记 ----
    public boolean wasShutdownGracefully() {
        return prefs.getBoolean("shutdown_graceful", true);
    }
    public void setShutdownGracefully(boolean graceful) {
        prefs.edit().putBoolean("shutdown_graceful", graceful).apply();
    }

    // ---- 事件日志 ----
    public String getEventLog() {
        return prefs.getString("event_log", "[]");
    }
    public void appendEventLog(String event) {
        String existing = getEventLog();
        try {
            JSONArray arr = existing.equals("[]") ? new JSONArray() : new JSONArray(existing);
            JSONObject obj = new JSONObject();
            obj.put("time", System.currentTimeMillis());
            obj.put("event", event);
            arr.put(obj);
            // Keep last 100 events
            while (arr.length() > 100) arr.remove(0);
            prefs.edit().putString("event_log", arr.toString()).apply();
        } catch (Exception ignored) {}
    }

    // ---- 微信 OpenID ----
    public String getWechatOpenId() {
        return prefs.getString("wechat_openid", "");
    }
    public void setWechatOpenId(String openId) {
        prefs.edit().putString("wechat_openid", openId).apply();
    }

    // ---- 通知偏好 ----
    public String getNotifyPreference() {
        return prefs.getString("notify_preference", "both");
    }
    public void setNotifyPreference(String channels) {
        prefs.edit().putString("notify_preference", channels).apply();
    }

    // ---- 清除管控状态 ----
    public void clearControlState() {
        prefs.edit()
            .putBoolean("control_active", false)
            .putString("control_type", "none")
            .putLong("duration_end_time", 0)
            .putString("window_start", "")
            .putString("window_end", "")
            .apply();
    }
}
