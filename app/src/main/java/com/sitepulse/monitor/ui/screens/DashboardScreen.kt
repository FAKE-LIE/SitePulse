package com.sitepulse.monitor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sitepulse.monitor.data.PlatformType
import com.sitepulse.monitor.data.SiteConfig
import com.sitepulse.monitor.ui.MainUiState
import com.sitepulse.monitor.ui.components.BreakdownBarList
import com.sitepulse.monitor.ui.components.Formatters
import com.sitepulse.monitor.ui.components.LivePulseBadge
import com.sitepulse.monitor.ui.components.TrafficAreaChart
import com.sitepulse.monitor.ui.theme.AmberWarn
import com.sitepulse.monitor.ui.theme.CoralError
import com.sitepulse.monitor.ui.theme.CyanAccent
import com.sitepulse.monitor.ui.theme.Emerald
import com.sitepulse.monitor.ui.theme.IndigoAccent

@Composable
fun DashboardScreen(
    state: MainUiState,
    onSelectSite: (String) -> Unit,
    onRefresh: () -> Unit,
    onSimulateSpike: () -> Unit,
    onSimulateDrop: () -> Unit,
    onGoToSites: () -> Unit
) {
    val site = state.selectedSite
    val snap = state.currentSnapshot
    var showSiteMenu by remember { mutableStateOf(false) }
    var chartMetricIdx by remember { mutableIntStateOf(0) } // 0: 在线, 1: 浏览量, 2: 访客
    var breakdownTabIdx by remember { mutableIntStateOf(0) } // 0: 页面, 1: 来源, 2: 地域, 3: 埋点

    if (site == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("还没有添加监测站点", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onGoToSites) {
                    Text("前往添加站点")
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 顶部站点切换栏
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.clickable { showSiteMenu = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            snap == null -> AmberWarn
                                            snap.isSuccess -> Emerald
                                            else -> CoralError
                                        }
                                    )
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                Text(
                                    text = site.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${site.platform.label} · ${site.displayUrl.ifBlank { site.baseUrl.ifBlank { "内置数据" } }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "切换站点",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSiteMenu,
                        onDismissRequest = { showSiteMenu = false }
                    ) {
                        state.sites.forEach { item: SiteConfig ->
                            val itemSnap = state.snapshots[item.id]
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(item.name, fontWeight = FontWeight.Medium)
                                            Text(
                                                item.platform.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (itemSnap?.isSuccess == true) {
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                "${itemSnap.online} 人在线",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Emerald
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    showSiteMenu = false
                                    onSelectSite(item.id)
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    IconButton(onClick = onRefresh, enabled = !state.isRefreshing) {
                        if (state.isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "立即刷新")
                        }
                    }
                    Text(
                        text = "${state.countdownSec}秒后刷新",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 错误提示卡片
        if (snap != null && !snap.isSuccess) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = CoralError,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "接口拉取失败",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = snap.errorMessage ?: "未知错误",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }

        // 核心实时在线人数卡片
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "当前实时在线人数",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LivePulseBadge(
                            isLive = snap == null || snap.isSuccess,
                            isDemo = site.platform == PlatformType.DEMO
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = if (snap?.isSuccess == true) "${snap.online}" else "--",
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            lineHeight = 52.sp
                        )
                        Text(
                            text = "人",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        if (snap?.isSuccess == true && snap.onlineDelta != 0) {
                            val up = snap.onlineDelta > 0
                            val c = if (up) Emerald else CoralError
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = if (up) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
                                    contentDescription = null,
                                    tint = c,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = if (up) "+${snap.onlineDelta}" else "${snap.onlineDelta}",
                                    color = c,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "更新于 ${Formatters.time(snap?.timestamp ?: 0L)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "接口耗时 ${snap?.latencyMs ?: 0} 毫秒",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (site.platform == PlatformType.DEMO) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onSimulateSpike,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                Text("模拟流量突增", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = onSimulateDrop,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 6.dp)
                            ) {
                                Text("模拟流量骤降", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // 2x2 今日核心指标网格
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "今日浏览量 (PV)",
                        value = if (snap?.isSuccess == true) Formatters.compactNumber(snap.pv) else "--",
                        subtitle = "累计页面浏览",
                        accent = Emerald,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "今日访客数 (UV)",
                        value = if (snap?.isSuccess == true) Formatters.compactNumber(snap.uv) else "--",
                        subtitle = "独立访问用户",
                        accent = CyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "跳出率",
                        value = if (snap?.isSuccess == true) "${"%.1f".format(snap.bounceRate)}%" else "--",
                        subtitle = "单页即离比例",
                        accent = AmberWarn,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "平均停留时长",
                        value = if (snap?.isSuccess == true) Formatters.duration(snap.avgDurationSec) else "--",
                        subtitle = "单次访问时长",
                        accent = IndigoAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 实时趋势图
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "实时流量趋势",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("在线", "浏览量", "访客").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = chartMetricIdx == idx,
                                    onClick = { chartMetricIdx = idx },
                                    label = { Text(label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    ),
                                    modifier = Modifier.height(28.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val (color, unit, selector) = when (chartMetricIdx) {
                        1 -> Triple(CyanAccent, "次", { p: com.sitepulse.monitor.data.MetricPoint -> p.pv })
                        2 -> Triple(IndigoAccent, "人", { p: com.sitepulse.monitor.data.MetricPoint -> p.uv })
                        else -> Triple(Emerald, "人", { p: com.sitepulse.monitor.data.MetricPoint -> p.online })
                    }
                    TrafficAreaChart(
                        points = snap?.series.orEmpty(),
                        valueSelector = selector,
                        accentColor = color,
                        unitLabel = unit
                    )
                }
            }
        }

        // 维度细分卡片（页面 / 来源 / 地域 / 埋点）
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "访问行为细分",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("热门页面", "来源", "地域", "埋点事件").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = breakdownTabIdx == idx,
                                onClick = { breakdownTabIdx = idx },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                                ),
                                modifier = Modifier.height(30.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    when (breakdownTabIdx) {
                        0 -> BreakdownBarList(snap?.topPages.orEmpty(), Emerald, "暂无热门页面数据")
                        1 -> BreakdownBarList(snap?.referrers.orEmpty(), CyanAccent, "暂无访问来源数据")
                        2 -> BreakdownBarList(snap?.countries.orEmpty(), IndigoAccent, "暂无地域分布数据")
                        else -> BreakdownBarList(snap?.events.orEmpty(), AmberWarn, "暂无自定义埋点事件")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = value,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
    }
}
