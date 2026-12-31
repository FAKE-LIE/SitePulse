package com.sitepulse.monitor.data

import java.util.UUID

enum class PlatformType(val label: String, val badge: String, val hint: String) {
    DEMO(
        label = "演示模式",
        badge = "演示",
        hint = "内置仿真流量数据流，支持一键模拟流量突增/骤降测试告警"
    ),
    UMAMI(
        label = "Umami",
        badge = "Umami",
        hint = "支持 Umami v2/v3 自建服务（Token 或账号密码）与 Umami Cloud（API Key）"
    ),
    PLAUSIBLE(
        label = "Plausible",
        badge = "Plausible",
        hint = "对接 Plausible Stats API v1（实时在线、今日聚合、趋势与维度细分）"
    ),
    GA4(
        label = "Google Analytics 4",
        badge = "GA4",
        hint = "对接 GA4 Data API v1beta（需填写 Property ID 与有效 OAuth2 Access Token）"
    ),
    CUSTOM_JSON(
        label = "自定义 JSON 接口",
        badge = "JSON",
        hint = "对接任意 GET JSON 接口，支持自定义请求头与字段路径映射"
    )
}

data class JsonFieldMap(
    val online: String = "online",
    val pv: String = "pv",
    val uv: String = "uv",
    val bounceRate: String = "bounceRate",
    val avgDuration: String = "avgDuration",
    val series: String = "series",
    val topPages: String = "topPages",
    val referrers: String = "referrers",
    val countries: String = "countries",
    val events: String = "events"
)

data class SiteConfig(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val displayUrl: String,
    val platform: PlatformType,
    val baseUrl: String = "",
    val siteId: String = "",
    val apiKey: String = "",
    val username: String = "",
    val password: String = "",
    val useCloudKeyHeader: Boolean = false,
    val customHeadersRaw: String = "",
    val fieldMap: JsonFieldMap = JsonFieldMap(),
    val enabled: Boolean = true
)

data class MetricPoint(
    val label: String,
    val online: Int,
    val pv: Int,
    val uv: Int,
    val timestamp: Long = System.currentTimeMillis()
)

data class BreakdownItem(
    val name: String,
    val count: Long,
    val extra: String = ""
)

data class SiteSnapshot(
    val siteId: String,
    val timestamp: Long = System.currentTimeMillis(),
    val online: Int = 0,
    val onlineDelta: Int = 0,
    val pv: Long = 0,
    val uv: Long = 0,
    val visits: Long = 0,
    val bounceRate: Double = 0.0,
    val avgDurationSec: Double = 0.0,
    val latencyMs: Long = 0,
    val series: List<MetricPoint> = emptyList(),
    val topPages: List<BreakdownItem> = emptyList(),
    val referrers: List<BreakdownItem> = emptyList(),
    val countries: List<BreakdownItem> = emptyList(),
    val events: List<BreakdownItem> = emptyList(),
    val rawPreview: String = "",
    val errorMessage: String? = null,
    val isDemo: Boolean = false
) {
    val isSuccess: Boolean get() = errorMessage == null
}

enum class AlertChannelType(val label: String, val hint: String) {
    DINGTALK("钉钉机器人", "支持加签密钥 SEC...（HMAC-SHA256）"),
    FEISHU("飞书机器人", "支持签名校验 Secret，发送富文本消息卡片"),
    WECOM("企业微信", "支持群机器人 Webhook，发送 Markdown 告警"),
    WEBHOOK("通用 Webhook", "向任意地址 POST JSON 告警载荷")
}

data class AlertChannel(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: AlertChannelType,
    val webhookUrl: String,
    val secret: String = "",
    val customHeaderKey: String = "",
    val customHeaderValue: String = "",
    val enabled: Boolean = true
)

enum class AlertMetricType(val label: String, val unit: String, val severity: String) {
    ONLINE_ABOVE("在线人数高于", "人", "warning"),
    ONLINE_BELOW("在线人数低于", "人", "critical"),
    SPIKE_PERCENT("在线环比突增超过", "%", "warning"),
    API_ERROR("接口异常 / 失联", "", "critical")
}

data class AlertRule(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val siteId: String = "*",
    val metric: AlertMetricType,
    val threshold: Int = 100,
    val cooldownMinutes: Int = 10,
    val channelIds: List<String> = emptyList(),
    val notifyLocal: Boolean = true,
    val enabled: Boolean = true,
    val lastTriggeredAt: Long = 0L
)

data class AlertRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val ruleId: String,
    val ruleName: String,
    val siteName: String,
    val severity: String,
    val message: String,
    val channelSummary: String,
    val success: Boolean,
    val errorDetail: String = ""
)

enum class ThemeMode(val label: String) {
    DARK("深色（推荐）"),
    LIGHT("浅色"),
    SYSTEM("跟随系统")
}

data class AppSettings(
    val refreshIntervalSec: Int = 10,
    val backgroundCheckEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val selectedSiteId: String = ""
)

data class PushResult(
    val channelName: String,
    val success: Boolean,
    val statusCode: Int = 0,
    val detail: String = ""
)
