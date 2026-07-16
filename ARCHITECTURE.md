# 番茄钟 v2.0 架构速查

## 目录结构
```
├── pomodoro-android/         # Android App (WebView+原生混合)
│   └── app/src/main/
│       ├── java/com/cathy729/pomodoro/
│       │   ├── MainActivity.java           # WebView容器+PiP+权限引导
│       │   ├── JsBridge.java              # JS↔原生桥接(@JavascriptInterface)
│       │   ├── PiPHelper.java             # 画中画悬浮窗
│       │   ├── ParentalControlService.java # 管控前台服务(计时+白名单+心跳)
│       │   ├── LockOverlayActivity.java   # 全屏锁定覆盖层（XML布局，手机+平板自适应）
│       │   ├── AppMonitorHelper.java      # 前台App检测+黑名单
│       │   ├── CloudSyncHelper.java       # 云端通信(心跳/事件/指令)
│       │   ├── BootShutdownReceiver.java  # 开关机广播
│       │   ├── PreferenceHelper.java      # SharedPreferences封装
│       │   └── Utils.java                 # sha256()+isInTimeWindow()
│       ├── assets/                         # WebView加载的PWA
│       │   ├── index.html + app.js + styles.css  # 番茄钟主界面
│       │   ├── privacy.html               # 隐私政策
│       │   └── *.wav/*.mp3                # 音频文件
│       ├── res/
│       │   ├── drawable/                   # 图标矢量（番茄+渐变+计时面板）
│       │   │   ├── ic_launcher_foreground.xml
│       │   │   └── ic_launcher_background.xml
│       │   ├── layout/                     # 手机布局
│       │   │   └── activity_lock_overlay.xml
│       │   ├── layout-sw600dp/             # 平板布局（≥600dp自动切换）
│       │   │   └── activity_lock_overlay.xml
│       │   └── mipmap-*/                   # PNG图标(5密度, SVG母版渲染)
│       │       ├── ic_launcher.png
│       │       └── ic_launcher_round.png
├── app_icon.svg               # App图标SVG母版(512×512, 轻拟物, 浏览器可预览)
├── server/                   # Node.js后端(Express)
│   ├── server.js             # 全部API(见下方端点表)
│   ├── .env.example          # 环境变量模板(SMTP+公众号)
│   └── package.json          # express+cors+nodemailer+dotenv
├── parent-dashboard/         # 家长Web控制台(单HTML文件)
│   └── index.html            # 登录→设备列表→远程设置→事件日志
├── mobile-pwa/               # 原始PWA(已被Android assets引用)
└── *.cs/*.xaml               # WPF桌面版(WinExe,.NET8,非Android)
```

## API 端点 (server.js)
| 方法 | 路径 | 用途 |
|------|------|------|
| POST | `/api/heartbeat` | 设备心跳(60s) |
| POST | `/api/event` | 事件上报→触发通知 |
| POST | `/api/emergency` | 紧急解锁申请 |
| GET | `/api/commands/:id` | 设备轮询指令 |
| POST | `/api/command` | 家长下发指令 |
| GET | `/api/devices?account=` | 设备列表 |
| POST/GET | `/api/parent-contact` | 联系方式(email+wechatOpenId) |
| POST/GET | `/api/notify-preference` | 通知偏好(email/wechat/both/app_only) |
| GET | `/api/wechat/verify` | 公众号Token验证 |
| POST | `/api/wechat/verify` | 公众号消息接收 |
| POST | `/api/test-email` | 测试邮件 |
| POST | `/api/test-wechat` | 测试公众号 |
| GET | `/api/health` | 健康检查 |

## 通知系统
- **通道**: 邮箱(nodemailer+SMTP) / 公众号模板消息 / 双通道 / 仅本地
- **触发**: 关机/强杀/卸载/密码错误5次/紧急申请
- **邮件**: HTML模板+指数退避重试(3次)+频率限制(20封/时/账号)
- **公众号**: access_token自动缓存刷新 → 模板消息API
- **数据**: 内存+30秒间隔持久化到`server/data/*.json`

## 管控流程
1. 孩子端设置→`JsBridge.startDurationControl()`→启动`ParentalControlService`
2. 前台Service每秒检查: 时长到期/时段到达→触发`LockOverlayActivity`
3. 管控中检测前台App→白名单放行/黑名单拦截(含华为系统包名)
4. 心跳60s→云端→2分钟无心跳=离线→10分钟=疑似强杀→24h=疑似卸载
5. 开关机:`BootShutdownReceiver`→关机上报→开机自动恢复管控

## 公众号「玩转番茄钟」接入
- **Token验证**: `GET /api/wechat/verify?signature=&timestamp=&nonce=&echostr=`
- **服务器配置**: mp.weixin.qq.com→开发→基本配置→URL填`https://域名/api/wechat/verify`
- **Token**: `pomodoro_token_2024`(可在.env中自定义)
- **模板消息**: 需在公众号后台添加模板，ID填入`WECHAT_TEMPLATE_ID`

## Android 关键配置
- `minSdk=26`(Android8.0) / `targetSdk=35`
- `applicationId=com.cathy729.pomodoro`
- 权限: INTERNET/FOREGROUND_SERVICE/SYSTEM_ALERT_WINDOW/PACKAGE_USAGE_STATS/RECEIVE_BOOT_COMPLETED/POST_NOTIFICATIONS/VIBRATE
- `usesCleartextTraffic=true`(开发阶段,上架前改HTTPS)
- ProGuard已配置JsBridge/CloudSyncHelper/PreferenceHelper/Utils保护

## 部署清单
1. **Android**: Android Studio→Build→Generate Signed Bundle→上传华为AppGallery
2. **后端**: `cp .env.example .env`→填SMTP+公众号→`npm install && npm start`
3. **控制台**: `parent-dashboard/index.html`→部署到GitHub Pages或服务器静态目录

## 常见修改路径
- 改UI→`assets/index.html`+`styles.css`+`app.js`
- 改原生功能→对应Java文件
- 改图标→`app_icon.svg`→`node generate-icons.js`（或用 sharp 转化）
- 改锁定界面样式→`res/layout/activity_lock_overlay.xml`（手机）和`res/layout-sw600dp/`（平板）
- 改后端逻辑→`server.js`
- 改通知模板→`server.js`中`buildEmailHtml()`
- 添加华为黑名单→`AppMonitorHelper.java`中`SETTINGS_BLACKLIST`
- 修改权限→`AndroidManifest.xml`

## 已知待办
- [ ] HTTPS替换`usesCleartextTraffic`
- [ ] 集成HMS Push Kit替代轮询
- [ ] 华为审核：权限说明视频+应用备案号
- [ ] 公众号模板消息需要实际模板ID
- [ ] 服务器部署后修改`CloudSyncHelper.setBaseUrl()`
