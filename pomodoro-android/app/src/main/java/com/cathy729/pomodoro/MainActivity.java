package com.cathy729.pomodoro;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

/**
 * 主 Activity — WebView 容器 + PiP 管理 + 权限引导
 */
public class MainActivity extends AppCompatActivity {
    private static final String TAG = "MainActivity";
    private static final int REQ_OVERLAY = 101;
    private static final int REQ_USAGE = 102;

    private WebView webView;
    private PiPHelper pipHelper;
    private JsBridge jsBridge;
    private View piPNativeView; // PiP 模式下的原生计时卡片

    @Override
    @SuppressLint("SetJavaScriptEnabled")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        pipHelper = new PiPHelper();
        jsBridge = new JsBridge(this, pipHelper);

        // 全屏布局
        FrameLayout root = new FrameLayout(this);
        root.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 创建 WebView
        webView = new WebView(this);
        FrameLayout.LayoutParams webParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        webView.setLayoutParams(webParams);
        setupWebView();
        root.addView(webView);

        // 创建 PiP 原生卡片（默认隐藏）
        piPNativeView = createPiPCard();
        piPNativeView.setVisibility(View.GONE);
        root.addView(piPNativeView);

        setContentView(root);

        // 云端同步配置（部署后端后修改此 URL）
        // 例如: CloudSyncHelper.setBaseUrl("https://your-server.com");
        // 不配置则使用本地离线模式

        // 全屏沉浸式
        hideSystemBars();

        // 检查并请求权限
        checkPermissions();

        // 检查是否需要恢复管控
        checkAndRestoreControl();

        // 加载 PWA
        webView.loadUrl("file:///android_asset/index.html");
    }

    // ==================== WebView 配置 ====================

    @SuppressLint("SetJavaScriptEnabled")
    private void setupWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);           // localStorage
        settings.setAllowFileAccess(true);              // file:// 资源
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false); // 自动播放音频
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE); // 开发阶段不缓存

        // 注册 JS 桥接
        webView.addJavascriptInterface(jsBridge, "Android");

        // WebViewClient — 拦截 URL 跳转（保持在本 WebView 中）
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String url = request.getUrl().toString();
                // 所有链接在本 WebView 中打开
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                Log.d(TAG, "PWA 加载完成: " + url);
            }
        });

        // WebChromeClient — 支持全屏、对话框等
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                super.onReceivedTitle(view, title);
                setTitle(title);
            }
        });
    }

    // ==================== PiP 原生卡片 ====================

    private View createPiPCard() {
        TextView card = new TextView(this);
        card.setText("🍅 工作中\n25:00");
        card.setTextSize(24);
        card.setTextColor(0xFFFFFFFF);
        card.setBackgroundColor(0xFF1E1E2E);
        card.setGravity(android.view.Gravity.CENTER);
        card.setPadding(40, 40, 40, 40);
        card.setVisibility(View.GONE);
        return card;
    }

    private void updatePiPCard() {
        if (piPNativeView instanceof TextView) {
            TextView card = (TextView) piPNativeView;
            String icon = "work".equals(pipHelper.getCurrentType()) ? "🍅" : "☕";
            String label = "work".equals(pipHelper.getCurrentType()) ? "工作中" : "休息中";
            card.setText(icon + " " + label + "\n" + pipHelper.getCurrentTime());
        }
    }

    // ==================== PiP 生命周期 ====================

    @Override
    public void onPictureInPictureModeChanged(boolean isInPiP, @NonNull android.content.res.Configuration newConfig) {
        super.onPictureInPictureModeChanged(isInPiP, newConfig);
        pipHelper.onPiPModeChanged(isInPiP);

        if (isInPiP) {
            // 进入 PiP：隐藏 WebView，显示原生计时卡片
            webView.setVisibility(View.GONE);
            updatePiPCard();
            piPNativeView.setVisibility(View.VISIBLE);
            Log.d(TAG, "进入 PiP，显示原生卡片");
        } else {
            // 退出 PiP：恢复 WebView
            piPNativeView.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            hideSystemBars();
            Log.d(TAG, "退出 PiP，恢复 WebView");
        }
    }

    // ==================== 权限管理 ====================

    private void checkPermissions() {
        // 1. 悬浮窗权限（锁定覆盖层需要）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            showPermissionDialog("悬浮窗权限",
                "家长管控锁定界面需要在其他 App 上方显示。",
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION, REQ_OVERLAY);
        }

        // 2. 使用情况访问权限（App 白名单需要）
        if (!hasUsageStatsPermission()) {
            showPermissionDialog("使用情况访问",
                "学习 App 白名单功能需要检测前台运行的应用。",
                Settings.ACTION_USAGE_ACCESS_SETTINGS, REQ_USAGE);
        }

        // 3. 通知权限（前台服务需要）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, 103);
            }
        }
    }

    private boolean hasUsageStatsPermission() {
        try {
            android.app.usage.UsageStatsManager usm =
                (android.app.usage.UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            // 使用 24 小时窗口而非 10 秒，确保正确检测权限
            return usm != null && !usm.queryUsageStats(
                android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                now - 86400000, now).isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private void showPermissionDialog(String title, String msg, String action, int reqCode) {
        new AlertDialog.Builder(this)
            .setTitle("需要" + title)
            .setMessage(msg + "\n\n点击确认后将跳转到设置页面。")
            .setPositiveButton("去设置", (d, w) -> {
                try {
                    startActivityForResult(new Intent(action), reqCode);
                } catch (Exception e) {
                    Toast.makeText(this, "无法打开设置页面", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("稍后", null)
            .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_OVERLAY) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "✅ 悬浮窗权限已开启", Toast.LENGTH_SHORT).show();
            }
        }
    }

    // ==================== 管控检查 ====================

    private void checkAndRestoreControl() {
        PreferenceHelper prefs = new PreferenceHelper(this);
        if (prefs.isParentalControlActive()) {
            String type = prefs.getControlType();
            if ("duration".equals(type)) {
                long remain = prefs.getDurationEndTime() - System.currentTimeMillis();
                if (remain <= 0) {
                    // 已到期但服务未运行，直接显示锁定界面
                    prefs.appendEventLog("lock_restored_on_launch");
                    Intent lockIntent = new Intent(this, LockOverlayActivity.class);
                    lockIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(lockIntent);
                } else {
                    // 管控未到期，确保服务在运行
                    Intent si = new Intent(this, ParentalControlService.class);
                    si.setAction("RESTORE_ON_BOOT");
                    si.putExtra("control_type", "duration");
                    si.putExtra("end_time", prefs.getDurationEndTime());
                    startForegroundService(si);
                }
            } else if ("window".equals(type)) {
                Intent si = new Intent(this, ParentalControlService.class);
                si.setAction("RESTORE_ON_BOOT");
                si.putExtra("control_type", "window");
                si.putExtra("window_start", prefs.getWindowStart());
                si.putExtra("window_end", prefs.getWindowEnd());
                startForegroundService(si);
            }
        }
    }

    // ==================== 按键处理 ====================

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // WebView 返回键回退
        if (keyCode == KeyEvent.KEYCODE_BACK && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ==================== 全屏辅助 ====================

    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController ctrl = getWindow().getInsetsController();
            if (ctrl != null) {
                ctrl.hide(WindowInsets.Type.systemBars());
                ctrl.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    // ==================== 生命周期 ====================

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.removeJavascriptInterface("Android");
            webView.destroy();
        }
        super.onDestroy();
    }
}
