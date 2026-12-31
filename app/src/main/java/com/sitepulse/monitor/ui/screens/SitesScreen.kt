package com.sitepulse.monitor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sitepulse.monitor.data.JsonFieldMap
import com.sitepulse.monitor.data.PlatformType
import com.sitepulse.monitor.data.SiteConfig
import com.sitepulse.monitor.data.SiteSnapshot
import com.sitepulse.monitor.ui.MainUiState
import com.sitepulse.monitor.ui.components.Formatters
import com.sitepulse.monitor.ui.theme.AmberWarn
import com.sitepulse.monitor.ui.theme.CoralError
import com.sitepulse.monitor.ui.theme.CyanAccent
import com.sitepulse.monitor.ui.theme.Emerald
import kotlinx.coroutines.launch

@Composable
fun SitesScreen(
    state: MainUiState,
    onSelectAndOpen: (String) -> Unit,
    onSaveSite: (SiteConfig) -> Unit,
    onDeleteSite: (String) -> Unit,
    onTestConnection: suspend (SiteConfig) -> SiteSnapshot
) {
    var editingSite by remember { mutableStateOf<SiteConfig?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingSite = null
                    showEditor = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "添加站点")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(bottom = 4.dp)) {
                    Text(
                        text = "监测站点管理",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "支持对接 Umami、Plausible、GA4 与任意自定义 JSON 接口",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (state.sites.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Rounded.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("暂未配置任何站点", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "点击右下角「+」添加你的网站统计接口",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            items(state.sites, key = { it.id }) { site ->
                val snap = state.snapshots[site.id]
                val isSelected = site.id == state.selectedSiteId
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surface
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.clickable { onSelectAndOpen(site.id) }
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
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                !site.enabled -> MaterialTheme.colorScheme.outline
                                                snap == null -> AmberWarn
                                                snap.isSuccess -> Emerald
                                                else -> CoralError
                                            }
                                        )
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = site.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = site.platform.badge,
                                    fontSize = 10.sp,
                                    color = CyanAccent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(CyanAccent.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            Row {
                                IconButton(
                                    onClick = {
                                        editingSite = site
                                        showEditor = true
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "编辑", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onDeleteSite(site.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = CoralError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = site.displayUrl.ifBlank { site.baseUrl.ifBlank { "内置演示数据源" } },
                            style = MaterialTheme.typography.bodySmall,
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
                            when {
                                !site.enabled -> Text(
                                    "已暂停监测",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                snap == null -> Text(
                                    "等待首次拉取...",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AmberWarn
                                )
                                snap.isSuccess -> Text(
                                    "在线 ${snap.online} 人 · 浏览量 ${Formatters.compactNumber(snap.pv)} · 访客 ${Formatters.compactNumber(snap.uv)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Emerald
                                )
                                else -> Text(
                                    "异常：${snap.errorMessage}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralError,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(68.dp)) }
        }
    }

    if (showEditor) {
        SiteEditorDialog(
            initial = editingSite,
            onDismiss = { showEditor = false },
            onSave = {
                onSaveSite(it)
                showEditor = false
            },
            onTest = onTestConnection
        )
    }
}

@Composable
private fun SiteEditorDialog(
    initial: SiteConfig?,
    onDismiss: () -> Unit,
    onSave: (SiteConfig) -> Unit,
    onTest: suspend (SiteConfig) -> SiteSnapshot
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var displayUrl by remember { mutableStateOf(initial?.displayUrl.orEmpty()) }
    var platform by remember { mutableStateOf(initial?.platform ?: PlatformType.UMAMI) }
    var baseUrl by remember { mutableStateOf(initial?.baseUrl.orEmpty()) }
    var siteId by remember { mutableStateOf(initial?.siteId.orEmpty()) }
    var apiKey by remember { mutableStateOf(initial?.apiKey.orEmpty()) }
    var username by remember { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember { mutableStateOf(initial?.password.orEmpty()) }
    var useCloudKey by remember { mutableStateOf(initial?.useCloudKeyHeader ?: false) }
    var customHeaders by remember { mutableStateOf(initial?.customHeadersRaw.orEmpty()) }
    var fmOnline by remember { mutableStateOf(initial?.fieldMap?.online ?: "online") }
    var fmPv by remember { mutableStateOf(initial?.fieldMap?.pv ?: "pv") }
    var fmUv by remember { mutableStateOf(initial?.fieldMap?.uv ?: "uv") }
    var fmBounce by remember { mutableStateOf(initial?.fieldMap?.bounceRate ?: "bounceRate") }
    var fmDuration by remember { mutableStateOf(initial?.fieldMap?.avgDuration ?: "avgDuration") }
    var fmSeries by remember { mutableStateOf(initial?.fieldMap?.series ?: "series") }
    var enabled by remember { mutableStateOf(initial?.enabled ?: true) }

    var testing by remember { mutableStateOf(false) }
    var testResultText by remember { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf(false) }

    fun buildConfig(): SiteConfig = SiteConfig(
        id = initial?.id ?: java.util.UUID.randomUUID().toString(),
        name = name.trim().ifBlank { "${platform.label} 站点" },
        displayUrl = displayUrl.trim(),
        platform = platform,
        baseUrl = baseUrl.trim(),
        siteId = siteId.trim(),
        apiKey = apiKey.trim(),
        username = username.trim(),
        password = password,
        useCloudKeyHeader = useCloudKey,
        customHeadersRaw = customHeaders.trim(),
        fieldMap = JsonFieldMap(
            online = fmOnline.trim(),
            pv = fmPv.trim(),
            uv = fmUv.trim(),
            bounceRate = fmBounce.trim(),
            avgDuration = fmDuration.trim(),
            series = fmSeries.trim()
        ),
        enabled = enabled
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加监测站点" else "编辑监测站点", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("选择统计平台", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PlatformType.entries.forEach { p ->
                        FilterChip(
                            selected = platform == p,
                            onClick = {
                                platform = p
                                testResultText = null
                                if (baseUrl.isBlank()) {
                                    baseUrl = when (p) {
                                        PlatformType.PLAUSIBLE -> "https://plausible.io"
                                        PlatformType.GA4 -> "https://analyticsdata.googleapis.com"
                                        else -> ""
                                    }
                                }
                            },
                            label = { Text(p.badge, fontSize = 12.sp) }
                        )
                    }
                }
                Text(
                    text = platform.hint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("站点名称") },
                    placeholder = { Text("例如：我的主站") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = displayUrl,
                    onValueChange = { displayUrl = it },
                    label = { Text("网站域名（展示用）") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (platform != PlatformType.DEMO) {
                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = {
                            Text(
                                when (platform) {
                                    PlatformType.CUSTOM_JSON -> "JSON 接口完整地址"
                                    PlatformType.UMAMI -> "Umami 服务地址"
                                    PlatformType.PLAUSIBLE -> "Plausible 服务地址"
                                    PlatformType.GA4 -> "接口网关地址（默认官方）"
                                    else -> "接口地址"
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                when (platform) {
                                    PlatformType.UMAMI -> "https://analytics.yourdomain.com"
                                    PlatformType.PLAUSIBLE -> "https://plausible.io"
                                    PlatformType.CUSTOM_JSON -> "https://api.example.com/metrics"
                                    else -> "https://analyticsdata.googleapis.com"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (platform == PlatformType.UMAMI || platform == PlatformType.PLAUSIBLE || platform == PlatformType.GA4) {
                    OutlinedTextField(
                        value = siteId,
                        onValueChange = { siteId = it },
                        label = {
                            Text(
                                when (platform) {
                                    PlatformType.UMAMI -> "站点 ID（Website ID）"
                                    PlatformType.PLAUSIBLE -> "站点标识（通常为域名）"
                                    PlatformType.GA4 -> "媒体资源编号（Property ID）"
                                    else -> "站点 ID"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (platform == PlatformType.UMAMI) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("使用 Umami 云端 API 密钥头", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = useCloudKey, onCheckedChange = { useCloudKey = it })
                    }
                }

                if (platform != PlatformType.DEMO) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = {
                            Text(
                                when (platform) {
                                    PlatformType.UMAMI -> if (useCloudKey) "API Key" else "访问令牌 Token（选填）"
                                    PlatformType.PLAUSIBLE -> "API 密钥"
                                    PlatformType.GA4 -> "OAuth2 访问令牌"
                                    PlatformType.CUSTOM_JSON -> "Bearer 令牌（选填）"
                                    else -> "密钥"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (platform == PlatformType.UMAMI && !useCloudKey) {
                    Text(
                        "若未填写令牌，可填写自建 Umami 的管理员账号密码：",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("用户名（选填）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("密码（选填）") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (platform == PlatformType.CUSTOM_JSON) {
                    OutlinedTextField(
                        value = customHeaders,
                        onValueChange = { customHeaders = it },
                        label = { Text("自定义请求头（每行 键: 值）") },
                        placeholder = { Text("X-API-Key: your-key") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("JSON 字段路径映射（支持点号，如 data.online）", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = fmOnline, onValueChange = { fmOnline = it }, label = { Text("在线") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = fmPv, onValueChange = { fmPv = it }, label = { Text("浏览量") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = fmUv, onValueChange = { fmUv = it }, label = { Text("访客数") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = fmBounce, onValueChange = { fmBounce = it }, label = { Text("跳出率") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = fmDuration, onValueChange = { fmDuration = it }, label = { Text("停留时长") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = fmSeries, onValueChange = { fmSeries = it }, label = { Text("趋势数组") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("启用自动监测", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                OutlinedButton(
                    onClick = {
                        testing = true
                        testResultText = null
                        val cfg = buildConfig()
                        scope.launch {
                            val res = onTest(cfg)
                            testing = false
                            testSuccess = res.isSuccess
                            testResultText = if (res.isSuccess) {
                                "连接成功（${res.latencyMs} 毫秒）：在线 ${res.online} 人 · 浏览量 ${res.pv} · 访客 ${res.uv}"
                            } else {
                                "连接失败：${res.errorMessage}"
                            }
                        }
                    },
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (testing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("测试接口连接")
                }

                if (testResultText != null) {
                    Text(
                        text = testResultText!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (testSuccess) Emerald else CoralError
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(buildConfig()) }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
