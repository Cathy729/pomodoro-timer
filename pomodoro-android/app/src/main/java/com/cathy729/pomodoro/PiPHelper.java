package com.cathy729.pomodoro;

import android.app.Activity;
import android.app.PictureInPictureParams;
import android.os.Build;
import android.util.Log;
import android.util.Rational;

/**
 * 画中画悬浮窗管理
 * 使用 Android 原生 PiP API，在计时期间将 Activity 缩成浮窗
 */
public class PiPHelper {
    private static final String TAG = "PiPHelper";
    private boolean isInPiP = false;
    private String currentName = "";
    private String currentTime = "";
    private int currentProgress = 100;
    private String currentType = "work";

    public void enterPiP(Activity activity, String name, String time,
                          int progressPercent, String type) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Log.w(TAG, "PiP 需要 Android 8.0+");
            return;
        }
        if (activity.isInPictureInPictureMode()) return;

        this.currentName = name;
        this.currentTime = time;
        this.currentProgress = progressPercent;
        this.currentType = type;

        try {
            PictureInPictureParams.Builder builder = new PictureInPictureParams.Builder()
                .setAspectRatio(new Rational(16, 9));

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setSeamlessResizeEnabled(false);
                builder.setAutoEnterEnabled(false);
            }

            activity.enterPictureInPictureMode(builder.build());
            isInPiP = true;
            Log.d(TAG, "进入 PiP 模式");
        } catch (Exception e) {
            Log.e(TAG, "PiP 启动失败: " + e.getMessage());
        }
    }

    public void updatePiP(String name, String time, int progressPercent, String type) {
        this.currentName = name;
        this.currentTime = time;
        this.currentProgress = progressPercent;
        this.currentType = type;

        if (isInPiP) {
            // PiP 中，由 MainActivity.onPictureInPictureModeChanged 处理 UI 更新
            // 这里只更新状态缓存
        }
    }

    public void onPiPModeChanged(boolean inPiP) {
        this.isInPiP = inPiP;
        if (!inPiP) {
            Log.d(TAG, "退出 PiP 模式");
        }
    }

    // ---- getters ----
    public boolean isInPiP() { return isInPiP; }
    public String getCurrentName() { return currentName; }
    public String getCurrentTime() { return currentTime; }
    public int getCurrentProgress() { return currentProgress; }
    public String getCurrentType() { return currentType; }
}
