# 番茄钟 ProGuard 规则 v2.0

# === WebView JavaScript 接口（不被混淆） ===
-keepclassmembers class com.cathy729.pomodoro.JsBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.cathy729.pomodoro.JsBridge { *; }

# === JSON 序列化相关（CloudSyncHelper, PreferenceHelper） ===
-keep class com.cathy729.pomodoro.CloudSyncHelper { *; }
-keep class com.cathy729.pomodoro.PreferenceHelper { *; }
-keep class com.cathy729.pomodoro.Utils { *; }

# === Android 核心 ===
-keepattributes Signature
-keepattributes *Annotation*
-keepattributes InnerClasses

# === org.json (JSON 序列化) ===
-keep class org.json.** { *; }
-dontwarn org.json.**

# === 保持 Service 和 Receiver（不被混淆移除） ===
-keep class com.cathy729.pomodoro.ParentalControlService { *; }
-keep class com.cathy729.pomodoro.LockOverlayActivity { *; }
-keep class com.cathy729.pomodoro.BootShutdownReceiver { *; }
-keep class com.cathy729.pomodoro.AppMonitorHelper { *; }
