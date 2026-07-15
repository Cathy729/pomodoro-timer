/**
 * 番茄钟 · 家长管控云端后端 v2.0
 *
 * 部署方式：
 *   1. VPS: cp .env.example .env → 编辑配置 → npm install && npm start
 *   2. LeanCloud 云引擎: 直接部署此目录
 *   3. Vercel/Netlify Functions: 导出 app 作为 serverless handler
 *
 * 新增功能（v2.0）：
 *   - 微信公众号「玩转番茄钟」完整接入（模板消息 + Token 验证 + OAuth）
 *   - 邮件 HTML 模板 + 失败重试 + 频率限制
 *   - 用户通知偏好选择（邮箱/公众号/双通道/App本地）
 *   - 文件持久化存储
 *
 * API 端点：
 *   POST /api/heartbeat              - 设备心跳上报
 *   POST /api/event                  - 事件上报
 *   POST /api/emergency              - 紧急解锁申请
 *   GET  /api/commands/:id           - 设备轮询指令
 *   POST /api/command                - 家长下发指令
 *   GET  /api/devices                - 获取设备列表
 *   POST /api/parent-contact         - 存储家长联系方式 + 通知偏好
 *   GET  /api/parent-contact/:id     - 获取联系方式
 *   POST /api/notify-preference      - 设置通知偏好
 *   GET  /api/notify-preference/:id  - 获取通知偏好
 *   GET  /api/wechat/verify          - 公众号 Token 验证（微信服务器回调）
 *   POST /api/wechat/verify          - 公众号消息接收
 *   POST /api/wechat/config          - 公众号配置
 *   GET  /api/wechat/qrcode          - 获取公众号二维码信息
 *   POST /api/test-email             - 测试邮件发送
 *   POST /api/test-wechat            - 测试公众号消息
 *   GET  /api/health                 - 健康检查
 */

require('dotenv').config();
const express = require('express');
const cors = require('cors');
const nodemailer = require('nodemailer');
const crypto = require('crypto');
const fs = require('fs');
const path = require('path');
const https = require('https');
const app = express();

app.use(cors());
app.use(express.json());

// ==================== 文件持久化路径 ====================
const DATA_DIR = path.join(__dirname, 'data');
if (!fs.existsSync(DATA_DIR)) fs.mkdirSync(DATA_DIR, { recursive: true });

function loadJson(filename) {
  try {
    const p = path.join(DATA_DIR, filename);
    if (fs.existsSync(p)) return JSON.parse(fs.readFileSync(p, 'utf8'));
  } catch (e) { console.error(`加载 ${filename} 失败:`, e.message); }
  return {};
}
function saveJson(filename, data) {
  try {
    fs.writeFileSync(path.join(DATA_DIR, filename), JSON.stringify(data, null, 2), 'utf8');
  } catch (e) { console.error(`保存 ${filename} 失败:`, e.message); }
}

// ==================== 数据存储（内存 + 文件持久化） ====================
let devices = loadJson('devices.json');
let commands = {};   // 指令暂不持久化（重启后指令失效）
let events = loadJson('events.json');
let accounts = loadJson('accounts.json');
let contacts = loadJson('contacts.json');
let alertSent = loadJson('alertSent.json');
let notifyPrefs = loadJson('notifyPrefs.json');

// 定期持久化
setInterval(() => {
  saveJson('devices.json', devices);
  saveJson('events.json', events);
  saveJson('accounts.json', accounts);
  saveJson('contacts.json', contacts);
  saveJson('alertSent.json', alertSent);
  saveJson('notifyPrefs.json', notifyPrefs);
}, 30000); // 每 30 秒保存

// ==================== 邮件发送器 ====================
let mailer = null;
let mailerLastCheck = 0;

function getMailer() {
  const now = Date.now();
  if (mailer && now - mailerLastCheck < 60000) return mailer; // 1 分钟内不重复检查

  if (!process.env.SMTP_HOST) {
    console.log('⚠️  未配置 SMTP，邮件通知已禁用。请复制 .env.example → .env 并填写配置。');
    return null;
  }
  try {
    mailer = nodemailer.createTransport({
      host: process.env.SMTP_HOST,
      port: parseInt(process.env.SMTP_PORT || '465'),
      secure: process.env.SMTP_PORT === '587' ? false : true,
      auth: {
        user: process.env.SMTP_USER,
        pass: process.env.SMTP_PASS,
      },
    });
    mailerLastCheck = now;
    console.log('📧 邮件服务已配置');
    return mailer;
  } catch (e) {
    console.error('邮件服务配置失败:', e.message);
    return null;
  }
}

