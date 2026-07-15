package com.cathy729.pomodoro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import androidx.core.app.NotificationCompat;

/**
 * 家长管控前台服务
 * 职责：后台计时（时长/时段）、App 监听（白名单/黑名单）、心跳上报、触发锁定覆盖层
 */
public class ParentalControlService extends Service {
    private static final String TAG = "ControlService";
    private static final String CHANNEL_ID = "parental_control";
    private static final int NOTIFY_ID = 1001;

    private PreferenceHelper prefs;
    private Handler handler;
    private Handler backgroundHandler;
    private Runnable tickRunnable;
    private Runnable cloudRunnable;
    private boolean lockOverlayShown = false;

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = new PreferenceHelper(this);
        handler = new Handler(Looper.getMainLooper());
        // 后台线程用于云端同步（避免主线程网络操作）
        HandlerThread bgThread = new HandlerThread("ControlBg");
        bgThread.start();
        backgroundHandler = new Handler(bgThread.getLooper());
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }

        String action = intent.getAction();
        if (action == null) action = "";

        switch (action) {
            case "START_CONTROL":
            case "RESTORE_ON_BOOT":
                handleStart(intent);
                break;
            case "STOP_CONTROL":
                stopControl();
                break;
            default:
                // 未知 action，检查是否应继续运行
                if (!prefs.isParentalControlActive()) {
                    stopControl();
                }
                break;
        }
        return START_STICKY;
    }

    private void handleStart(Intent intent) {
        // 启动前台通知
        startForeground(NOTIFY_ID, buildNotification("管控运行中"));

        // 开始主循环（每秒检查）
        lockOverlayShown = false;
        startTick();
        startCloudSync();

        Log.i(TAG, "管控服务已启动");
    }

    private void stopControl() {
        handler.removeCallbacks(tickRunnable);
        backgroundHandler.removeCallbacks(cloudRunnable);
        dismissLockOverlay();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
        Log.i(TAG, "管控服务已停止");
    }

    // ==================== 主循环 ====================

    private void startTick() {
        tickRunnable = new Runnable() {
            @Override
            public void run() {
                if (!prefs.isParentalControlActive()) {
                    stopControl();
                    return;
                }

                String type = prefs.getControlType();
                boolean shouldLock = false;

                if ("duration".equals(type)) {
                    shouldLock = System.currentTimeMillis() >= prefs.getDurationEndTime();
                } else if ("window".equals(type)) {
                    shouldLock = Utils.isInTimeWindow(prefs.getWindowStart(), prefs.getWindowEnd());
                }

                if (shouldLock) {
                    if (!lockOverlayShown) {
                        showLockOverlay();
                        lockOverlayShown = true;
                    }
                } else {
                    // 不在锁定时段，但检查 App 白名单/黑名单
                    if (lockOverlayShown && "window".equals(type)) {
                        // 时段管控：离开管控时段自动解除锁定
                        dismissLockOverlay();
                        lockOverlayShown = false;
                    }
                }

                // 管控期间检查前台 App（白名单/黑名单/系统设置拦截）
                if (prefs.isParentalControlActive() && lockOverlayShown) {
                    String fgPkg = AppMonitorHelper.getForegroundPackage(ParentalControlService.this);
                    if (fgPkg != null && !AppMonitorHelper.isSelf(fgPkg)) {
                        boolean isWhitelisted = AppMonitorHelper.isInWhitelist(fgPkg, prefs.getWhitelistJson());
                        boolean isSettings = AppMonitorHelper.isSettingsBlacklist(fgPkg);
                        if (isWhitelisted) {
                            // 白名单 App → 隐藏锁定层
                            dismissLockOverlay();
                            lockOverlayShown = false;
                        } else if (isSettings || !isWhitelisted) {
                            // 非白名单或系统设置 → 显示锁定层
                            showLockOverlay();
                            lockOverlayShown = true;
                        }
                    }
                }

                // 更新通知内容
                updateNotification();

                // 继续循环
                handler.postDelayed(this, 1000);
            }
        };
        handler.post(tickRunnable);
    }

    private void startCloudSync() {
        cloudRunnable = new Runnable() {
            @Override
            public void run() {
                // 在后台线程执行网络操作，避免主线程阻塞
                CloudSyncHelper.sendHeartbeat(ParentalControlService.this);
                // 检查云端指令
                org.json.JSONObject cmds = CloudSyncHelper.pollCommands(ParentalControlService.this);
                if (cmds != null) {
                    try {
                        org.json.JSONArray arr = cmds.optJSONArray("commands");
                        if (arr != null && arr.length() > 0) {
                            for (int i = 0; i < arr.length(); i++) {
                                org.json.JSONObject cmd = arr.getJSONObject(i);
                                processRemoteCommand(cmd);
                            }
                        }
                    } catch (Exception ignored) {}
                }
                backgroundHandler.postDelayed(this, 60000); // 每 60 秒
            }
        };
        backgroundHandler.post(cloudRunnable);
    }

    /** 处理远程指令 */
    private void processRemoteCommand(org.json.JSONObject cmd) {
        try {
            String action = cmd.optString("action", "");
            if ("stop".equals(action)) {
                prefs.clearControlState();
                handler.post(() -> stopControl());
                prefs.appendEventLog("remote_stop_command");
            } else if ("start".equals(action)) {
                String type = cmd.optString("control_type", "duration");
                if ("duration".equals(type)) {
                    int mins = cmd.optInt("duration_minutes", 60);
                    prefs.setControlType("duration");
                    prefs.setParentalControlActive(true);
                    prefs.setDurationEndTime(System.currentTimeMillis() + mins * 60000L);
                } else if ("window".equals(type)) {
                    prefs.setControlType("window");
                    prefs.setParentalControlActive(true);
                    prefs.setWindowStart(cmd.optString("window_start", "12:00"));
                    prefs.setWindowEnd(cmd.optString("window_end", "14:00"));
                }
                String newPin = cmd.optString("new_pin", "");
                if (!newPin.isEmpty()) {
                    prefs.setPinHash(newPin);
                }
                prefs.appendEventLog("remote_start_command:" + type);
            }
        } catch (Exception ignored) {}
    }

    // ==================== 锁定覆盖层 ====================

    private void showLockOverlay() {
        Intent intent = new Intent(this, LockOverlayActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);

        prefs.appendEventLog("lock_overlay_shown");
        CloudSyncHelper.reportEvent(this, "lock_screen_activated");
        Log.i(TAG, "🔒 锁定覆盖层已显示");
    }

    private void dismissLockOverlay() {
        Intent intent = new Intent(this, LockOverlayActivity.class);
        intent.setAction("DISMISS");
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        lockOverlayShown = false;
    }

    // ==================== 通知 ====================

    private void updateNotification() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.notify(NOTIFY_ID, buildNotification(getNotificationText()));
    }

    private String getNotificationText() {
        if (!prefs.isParentalControlActive()) return "管控已停止";

        if ("duration".equals(prefs.getControlType())) {
            long remainMs = prefs.getDurationEndTime() - System.currentTimeMillis();
            if (remainMs <= 0) return "⏰ 管控时间到！设备已锁定";
            long mins = Math.max(0, remainMs / 60000);
            return "🛡️ 管控中 · 剩余 " + mins + " 分钟";
        }
        if ("window".equals(prefs.getControlType())) {
            if (Utils.isInTimeWindow(prefs.getWindowStart(), prefs.getWindowEnd())) {
                return "🛡️ 管控时段中 · " + prefs.getWindowStart() + "-" + prefs.getWindowEnd();
            }
            return "⏳ 等待管控时段 · " + prefs.getWindowStart() + "-" + prefs.getWindowEnd();
        }
        return "管控运行中";
    }

    private Notification buildNotification(String text) {
        Intent openIntent = new Intent(this, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🍅 番茄钟 · 家长管控")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "家长管控", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("家长管控服务的常驻通知");
            channel.setShowBadge(false);
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
