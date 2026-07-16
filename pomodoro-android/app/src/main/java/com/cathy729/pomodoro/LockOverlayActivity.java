package com.cathy729.pomodoro;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

/**
 * 全屏锁定覆盖层 Activity
 * 管控到期后显示，拦截返回/Home（在允许范围内），必须输入密码或请求紧急解锁
 */
public class LockOverlayActivity extends Activity {

    private PreferenceHelper prefs;
    private EditText pinInput;
    private TextView statusText;
    private int wrongAttempts = 0;

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // singleInstance 模式下，后续 DISMISS 会走这里
        if ("DISMISS".equals(intent.getAction()) || !prefs.isParentalControlActive()) {
            finish();
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        prefs = new PreferenceHelper(this);

        // 检查是否需要解散
        if ("DISMISS".equals(getIntent().getAction()) || !prefs.isParentalControlActive()) {
            finish();
            return;
        }

        // 全屏 + 锁屏上显示 + 保持屏幕常亮
        setupWindowFlags();
        // 使用 XML 布局（自动适配手机/平板）
        setContentView(R.layout.activity_lock_overlay);
        bindViews();
    }

    private void bindViews() {
        pinInput = findViewById(R.id.lock_pin_input);
        statusText = findViewById(R.id.lock_status);

        // 设置状态文字
        String controlType = prefs.getControlType();
        if ("window".equals(controlType)) {
            statusText.setText("管控时段中\n" + prefs.getWindowStart() + " — " + prefs.getWindowEnd()
                + "\n\n请家长输入密码解锁");
        } else {
            statusText.setText("使用时间已到\n请家长输入密码解锁");
        }

        // 解锁按钮
        findViewById(R.id.lock_unlock_btn).setOnClickListener(v -> attemptUnlock());
        // 紧急解锁按钮
        findViewById(R.id.lock_emergency_btn).setOnClickListener(v -> requestEmergency());
    }

    private void setupWindowFlags() {
        WindowManager.LayoutParams attrs = getWindow().getAttributes();
        attrs.flags |= WindowManager.LayoutParams.FLAG_FULLSCREEN;
        attrs.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        attrs.flags |= WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD;
        attrs.flags |= WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED;
        attrs.flags |= WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON;
        attrs.gravity = Gravity.TOP;
        attrs.format = PixelFormat.TRANSLUCENT;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            attrs.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        getWindow().setAttributes(attrs);

        // 使窗口不可被滑动关闭
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setFinishOnTouchOutside(false);
    }

    private void attemptUnlock() {
        String pin = pinInput.getText().toString().trim();
        if (pin.isEmpty()) {
            Toast.makeText(this, "请输入密码", Toast.LENGTH_SHORT).show();
            return;
        }

        String hashedInput = Utils.sha256(pin);
        if (hashedInput.equals(prefs.getPinHash())) {
            // 解锁成功
            vibrate(50);
            Toast.makeText(this, "✅ 解锁成功", Toast.LENGTH_SHORT).show();
            prefs.appendEventLog("locked_screen_unlocked");
            prefs.clearControlState();

            CloudSyncHelper.reportEvent(this, "lock_screen_unlocked_by_pin");

            // 停止管控服务
            Intent si = new Intent(this, ParentalControlService.class);
            si.setAction("STOP_CONTROL");
            startService(si);

            // 延迟关闭，让用户看到提示
            pinInput.postDelayed(this::finish, 500);
        } else {
            wrongAttempts++;
            vibrate(200);
            statusText.setText("❌ 密码错误（" + wrongAttempts + " 次）\n请重新输入");
            statusText.setTextColor(Color.parseColor("#E74C3C"));
            pinInput.setText("");
            prefs.appendEventLog("lock_screen_wrong_pin:" + wrongAttempts);

            if (wrongAttempts >= 5) {
                // 连续 5 次错误，通知家长
                CloudSyncHelper.reportEvent(this, "lock_screen_5_wrong_attempts");
                Toast.makeText(this, "密码错误次数过多，已通知家长", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void requestEmergency() {
        prefs.appendEventLog("emergency_unlock_requested_from_lock");
        CloudSyncHelper.reportEmergencyUnlock(this, "孩子从锁定界面申请紧急解锁");
        Toast.makeText(this, "📤 已向家长发送紧急解锁申请\n请等待家长处理", Toast.LENGTH_LONG).show();
    }

    // ==================== 按键拦截 ====================

    @Override
    public void onBackPressed() {
        // 拦截返回键，不允许退出
        Toast.makeText(this, "设备已锁定，请输入密码解锁", Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // 拦截返回键和最近任务键
        // 注意：Android 5.0+ 不允许拦截 Home 键，这是系统安全限制
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onUserLeaveHint() {
        // Home 键无法拦截（Android 系统限制）
        // 但 SYSTEM_ALERT_WINDOW 权限的遮罩会覆盖桌面，阻止触摸交互
        super.onUserLeaveHint();
        // 立即重新显示以保持遮罩
        if (!isFinishing() && prefs.isParentalControlActive()) {
            getWindow().getDecorView().postDelayed(() -> {
                getWindow().getDecorView().requestFocus();
            }, 500);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 如果失去焦点，尝试重新显示（防止被覆盖）
        if (prefs.isParentalControlActive()) {
            // 短暂延迟后重新置顶
            getWindow().getDecorView().postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    // 重新获取焦点
                    getWindow().getDecorView().requestFocus();
                }
            }, 300);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 如果 Activity 被意外销毁但管控仍在，由 Service 重新触发
        if (prefs.isParentalControlActive()) {
            prefs.appendEventLog("lock_activity_destroyed_unexpectedly");
        }
    }

    // ==================== 工具 ====================

    private void vibrate(long ms) {
        Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null && v.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                v.vibrate(ms);
            }
        }
    }
}