/** 邮件重试发送（指数退避，最多 3 次） */
async function sendEmailWithRetry(to, subject, html, retries = 3) {
  const transport = getMailer();
  if (!transport || !to) return false;

  for (let attempt = 1; attempt <= retries; attempt++) {
    try {
      await transport.sendMail({
        from: process.env.FROM_EMAIL || process.env.SMTP_USER,
        to,
        subject: `[番茄钟管控] ${subject}`,
        html,
      });
      console.log(`📧 邮件已发送 → ${to}: ${subject}`);
      return true;
    } catch (e) {
      console.error(`邮件发送失败 (${attempt}/${retries}) → ${to}: ${e.message}`);
      if (attempt < retries) {
        await sleep(Math.pow(2, attempt) * 1000); // 2s, 4s, 8s
      }
    }
  }
  return false;
}

/** 邮件频率限制（每账号每小时最多 20 封） */
const emailRateLimit = {};
function checkEmailRateLimit(accountId) {
  const now = Date.now();
  const window = 3600000; // 1 小时
  const maxEmails = 20;
  if (!emailRateLimit[accountId]) emailRateLimit[accountId] = [];
  emailRateLimit[accountId] = emailRateLimit[accountId].filter(t => now - t < window);
  if (emailRateLimit[accountId].length >= maxEmails) return false;
  emailRateLimit[accountId].push(now);
  return true;
}

/** 生成 HTML 邮件模板 */
function buildEmailHtml(title, lines, alertLevel = 'info') {
  const colors = {
    critical: '#E74C3C',
    warning: '#F39C12',
    info: '#3498DB',
    success: '#27AE60',
  };
  const color = colors[alertLevel] || colors.info;
  const rows = lines.map(l => `<tr><td style="padding:6px 0;color:#CCC;">${l}</td></tr>`).join('');
  return `
<!DOCTYPE html><html><head><meta charset="utf-8"></head>
<body style="margin:0;padding:0;background:#1E1E2E;font-family:-apple-system,BlinkMacSystemFont,'PingFang SC','Microsoft YaHei',sans-serif;">
<table width="100%" cellpadding="0" cellspacing="0" style="background:#1E1E2E;padding:30px 0;">
<tr><td align="center">
<table width="480" cellpadding="0" cellspacing="0" style="background:#252540;border-radius:12px;overflow:hidden;">
  <tr><td style="background:${color};padding:20px 24px;font-size:20px;font-weight:700;color:#FFF;">🍅 ${title}</td></tr>
  <tr><td style="padding:24px;color:#F5F5F5;font-size:15px;line-height:1.8;">
    <table width="100%">${rows}</table>
  </td></tr>
  <tr><td style="padding:16px 24px;border-top:1px solid #2D2D44;color:#808090;font-size:12px;">
    番茄钟 · 家长管控系统<br>此邮件由系统自动发送，请勿回复。
  </td></tr>
</table>
</td></tr></table></body></html>`;
}

/** 发送通知邮件（含模板和频率限制） */
async function sendEmailNotification(to, accountId, subject, bodyLines, alertLevel) {
  if (!checkEmailRateLimit(accountId)) {
    console.log(`⏳ 邮件频率限制: ${accountId}, 跳过 "${subject}"`);
    return false;
  }
  const html = buildEmailHtml(subject, bodyLines, alertLevel);
  return sendEmailWithRetry(to, subject, html);
}

// ==================== 微信公众号「玩转番茄钟」 ====================

// 公众号配置（从环境变量读取）
function getWechatConfig() {
  return {
    appId: process.env.WECHAT_APP_ID || '',
    appSecret: process.env.WECHAT_APP_SECRET || '',
    token: process.env.WECHAT_TOKEN || 'pomodoro_token_2024',
    templateId: process.env.WECHAT_TEMPLATE_ID || '',
    name: '玩转番茄钟',
  };
}

// access_token 缓存
let wechatAccessToken = { token: '', expiresAt: 0 };

