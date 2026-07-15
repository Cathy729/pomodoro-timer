package com.cathy729.pomodoro;

import android.content.Context;
import android.util.Log;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * 云端同步助手 — 心跳上报、事件通知、指令轮询
 *
 * 默认使用 LeanCloud REST API。如需更换后端，只需修改 URL。
 * 如果未配置云端 URL，则静默跳过（本地离线模式可用）。
 */
public class CloudSyncHelper {
    private static final String TAG = "CloudSync";
    // TODO: 部署后端后替换为实际 URL
    private static String CLOUD_BASE_URL = "";

    /** 由 MainActivity 在启动时设置 */
    public static void setBaseUrl(String url) {
        CLOUD_BASE_URL = url;
    }

    public static boolean isConfigured() {
        return CLOUD_BASE_URL != null && !CLOUD_BASE_URL.isEmpty();
    }

    // ==================== 心跳上报 ====================

    /** 定时心跳（每 60 秒调用一次） */
    public static void sendHeartbeat(Context context) {
        if (!isConfigured()) return;
        PreferenceHelper prefs = new PreferenceHelper(context);
        prefs.setLastHeartbeatTime(System.currentTimeMillis());

        try {
            JSONObject payload = new JSONObject();
            payload.put("device_id", prefs.getDeviceId());
            payload.put("account_id", prefs.getParentAccountId());
            payload.put("timestamp", System.currentTimeMillis());
            payload.put("control_active", prefs.isParentalControlActive());
            payload.put("control_type", prefs.getControlType());

            if ("duration".equals(prefs.getControlType())) {
                long remaining = prefs.getDurationEndTime() - System.currentTimeMillis();
                payload.put("remaining_seconds", Math.max(0, remaining / 1000));
            }
            if ("window".equals(prefs.getControlType())) {
                payload.put("window_start", prefs.getWindowStart());
                payload.put("window_end", prefs.getWindowEnd());
            }

            postJson("/api/heartbeat", payload);
        } catch (Exception e) {
            Log.w(TAG, "心跳上报失败: " + e.getMessage());
        }
    }

    // ==================== 事件上报 ====================

    public static void reportEvent(Context context, String event) {
        if (!isConfigured()) return;
        PreferenceHelper prefs = new PreferenceHelper(context);
        prefs.appendEventLog(event);

        try {
            JSONObject payload = new JSONObject();
            payload.put("device_id", prefs.getDeviceId());
            payload.put("account_id", prefs.getParentAccountId());
            payload.put("event", event);
            payload.put("timestamp", System.currentTimeMillis());
            postJson("/api/event", payload);
        } catch (Exception e) {
            Log.w(TAG, "事件上报失败: " + e.getMessage());
        }
    }

    /** 管控开始 */
    public static void reportControlStart(Context context, String type, int minutes) {
        reportEvent(context, "control_started:" + type + (minutes > 0 ? ":" + minutes + "min" : ""));
    }

    /** 紧急解锁请求 */
    public static void reportEmergencyUnlock(Context context, String reason) {
        PreferenceHelper prefs = new PreferenceHelper(context);
        try {
            JSONObject payload = new JSONObject();
            payload.put("device_id", prefs.getDeviceId());
            payload.put("account_id", prefs.getParentAccountId());
            payload.put("event", "emergency_unlock_request");
            payload.put("reason", reason);
            payload.put("timestamp", System.currentTimeMillis());
            postJson("/api/emergency", payload);
        } catch (Exception e) {
            Log.w(TAG, "紧急请求失败: " + e.getMessage());
        }
    }

    /** 保存家长联系方式到云端 */
    public static void saveParentContact(Context context, String accountId,
                                          String email, String wechatOpenId, String phone) {
        if (!isConfigured()) return;
        try {
            JSONObject payload = new JSONObject();
            payload.put("account_id", accountId);
            payload.put("email", email);
            payload.put("wechat_openid", wechatOpenId);
            payload.put("phone", phone);
            postJson("/api/parent-contact", payload);
        } catch (Exception e) {
            Log.w(TAG, "保存联系方式失败: " + e.getMessage());
        }
    }

    /** 保存通知偏好到云端 */
    public static void saveNotifyPreference(Context context, String accountId, String channels) {
        if (!isConfigured()) return;
        try {
            JSONObject payload = new JSONObject();
            payload.put("account_id", accountId);
            payload.put("channels", channels);
            postJson("/api/notify-preference", payload);
        } catch (Exception e) {
            Log.w(TAG, "保存通知偏好失败: " + e.getMessage());
        }
    }

    // ==================== 指令轮询 ====================

    /** 检查云端是否有待执行指令 */
    public static JSONObject pollCommands(Context context) {
        if (!isConfigured()) return null;
        PreferenceHelper prefs = new PreferenceHelper(context);
        try {
            String url = CLOUD_BASE_URL + "/api/commands/" + prefs.getDeviceId();
            HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("X-Device-Id", prefs.getDeviceId());

            if (conn.getResponseCode() == 200) {
                String response = new String(
                    readFully(conn.getInputStream()), StandardCharsets.UTF_8);
                return new JSONObject(response);
            }
            conn.disconnect();
        } catch (Exception e) {
            Log.w(TAG, "指令轮询失败: " + e.getMessage());
        }
        return null;
    }

    // ==================== 内部工具 ====================


    /** readAllBytes API 26-32 兼容实现 */
    private static byte[] readFully(java.io.InputStream is) throws Exception {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        byte[] data = new byte[4096];
        int n;
        while ((n = is.read(data)) >= 0) buf.write(data, 0, n);
        return buf.toByteArray();
    }
    private static void postJson(String path, JSONObject data) throws Exception {
        String url = CLOUD_BASE_URL + path;
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setRequestProperty("Accept", "application/json");

        byte[] bytes = data.toString().getBytes(StandardCharsets.UTF_8);
        try (OutputStream os = conn.getOutputStream()) {
            os.write(bytes);
        }
        conn.getResponseCode(); // trigger the request
        conn.disconnect();
    }
}
