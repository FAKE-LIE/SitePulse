package com.sitepulse.monitor.net

import com.sitepulse.monitor.data.BreakdownItem
import com.sitepulse.monitor.data.DemoDataEngine
import com.sitepulse.monitor.data.MetricPoint
import com.sitepulse.monitor.data.PlatformType
import com.sitepulse.monitor.data.SiteConfig
import com.sitepulse.monitor.data.SiteSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object AnalyticsClient {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val umamiTokenCache = ConcurrentHashMap<String, Pair<String, Long>>()
    private val lastOnlineCache = ConcurrentHashMap<String, Int>()
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    suspend fun fetchSnapshot(site: SiteConfig): SiteSnapshot = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val raw = when (site.platform) {
                PlatformType.DEMO -> DemoDataEngine.nextSnapshot(site)
                PlatformType.UMAMI -> fetchUmami(site)
                PlatformType.PLAUSIBLE -> fetchPlausible(site)
                PlatformType.GA4 -> fetchGa4(site)
                PlatformType.CUSTOM_JSON -> fetchCustomJson(site)
            }
            val prev = lastOnlineCache[site.id]
            val delta = if (site.platform == PlatformType.DEMO) {
                raw.onlineDelta
            } else if (prev != null) {
                raw.online - prev
            } else {
                0
            }
            lastOnlineCache[site.id] = raw.online
            raw.copy(
                onlineDelta = delta,
                latencyMs = if (site.platform == PlatformType.DEMO) raw.latencyMs
                else System.currentTimeMillis() - start
            )
        } catch (e: Exception) {
            SiteSnapshot(
                siteId = site.id,
                timestamp = System.currentTimeMillis(),
                latencyMs = System.currentTimeMillis() - start,
                errorMessage = e.message ?: "请求失败 (${e.javaClass.simpleName})"
            )
        }
    }

    // ==================== UMAMI (v2 / v3 / Cloud) ====================
    private fun fetchUmami(site: SiteConfig): SiteSnapshot {
        val base = cleanBaseUrl(site.baseUrl)
        if (base.isBlank()) throw IllegalArgumentException("请填写 Umami 服务地址")
        if (site.siteId.isBlank()) throw IllegalArgumentException("请填写 Umami Website ID")

        val useCloudKey = site.useCloudKeyHeader && site.apiKey.isNotBlank()
        val bearerToken = if (useCloudKey) {
            null
        } else if (site.apiKey.isNotBlank()) {
            site.apiKey.trim()
        } else if (site.username.isNotBlank() && site.password.isNotBlank()) {
            loginUmami(base, site.username.trim(), site.password)
        } else {
            throw IllegalArgumentException("请填写 API Token，或填写用户名和密码")
        }

        fun authGet(path: String): String {
            val reqBuilder = Request.Builder().url("$base$path").get()
            if (useCloudKey) {
                reqBuilder.header("x-umami-api-key", site.apiKey.trim())
            } else if (bearerToken != null) {
                reqBuilder.header("Authorization", "Bearer $bearerToken")
            }
            reqBuilder.header("Accept", "application/json")
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    if (resp.code == 401) umamiTokenCache.remove("$base|${site.username}")
                    throw IllegalStateException("Umami HTTP ${resp.code}: ${body.take(180)}")
                }
                return body
            }
        }

        val endAt = System.currentTimeMillis()
        val startAt = startOfTodayMillis()
        val wid = site.siteId.trim()
        val tz = URLEncoder.encode(TimeZone.getDefault().id, "UTF-8")

        // 1. Real-time active visitors
        val activeJson = JSONObject(authGet("/api/websites/$wid/active"))
        val online = when {
            activeJson.has("visitors") -> activeJson.optInt("visitors", 0)
            activeJson.has("x") -> activeJson.optInt("x", 0)
            else -> activeJson.optInt("count", 0)
        }

        // 2. Today's stats
        val statsBody = authGet("/api/websites/$wid/stats?startAt=$startAt&endAt=$endAt")
        val stats = JSONObject(statsBody)
        val pv = extractUmamiStat(stats, "pageviews")
        val uv = extractUmamiStat(stats, "visitors")
        val visits = extractUmamiStat(stats, "visits")
        val bounces = extractUmamiStat(stats, "bounces")
        val totalTime = extractUmamiStat(stats, "totaltime")
        val denom = if (visits > 0) visits else uv
        val bounceRate = if (denom > 0) (bounces.toDouble() / denom * 100.0).coerceIn(0.0, 100.0) else 0.0
        val avgDuration = if (denom > 0) (totalTime.toDouble() / denom) else 0.0

        // 3. Time series
        val series = mutableListOf<MetricPoint>()
        runCatching {
            val pvJson = JSONObject(
                authGet("/api/websites/$wid/pageviews?startAt=$startAt&endAt=$endAt&unit=hour&timezone=$tz")
            )
            val pvArr = pvJson.optJSONArray("pageviews") ?: JSONArray()
            val sessArr = pvJson.optJSONArray("sessions") ?: JSONArray()
            val sessMap = mutableMapOf<String, Int>()
            for (i in 0 until sessArr.length()) {
                val o = sessArr.getJSONObject(i)
                sessMap[o.optString("x")] = o.optInt("y", 0)
            }
            for (i in 0 until pvArr.length()) {
                val o = pvArr.getJSONObject(i)
                val x = o.optString("x")
                val label = x.substringAfter("T").take(5).ifBlank { x.takeLast(5) }
                val pvCount = o.optInt("y", 0)
                val uvCount = sessMap[x] ?: 0
                series.add(MetricPoint(label = label, online = uvCount, pv = pvCount, uv = uvCount))
            }
        }

        // 4. Breakdowns (best-effort)
        fun loadMetrics(type: String): List<BreakdownItem> = runCatching {
            val arr = JSONArray(authGet("/api/websites/$wid/metrics?startAt=$startAt&endAt=$endAt&type=$type"))
            buildList {
                for (i in 0 until minOf(arr.length(), 8)) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("x").ifBlank { "(直接访问 / 空)" }
                    add(BreakdownItem(name = name, count = o.optLong("y", 0)))
                }
            }
        }.getOrDefault(emptyList())

        val topPages = loadMetrics("url").ifEmpty { loadMetrics("path") }
        val referrers = loadMetrics("referrer")
        val countries = loadMetrics("country")
        val events = loadMetrics("event")

        return SiteSnapshot(
            siteId = site.id,
            online = online,
            pv = pv,
            uv = uv,
            visits = visits,
            bounceRate = bounceRate,
            avgDurationSec = avgDuration,
            series = series,
            topPages = topPages,
            referrers = referrers,
            countries = countries,
            events = events,
            rawPreview = statsBody.take(360)
        )
    }

    private fun extractUmamiStat(stats: JSONObject, key: String): Long {
        val obj = stats.optJSONObject(key)
        return if (obj != null) obj.optLong("value", 0) else stats.optLong(key, 0)
    }

    private fun loginUmami(base: String, user: String, pass: String): String {
        val cacheKey = "$base|$user"
        val cached = umamiTokenCache[cacheKey]
        if (cached != null && System.currentTimeMillis() - cached.second < 6 * 3600_000L) {
            return cached.first
        }
        val payload = JSONObject().apply {
            put("username", user)
            put("password", pass)
        }.toString()
        val req = Request.Builder()
            .url("$base/api/auth/login")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Umami 登录失败 HTTP ${resp.code}: ${body.take(160)}")
            }
            val token = JSONObject(body).optString("token")
            if (token.isBlank()) throw IllegalStateException("Umami 登录响应缺少 token")
            umamiTokenCache[cacheKey] = token to System.currentTimeMillis()
            return token
        }
    }

    // ==================== PLAUSIBLE (Stats API v1) ====================
    private fun fetchPlausible(site: SiteConfig): SiteSnapshot {
        val base = cleanBaseUrl(site.baseUrl.ifBlank { "https://plausible.io" })
        if (site.siteId.isBlank()) throw IllegalArgumentException("请填写 Plausible Site ID（域名）")
        if (site.apiKey.isBlank()) throw IllegalArgumentException("请填写 Plausible API Key")

        val encSite = URLEncoder.encode(site.siteId.trim(), "UTF-8")

        fun authGet(path: String): String {
            val req = Request.Builder()
                .url("$base$path")
                .header("Authorization", "Bearer ${site.apiKey.trim()}")
                .header("Accept", "application/json")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Plausible HTTP ${resp.code}: ${body.take(180)}")
                }
                return body
            }
        }

        // 1. Realtime visitors
        val realtimeRaw = authGet("/api/v1/stats/realtime/visitors?site_id=$encSite").trim()
        val online = realtimeRaw.toIntOrNull()
            ?: runCatching { JSONObject(realtimeRaw).optInt("results", 0) }.getOrDefault(0)

        // 2. Today's aggregate
        val aggBody = authGet(
            "/api/v1/stats/aggregate?site_id=$encSite&period=day&metrics=visitors,pageviews,bounce_rate,visit_duration,visits"
        )
        val agg = JSONObject(aggBody).optJSONObject("results") ?: JSONObject()
        val uv = agg.optJSONObject("visitors")?.optLong("value", 0) ?: 0
        val pv = agg.optJSONObject("pageviews")?.optLong("value", 0) ?: 0
        val visits = agg.optJSONObject("visits")?.optLong("value", 0) ?: uv
        val bounceRate = agg.optJSONObject("bounce_rate")?.optDouble("value", 0.0) ?: 0.0
        val avgDuration = agg.optJSONObject("visit_duration")?.optDouble("value", 0.0) ?: 0.0

        // 3. Time series
        val series = runCatching {
            val arr = JSONObject(
                authGet("/api/v1/stats/timeseries?site_id=$encSite&period=day&metrics=visitors,pageviews")
            ).optJSONArray("results") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val dateStr = o.optString("date")
                    val label = dateStr.substringAfter(" ").take(5).ifBlank { dateStr.takeLast(5) }
                    val v = o.optInt("visitors", 0)
                    val p = o.optInt("pageviews", 0)
                    add(MetricPoint(label = label, online = v, pv = p, uv = v))
                }
            }
        }.getOrDefault(emptyList())

        // 4. Breakdowns
        fun breakdown(property: String, metric: String = "visitors"): List<BreakdownItem> = runCatching {
            val encProp = URLEncoder.encode(property, "UTF-8")
            val arr = JSONObject(
                authGet("/api/v1/stats/breakdown?site_id=$encSite&period=day&property=$encProp&metrics=$metric&limit=8")
            ).optJSONArray("results") ?: JSONArray()
            val key = property.substringAfter(":")
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString(key).ifBlank { "(未知)" }
                    add(BreakdownItem(name = name, count = o.optLong(metric, 0)))
                }
            }
        }.getOrDefault(emptyList())

        return SiteSnapshot(
            siteId = site.id,
            online = online,
            pv = pv,
            uv = uv,
            visits = visits,
            bounceRate = bounceRate,
            avgDurationSec = avgDuration,
            series = series,
            topPages = breakdown("event:page", "visitors"),
            referrers = breakdown("visit:source", "visitors"),
            countries = breakdown("visit:country", "visitors"),
            events = breakdown("event:goal", "visitors"),
            rawPreview = aggBody.take(360)
        )
    }

    // ==================== GOOGLE ANALYTICS 4 (Data API v1beta) ====================
    private fun fetchGa4(site: SiteConfig): SiteSnapshot {
        val propertyId = site.siteId.trim().removePrefix("properties/")
        if (propertyId.isBlank()) throw IllegalArgumentException("请填写 GA4 Property ID（数字 ID）")
        if (site.apiKey.isBlank()) throw IllegalArgumentException("请填写 GA4 OAuth2 Access Token")

        val base = cleanBaseUrl(site.baseUrl.ifBlank { "https://analyticsdata.googleapis.com" })

        fun postReport(endpoint: String, body: JSONObject): JSONObject {
            val req = Request.Builder()
                .url("$base/v1beta/properties/$propertyId:$endpoint")
                .header("Authorization", "Bearer ${site.apiKey.trim()}")
                .header("Content-Type", "application/json")
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("GA4 HTTP ${resp.code}: ${text.take(200)}")
                }
                return JSONObject(text)
            }
        }

        // 1. Realtime active users
        val rtReq = JSONObject().apply {
            put("metrics", JSONArray().put(JSONObject().put("name", "activeUsers")))
        }
        val rtRes = postReport("runRealtimeReport", rtReq)
        val online = rtRes.optJSONArray("rows")
            ?.optJSONObject(0)
            ?.optJSONArray("metricValues")
            ?.optJSONObject(0)
            ?.optString("value")
            ?.toIntOrNull() ?: 0

        // 2. Today's summary
        val today = dateFmt.format(Date())
        val summaryReq = JSONObject().apply {
            put("dateRanges", JSONArray().put(JSONObject().put("startDate", today).put("endDate", today)))
            put(
                "metrics", JSONArray()
                    .put(JSONObject().put("name", "screenPageViews"))
                    .put(JSONObject().put("name", "activeUsers"))
                    .put(JSONObject().put("name", "sessions"))
                    .put(JSONObject().put("name", "bounceRate"))
                    .put(JSONObject().put("name", "averageSessionDuration"))
            )
        }
        val summaryRes = postReport("runReport", summaryReq)
        val mv = summaryRes.optJSONArray("rows")?.optJSONObject(0)?.optJSONArray("metricValues")
        val pv = mv?.optJSONObject(0)?.optString("value")?.toDoubleOrNull()?.toLong() ?: 0L
        val uv = mv?.optJSONObject(1)?.optString("value")?.toDoubleOrNull()?.toLong() ?: 0L
        val visits = mv?.optJSONObject(2)?.optString("value")?.toDoubleOrNull()?.toLong() ?: uv
        val bounceRate = (mv?.optJSONObject(3)?.optString("value")?.toDoubleOrNull() ?: 0.0) * 100.0
        val avgDuration = mv?.optJSONObject(4)?.optString("value")?.toDoubleOrNull() ?: 0.0

        // 3. Realtime minute trend (last 29 minutes)
        val series = runCatching {
            val trendReq = JSONObject().apply {
                put("dimensions", JSONArray().put(JSONObject().put("name", "minutesAgo")))
                put("metrics", JSONArray().put(JSONObject().put("name", "activeUsers")))
                put("limit", 24)
            }
            val rows = postReport("runRealtimeReport", trendReq).optJSONArray("rows") ?: JSONArray()
            buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val mins = row.optJSONArray("dimensionValues")?.optJSONObject(0)?.optString("value")?.toIntOrNull() ?: 0
                    val users = row.optJSONArray("metricValues")?.optJSONObject(0)?.optString("value")?.toIntOrNull() ?: 0
                    add(mins to users)
                }
            }.sortedByDescending { it.first }.map { (mins, users) ->
                MetricPoint(label = "-${mins}m", online = users, pv = users, uv = users)
            }
        }.getOrDefault(emptyList())

        fun rtBreakdown(dimension: String, metric: String = "activeUsers"): List<BreakdownItem> = runCatching {
            val req = JSONObject().apply {
                put("dimensions", JSONArray().put(JSONObject().put("name", dimension)))
                put("metrics", JSONArray().put(JSONObject().put("name", metric)))
                put("limit", 8)
            }
            val rows = postReport("runRealtimeReport", req).optJSONArray("rows") ?: JSONArray()
            buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val name = row.optJSONArray("dimensionValues")?.optJSONObject(0)?.optString("value").orEmpty()
                        .ifBlank { "(未知)" }
                    val count = row.optJSONArray("metricValues")?.optJSONObject(0)?.optString("value")
                        ?.toDoubleOrNull()?.toLong() ?: 0L
                    add(BreakdownItem(name = name, count = count))
                }
            }
        }.getOrDefault(emptyList())

        return SiteSnapshot(
            siteId = site.id,
            online = online,
            pv = pv,
            uv = uv,
            visits = visits,
            bounceRate = bounceRate,
            avgDurationSec = avgDuration,
            series = series,
            topPages = rtBreakdown("unifiedScreenName"),
            countries = rtBreakdown("country"),
            events = rtBreakdown("eventName", "eventCount"),
            referrers = emptyList(),
            rawPreview = rtRes.toString().take(360)
        )
    }

    // ==================== CUSTOM JSON API ====================
    private fun fetchCustomJson(site: SiteConfig): SiteSnapshot {
        val url = site.baseUrl.trim()
        if (url.isBlank()) throw IllegalArgumentException("请填写自定义 JSON 接口地址")

        val reqBuilder = Request.Builder().url(url).get().header("Accept", "application/json")
        if (site.apiKey.isNotBlank()) {
            val value = if (site.apiKey.trim().startsWith("Bearer ", ignoreCase = true)) {
                site.apiKey.trim()
            } else {
                "Bearer ${site.apiKey.trim()}"
            }
            reqBuilder.header("Authorization", value)
        }
        // Parse custom headers (one per line: Key: Value)
        site.customHeadersRaw.lines().forEach { line ->
            val idx = line.indexOf(':')
            if (idx > 0) {
                val k = line.substring(0, idx).trim()
                val v = line.substring(idx + 1).trim()
                if (k.isNotBlank() && v.isNotBlank()) {
                    reqBuilder.header(k, v)
                }
            }
        }

        val body = httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}: ${text.take(180)}")
            }
            text
        }
        val root = JSONObject(body)
        val fm = site.fieldMap

        val online = readNumber(root, fm.online, listOf("online", "active", "activeUsers", "realtime", "visitors_online", "data.online")).roundToInt()
        val pv = readNumber(root, fm.pv, listOf("pv", "pageviews", "page_views", "today_pv", "data.pv")).toLong()
        val uv = readNumber(root, fm.uv, listOf("uv", "visitors", "unique_visitors", "today_uv", "data.uv")).toLong()
        val bounceRate = readNumber(root, fm.bounceRate, listOf("bounceRate", "bounce_rate", "data.bounceRate"))
        val avgDuration = readNumber(root, fm.avgDuration, listOf("avgDuration", "avg_duration", "visit_duration", "data.avgDuration"))

        val seriesArr = readArray(root, fm.series)
        val series = buildList {
            for (i in 0 until seriesArr.length()) {
                val item = seriesArr.opt(i)
                when (item) {
                    is JSONObject -> {
                        val label = item.optString("label")
                            .ifBlank { item.optString("time") }
                            .ifBlank { item.optString("x") }
                            .ifBlank { "${i + 1}" }
                        val o = item.optInt("online", item.optInt("value", item.optInt("y", item.optInt("uv", 0))))
                        val p = item.optInt("pv", item.optInt("pageviews", o))
                        val u = item.optInt("uv", item.optInt("visitors", o))
                        add(MetricPoint(label = label, online = o, pv = p, uv = u))
                    }
                    is Number -> {
                        val v = item.toInt()
                        add(MetricPoint(label = "${i + 1}", online = v, pv = v, uv = v))
                    }
                }
            }
        }.ifEmpty {
            listOf(MetricPoint(label = timeFmt.format(Date()), online = online, pv = pv.toInt(), uv = uv.toInt()))
        }

        return SiteSnapshot(
            siteId = site.id,
            online = online,
            pv = pv,
            uv = uv,
            visits = uv,
            bounceRate = if (bounceRate in 0.0..1.0 && bounceRate > 0.0) bounceRate * 100.0 else bounceRate,
            avgDurationSec = avgDuration,
            series = series,
            topPages = readBreakdown(root, fm.topPages),
            referrers = readBreakdown(root, fm.referrers),
            countries = readBreakdown(root, fm.countries),
            events = readBreakdown(root, fm.events),
            rawPreview = body.take(400)
        )
    }

    private fun readByPath(root: JSONObject, path: String): Any? {
        if (path.isBlank()) return null
        var cur: Any? = root
        for (part in path.trim().split(".")) {
            cur = when (cur) {
                is JSONObject -> if (cur.has(part)) cur.opt(part) else return null
                is JSONArray -> part.toIntOrNull()?.let { cur.opt(it) } ?: return null
                else -> return null
            }
        }
        return cur
    }

    private fun readNumber(root: JSONObject, primaryPath: String, fallbacks: List<String>): Double {
        val candidates = listOf(primaryPath) + fallbacks
        for (path in candidates) {
            val v = readByPath(root, path) ?: continue
            when (v) {
                is Number -> return v.toDouble()
                is String -> v.toDoubleOrNull()?.let { return it }
            }
        }
        return 0.0
    }

    private fun readArray(root: JSONObject, path: String): JSONArray {
        val v = readByPath(root, path)
        return v as? JSONArray ?: JSONArray()
    }

    private fun readBreakdown(root: JSONObject, path: String): List<BreakdownItem> {
        val arr = readArray(root, path)
        return buildList {
            for (i in 0 until minOf(arr.length(), 10)) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name")
                    .ifBlank { o.optString("path") }
                    .ifBlank { o.optString("url") }
                    .ifBlank { o.optString("source") }
                    .ifBlank { o.optString("event") }
                    .ifBlank { o.optString("x") }
                    .ifBlank { "(未知)" }
                val count = o.optLong(
                    "count",
                    o.optLong("value", o.optLong("pv", o.optLong("uv", o.optLong("y", 0))))
                )
                val extra = o.optString("extra")
                add(BreakdownItem(name = name, count = count, extra = extra))
            }
        }
    }

    private fun cleanBaseUrl(raw: String): String = raw.trim().trimEnd('/')

    private fun startOfTodayMillis(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
