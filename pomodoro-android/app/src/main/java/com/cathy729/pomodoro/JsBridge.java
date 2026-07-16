package com.cathy729.pomodoro;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;

/**
 * JavaScript ↔ Android 原生桥接
 * 所有 @JavascriptInterface 方法可被 WebView 中的 JS 直接调用
 */
public class JsBridge {
    private final Context context;
    private final PiPHelper pipHelper;
    private final PreferenceHelper prefs;
    private static final String TAG = "JsBridge";

    public JsBridge(Context context, PiPHelper pipHelper) {
        this.context = context;
        this.pipHelper = pipHelper;
        this.prefs = new PreferenceHelper(context);
    }

    // ==================== PiP 悬浮窗 ====================

    @JavascriptInterface
    public void startPiP(String name, String time, int progressPercent, String type) {
        runOnUi(() -> {
            if (context instanceof Activity && pipHelper != null) {
                pipHelper.enterPiP((Activity) context, name, time, progressPercent, type);
            }
        });
    }

    @JavascriptInterface
    public void stopPiP() {
        // PiP 在用户点击浮窗或返回时自动退出
        Log.d(TAG, "stopPiP called from JS");
    }

    @JavascriptInterface
    public void updatePiPState(String name, String time, int progressPercent, String type) {
        if (pipHelper != null) {
            pipHelper.updatePiP(name, time, progressPercent, type);
        }
    }

    @JavascriptInterface
    public boolean isPiPSupported() {
        return android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O;
    }

    // ==================== 家长管控 ====================

    @JavascriptInterface
    public void startDurationControl(int totalMinutes, String pin) {
        Log.i(TAG, "启动时长管控: " + totalMinutes + " 分钟");
        prefs.setControlType("duration");
        prefs.setParentalControlActive(true);
        prefs.setPinHash(Utils.sha256(pin));

        long endTime = System.currentTimeMillis() + (totalMinutes * 60L * 1000L);
        prefs.setDurationEndTime(endTime);

        Intent si = new Intent(context, ParentalControlService.class);
        si.setAction("START_CONTROL");
        si.putExtra("control_type", "duration");
        si.putExtra("end_time", endTime);
        context.startForegroundService(si);

        CloudSyncHelper.reportControlStart(context, "duration", totalMinutes);
    }

    @JavascriptInterface
    public void startWindowControl(String windowStart, String windowEnd, String pin) {
        Log.i(TAG, "启动时段时间管控: " + windowStart + "-" + windowEnd);
        prefs.setControlType("window");
        prefs.setParentalControlActive(true);
        prefs.setPinHash(Utils.sha256(pin));
        prefs.setWindowStart(windowStart);
        prefs.setWindowEnd(windowEnd);

        Intent si = new Intent(context, ParentalControlService.class);
        si.setAction("START_CONTROL");
        si.putExtra("control_type", "window");
        si.putExtra("window_start", windowStart);
        si.putExtra("window_end", windowEnd);
        context.startForegroundService(si);

        CloudSyncHelper.reportControlStart(context, "window", 0);
    }

    @JavascriptInterface
    public String getControlStatus() {
        try {
            JSONObject s = new JSONObject();
            s.put("active", prefs.isParentalControlActive());
            s.put("type", prefs.getControlType());

            if ("duration".equals(prefs.getControlType())) {
                long remain = prefs.getDurationEndTime() - System.currentTimeMillis();
                s.put("remaining_minutes", Math.max(0, remain / 60000));
                s.put("end_time", prefs.getDurationEndTime());
            }
            if ("window".equals(prefs.getControlType())) {
                String ws = prefs.getWindowStart();
                String we = prefs.getWindowEnd();
                s.put("window_start", ws);
                s.put("window_end", we);
                s.put("in_window", Utils.isInTimeWindow(ws, we));
            }
            return s.toString();
        } catch (Exception e) {
            return "{\"active\":false}";
        }
    }

    // ==================== 密码与解锁 ====================

    @JavascriptInterface
    public boolean verifyPin(String pin) {
        return Utils.sha256(pin).equals(prefs.getPinHash());
    }

    @JavascriptInterface
    public boolean unlockControl(String pin) {
        if (Utils.sha256(pin).equals(prefs.getPinHash())) {
            Log.i(TAG, "密码验证成功，解除管控");
            prefs.appendEventLog("unlocked_by_pin");
            prefs.clearControlState();

            Intent si = new Intent(context, ParentalControlService.class);
            si.setAction("STOP_CONTROL");
            context.startService(si);

            CloudSyncHelper.reportEvent(context, "control_unlocked_by_pin");
            return true;
        }
        prefs.appendEventLog("failed_pin_attempt");
        return false;
    }

    // ==================== 白名单 ====================

    @JavascriptInterface
    public String getWhitelist() {
        return prefs.getWhitelistJson();
    }

    @JavascriptInterface
    public boolean updateWhitelist(String json, String pin) {
        // 白名单修改必须在非管控状态 + 输入正确密码
        if (!prefs.isParentalControlActive() && Utils.sha256(pin).equals(prefs.getPinHash())) {
            prefs.setWhitelistJson(json);
            prefs.appendEventLog("whitelist_updated");
            return true;
        }
        return false;
    }

    @JavascriptInterface
    public String getInstalledApps() {
        return AppMonitorHelper.getInstalledApps(context);
    }

    // ==================== 紧急申请 ====================

    @JavascriptInterface
    public void requestEmergencyUnlock(String reason) {
        Log.i(TAG, "紧急解锁申请: " + reason);
        prefs.appendEventLog("emergency_request:" + reason);
        CloudSyncHelper.reportEmergencyUnlock(context, reason);
    }

    // ==================== 云端绑定 ====================

    @JavascriptInterface
    public String getDeviceId() {
        return prefs.getDeviceId();
    }

    @JavascriptInterface
    public void bindParentAccount(String accountId) {
        prefs.setParentAccountId(accountId);
        prefs.appendEventLog("parent_bound:" + accountId);
        CloudSyncHelper.reportEvent(context, "device_bound_to_parent");
    }

    @JavascriptInterface
    public String getEventLog() {
        return prefs.getEventLog();
    }

    @JavascriptInterface
    public void saveParentEmail(String email, String accountId) {
        Log.i(TAG, "保存家长邮箱: " + email + " 账号: " + accountId);
        prefs.setParentEmail(email);
        CloudSyncHelper.saveParentContact(context, accountId, email, "", "");
    }

    @JavascriptInterface
    public void saveWechatOpenId(String openId, String accountId) {
        Log.i(TAG, "保存微信 OpenID: " + accountId);
        prefs.setWechatOpenId(openId);
        CloudSyncHelper.saveParentContact(context, accountId, "", openId, "");
    }

    @JavascriptInterface
    public void setNotifyPreference(String channels, String accountId) {
        Log.i(TAG, "设置通知偏好: " + channels);
        prefs.setNotifyPreference(channels);
        CloudSyncHelper.saveNotifyPreference(context, accountId, channels);
    }

    @JavascriptInterface
    public String getNotifyPreference() {
        return prefs.getNotifyPreference();
    }

    // ==================== 工具方法 ====================

    private void runOnUi(Runnable r) {
        if (context instanceof Activity) {
            ((Activity) context).runOnUiThread(r);
        }
    }
}
