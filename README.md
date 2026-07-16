# 🍅 番茄钟 · 华为应用市场 App — 完整文档

> 最后更新：2026-07-16

---

## 目录

- [项目概述](#项目概述)
- [快速开始](#快速开始)
- [App 图标](#app-图标)
- [手机调试指引](#手机调试指引)
- [功能测试清单](#功能测试清单)
- [家长管控使用](#家长管控使用)
- [平板适配](#平板适配)
- [云端部署](#云端部署)
- [华为手机上架](#华为手机上架)
- [常见问题排查](#常见问题排查)
- [华为手机特殊设置](#华为手机特殊设置)
- [代码审查记录](#代码审查记录)
- [技术架构](#技术架构)
- [开发中遇到的问题](#开发中遇到的问题)
- [附录 A：LobeHub 技能市场 & Android Studio 汉化](#附录-alobehub-技能市场--android-studio-汉化)
- [附录 B：项目文件清单](#附录-b项目文件清单)

---

## 项目概述

本项目把番茄钟 PWA（网页版）转变为一个完整的 Android 应用，可在华为应用市场上架。同时增加了"家长管控"功能和远程管理系统。

### 三部分架构

| 部分 | 说明 | 位置 |
|------|------|------|
| **Android App** | 孩子手机安装，WebView 封装 PWA + 原生管控 | `pomodoro-android/` |
| **家长 Web 控制台** | 家长手机/电脑浏览器打开，远程管理 | `parent-dashboard/` |
| **云端后端** | Node.js REST API，心跳/事件/指令 | `server/` |

### App 核心功能

- ✅ 番茄钟所有功能（计时、预设、提示音、全屏提醒）
- ✅ 画中画悬浮窗（原生 Android PiP）
- ✅ 家长时长管控（如：管控 1 小时）
- ✅ 家长时段时间管控（如：每天 12:00-14:00）
- ✅ 全屏强制锁定（返回键/Home键/系统设置均被拦截）
- ✅ 4位密码解锁 + 紧急申请解锁
- ✅ 学习App白名单（管控期间只允许特定App）
- ✅ 关机/开机检测 + 开机自动恢复管控
- ✅ 云端数据同步（心跳上报、远程指令接收）

---

## 快速开始

### 准备工作

- 一台华为手机（Android 8.0 以上）
- 一根 USB 数据线
- 电脑上已安装 Android Studio（`D:\Android Studio\`）
- **不需要**：Google Play 服务、华为开发者账号（测试阶段）、签名密钥（Debug 模式自动签名）

### 导入项目

1. 打开 `D:\Android Studio\bin\studio64.exe`
2. 点击 **Open** → 选择 `pomodoro-android/` 文件夹
3. 等待 **Gradle Sync**（首次 5-15 分钟，需网络）
4. 看到 "Gradle sync completed" 即成功

### 在手机上运行

1. 华为手机开启开发者模式：设置 → 关于手机 → 连续点击 7 次「版本号」
2. 开启 USB 调试：设置 → 系统和更新 → 开发人员选项 → USB 调试
3. USB 连接电脑，手机上确认「允许 USB 调试」
4. Android Studio 顶部点 ▶ 运行按钮（或 `Shift + F10`）
5. App 自动安装并启动

---

## App 图标

项目包含完整的番茄钟品牌图标系统：

| 文件 | 说明 |
|------|------|
| `app_icon.svg` | SVG 母版（512×512），轻拟物风格，浏览器可直接预览 |
| `pomodoro-android/…/drawable/ic_launcher_foreground.xml` | Android 自适应图标前景（矢量） |
| `pomodoro-android/…/drawable/ic_launcher_background.xml` | Android 自适应图标背景（橙红渐变） |
| `pomodoro-android/…/mipmap-*/ic_launcher.png` | 5 种密度 PNG 图标（48~192px） |
| `pomodoro-android/…/mipmap-*/ic_launcher_round.png` | 5 种密度圆形 PNG 图标 |

### 图标设计要素

- **番茄本体**：橙红渐变（#F97316 → #DC2626），宽扁饱满外形
- **果蒂绿叶**：4~5 片嫩草绿 + 橄榄绿叠加
- **计时面板**：米白圆角矩形 + 细边框 + 钟表指针
- **光影**：左上柔和高光 + 底部淡阴影（轻拟物风格）
- **安全边距**：10%，透明背景

### 更新图标

修改 `app_icon.svg` 后运行以下命令重新生成所有尺寸：

```bash
# 安装依赖
npm install sharp

# 生成 PNG
node -e "
const sharp = require('sharp');
const sizes = [{n:'mdpi',s:48},{n:'hdpi',s:72},{n:'xhdpi',s:96},{n:'xxhdpi',s:144},{n:'xxxhdpi',s:192}];
sizes.forEach(({n,s}) => {
  const dir = 'pomodoro-android/app/src/main/res/mipmap-' + n;
  sharp('app_icon.svg').resize(s,s).png().toFile(dir + '/ic_launcher.png');
  sharp('app_icon.svg').resize(s,s).png().toFile(dir + '/ic_launcher_round.png');
});
"
```

## 手机调试指引

> 详见下方 [华为手机特殊设置](#华为手机特殊设置) 确保管控功能可靠运行。

### 华为手机开启开发者模式

1. 设置 → 关于手机 → 连续点击 7 次「版本号」→ 弹出"您已进入开发者模式"
2. 设置 → 系统和更新 → 开发人员选项 → 开启「USB 调试」
3. USB 连接电脑 → 手机弹出「允许 USB 调试吗？」→ 勾选「始终允许」→ 确定
4. 确保连接模式为「传输文件」而非「仅充电」

### 验证连接

Android Studio 顶部工具栏应显示手机型号（如 HUAWEI P60 - Android 14）。

如果看不到：
- 检查数据线是否支持数据传输
- 重新插拔 USB 线
- 在手机上重新确认 USB 调试授权

---

## 功能测试清单

### 第一轮：番茄钟基本功能

- [ ] 主界面显示正常（标题、标签栏、预设序列）
- [ ] 编辑时段（点击选择、± 调整时长、切换 🍅工作/☕休息）
- [ ] 添加/删除时段
- [ ] 开始计时（倒计时 + 进度条）
- [ ] 暂停和继续
- [ ] 重置
- [ ] 全屏提醒（计时结束弹出 ⏰）
- [ ] 提示音播放

### 第二轮：PiP 悬浮窗

- [ ] 点击「📌 悬浮窗」→ 缩成悬浮窗，桌面可见
- [ ] 点击悬浮窗 → 返回全屏 App
- [ ] 关闭悬浮窗 → 恢复正常

### 第三轮：家长管控

- [ ] 切换到「🛡️ 家长管控」标签
- [ ] 时长管控：设置 0.1 小时测试 → 通知栏出现管控通知
- [ ] 管控到期锁定：全屏 🔒 + 无法退出 + 密码解锁
- [ ] 时段管控：设置当前时段 → 自动锁定
- [ ] 停止管控：密码解除

### 第四轮：白名单 & 设置拦截

- [ ] 管控期间打开系统设置 → 锁定界面覆盖
- [ ] 白名单 App 可正常使用
- [ ] 非白名单 App → 锁定遮罩

### 第五轮：关机 & 重启

- [ ] 管控中重启手机 → 开机自动恢复管控
- [ ] 部署后端后 → 关机通知家长

### 第六轮：权限引导

- [ ] 首次启动 → 悬浮窗权限引导
- [ ] 使用情况访问引导
- [ ] 通知权限请求

---

## 家长管控使用

### 孩子端（设置管控）

1. 打开 App → 点「🛡️ 家长管控」标签
2. 选择模式：**时长管控**（如 1 小时）或 **时段时间管控**（如 12:00-14:00）
3. 设置 4 位数密码（记住！解锁要用）
4. 可选：添加学习 App 到白名单
5. 点「▶ 开始管控」
6. 管控到期 → 全屏锁定 → 只能用密码解锁

### 家长端（远程管理）

1. 浏览器打开 parent-dashboard/index.html（部署到 GitHub Pages 后）
2. 输入家长账号 ID 登录
3. 查看孩子设备状态
4. 远程设置管控参数、修改密码、解锁设备

### 关于 ID 号

| ID | 说明 |
|-----|------|
| **设备 ID** | 8 位随机 UUID，App 首次启动自动生成，云端唯一标识 |
| **家长账号 ID** | 家长手动输入（建议用手机号），可绑定多个设备 |

绑定流程：孩子手机输入家长账号 ID → 绑定 → 家长用同一 ID 登录 Web 控制台 → 看到设备

---

## 平板适配

项目已适配华为平板（屏幕宽度 ≥ 600dp），同时保留手机原有布局：

| 布局目录 | 目标设备 | 说明 |
|----------|----------|------|
| `res/layout/` | 手机（< 600dp） | 紧凑布局，字号 14-24sp |
| `res/layout-sw600dp/` | 平板（≥ 600dp） | 居中卡片（max 480dp）、字号 16-36sp、更大间距 |

### 适配范围

- **锁定覆盖层**（`LockOverlayActivity`）：手机 XML 布局 + 平板 XML 布局，Android 系统自动选择
- **主界面**（`MainActivity`）：WebView 自适应，PWA 内容由 CSS 处理
- **其他原生 UI**：PiP 卡片、通知栏均使用系统标准尺寸，平板自动缩放

### 验证方法

在 Android Studio 中创建平板 AVD（如 Pixel Tablet），或在华为平板真机上运行即可自动加载平板布局。

## 云端部署

### 部署 server.js

- **VPS**：复制 `.env.example` → `.env` → 编辑配置 → `npm install && npm start`
- **LeanCloud 云引擎**：直接部署此目录
- **Vercel/Netlify Functions**：导出 app 作为 serverless handler

### 部署家长控制台

`parent-dashboard/index.html` 是单文件，部署到 **GitHub Pages** 免费使用。

### 事件通知

| 事件 | 检测方式 | 通知 |
|------|----------|------|
| 孩子关机 | `ACTION_SHUTDOWN` 广播 | 立即发邮件 |
| App 被强杀 | 心跳中断 10 分钟 | 发邮件告警 |
| App 被卸载 | 心跳中断 24 小时 | 发邮件告警 |
| 密码错误 5 次 | 锁定界面计数 | 发邮件告警 |
| 紧急解锁申请 | 孩子点击申请按钮 | 立即发邮件 |

通知通道：邮件（已实现，免费）→ 公众号（预留接口）→ 短信（需付费）

---

## 华为手机上架

1. Android Studio → **Build** → **Generate Signed Bundle/APK**
2. 选择 **Android App Bundle (.aab)**
3. 创建签名密钥（**保存好 .jks 文件**，丢了以后不能更新 App）
4. 登录 [华为 AppGallery Connect](https://developer.huawei.com) → 创建应用 → 上传 .aab
5. 填写应用信息、隐私政策、截图
6. 提交审核 → 等待 3-7 天 → 上架

---

## 常见问题排查

### Gradle Sync Failed
网络问题导致依赖下载失败：
1. 检查网络连接
2. File → Settings → HTTP Proxy → Auto-detect proxy settings
3. 重新 Sync：File → Sync Project with Gradle Files

### App 闪退
1. Android Studio 底部点 **Logcat** → 过滤器选 **Error**
2. 重新启动 App，搜关键词 `FATAL`
3. 常见原因：音频文件加载失败、权限未授权

### WebView 白屏
assets 中文文件路径编码问题。确保 loadUrl 正确：
```java
webView.loadUrl("file:///android_asset/index.html");
```

### PiP 悬浮窗不起作用
Android Studio 模拟器上 PiP 可能不正常，**在真机上测试**。

### 锁定界面被 Home 键绕过
Android 限制，Home 键无法完全拦截。但 SYSTEM_ALERT_WINDOW 遮罩会覆盖桌面，阻止触摸交互。

### 管控服务被杀死
见下方 [华为手机特殊设置](#华为手机特殊设置)。

### 修改 App 后是否需要卸载重装？
- **开发阶段**：通过 USB 连接，直接覆盖安装（数据不丢失）
- **上架后**：用户在应用市场收到更新 → 自动下载安装，无需数据线

---

## 华为手机特殊设置

为确保管控功能可靠运行（不被系统杀死），华为手机需做以下 5 项设置：

### ① 悬浮窗权限
设置 → 应用 → 番茄钟 → 悬浮窗 → **允许**

### ② 使用情况访问
设置 → 应用 → 特殊访问权限 → 使用情况访问 → 番茄钟 → **允许**

### ③ 自启动管理
手机管家 → 应用启动管理 → 番茄钟 → **手动管理** → 开启：自启动 + 关联启动 + 后台活动

### ④ 电池优化白名单
设置 → 应用 → 特殊访问权限 → 忽略电池优化 → 番茄钟 → **允许**

### ⑤ App 锁定（华为特色）
进入多任务界面 → 下拉番茄钟 App 卡片 → 出现 🔒 图标 → 锁定成功

### 无法 100% 阻止的行为（Android 系统限制）

- 长按电源键强制关机（可检测并通知，无法阻止）
- Recovery 模式刷机（系统底层操作）
- 系统设置强制停止 App（管控期间设置被屏蔽）

---

## 代码审查记录

> 审查日期：2026-07-10 | 范围：9 个 Java 源文件 + Manifest + res/ 资源 | 发现问题：18 个

### 已修复的严重问题（3/3）

1. **CloudSyncHelper.java — readAllBytes() 崩溃**：`InputStream.readAllBytes()` 在 API 33 引入，minSdk 26 会崩 → 新增 `readFully()` 兼容方法
2. **ParentalControlService.java — 主线程网络操作**：云端心跳在 Handler(Looper.getMainLooper()) 上执行 HTTP → 创建后台 HandlerThread
3. **LockOverlayActivity.java — DISMISS 指令无效**：singleInstance 下 DISMISS 不触发 onCreate → 新增 `onNewIntent()` 处理

### 已修复的中等问题（4/4）

4. **LockOverlayActivity HOME 键拦截无效**：Android 5.0+ 不向 App 传递 KEYCODE_HOME → 移除无效代码
5. **isInTimeWindow() Calendar 重复实例化**：单次获取避免分钟边界错误
6. **MainActivity hasUsageStatsPermission 窗口太小**：10s → 24h 窗口
7. **AppMonitorHelper 死代码**：getForegroundPackage/isInWhitelist 接入管控主循环

### 当前代码质量

- ✅ 编译就绪 — 所有文件语法正确
- ✅ API 26+ 兼容 — 无高版本 API 调用
- ✅ 无主线程网络 — 所有 HTTP 在后台线程
- ✅ 白名单逻辑已连接
- ✅ 远程命令接收 — 指令轮询 + 处理就绪
- ✅ 锁定 DISMISS — onNewIntent 处理正常

---

## 技术架构

### 技术要点

| 项目 | 说明 |
|------|------|
| minSdk | 26 (Android 8.0)，PiP 需要 |
| 架构 | WebView (PWA) + 原生 Java (PiP/锁定/服务) |
| 通信 | JsBridge 实现 JS ↔ 原生 |
| 保活 | ForegroundService + 四重保活策略 |
| App 管控 | UsageStatsManager 实现白名单/黑名单 |
| 密码 | SHA-256 哈希 |
| 云端 | REST API（心跳/事件/指令） |

### 四重保活机制

1. 前台服务（通知栏常驻）
2. 电池优化白名单引导
3. 开机自启动
4. 华为 App 锁定引导

### API 端点

```
POST /api/heartbeat              - 设备心跳上报
POST /api/event                  - 事件上报
POST /api/emergency              - 紧急解锁申请
GET  /api/commands/:id           - 设备轮询指令
POST /api/command                - 家长下发指令
GET  /api/devices                - 获取设备列表
POST /api/parent-contact         - 存储家长联系方式
POST /api/notify-preference      - 设置通知偏好
GET  /api/health                 - 健康检查
```

---

## 开发中遇到的问题

### 问题 1：编译报错 — getApplicationsInfo 找不到符号

方法名拼写错误，Android PackageManager 中无此方法。改为 `getInstalledApplications(int flags)`。

### 问题 2：如何通知家长 App 卸载或变动？

完整检测链路已实现：关机检测、强杀检测（10分钟心跳中断）、卸载检测（24小时心跳中断）。server.js 自动发邮件通知家长。

### 问题 3：邮件通知和公众号的配置要求

- **邮件**（已实现，免费）：QQ邮箱/163邮箱 SMTP，获取授权码填入 server/.env
- **公众号**（预留接口）：需注册微信公众平台，个人可注册订阅号（免费，功能受限），服务号需企业资质

### 问题 4：画中画悬浮窗在 WebView 中不可用

改用 Android 原生 PiP API，WebView 和原生混合使用。PiP 时隐藏 WebView 显示原生卡片，退出 PiP 恢复 WebView。

### 问题 5：无法完全阻止孩子关机

捕获关机广播（ACTION_SHUTDOWN），关机前立刻上报云端。心跳中断检测失联。

---

## 附录 A：LobeHub 技能市场 & Android Studio 汉化

### LobeHub 状态

- ✅ LobeHub CLI 已安装（npm 全局包 `@lobehub/market-cli`）
- ✅ 账号已注册
- ✅ 4 个 GitHub Skills 已安装

```bash
# 搜索技能
npx -y @lobehub/market-cli skills search --query "关键词"

# 安装技能
npx -y @lobehub/market-cli skills install <技能名> --agent claude-code
```

### Android Studio 汉化

- ✅ 汉化包已下载：`chinese-pack/zh.jar` (12.6 MB)
- ✅ 已复制到 `D:\Android Studio\plugins\zh.jar`

**安装步骤**：
1. Android Studio → Settings → Plugins → ⚙ → Install Plugin from Disk
2. 选择 `D:\Android Studio\plugins\zh.jar`
3. 重启 → Settings → Language and Region → Chinese → 重启

---

## 附录 B：项目文件清单

```
D:\ClaudeOutput\PomodoroTimer mobile vision\

📁 pomodoro-android/          ← Android App 源代码（Android Studio 打开）
  ├── build.gradle.kts
  ├── app/
  │   ├── build.gradle.kts    （minSdk 26, targetSdk 35）
  │   └── src/main/
  │       ├── AndroidManifest.xml
  │       ├── java/com/cathy729/pomodoro/
  │       │   ├── MainActivity.java           主界面 + WebView 容器
  │       │   ├── JsBridge.java               JS ↔ 原生通信桥接
  │       │   ├── PiPHelper.java              画中画管理
  │       │   ├── ParentalControlService.java  管控前台服务
  │       │   ├── LockOverlayActivity.java    全屏锁定界面
  │       │   ├── AppMonitorHelper.java       前台App监听
  │       │   ├── CloudSyncHelper.java        云端同步
  │       │   ├── BootShutdownReceiver.java   开关机检测
  │       │   ├── PreferenceHelper.java       数据存储
  │       │   └── Utils.java                  工具方法
  │       ├── res/
  │       │   ├── drawable/    App 图标（矢量番茄 + 渐变背景）
  │       │   ├── layout/      手机布局（锁定界面等）
  │       │   ├── layout-sw600dp/  平板布局（≥600dp 宽度自动切换）
  │       │   ├── mipmap-*/    PNG 图标（5 种密度，从 SVG 生成）
  │       │   └── values/      颜色、文字、主题
  │       └── assets/
  │           ├── index.html    番茄钟主界面（含家长管控标签页）
  │           ├── app.js        核心逻辑
  │           ├── styles.css    样式
  │           └── *.wav/*.mp3   提示音

📁 app_icon.svg               ← App 图标 SVG 母版（512×512，可浏览器预览）

📁 parent-dashboard/          ← 家长远程管理 Web 控制台
  └── index.html               单文件，浏览器打开即用

📁 server/                    ← 云端后端服务器
  ├── package.json
  ├── server.js                REST API（心跳/事件/指令）
  └── .env.example             环境变量模板
```

---

> 祝上架顺利！🍅