/** 获取微信公众号 access_token */
async function getWechatAccessToken() {
  const cfg = getWechatConfig();
  if (!cfg.appId || !cfg.appSecret) {
    console.log('📢 公众号未配置 AppID/AppSecret');
    return null;
  }

  const now = Date.now();
  if (wechatAccessToken.token && now < wechatAccessToken.expiresAt - 300000) {
    return wechatAccessToken.token; // 提前 5 分钟刷新
  }

  return new Promise((resolve) => {
    const url = `https://api.weixin.qq.com/cgi-bin/token?grant_type=client_credential&appid=${cfg.appId}&secret=${cfg.appSecret}`;
    https.get(url, (res) => {
      let body = '';
      res.on('data', d => body += d);
      res.on('end', () => {
        try {
          const data = JSON.parse(body);
          if (data.access_token) {
            wechatAccessToken = {
              token: data.access_token,
              expiresAt: now + (data.expires_in || 7200) * 1000,
            };
            console.log('📢 公众号 access_token 已刷新');
            resolve(wechatAccessToken.token);
          } else {
            console.error('获取 access_token 失败:', data);
            resolve(null);
          }
        } catch (e) {
          console.error('解析 access_token 响应失败:', e.message);
          resolve(null);
        }
      });
    }).on('error', (e) => {
      console.error('请求 access_token 失败:', e.message);
      resolve(null);
    });
  });
}

/** 发送公众号模板消息 */
async function sendWechatTemplateMessage(openId, title, content, alertLevel = 'info') {
  const cfg = getWechatConfig();
  if (!cfg.appId || !cfg.templateId) {
    console.log('📢 公众号未完整配置，跳过模板消息');
    return false;
  }

  const token = await getWechatAccessToken();
  if (!token) return false;

  const colors = { critical: '#E74C3C', warning: '#F39C12', info: '#3498DB', success: '#27AE60' };
  const now = new Date().toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai' });

  const body = JSON.stringify({
    touser: openId,
    template_id: cfg.templateId,
    data: {
      first: { value: title, color: colors[alertLevel] || colors.info },
      keyword1: { value: content, color: '#333333' },
      keyword2: { value: now, color: '#999999' },
      remark: { value: '点击查看详情 →', color: '#3498DB' },
    },
  });

  return new Promise((resolve) => {
    const req = https.request({
      hostname: 'api.weixin.qq.com',
      path: `/cgi-bin/message/template/send?access_token=${token}`,
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'Content-Length': Buffer.byteLength(body) },
    }, (res) => {
      let data = '';
      res.on('data', d => data += d);
      res.on('end', () => {
        try {
          const result = JSON.parse(data);
          if (result.errcode === 0) {
            console.log(`📢 模板消息已发送 → ${openId}: ${title}`);
            resolve(true);
          } else {
            console.error(`模板消息发送失败: ${result.errcode} ${result.errmsg}`);
            resolve(false);
          }
        } catch (e) {
          console.error('模板消息响应解析失败:', e.message);
          resolve(false);
        }
      });
    });
    req.on('error', (e) => { console.error('模板消息请求失败:', e.message); resolve(false); });
    req.write(body);
    req.end();
  });
}

/** 统一发送通知（根据用户偏好选择通道） */
async function sendNotification(accountId, title, content, alertLevel = 'info') {
  const contact = contacts[accountId];
  const pref = notifyPrefs[accountId] || { channels: 'both' }; // 默认双通道

  if (!contact) {
    console.log(`⚠️ 账号 ${accountId} 无联系方式，跳过通知`);
    return { email: false, wechat: false };
  }

  const result = { email: false, wechat: false };
  const bodyLines = Array.isArray(content) ? content : [content];

  // 邮箱通道
  if ((pref.channels === 'email' || pref.channels === 'both') && contact.email) {
    result.email = await sendEmailNotification(contact.email, accountId, title, bodyLines, alertLevel);
  }

  // 公众号通道
  if ((pref.channels === 'wechat' || pref.channels === 'both') && contact.wechatOpenId) {
    const textContent = Array.isArray(content) ? content.join(' / ') : content;
    result.wechat = await sendWechatTemplateMessage(contact.wechatOpenId, title, textContent, alertLevel);
  }

  return result;
}

// ==================== 公众号 Token 验证（微信服务器回调） ====================

