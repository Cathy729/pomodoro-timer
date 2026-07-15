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
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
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
        buildUI();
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

    private void buildUI() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.parseColor("#1E1E2E"));
        root.setPadding(60, 80, 60, 80);

        // ---- 锁图标 ----
        TextView lockIcon = new TextView(this);
        lockIcon.setText("🔒");
        lockIcon.setTextSize(80);
        lockIcon.setGravity(Gravity.CENTER);
        root.addView(lockIcon);

        // ---- 标题 ----
        TextView title = new TextView(this);
        title.setText("设备已锁定");
        title.setTextColor(Color.parseColor("#E74C3C"));
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, 30, 0, 10);
        root.addView(title);

        // ---- 说明文字 ----
        statusText = new TextView(this);

        String controlType = prefs.getControlType();
        if ("window".equals(controlType)) {
            statusText.setText("管控时段中\n" + prefs.getWindowStart() + " — " + prefs.getWindowEnd()
                + "\n\n请家长输入密码解锁");
        } else {
            statusText.setText("使用时间已到\n请家长输入密码解锁");
        }
        statusText.setTextColor(Color.parseColor("#A0A0B0"));
        statusText.setTextSize(16);
        statusText.setGravity(Gravity.CENTER);
        statusText.setLineSpacing(8, 1.2f);
        root.addView(statusText);

        // ---- PIN 输入框 ----
        pinInput = new EditText(this);
        pinInput.setHint("输入 4 位数密码");
        pinInput.setTextColor(Color.WHITE);
        pinInput.setHintTextColor(Color.parseColor("#606070"));
        pinInput.setTextSize(24);
        pinInput.setGravity(Gravity.CENTER);
        pinInput.setBackgroundColor(Color.parseColor("#2D2D44"));
        pinInput.setPadding(30, 25, 30, 25);
        pinInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                            | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        pinInput.setMaxLines(1);

        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        inputParams.setMargins(0, 40, 0, 20);
        pinInput.setLayoutParams(inputParams);
        root.addView(pinInput);

        // ---- 解锁按钮 ----
        Button unlockBtn = new Button(this);
        unlockBtn.setText("🔓 解锁");
        unlockBtn.setTextColor(Color.WHITE);
        unlockBtn.setTextSize(20);
        unlockBtn.setBackgroundColor(Color.parseColor("#27AE60"));
        unlockBtn.setPadding(40, 20, 40, 20);
        unlockBtn.setOnClickListener(v -> attemptUnlock());
        LinearLayout.LayoutParams btnParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btnParams.setMargins(0, 10, 0, 20);
        unlockBtn.setLayoutParams(btnParams);
        root.addView(unlockBtn);

        // ---- 紧急解锁按钮 ----
        Button emergencyBtn = new Button(this);
        emergencyBtn.setText("🆘 紧急申请解锁");
        emergencyBtn.setTextColor(Color.parseColor("#E74C3C"));
        emergencyBtn.setTextSize(16);
        emergencyBtn.setBackgroundColor(Color.TRANSPARENT);
        emergencyBtn.setOnClickListener(v -> requestEmergency());

        LinearLayout.LayoutParams emBtnParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        emBtnParams.setMargins(0, 0, 0, 40);
        emergencyBtn.setLayoutParams(emBtnParams);
        root.addView(emergencyBtn);

        // ---- 提示文字 ----
        TextView hint = new TextView(this);
        hint.setText("管控期间系统设置已被屏蔽\n如需帮助请点击紧急申请");
        hint.setTextColor(Color.parseColor("#606070"));
        hint.setTextSize(12);
        hint.setGravity(Gravity.CENTER);
        root.addView(hint);

        setContentView(root);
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
