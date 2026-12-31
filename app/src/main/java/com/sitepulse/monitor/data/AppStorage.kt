package com.sitepulse.monitor.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class AppStorage(context: Context) {
    private val prefs = context.getSharedPreferences("sitepulse_prefs_v1", Context.MODE_PRIVATE)

    fun loadSites(): List<SiteConfig> {
        val raw = prefs.getString(KEY_SITES, null) ?: return defaultSites().also { saveSites(it) }
        return try {
            parseSites(JSONArray(raw))
        } catch (_: Exception) {
            defaultSites().also { saveSites(it) }
        }
    }

    fun saveSites(sites: List<SiteConfig>) {
        prefs.edit().putString(KEY_SITES, sitesToJson(sites).toString()).apply()
    }

    fun loadChannels(): List<AlertChannel> {
        val raw = prefs.getString(KEY_CHANNELS, null) ?: return emptyList()
        return try {
            parseChannels(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveChannels(channels: List<AlertChannel>) {
        prefs.edit().putString(KEY_CHANNELS, channelsToJson(channels).toString()).apply()
    }

    fun loadRules(): List<AlertRule> {
        val raw = prefs.getString(KEY_RULES, null) ?: return defaultRules().also { saveRules(it) }
        return try {
            parseRules(JSONArray(raw))
        } catch (_: Exception) {
            defaultRules().also { saveRules(it) }
        }
    }

    fun saveRules(rules: List<AlertRule>) {
        prefs.edit().putString(KEY_RULES, rulesToJson(rules).toString()).apply()
    }

    fun loadRecords(): List<AlertRecord> {
        val raw = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        AlertRecord(
                            id = o.optString("id"),
                            timestamp = o.optLong("timestamp"),
                            ruleId = o.optString("ruleId"),
                            ruleName = o.optString("ruleName"),
                            siteName = o.optString("siteName"),
                            severity = o.optString("severity", "warning"),
                            message = o.optString("message"),
                            channelSummary = o.optString("channelSummary"),
                            success = o.optBoolean("success", true),
                            errorDetail = o.optString("errorDetail")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveRecords(records: List<AlertRecord>) {
        val trimmed = records.take(MAX_RECORDS)
        val arr = JSONArray()
        trimmed.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("timestamp", r.timestamp)
                    put("ruleId", r.ruleId)
                    put("ruleName", r.ruleName)
                    put("siteName", r.siteName)
                    put("severity", r.severity)
                    put("message", r.message)
                    put("channelSummary", r.channelSummary)
                    put("success", r.success)
                    put("errorDetail", r.errorDetail)
                }
            )
        }
        prefs.edit().putString(KEY_RECORDS, arr.toString()).apply()
    }

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return try {
            val o = JSONObject(raw)
            AppSettings(
                refreshIntervalSec = o.optInt("refreshIntervalSec", 10).coerceIn(5, 300),
                backgroundCheckEnabled = o.optBoolean("backgroundCheckEnabled", false),
                themeMode = runCatching {
                    ThemeMode.valueOf(o.optString("themeMode", ThemeMode.DARK.name))
                }.getOrDefault(ThemeMode.DARK),
                selectedSiteId = o.optString("selectedSiteId", "")
            )
        } catch (_: Exception) {
            AppSettings()
        }
    }

    fun saveSettings(settings: AppSettings) {
        val o = JSONObject().apply {
            put("refreshIntervalSec", settings.refreshIntervalSec)
            put("backgroundCheckEnabled", settings.backgroundCheckEnabled)
            put("themeMode", settings.themeMode.name)
            put("selectedSiteId", settings.selectedSiteId)
        }
        prefs.edit().putString(KEY_SETTINGS, o.toString()).apply()
    }

    fun exportAllJson(): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("sites", sitesToJson(loadSites()))
        root.put("channels", channelsToJson(loadChannels()))
        root.put("rules", rulesToJson(loadRules()))
        return root.toString(2)
    }

    fun importAllJson(jsonText: String): Result<String> = runCatching {
        val root = JSONObject(jsonText)
        var countSites = 0
        var countChannels = 0
        var countRules = 0
        if (root.has("sites")) {
            val sites = parseSites(root.getJSONArray("sites"))
            saveSites(sites)
            countSites = sites.size
        }
        if (root.has("channels")) {
            val channels = parseChannels(root.getJSONArray("channels"))
            saveChannels(channels)
            countChannels = channels.size
        }
        if (root.has("rules")) {
            val rules = parseRules(root.getJSONArray("rules"))
            saveRules(rules)
            countRules = rules.size
        }
        "已导入 $countSites 个站点、$countChannels 个通道、$countRules 条规则"
    }

    fun resetDefaults() {
        prefs.edit().clear().apply()
        saveSites(defaultSites())
        saveRules(defaultRules())
    }

    private fun sitesToJson(sites: List<SiteConfig>): JSONArray = JSONArray().apply {
        sites.forEach { s ->
            put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("displayUrl", s.displayUrl)
                    put("platform", s.platform.name)
                    put("baseUrl", s.baseUrl)
                    put("siteId", s.siteId)
                    put("apiKey", s.apiKey)
                    put("username", s.username)
                    put("password", s.password)
                    put("useCloudKeyHeader", s.useCloudKeyHeader)
                    put("customHeadersRaw", s.customHeadersRaw)
                    put("enabled", s.enabled)
                    put("fieldMap", JSONObject().apply {
                        put("online", s.fieldMap.online)
                        put("pv", s.fieldMap.pv)
                        put("uv", s.fieldMap.uv)
                        put("bounceRate", s.fieldMap.bounceRate)
                        put("avgDuration", s.fieldMap.avgDuration)
                        put("series", s.fieldMap.series)
                        put("topPages", s.fieldMap.topPages)
                        put("referrers", s.fieldMap.referrers)
                        put("countries", s.fieldMap.countries)
                        put("events", s.fieldMap.events)
                    })
                }
            )
        }
    }

    private fun parseSites(arr: JSONArray): List<SiteConfig> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val fm = o.optJSONObject("fieldMap")
            add(
                SiteConfig(
                    id = o.optString("id"),
                    name = o.optString("name", "未命名站点"),
                    displayUrl = o.optString("displayUrl", ""),
                    platform = runCatching {
                        PlatformType.valueOf(o.optString("platform", PlatformType.DEMO.name))
                    }.getOrDefault(PlatformType.DEMO),
                    baseUrl = o.optString("baseUrl", ""),
                    siteId = o.optString("siteId", ""),
                    apiKey = o.optString("apiKey", ""),
                    username = o.optString("username", ""),
                    password = o.optString("password", ""),
                    useCloudKeyHeader = o.optBoolean("useCloudKeyHeader", false),
                    customHeadersRaw = o.optString("customHeadersRaw", ""),
                    enabled = o.optBoolean("enabled", true),
                    fieldMap = if (fm != null) {
                        JsonFieldMap(
                            online = fm.optString("online", "online"),
                            pv = fm.optString("pv", "pv"),
                            uv = fm.optString("uv", "uv"),
                            bounceRate = fm.optString("bounceRate", "bounceRate"),
                            avgDuration = fm.optString("avgDuration", "avgDuration"),
                            series = fm.optString("series", "series"),
                            topPages = fm.optString("topPages", "topPages"),
                            referrers = fm.optString("referrers", "referrers"),
                            countries = fm.optString("countries", "countries"),
                            events = fm.optString("events", "events")
                        )
                    } else JsonFieldMap()
                )
            )
        }
    }

    private fun channelsToJson(channels: List<AlertChannel>): JSONArray = JSONArray().apply {
        channels.forEach { c ->
            put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("type", c.type.name)
                    put("webhookUrl", c.webhookUrl)
                    put("secret", c.secret)
                    put("customHeaderKey", c.customHeaderKey)
                    put("customHeaderValue", c.customHeaderValue)
                    put("enabled", c.enabled)
                }
            )
        }
    }

    private fun parseChannels(arr: JSONArray): List<AlertChannel> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            add(
                AlertChannel(
                    id = o.optString("id"),
                    name = o.optString("name", "推送通道"),
                    type = runCatching {
                        AlertChannelType.valueOf(o.optString("type", AlertChannelType.WEBHOOK.name))
                    }.getOrDefault(AlertChannelType.WEBHOOK),
                    webhookUrl = o.optString("webhookUrl", ""),
                    secret = o.optString("secret", ""),
                    customHeaderKey = o.optString("customHeaderKey", ""),
                    customHeaderValue = o.optString("customHeaderValue", ""),
                    enabled = o.optBoolean("enabled", true)
                )
            )
        }
    }

    private fun rulesToJson(rules: List<AlertRule>): JSONArray = JSONArray().apply {
        rules.forEach { r ->
            put(
                JSONObject().apply {
                    put("id", r.id)
                    put("name", r.name)
                    put("siteId", r.siteId)
                    put("metric", r.metric.name)
                    put("threshold", r.threshold)
                    put("cooldownMinutes", r.cooldownMinutes)
                    put("channelIds", JSONArray(r.channelIds))
                    put("notifyLocal", r.notifyLocal)
                    put("enabled", r.enabled)
                    put("lastTriggeredAt", r.lastTriggeredAt)
                }
            )
        }
    }

    private fun parseRules(arr: JSONArray): List<AlertRule> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val idsArr = o.optJSONArray("channelIds") ?: JSONArray()
            val ids = buildList {
                for (j in 0 until idsArr.length()) add(idsArr.getString(j))
            }
            add(
                AlertRule(
                    id = o.optString("id"),
                    name = o.optString("name", "告警规则"),
                    siteId = o.optString("siteId", "*"),
                    metric = runCatching {
                        AlertMetricType.valueOf(o.optString("metric", AlertMetricType.ONLINE_ABOVE.name))
                    }.getOrDefault(AlertMetricType.ONLINE_ABOVE),
                    threshold = o.optInt("threshold", 100),
                    cooldownMinutes = o.optInt("cooldownMinutes", 10),
                    channelIds = ids,
                    notifyLocal = o.optBoolean("notifyLocal", true),
                    enabled = o.optBoolean("enabled", true),
                    lastTriggeredAt = o.optLong("lastTriggeredAt", 0L)
                )
            )
        }
    }

    companion object {
        private const val KEY_SITES = "sites"
        private const val KEY_CHANNELS = "channels"
        private const val KEY_RULES = "rules"
        private const val KEY_RECORDS = "records"
        private const val KEY_SETTINGS = "settings"
        private const val MAX_RECORDS = 200

        fun defaultSites(): List<SiteConfig> = listOf(
            SiteConfig(
                id = "demo-main",
                name = "示例官网（演示）",
                displayUrl = "https://shop.example.com",
                platform = PlatformType.DEMO,
                enabled = true
            )
        )

        fun defaultRules(): List<AlertRule> = listOf(
            AlertRule(
                id = "rule-spike",
                name = "流量突增告警",
                siteId = "*",
                metric = AlertMetricType.ONLINE_ABOVE,
                threshold = 220,
                cooldownMinutes = 5,
                notifyLocal = true,
                enabled = true
            ),
            AlertRule(
                id = "rule-drop",
                name = "流量骤降告警",
                siteId = "*",
                metric = AlertMetricType.ONLINE_BELOW,
                threshold = 10,
                cooldownMinutes = 10,
                notifyLocal = true,
                enabled = true
            ),
            AlertRule(
                id = "rule-error",
                name = "接口失联告警",
                siteId = "*",
                metric = AlertMetricType.API_ERROR,
                threshold = 1,
                cooldownMinutes = 5,
                notifyLocal = true,
                enabled = true
            )
        )
    }
}