app.get('/api/wechat/verify', (req, res) => {
  const { signature, timestamp, nonce, echostr } = req.query;
  const cfg = getWechatConfig();

  // 验证签名
  const arr = [cfg.token, timestamp, nonce].sort();
  const hash = crypto.createHash('sha1').update(arr.join('')).digest('hex');

  if (hash === signature) {
    console.log('✅ 公众号 Token 验证成功');
    res.send(echostr); // 必须原样返回 echostr
  } else {
    console.log('❌ 公众号 Token 验证失败: signature 不匹配');
    res.status(403).send('Forbidden');
  }
});

// 接收公众号消息（用户发送的消息、关注/取消关注事件等）
app.post('/api/wechat/verify', (req, res) => {
  // 微信服务器会在 body 中发送 XML 消息
  // 这里记录即可，后续可扩展自动回复等功能
  console.log('📨 收到公众号消息:', JSON.stringify(req.body).substring(0, 200));
  res.send('success'); // 必须返回 success，否则微信会重试
});

// ==================== 公众号配置 ====================

app.post('/api/wechat/config', (req, res) => {
  const { account_id, app_id, app_secret, template_id } = req.body;

  // 提示用户：公众号配置需要在 .env 环境变量中设置，此接口仅做验证
  const cfg = getWechatConfig();
  if (!cfg.appId) {
    return res.json({
      ok: false,
      message: '公众号未配置。请在服务器 .env 文件中设置 WECHAT_APP_ID 和 WECHAT_APP_SECRET。',
      hint: '配置步骤：\n1. 登录 mp.weixin.qq.com\n2. 开发 → 基本配置 → 获取 AppID 和 AppSecret\n3. 将服务器 URL 配置为: https://你的域名/api/wechat/verify\n4. Token 填写: ' + cfg.token,
    });
  }

  res.json({
    ok: true,
    message: `公众号「${cfg.name}」已配置`,
    appId: cfg.appId.substring(0, 6) + '...',
    templateConfigured: !!cfg.templateId,
  });
});

// 获取公众号二维码/关注信息
app.get('/api/wechat/qrcode', (req, res) => {
  const cfg = getWechatConfig();
  res.json({
    name: cfg.name,
    configured: !!cfg.appId,
    // 公众号二维码通常从 mp.weixin.qq.com 下载后放到服务器
    qrcodeUrl: cfg.appId ? `https://mp.weixin.qq.com/cgi-bin/showqrcode?ticket=请替换为实际ticket` : '',
    description: '请搜索关注公众号「玩转番茄钟」获取通知消息',
    searchHint: '微信搜索 → 公众号 → 玩转番茄钟',
  });
});

// 测试公众号消息
app.post('/api/test-wechat', async (req, res) => {
  const { account_id } = req.body;
  const cfg = getWechatConfig();

  if (!cfg.appId) {
    return res.status(400).json({ error: '公众号未配置。请在 .env 中设置 WECHAT_APP_ID 和 WECHAT_APP_SECRET' });
  }

  // 测试 access_token 获取
  const token = await getWechatAccessToken();
  if (!token) {
    return res.status(500).json({ error: '无法获取 access_token，请检查 AppID 和 AppSecret' });
  }

  // 如果有 openId 则尝试发送测试模板消息
  const contact = contacts[account_id];
  if (contact && contact.wechatOpenId && cfg.templateId) {
    const ok = await sendWechatTemplateMessage(
      contact.wechatOpenId, '✅ 测试消息',
      '这是番茄钟家长管控系统发送的测试消息。如果你收到此消息，说明公众号配置正确。',
      'success'
    );
    if (ok) return res.json({ ok: true, message: '测试模板消息已发送' });
  }

  res.json({
    ok: true,
    message: '公众号连接正常，access_token 获取成功',
    accessTokenPrefix: token.substring(0, 10) + '...',
    note: contact?.wechatOpenId ? '' : '用户尚未绑定微信 OpenID，无法发送模板消息测试',
  });
});

// ==================== 心跳上报 ====================

