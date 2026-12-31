package com.sitepulse.monitor.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.random.Random

/**
 * Generates realistic live-streaming website traffic metrics for demo sites,
 * and allows simulating traffic spikes/drops to test alert rules end-to-end.
 */
object DemoDataEngine {
    private data class DemoState(
        var online: Int = 128,
        var pv: Long = 18_420,
        var uv: Long = 6_318,
        var visits: Long = 8_940,
        var bounceRate: Double = 38.4,
        var avgDurationSec: Double = 164.0,
        val series: MutableList<MetricPoint> = mutableListOf(),
        var spikeCountdown: Int = 0
    )

    private val states = ConcurrentHashMap<String, DemoState>()
    private val fmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    fun triggerSpike(siteId: String) {
        val state = getOrCreate(siteId)
        state.online = Random.nextInt(260, 340)
        state.spikeCountdown = 3
    }

    fun triggerDrop(siteId: String) {
        val state = getOrCreate(siteId)
        state.online = Random.nextInt(2, 7)
        state.spikeCountdown = 2
    }

    fun nextSnapshot(site: SiteConfig): SiteSnapshot {
        val state = getOrCreate(site.id)
        val prevOnline = state.online
        val delta = if (state.spikeCountdown > 0) {
            state.spikeCountdown--
            Random.nextInt(-8, 12)
        } else {
            // Pull gently back toward baseline ~120-165
            val drift = (140 - state.online) / 8
            drift + Random.nextInt(-14, 17)
        }
        state.online = (state.online + delta).coerceIn(2, 420)
        val newPv = Random.nextInt(max(6, state.online / 6), max(12, state.online / 2)).toLong()
        val newUv = max(1L, (newPv * Random.nextDouble(0.28, 0.45)).toLong())
        state.pv += newPv
        state.uv += newUv
        state.visits += max(1L, (newUv * 1.2).toLong())
        state.bounceRate = (state.bounceRate + Random.nextDouble(-0.6, 0.6)).coerceIn(22.0, 68.0)
        state.avgDurationSec = (state.avgDurationSec + Random.nextDouble(-4.0, 5.0)).coerceIn(85.0, 320.0)

        val now = System.currentTimeMillis()
        state.series.add(
            MetricPoint(
                label = fmt.format(Date(now)),
                online = state.online,
                pv = (newPv * 3).toInt(),
                uv = (newUv * 3).toInt(),
                timestamp = now
            )
        )
        while (state.series.size > 24) {
            state.series.removeAt(0)
        }

        val scale = state.pv.toDouble() / 18420.0
        return SiteSnapshot(
            siteId = site.id,
            timestamp = now,
            online = state.online,
            onlineDelta = state.online - prevOnline,
            pv = state.pv,
            uv = state.uv,
            visits = state.visits,
            bounceRate = state.bounceRate,
            avgDurationSec = state.avgDurationSec,
            latencyMs = Random.nextLong(38, 118),
            series = state.series.toList(),
            topPages = listOf(
                BreakdownItem("/", (4820 * scale).toLong(), "首页"),
                BreakdownItem("/products/pro-plan", (3210 * scale).toLong(), "产品"),
                BreakdownItem("/pricing", (2480 * scale).toLong(), "定价"),
                BreakdownItem("/docs/quickstart", (1930 * scale).toLong(), "文档"),
                BreakdownItem("/blog/realtime-metrics", (1410 * scale).toLong(), "博客"),
                BreakdownItem("/checkout", (920 * scale).toLong(), "结算")
            ),
            referrers = listOf(
                BreakdownItem("直接访问", (3120 * scale).toLong()),
                BreakdownItem("百度搜索", (2140 * scale).toLong()),
                BreakdownItem("谷歌搜索", (1280 * scale).toLong()),
                BreakdownItem("微信公众号", (980 * scale).toLong()),
                BreakdownItem("知乎专栏", (610 * scale).toLong()),
                BreakdownItem("必应搜索", (430 * scale).toLong())
            ),
            countries = listOf(
                BreakdownItem("中国大陆", (3420 * scale).toLong()),
                BreakdownItem("日本", (1180 * scale).toLong()),
                BreakdownItem("美国", (940 * scale).toLong()),
                BreakdownItem("新加坡", (460 * scale).toLong()),
                BreakdownItem("德国", (210 * scale).toLong())
            ),
            events = listOf(
                BreakdownItem("点击注册按钮", (842 * scale).toLong(), "转化"),
                BreakdownItem("切换年付套餐", (615 * scale).toLong(), "定价"),
                BreakdownItem("复制接入代码", (488 * scale).toLong(), "互动"),
                BreakdownItem("发起结算订单", (264 * scale).toLong(), "漏斗"),
                BreakdownItem("完成支付成交", (118 * scale).toLong(), "营收")
            ),
            rawPreview = """{"mode":"demo","online":${state.online},"pv":${state.pv},"uv":${state.uv}}""",
            isDemo = true
        )
    }

    private fun getOrCreate(siteId: String): DemoState = states.getOrPut(siteId) {
        val now = System.currentTimeMillis()
        val initial = DemoState()
        var current = 96
        for (i in 19 downTo 1) {
            current = (current + Random.nextInt(-12, 16)).coerceIn(65, 190)
            val ts = now - i * 10_000L
            initial.series.add(
                MetricPoint(
                    label = fmt.format(Date(ts)),
                    online = current,
                    pv = current * 2 + Random.nextInt(10, 40),
                    uv = (current * 0.72).toInt() + Random.nextInt(4, 15),
                    timestamp = ts
                )
            )
        }
        initial.online = current
        initial
    }
}
