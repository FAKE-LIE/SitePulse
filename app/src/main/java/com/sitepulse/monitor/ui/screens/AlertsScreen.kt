package com.sitepulse.monitor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sitepulse.monitor.data.AlertChannel
import com.sitepulse.monitor.data.AlertChannelType
import com.sitepulse.monitor.data.AlertMetricType
import com.sitepulse.monitor.data.AlertRule
import com.sitepulse.monitor.data.PushResult
import com.sitepulse.monitor.ui.MainUiState
import com.sitepulse.monitor.ui.components.Formatters
import com.sitepulse.monitor.ui.theme.AmberWarn
import com.sitepulse.monitor.ui.theme.CoralError
import com.sitepulse.monitor.ui.theme.CyanAccent
import com.sitepulse.monitor.ui.theme.Emerald
import kotlinx.coroutines.launch

@Composable
fun AlertsScreen(
    state: MainUiState,
    onSaveRule: (AlertRule) -> Unit,
    onDeleteRule: (String) -> Unit,
    onSaveChannel: (AlertChannel) -> Unit,
    onDeleteChannel: (String) -> Unit,
    onTestChannel: suspend (AlertChannel) -> PushResult,
    onClearRecords: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var subTab by remember { mutableIntStateOf(0) } // 0: 规则, 1: 通道, 2: 记录
    var editingRule by remember { mutableStateOf<AlertRule?>(null) }
    var showRuleDialog by remember { mutableStateOf(false) }
    var editingChannel by remember { mutableStateOf<AlertChannel?>(null) }
    var showChannelDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            if (subTab == 0 || subTab == 1) {
                FloatingActionButton(
                    onClick = {
                        if (subTab == 0) {
                            editingRule = null
                            showRuleDialog = true
                        } else {
                            editingChannel = null
                            showChannelDialog = true
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "新增")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("异常告警与推送", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "支持钉钉、飞书、企业微信、通用推送与手机本地通知",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            TabRow(selectedTabIndex = subTab) {
                Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("告警规则 (${state.rules.size})") })
                Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("推送通道 (${state.channels.size})") })
                Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("历史记录 (${state.records.size})") })
            }

            when (subTab) {
                0 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.rules.isEmpty()) {
                        item { EmptyHint("暂无告警规则，点击右下角「+」添加") }
                    }
                    items(state.rules, key = { it.id }) { rule ->
                        val scopeName = if (rule.siteId == "*") "全部站点"
                        else state.sites.find { it.id == rule.siteId }?.name ?: "已删除站点"
                        val severityColor = if (rule.metric.severity == "critical") CoralError else AmberWarn
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(4.dp)
                                                .height(20.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (rule.enabled) severityColor else MaterialTheme.colorScheme.outline)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(rule.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                                    }
                                    Switch(
                                        checked = rule.enabled,
                                        onCheckedChange = { onSaveRule(rule.copy(enabled = it)) }
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                val condText = if (rule.metric == AlertMetricType.API_ERROR) {
                                    "当接口请求失败或失联时触发"
                                } else {
                                    "${rule.metric.label} ${rule.threshold}${rule.metric.unit} 时触发"
                                }
                                Text(condText, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "范围：$scopeName · 冷却：${rule.cooldownMinutes} 分钟 · ${
                                        if (rule.channelIds.isEmpty()) "全部启用通道" else "指定 ${rule.channelIds.size} 个通道"
                                    }",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = {
                                        editingRule = rule
                                        showRuleDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("编辑", fontSize = 12.sp)
                                    }
                                    TextButton(onClick = { onDeleteRule(rule.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = CoralError, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("删除", color = CoralError, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(68.dp)) }
                }

                1 -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.channels.isEmpty()) {
                        item {
                            EmptyHint("还没有配置钉钉、飞书、企业微信或通用推送通道。\n点击右下角「+」添加后可一键测试发送。")
                        }
                    }
                    items(state.channels, key = { it.id }) { ch ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(ch.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = ch.type.label,
                                            fontSize = 10.sp,
                                            color = CyanAccent,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(CyanAccent.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                    Switch(
                                        checked = ch.enabled,
                                        onCheckedChange = { onSaveChannel(ch.copy(enabled = it)) }
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = ch.webhookUrl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                val res = onTestChannel(ch)
                                                onShowToast(if (res.success) "「${ch.name}」测试发送成功" else "发送失败：${res.detail}")
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("发送测试", fontSize = 12.sp)
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingChannel = ch
                                            showChannelDialog = true
                                        }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDeleteChannel(ch.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = CoralError, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(68.dp)) }
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (state.records.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(onClick = onClearRecords) {
                                    Text("清空记录", color = CoralError, fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        item { EmptyHint("暂无告警触发记录。\n可在总览页演示模式下点击「模拟流量突增」立即体验。") }
                    }

                    items(state.records, key = { it.id }) { rec ->
                        val color = if (rec.severity == "critical") CoralError else AmberWarn
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.NotificationsActive,
                                            contentDescription = null,
                                            tint = color,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(rec.ruleName, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                                    }
                                    Text(
                                        text = if (rec.success) "已送达" else "部分失败",
                                        fontSize = 11.sp,
                                        color = if (rec.success) Emerald else CoralError
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(rec.message, style = MaterialTheme.typography.bodySmall)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${Formatters.dateTime(rec.timestamp)} · ${rec.channelSummary}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (rec.errorDetail.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "错误详情：${rec.errorDetail}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = CoralError
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRuleDialog) {
        RuleEditorDialog(
            initial = editingRule,
            state = state,
            onDismiss = { showRuleDialog = false },
            onSave = {
                onSaveRule(it)
                showRuleDialog = false
            }
        )
    }

    if (showChannelDialog) {
        ChannelEditorDialog(
            initial = editingChannel,
            onDismiss = { showChannelDialog = false },
            onSave = {
                onSaveChannel(it)
                showChannelDialog = false
            },
            onTest = onTestChannel
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun RuleEditorDialog(
    initial: AlertRule?,
    state: MainUiState,
    onDismiss: () -> Unit,
    onSave: (AlertRule) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var siteId by remember { mutableStateOf(initial?.siteId ?: "*") }
    var metric by remember { mutableStateOf(initial?.metric ?: AlertMetricType.ONLINE_ABOVE) }
    var thresholdText by remember { mutableStateOf((initial?.threshold ?: 200).toString()) }
    var cooldownText by remember { mutableStateOf((initial?.cooldownMinutes ?: 10).toString()) }
    var notifyLocal by remember { mutableStateOf(initial?.notifyLocal ?: true) }
    val selectedChannels = remember {
        mutableStateListOf<String>().apply { addAll(initial?.channelIds.orEmpty()) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增告警规则" else "编辑告警规则", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("规则名称") },
                    placeholder = { Text("例如：主站流量突增") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("监测范围", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = siteId == "*",
                        onClick = { siteId = "*" },
                        label = { Text("全部站点", fontSize = 12.sp) }
                    )
                    state.sites.forEach { s ->
                        FilterChip(
                            selected = siteId == s.id,
                            onClick = { siteId = s.id },
                            label = { Text(s.name, fontSize = 12.sp) }
                        )
                    }
                }

                Text("触发条件", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlertMetricType.entries.forEach { m ->
                        FilterChip(
                            selected = metric == m,
                            onClick = { metric = m },
                            label = { Text(m.label, fontSize = 12.sp) }
                        )
                    }
                }

                if (metric != AlertMetricType.API_ERROR) {
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it.filter { c -> c.isDigit() } },
                        label = { Text("阈值（${metric.unit}）") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = cooldownText,
                    onValueChange = { cooldownText = it.filter { c -> c.isDigit() } },
                    label = { Text("冷却时间（分钟，避免重复刷屏）") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("同时发送手机本地通知", style = MaterialTheme.typography.bodySmall)
                    Switch(checked = notifyLocal, onCheckedChange = { notifyLocal = it })
                }

                if (state.channels.isNotEmpty()) {
                    Text("绑定推送通道（不勾选则默认推送全部启用通道）", style = MaterialTheme.typography.labelSmall)
                    state.channels.forEach { ch ->
                        val checked = ch.id in selectedChannels
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    if (it) selectedChannels.add(ch.id) else selectedChannels.remove(ch.id)
                                }
                            )
                            Text("${ch.name}（${ch.type.label}）", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    AlertRule(
                        id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                        name = name.trim().ifBlank { metric.label },
                        siteId = siteId,
                        metric = metric,
                        threshold = thresholdText.toIntOrNull() ?: 100,
                        cooldownMinutes = (cooldownText.toIntOrNull() ?: 10).coerceAtLeast(1),
                        channelIds = selectedChannels.toList(),
                        notifyLocal = notifyLocal,
                        enabled = initial?.enabled ?: true,
                        lastTriggeredAt = initial?.lastTriggeredAt ?: 0L
                    )
                )
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun ChannelEditorDialog(
    initial: AlertChannel?,
    onDismiss: () -> Unit,
    onSave: (AlertChannel) -> Unit,
    onTest: suspend (AlertChannel) -> PushResult
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var type by remember { mutableStateOf(initial?.type ?: AlertChannelType.DINGTALK) }
    var url by remember { mutableStateOf(initial?.webhookUrl.orEmpty()) }
    var secret by remember { mutableStateOf(initial?.secret.orEmpty()) }
    var headerKey by remember { mutableStateOf(initial?.customHeaderKey.orEmpty()) }
    var headerVal by remember { mutableStateOf(initial?.customHeaderValue.orEmpty()) }
    var testing by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf<String?>(null) }
    var testOk by remember { mutableStateOf(false) }

    fun buildChannel() = AlertChannel(
        id = initial?.id ?: java.util.UUID.randomUUID().toString(),
        name = name.trim().ifBlank { type.label },
        type = type,
        webhookUrl = url.trim(),
        secret = secret.trim(),
        customHeaderKey = headerKey.trim(),
        customHeaderValue = headerVal.trim(),
        enabled = initial?.enabled ?: true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "新增推送通道" else "编辑推送通道", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AlertChannelType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label, fontSize = 12.sp) }
                        )
                    }
                }
                Text(
                    type.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("通道名称") },
                    placeholder = { Text("例如：运维告警群") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Webhook 回调地址") },
                    placeholder = { Text("https://...") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == AlertChannelType.DINGTALK || type == AlertChannelType.FEISHU) {
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text("签名密钥（选填）") },
                        placeholder = { Text(if (type == AlertChannelType.DINGTALK) "SEC..." else "飞书签名校验密钥") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (type == AlertChannelType.WEBHOOK) {
                    OutlinedTextField(
                        value = headerKey,
                        onValueChange = { headerKey = it },
                        label = { Text("自定义请求头名称（选填）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = headerVal,
                        onValueChange = { headerVal = it },
                        label = { Text("自定义请求头内容（选填）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedButton(
                    onClick = {
                        testing = true
                        testMsg = null
                        scope.launch {
                            val res = onTest(buildChannel())
                            testing = false
                            testOk = res.success
                            testMsg = res.detail
                        }
                    },
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("发送测试消息")
                }
                if (testMsg != null) {
                    Text(
                        testMsg!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (testOk) Emerald else CoralError
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(buildChannel()) }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