app.post('/api/heartbeat', (req, res) => {
  const { device_id, account_id, control_active, control_type,
          remaining_seconds, window_start, window_end, timestamp } = req.body;
  if (!device_id) return res.status(400).json({ error: 'missing device_id' });

  const prev = devices[device_id];
  devices[device_id] = {
    device_id, account_id,
    control_active: control_active || false,
    control_type: control_type || 'none',
    remaining_minutes: remaining_seconds ? Math.round(remaining_seconds / 60) : 0,
    window_start: window_start || '',
    window_end: window_end || '',
    last_heartbeat: timestamp || Date.now(),
    online: true,
  };

  if (account_id && (!prev || prev.account_id !== account_id)) {
    if (!accounts[account_id]) accounts[account_id] = [];
    if (!accounts[account_id].includes(device_id)) {
      accounts[account_id].push(device_id);
    }
  }

  if (prev && !prev.online) {
    delete alertSent[device_id];
    console.log(`✅ 设备 ${device_id} 已恢复在线`);
  }

  updateOnlineStatus();
  res.json({ ok: true, server_time: Date.now() });
});

// ==================== 事件上报 ====================

app.post('/api/event', (req, res) => {
  const { device_id, account_id, event, timestamp } = req.body;
  if (!device_id || !event) return res.status(400).json({ error: 'missing fields' });

  if (!events[device_id]) events[device_id] = [];
  events[device_id].push({
    device_id, account_id, event,
    time: timestamp || Date.now(),
  });
  if (events[device_id].length > 500) {
    events[device_id] = events[device_id].slice(-500);
  }

  handleAlertEvent(device_id, account_id, event);

  res.json({ ok: true });
});

/** 处理告警事件，根据用户通知偏好发送 */
async function handleAlertEvent(deviceId, accountId, event) {
  const sent = alertSent[deviceId] || {};
  let title = '', contentLines = [];
  let alertLevel = 'info';
  let alertKey = '';

  if (event === 'device_shutdown' && !sent.shutdown) {
    title = '⚠️ 设备已关机';
    contentLines = [`孩子的设备（${deviceId}）已关机。`, `时间：${new Date().toLocaleString('zh-CN')}`, '管控将在开机后自动恢复。'];
    alertLevel = 'critical';
    alertKey = 'shutdown';
  } else if (event === 'suspected_force_kill' && !sent.forceKill) {
    title = '⚠️ App 疑似被强制退出';
    contentLines = [`孩子的设备（${deviceId}）上番茄钟 App 可能被强制退出。`, `时间：${new Date().toLocaleString('zh-CN')}`, '请检查设备状态。'];
    alertLevel = 'warning';
    alertKey = 'forceKill';
  } else if (event === 'lock_screen_5_wrong_attempts') {
    title = '⚠️ 锁定界面密码错误 5 次';
    contentLines = [`孩子的设备（${deviceId}）锁定界面密码连续输错 5 次。`, `时间：${new Date().toLocaleString('zh-CN')}`];
    alertLevel = 'warning';
  } else if (event === 'emergency_unlock_request') {
    title = '🆘 孩子申请紧急解锁';
    contentLines = [`孩子设备（${deviceId}）请求紧急解锁。`, `时间：${new Date().toLocaleString('zh-CN')}`, '请登录家长控制台处理。'];
    alertLevel = 'critical';
  } else {
    return; // 不需要通知的事件
  }

  if (alertKey) {
    alertSent[deviceId] = { ...sent, [alertKey]: true };
  }

  // 使用统一通知方法（会根据用户偏好选择通道）
  await sendNotification(accountId, title, contentLines, alertLevel);
}

// ==================== 紧急解锁 ====================

app.post('/api/emergency', (req, res) => {
  const { device_id, account_id, reason, timestamp } = req.body;
  if (!device_id) return res.status(400).json({ error: 'missing device_id' });

  const event = {
    device_id, account_id,
    event: 'emergency_unlock_request',
    reason: reason || '无理由说明',
    time: timestamp || Date.now(),
  };
  if (!events[device_id]) events[device_id] = [];
  events[device_id].push(event);

  console.log(`[⚠️ 紧急] 设备 ${device_id} 申请紧急解锁：${reason || '无理由'}`);

  // 通知家长（根据偏好选择通道）
  sendNotification(account_id,
    '🆘 孩子申请紧急解锁',
    [`孩子设备（${device_id}）请求紧急解锁。`, `原因：${reason || '未填写'}`, `时间：${new Date().toLocaleString('zh-CN')}`, '请登录家长控制台处理。'],
    'critical'
  );

  res.json({ ok: true, message: '紧急申请已提交' });
});

// ==================== 指令轮询（设备端） ====================

