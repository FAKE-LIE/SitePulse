# 站脉监测（SitePulse）

> 一款面向独立开发者、运营与运维团队的**全中文原生安卓网站实时流量监测与异常告警工具**。

[![Platform](https://img.shields.io/badge/Platform-Android%207.0%2B-10B981?style=flat-square)](https://github.com/FAKE-LIE/SitePulse/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-06B6D4?style=flat-square)](https://developer.android.com/compose)
[![License](https://img.shields.io/badge/License-MIT-blue?style=flat-square)](./LICENSE)

无需搭建中转服务器，安装即用——开箱自带**演示模式**，并支持直连 **Umami、Plausible、Google Analytics 4（GA4）** 及任意 **自定义 JSON 接口**，实时掌握在线人数、PV/UV、来源、地域与自定义埋点事件；异常时自动通过 **钉钉、飞书、企业微信、通用 Webhook** 与手机本地通知推送告警。

📖 查看完整产品介绍：[docs/PRODUCT_INTRO.md](./docs/PRODUCT_INTRO.md)

---

## ⬇️ 下载安装

- **直接下载 APK（推荐）**：[SitePulse-v1.0.0-zh-CN.apk（约 17 MB）](https://github.com/FAKE-LIE/SitePulse/raw/main/releases/SitePulse-v1.0.0-zh-CN.apk)
- **版本说明页面**：[Releases v1.0.0](https://github.com/FAKE-LIE/SitePulse/releases/tag/v1.0.0)

下载后在 Android 7.0 及以上手机直接安装即可（SHA-256：`1bacc0a50968658fd5b6e56f6dbdcf8867fdd722cb670831e9b33fc0dc9b0931`）。

> 注：当前发布包使用 Debug 签名打包，方便直接侧载体验；如需正式上架或长期自用，可克隆源码后使用自己的 Keystore 重新签名构建。

---

## ✨ 核心特性

- **全中文深色运维看板**：支持深色（默认推荐）/ 浅色 / 跟随系统三套主题，数据字号清晰醒目。
- **实时核心指标总览**：
  - 当前实时在线人数（含环比涨跌徽章与接口响应耗时）
  - 今日浏览量（PV）、今日访客数（UV）、跳出率、平均停留时长
  - 自绘 Compose `Canvas` 平滑面积趋势图（支持手指拖动查看具体点位）
  - 热门页面 / 访问来源 / 地域分布 / 自定义埋点事件四大维度排行
- **多平台统计 API 直连**：
  - **Umami**（支持 v2/v3 自建 Token、管理员账号密码登录，及云端 `x-umami-api-key`）
  - **Plausible**（对接 Stats API v1 实时与当日聚合接口）
  - **Google Analytics 4**（对接 Data API v1beta 实时与汇总报表）
  - **自定义 JSON 接口**（支持自定义请求头与点号路径字段映射，如 `data.online`）
  - **内置演示模式**：无需配置即可体验完整实时数据流，并支持一键「模拟流量突增 / 骤降」验证告警链路
- **多通道异常告警推送**：
  - 规则类型：在线人数高于阈值、在线人数低于阈值、环比突增百分比、接口异常失联
  - 推送渠道：**钉钉机器人**（支持 HMAC-SHA256 加签）、**飞书机器人**（支持签名校验与富文本卡片）、**企业微信机器人**（Markdown）、**通用 Webhook**（支持自定义请求头）
  - 支持防抖冷却时间、手机本地通知与完整告警历史记录
- **便捷运维设置**：
  - 前台自动刷新间隔（5 / 10 / 30 / 60 秒）
  - 后台定时巡检开关（基于 WorkManager，每 15 分钟检查真实站点）
  - JSON 配置一键导出备份与粘贴导入迁移
  - 支持 HTTP 明文地址，方便直连内网/局域网自建统计服务

---

## 🏗️ 架构概览

```mermaid
flowchart LR
    subgraph App["站脉监测 Android 客户端"]
        UI["Jetpack Compose 界面\n总览 / 站点 / 告警 / 设置"]
        VM["MainViewModel\n轮询调度与状态管理"]
        AD["AnalyticsClient\n多平台 API 适配器"]
        AL["AlertNotifier\n规则评估与推送引擎"]
        BG["BackgroundCheckWorker\n后台定时巡检"]
        ST["AppStorage\n本地 JSON 配置存储"]
    end

    UI <--> VM
    VM --> AD
    VM --> AL
    VM <--> ST
    BG --> AD
    BG --> AL
    BG <--> ST

    AD -->|"直连 HTTPS/HTTP"| P["Umami / Plausible / GA4 / 自定义 JSON"]
    AL -->|"Webhook 推送"| W["钉钉 / 飞书 / 企业微信 / 通用 Webhook"]
    AL --> N["手机本地通知"]
```

---

## 🔌 接口接入说明

### 1. 自定义 JSON 接口格式示例

App 默认兼容以下字段（也可在编辑站点时自定义点号路径映射）：

```json
{
  "online": 128,
  "pv": 18420,
  "uv": 6318,
  "bounceRate": 38.4,
  "avgDuration": 164,
  "series": [
    { "label": "12:00", "online": 120, "pv": 310, "uv": 98 },
    { "label": "12:05", "online": 128, "pv": 342, "uv": 106 }
  ],
  "topPages": [{ "name": "/", "count": 4820 }],
  "referrers": [{ "name": "直接访问", "count": 3120 }],
  "countries": [{ "name": "中国大陆", "count": 3420 }],
  "events": [{ "name": "点击注册按钮", "count": 842 }]
}
```

### 2. Umami 接入参数

- **服务地址**：如 `https://analytics.yourdomain.com`（末尾无需 `/`）
- **站点 ID（Website ID）**：Umami 后台站点设置里的 UUID
- **鉴权方式**（三选一）：
  1. 自建 Token（填入访问令牌）
  2. 自建管理员用户名 + 密码（自动调用 `/api/auth/login` 并缓存 Token）
  3. Umami Cloud（打开「使用 Umami 云端 API 密钥头」并填入 API Key）

### 3. Plausible / GA4 接入参数

- **Plausible**：默认地址 `https://plausible.io`（自建填你的域名），填写 Site ID（域名）与 API Key。
- **GA4**：默认地址 `https://analyticsdata.googleapis.com`，填写数字 Property ID 与有效 OAuth2 Access Token。

---

## 🛠️ 本地编译

### 环境要求

- JDK 17 或 JDK 21
- Android SDK（`compileSdk 35`、`build-tools 35.0.0`）
- Gradle 8.8+

### 构建命令

```bash
git clone https://github.com/FAKE-LIE/SitePulse.git
cd SitePulse

# 配置 local.properties（指向你的 Android SDK）
echo "sdk.dir=/path/to/android-sdk" > local.properties

# 编译 Debug APK
gradle assembleDebug --no-daemon
```

产物路径：`app/build/outputs/apk/debug/app-debug.apk`

---

## 🔒 隐私声明

本应用为**纯本地客户端**，不包含任何统计埋点或广告 SDK。你配置的站点地址、API 密钥、账号密码、Webhook URL 与告警签名密钥仅存储在手机本地，所有请求均由你的设备直接发往目标接口与推送通道。

---

## 🤝 参与贡献

欢迎提交 Issue 或 Pull Request！详见 [产品介绍与后续规划](./docs/PRODUCT_INTRO.md)。

## 📄 开源协议

本项目基于 [MIT License](./LICENSE) 开源。
