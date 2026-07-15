package com.cathy729.pomodoro;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/**
 * 开关机广播接收器
 * - 关机时：标记正常关机，上报云端
 * - 开机时：检查管控状态，自动恢复管控服务
 */
public class BootShutdownReceiver extends BroadcastReceiver {
    private static final String TAG = "BootShutdownRcv";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (action == null) return;

        PreferenceHelper prefs = new PreferenceHelper(context);

        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            Log.i(TAG, "📱 设备开机完成");
            restoreIfNeeded(context, prefs);

        } else if (Intent.ACTION_SHUTDOWN.equals(action)
                || "android.intent.action.QUICKBOOT_POWEROFF".equals(action)) {
            Log.i(TAG, "🔌 设备正在关机...");
            prefs.setShutdownGracefully(true);
            CloudSyncHelper.reportEvent(context, "device_shutdown");
        }
    }

    /** 开机后检查是否需要恢复管控 */
    private void restoreIfNeeded(Context context, PreferenceHelper prefs) {
        if (!prefs.isParentalControlActive()) {
            // 管控未激活，但检查是否有残留的"强行退出"记录
            if (!prefs.wasShutdownGracefully() && prefs.getControlType().equals("duration")) {
                // 上次是非正常退出（可能被强杀），记录事件
                prefs.appendEventLog("suspected_force_kill_detected_on_boot");
                CloudSyncHelper.reportEvent(context, "suspected_force_kill");
            }
            return;
        }

        // 管控仍在激活状态
        String type = prefs.getControlType();

        if ("duration".equals(type)) {
            long now = System.currentTimeMillis();
            long endTime = prefs.getDurationEndTime();

            if (now >= endTime) {
                // 管控时间已过，清除状态
                Log.i(TAG, "管控时长已到期，清除状态");
                prefs.clearControlState();
            } else {
                // 管控未到期，重启服务
                Log.i(TAG, "管控未到期（剩余 " + ((endTime - now) / 60000) + " 分钟），重启服务");
                startControlService(context, "duration", endTime, "", "");
            }
        } else if ("window".equals(type)) {
            // 时段管控：检查当前时间是否在管控时段内
            String windowStart = prefs.getWindowStart();
            String windowEnd = prefs.getWindowEnd();
            if (Utils.isInTimeWindow(windowStart, windowEnd)) {
                Log.i(TAG, "当前在管控时段 " + windowStart + "-" + windowEnd + "，重启服务");
                startControlService(context, "window", 0, windowStart, windowEnd);
            }
        }

        prefs.setShutdownGracefully(false);
        CloudSyncHelper.reportEvent(context, "control_restored_after_boot");
    }

    private void startControlService(Context ctx, String type, long endTime,
                                      String ws, String we) {
        Intent si = new Intent(ctx, ParentalControlService.class);
        si.setAction("RESTORE_ON_BOOT");
        si.putExtra("control_type", type);
        si.putExtra("end_time", endTime);
        si.putExtra("window_start", ws);
        si.putExtra("window_end", we);
        ctx.startForegroundService(si);
    }
}