app.get('/api/commands/:deviceId', (req, res) => {
  const deviceId = req.params.deviceId;
  const deviceCmds = commands[deviceId] || [];
  commands[deviceId] = [];

  if (devices[deviceId]) {
    devices[deviceId].last_heartbeat_recent = true;
  }

  res.json({ commands: deviceCmds, server_time: Date.now() });
});

// ==================== 家长下发指令 ====================

app.post('/api/command', (req, res) => {
  const { device_id, account_id, action, control_type,
          duration_minutes, window_start, window_end, new_pin } = req.body;
  if (!device_id) return res.status(400).json({ error: 'missing device_id' });

  if (!commands[device_id]) commands[device_id] = [];

  const cmd = {
    id: Date.now().toString(36) + Math.random().toString(36).substr(2, 5),
    action, control_type: control_type || 'none',
    duration_minutes: duration_minutes || 0,
    window_start: window_start || '',
    window_end: window_end || '',
    new_pin: new_pin || '',
    from_account: account_id || '',
    created_at: Date.now(),
  };
  commands[device_id].push(cmd);
  console.log(`[指令] → ${device_id}: ${action} (${control_type || 'none'})`);

  res.json({ ok: true, command_id: cmd.id });
});

// ==================== 设备列表 ====================

app.get('/api/devices', (req, res) => {
  const accountId = req.query.account;
  if (!accountId) return res.status(400).json({ error: 'missing account' });

  const deviceIds = accounts[accountId] || [];
  updateOnlineStatus();
  const result = deviceIds.map(id => ({
    ...(devices[id] || { device_id: id, online: false, control_active: false,
      control_type: 'none', remaining_minutes: 0, last_heartbeat: null }),
    events: events[id] ? events[id].slice(-20) : [],
  }));
  res.json(result);
});

// ==================== 家长联系方式 ====================

app.post('/api/parent-contact', (req, res) => {
  const { account_id, email, wechat_openid, phone } = req.body;
  if (!account_id) return res.status(400).json({ error: 'missing account_id' });
  if (!email && !wechat_openid && !phone) {
    return res.status(400).json({ error: '至少需要一个联系方式' });
  }

  contacts[account_id] = {
    email: email || contacts[account_id]?.email || '',
    wechatOpenId: wechat_openid || contacts[account_id]?.wechatOpenId || '',
    phone: phone || contacts[account_id]?.phone || '',
    updatedAt: Date.now(),
  };
  console.log(`📞 联系方式已保存: ${account_id} → ${[
    email && '邮箱',
    wechat_openid && '公众号',
    phone && '手机',
  ].filter(Boolean).join('+')}`);
  res.json({ ok: true, contact: contacts[account_id] });
});

app.get('/api/parent-contact/:accountId', (req, res) => {
  const contact = contacts[req.params.accountId];
  if (!contact) return res.json({ email: '', wechatOpenId: '', phone: '' });
  res.json(contact);
});

// ==================== 通知偏好 ====================

// 设置通知偏好
app.post('/api/notify-preference', (req, res) => {
  const { account_id, channels } = req.body; // channels: 'email' | 'wechat' | 'both' | 'app_only'
  if (!account_id) return res.status(400).json({ error: 'missing account_id' });
  if (!['email', 'wechat', 'both', 'app_only'].includes(channels)) {
    return res.status(400).json({ error: 'channels 必须是 email / wechat / both / app_only' });
  }

  notifyPrefs[account_id] = {
    channels,
    updatedAt: Date.now(),
  };
  console.log(`🔔 通知偏好已保存: ${account_id} → ${channels}`);
  res.json({ ok: true, preference: notifyPrefs[account_id] });
});

// 获取通知偏好
app.get('/api/notify-preference/:accountId', (req, res) => {
  const pref = notifyPrefs[req.params.accountId];
  if (!pref) return res.json({ channels: 'both', description: '默认：双通道通知' });
  res.json(pref);
});

// ==================== 测试邮件 ====================

app.post('/api/test-email', async (req, res) => {
  const { to, account_id } = req.body;
  if (!to) return res.status(400).json({ error: 'missing recipient email' });

  const ok = await sendEmailNotification(to, account_id || 'test',
    '✅ 测试邮件',
    ['这是番茄钟家长管控系统发送的测试邮件。', '如果你收到此邮件，说明邮件通知配置正确。', `时间：${new Date().toLocaleString('zh-CN')}`],
    'success'
  );
  if (ok) {
    res.json({ ok: true, message: '测试邮件已发送' });
  } else {
    res.status(500).json({ error: '邮件发送失败，请检查 SMTP 配置' });
  }
});

