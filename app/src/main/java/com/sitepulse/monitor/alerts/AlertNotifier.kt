package com.sitepulse.monitor.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sitepulse.monitor.data.AlertChannel
import com.sitepulse.monitor.data.AlertChannelType
import com.sitepulse.monitor.data.AlertMetricType
import com.sitepulse.monitor.data.AlertRecord
import com.sitepulse.monitor.data.AlertRule
import com.sitepulse.monitor.data.PushResult
import com.sitepulse.monitor.data.SiteConfig
import com.sitepulse.monitor.data.SiteSnapshot
import com.sitepulse.monitor.net.AnalyticsClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object AlertNotifier {
    const val NOTIFICATION_CHANNEL_ID = "sitepulse_alerts"
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "站脉异常告警",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "网站流量突增、骤降或接口失联时发送通知"
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showLocalNotification(context: Context, title: String, content: String, id: Int) {
        if (!hasNotificationPermission(context)) return
        ensureNotificationChannel(context)
        val notification = NotificationCompat.Builder(context, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(content)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(id, notification)
        }
    }

    data class EvaluationOutcome(
        val updatedRules: List<AlertRule>,
        val newRecords: List<AlertRecord>
    )

    suspend fun evaluateRules(
        context: Context,
        site: SiteConfig,
        snapshot: SiteSnapshot,
        previousOnline: Int?,
        rules: List<AlertRule>,
        channels: List<AlertChannel>
    ): EvaluationOutcome {
        val now = System.currentTimeMillis()
        val updated = rules.toMutableList()
        val records = mutableListOf<AlertRecord>()

        for (i in updated.indices) {
            val rule = updated[i]
            if (!rule.enabled) continue
            if (rule.siteId != "*" && rule.siteId != site.id) continue
            val cooldownMs = rule.cooldownMinutes.coerceAtLeast(1) * 60_000L
            if (rule.lastTriggeredAt > 0 && now - rule.lastTriggeredAt < cooldownMs) continue

            val message: String? = when (rule.metric) {
                AlertMetricType.API_ERROR -> {
                    if (!snapshot.isSuccess) {
                        "站点「${site.name}」接口请求异常：${snapshot.errorMessage}"
                    } else null
                }
                AlertMetricType.ONLINE_ABOVE -> {
                    if (snapshot.isSuccess && snapshot.online > rule.threshold) {
                        "站点「${site.name}」实时在线 ${snapshot.online} 人，超过阈值 ${rule.threshold} 人（今日 PV ${snapshot.pv} / UV ${snapshot.uv}）"
                    } else null
                }
                AlertMetricType.ONLINE_BELOW -> {
                    if (snapshot.isSuccess && snapshot.online < rule.threshold) {
                        "站点「${site.name}」实时在线仅 ${snapshot.online} 人，低于阈值 ${rule.threshold} 人"
                    } else null
                }
                AlertMetricType.SPIKE_PERCENT -> {
                    if (snapshot.isSuccess && previousOnline != null && previousOnline >= 5) {
                        val pct = ((snapshot.online - previousOnline).toDouble() / previousOnline * 100.0)
                        if (pct >= rule.threshold) {
                            "站点「${site.name}」在线人数环比突增 ${"%.1f".format(pct)}%（${previousOnline} → ${snapshot.online}）"
                        } else null
                    } else null
                }
            }

            if (message != null) {
                updated[i] = rule.copy(lastTriggeredAt = now)
                val title = "【站脉告警】${rule.name}"
                if (rule.notifyLocal) {
                    showLocalNotification(context, title, message, rule.id.hashCode())
                }

                val targetChannels = channels.filter { it.enabled && (rule.channelIds.isEmpty() || it.id in rule.channelIds) }
                val pushResults = targetChannels.map { ch ->
                    pushToChannel(ch, title, message, site.name, rule.metric.severity, now)
                }

                val summaryParts = mutableListOf<String>()
                if (rule.notifyLocal) summaryParts.add("本地通知")
                pushResults.forEach { pr ->
                    summaryParts.add(if (pr.success) "${pr.channelName}(成功)" else "${pr.channelName}(失败)")
                }
                val anyFail = pushResults.any { !it.success }
                val errDetail = pushResults.filter { !it.success }.joinToString("; ") { "${it.channelName}: ${it.detail}" }

                records.add(
                    AlertRecord(
                        timestamp = now,
                        ruleId = rule.id,
                        ruleName = rule.name,
                        siteName = site.name,
                        severity = rule.metric.severity,
                        message = message,
                        channelSummary = summaryParts.joinToString(" · ").ifBlank { "仅记录" },
                        success = !anyFail,
                        errorDetail = errDetail
                    )
                )
            }
        }
        return EvaluationOutcome(updated, records)
    }

    suspend fun pushToChannel(
        channel: AlertChannel,
        title: String,
        content: String,
        siteName: String,
        severity: String,
        timestampMs: Long = System.currentTimeMillis()
    ): PushResult = withContext(Dispatchers.IO) {
        val url = channel.webhookUrl.trim()
        if (url.isBlank()) {
            return@withContext PushResult(channel.name, false, 0, "Webhook 地址为空")
        }
        val tsStr = dateFmt.format(Date(timestampMs))
        try {
            val (finalUrl, bodyJson) = when (channel.type) {
                AlertChannelType.DINGTALK -> buildDingTalk(url, channel.secret, title, content, siteName, tsStr)
                AlertChannelType.FEISHU -> buildFeishu(url, channel.secret, title, content, siteName, severity, tsStr)
                AlertChannelType.WECOM -> url to buildWeCom(title, content, siteName, tsStr)
                AlertChannelType.WEBHOOK -> url to buildGenericWebhook(title, content, siteName, severity, tsStr, timestampMs)
            }

            val reqBuilder = Request.Builder()
                .url(finalUrl)
                .post(bodyJson.toString().toRequestBody(jsonMedia))
                .header("Content-Type", "application/json")

            if (channel.type == AlertChannelType.WEBHOOK &&
                channel.customHeaderKey.isNotBlank() &&
                channel.customHeaderValue.isNotBlank()
            ) {
                reqBuilder.header(channel.customHeaderKey.trim(), channel.customHeaderValue.trim())
            }

            AnalyticsClient.httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val respBody = resp.body?.string().orEmpty()
                val ok = resp.isSuccessful && !isBotBizError(channel.type, respBody)
                PushResult(
                    channelName = channel.name,
                    success = ok,
                    statusCode = resp.code,
                    detail = if (ok) "HTTP ${resp.code} 推送成功" else "HTTP ${resp.code}: ${respBody.take(160)}"
                )
            }
        } catch (e: Exception) {
            PushResult(channel.name, false, 0, e.message ?: "推送异常")
        }
    }

    private fun buildDingTalk(
        baseUrl: String,
        secret: String,
        title: String,
        content: String,
        siteName: String,
        tsStr: String
    ): Pair<String, JSONObject> {
        val url = if (secret.isNotBlank()) {
            val ts = System.currentTimeMillis()
            val sign = URLEncoder.encode(hmacSha256Base64("$ts\n${secret.trim()}", secret.trim()), "UTF-8")
            val sep = if (baseUrl.contains("?")) "&" else "?"
            "$baseUrl${sep}timestamp=$ts&sign=$sign"
        } else baseUrl

        val markdownText = """
            |### $title
            |
            |> **站点：** $siteName
            |> **时间：** $tsStr
            |
            |$content
        """.trimMargin()

        val body = JSONObject().apply {
            put("msgtype", "markdown")
            put("markdown", JSONObject().apply {
                put("title", title)
                put("text", markdownText)
            })
        }
        return url to body
    }

    private fun buildFeishu(
        baseUrl: String,
        secret: String,
        title: String,
        content: String,
        siteName: String,
        severity: String,
        tsStr: String
    ): Pair<String, JSONObject> {
        val body = JSONObject()
        if (secret.isNotBlank()) {
            val tsSec = (System.currentTimeMillis() / 1000L).toString()
            // Feishu signs with key = "$timestamp\n$secret" and empty message
            val sign = hmacSha256Base64("", "$tsSec\n${secret.trim()}")
            body.put("timestamp", tsSec)
            body.put("sign", sign)
        }
        val headerColor = if (severity == "critical") "red" else if (severity == "warning") "orange" else "green"
        body.put("msg_type", "interactive")
        body.put(
            "card",
            JSONObject().apply {
                put("header", JSONObject().apply {
                    put("template", headerColor)
                    put("title", JSONObject().put("tag", "plain_text").put("content", title))
                })
                put("elements", org.json.JSONArray().put(
                    JSONObject().apply {
                        put("tag", "markdown")
                        put("content", "**站点：** $siteName\n**时间：** $tsStr\n\n$content")
                    }
                ))
            }
        )
        return baseUrl to body
    }

    private fun buildWeCom(
        title: String,
        content: String,
        siteName: String,
        tsStr: String
    ): JSONObject {
        val md = """
            |### $title
            |> 站点：<font color="info">$siteName</font>
            |> 时间：$tsStr
            |
            |$content
        """.trimMargin()
        return JSONObject().apply {
            put("msgtype", "markdown")
            put("markdown", JSONObject().put("content", md))
        }
    }

    private fun buildGenericWebhook(
        title: String,
        content: String,
        siteName: String,
        severity: String,
        tsStr: String,
        tsMs: Long
    ): JSONObject = JSONObject().apply {
        put("event", "sitepulse_alert")
        put("title", title)
        put("message", content)
        put("site", siteName)
        put("severity", severity)
        put("time", tsStr)
        put("timestamp", tsMs)
    }

    private fun isBotBizError(type: AlertChannelType, body: String): Boolean {
        if (body.isBlank()) return false
        return runCatching {
            val o = JSONObject(body)
            when (type) {
                AlertChannelType.DINGTALK, AlertChannelType.WECOM -> o.has("errcode") && o.optInt("errcode", 0) != 0
                AlertChannelType.FEISHU -> {
                    (o.has("code") && o.optInt("code", 0) != 0) ||
                        (o.has("StatusCode") && o.optInt("StatusCode", 0) != 0)
                }
                AlertChannelType.WEBHOOK -> false
            }
        }.getOrDefault(false)
    }

    private fun hmacSha256Base64(data: String, key: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(data.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest, Base64.NO_WRAP)
    }
}