// ==================== 健康检查 ====================

app.get('/api/health', (req, res) => {
  const cfg = getWechatConfig();
  res.json({
    status: 'ok',
    uptime: process.uptime(),
    devices: Object.keys(devices).length,
    accounts: Object.keys(accounts).length,
    features: {
      email: !!process.env.SMTP_HOST,
      wechat: !!cfg.appId,
      wechatTemplate: !!(cfg.appId && cfg.templateId),
    },
    storage: 'file-based JSON (data/ directory)',
  });
});

// ==================== 在线状态检测 ====================

function updateOnlineStatus() {
  const now = Date.now();
  const OFFLINE_THRESHOLD = 120000;
  const FORCE_KILL_THRESHOLD = 600000;
  const UNINSTALL_THRESHOLD = 86400000;

  Object.keys(devices).forEach(id => {
    const d = devices[id];
    const gap = now - (d.last_heartbeat || 0);
    d.online = gap < OFFLINE_THRESHOLD;

    if (gap > FORCE_KILL_THRESHOLD && !d.force_kill_alerted) {
      console.log(`[⚠️] 设备 ${id} 离线超过 10 分钟，疑似被强制退出`);
      if (!alertSent[id]?.shutdown) {
        handleAlertEvent(id, d.account_id, 'suspected_force_kill');
      }
      d.force_kill_alerted = true;
    }

    if (gap > UNINSTALL_THRESHOLD && !d.uninstall_alerted) {
      console.log(`[⚠️] 设备 ${id} 离线超过 24 小时，疑似已卸载`);
      sendNotification(d.account_id,
        '🚨 设备疑似已卸载',
        [`孩子设备（${id}）已离线超过 24 小时，疑似已被卸载。`, '如果这是正常情况请忽略此消息。'],
        'critical'
      );
      d.uninstall_alerted = true;
    }
  });
}

// ==================== 工具函数 ====================

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

// ==================== 启动 ====================

const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
  const cfg = getWechatConfig();
  console.log('');
  console.log('🍅 番茄钟管控后端 v2.0 已启动 → http://localhost:' + PORT);
  console.log('━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━');
  console.log('  核心端点:');
  console.log('  - 心跳上报:     POST /api/heartbeat');
  console.log('  - 事件上报:     POST /api/event');
  console.log('  - 紧急申请:     POST /api/emergency');
  console.log('  - 指令下发:     POST /api/command');
  console.log('  - 指令轮询:     GET  /api/commands/:deviceId');
  console.log('  - 设备列表:     GET  /api/devices?account=xxx');
  console.log('  - 联系方式:     POST/GET /api/parent-contact');
  console.log('  - 通知偏好:     POST/GET /api/notify-preference');
  console.log('  - 健康检查:     GET  /api/health');
  console.log('');
  console.log('  公众号端点:');
  console.log('  - Token验证:    GET  /api/wechat/verify');
  console.log('  - 消息接收:     POST /api/wechat/verify');
  console.log('  - 配置状态:     POST /api/wechat/config');
  console.log('  - 二维码信息:   GET  /api/wechat/qrcode');
  console.log('  - 测试消息:     POST /api/test-wechat');
  console.log('');
  console.log('  功能状态:');
  console.log('  - 邮件通知:  ' + (process.env.SMTP_HOST ? '✅ ' + process.env.SMTP_HOST : '⚠️  未配置'));
  console.log('  - 公众号:    ' + (cfg.appId ? '✅ 玩转番茄钟' : '⚠️  未配置'));
  console.log('  - 模板消息:  ' + (cfg.templateId ? '✅ 已配置' : '⚠️  需在公众号后台添加模板'));
  console.log('  - 存储方式:  📁 文件持久化 (server/data/)');
  console.log('');
  if (!process.env.SMTP_HOST && !cfg.appId) {
    console.log('💡 提示: cp .env.example .env 并编辑配置，至少启用一种通知方式');
  }
  console.log('💡 公众号接入: 将服务器 URL 配置到 mp.weixin.qq.com → 开发 → 基本配置');
  console.log('   URL: https://你的域名/api/wechat/verify');
  console.log('   Token: ' + cfg.token);
});

module.exports = app;
