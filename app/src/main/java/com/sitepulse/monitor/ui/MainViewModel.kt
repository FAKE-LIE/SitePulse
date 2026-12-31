package com.sitepulse.monitor.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sitepulse.monitor.alerts.AlertNotifier
import com.sitepulse.monitor.alerts.BackgroundCheckWorker
import com.sitepulse.monitor.data.AlertChannel
import com.sitepulse.monitor.data.AlertRecord
import com.sitepulse.monitor.data.AlertRule
import com.sitepulse.monitor.data.AppSettings
import com.sitepulse.monitor.data.AppStorage
import com.sitepulse.monitor.data.DemoDataEngine
import com.sitepulse.monitor.data.PlatformType
import com.sitepulse.monitor.data.PushResult
import com.sitepulse.monitor.data.SiteConfig
import com.sitepulse.monitor.data.SiteSnapshot
import com.sitepulse.monitor.data.ThemeMode
import com.sitepulse.monitor.net.AnalyticsClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val sites: List<SiteConfig> = emptyList(),
    val selectedSiteId: String = "",
    val snapshots: Map<String, SiteSnapshot> = emptyMap(),
    val channels: List<AlertChannel> = emptyList(),
    val rules: List<AlertRule> = emptyList(),
    val records: List<AlertRecord> = emptyList(),
    val settings: AppSettings = AppSettings(),
    val isRefreshing: Boolean = false,
    val countdownSec: Int = 10
) {
    val selectedSite: SiteConfig?
        get() = sites.find { it.id == selectedSiteId } ?: sites.firstOrNull()
    val currentSnapshot: SiteSnapshot?
        get() = selectedSite?.let { snapshots[it.id] }
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val storage = AppStorage(app)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _toast = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toast: SharedFlow<String> = _toast.asSharedFlow()

    private var pollingJob: Job? = null
    private val previousOnlineMap = mutableMapOf<String, Int>()

    init {
        val sites = storage.loadSites()
        val settings = storage.loadSettings()
        val selectedId = sites.find { it.id == settings.selectedSiteId }?.id
            ?: sites.firstOrNull()?.id.orEmpty()
        _uiState.value = MainUiState(
            sites = sites,
            selectedSiteId = selectedId,
            channels = storage.loadChannels(),
            rules = storage.loadRules(),
            records = storage.loadRecords(),
            settings = settings,
            countdownSec = settings.refreshIntervalSec
        )
        startPolling()
    }

    private fun startPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            refreshSelectedAndOverview(silent = false)
            while (true) {
                val interval = _uiState.value.settings.refreshIntervalSec.coerceIn(5, 300)
                for (rem in interval downTo 1) {
                    _uiState.update { it.copy(countdownSec = rem) }
                    delay(1000L)
                }
                refreshSelectedAndOverview(silent = true)
            }
        }
    }

    fun selectSite(siteId: String) {
        val settings = _uiState.value.settings.copy(selectedSiteId = siteId)
        storage.saveSettings(settings)
        _uiState.update { it.copy(selectedSiteId = siteId, settings = settings) }
        viewModelScope.launch { refreshSite(siteId, evaluateAlerts = true) }
    }

    fun manualRefresh() {
        viewModelScope.launch {
            refreshSelectedAndOverview(silent = false)
            _uiState.update { it.copy(countdownSec = it.settings.refreshIntervalSec) }
        }
    }

    private suspend fun refreshSelectedAndOverview(silent: Boolean) {
        if (!silent) _uiState.update { it.copy(isRefreshing = true) }
        val activeSites = _uiState.value.sites.filter { it.enabled }
        val currentId = _uiState.value.selectedSite?.id
        for (site in activeSites) {
            if (site.id == currentId || site.platform != PlatformType.DEMO) {
                refreshSite(site.id, evaluateAlerts = true)
            } else if (!_uiState.value.snapshots.containsKey(site.id)) {
                refreshSite(site.id, evaluateAlerts = false)
            }
        }
        if (!silent) _uiState.update { it.copy(isRefreshing = false) }
    }

    private suspend fun refreshSite(siteId: String, evaluateAlerts: Boolean) {
        val site = _uiState.value.sites.find { it.id == siteId } ?: return
        val prevOnline = previousOnlineMap[siteId]
        val snap = AnalyticsClient.fetchSnapshot(site)
        if (snap.isSuccess) {
            previousOnlineMap[siteId] = snap.online
        }

        _uiState.update { state ->
            state.copy(snapshots = state.snapshots + (siteId to snap))
        }

        if (evaluateAlerts) {
            val outcome = AlertNotifier.evaluateRules(
                context = getApplication(),
                site = site,
                snapshot = snap,
                previousOnline = prevOnline,
                rules = _uiState.value.rules,
                channels = _uiState.value.channels
            )
            if (outcome.newRecords.isNotEmpty()) {
                val mergedRecords = (outcome.newRecords + _uiState.value.records).take(200)
                storage.saveRules(outcome.updatedRules)
                storage.saveRecords(mergedRecords)
                _uiState.update {
                    it.copy(rules = outcome.updatedRules, records = mergedRecords)
                }
                _toast.tryEmit("触发 ${outcome.newRecords.size} 条告警：${outcome.newRecords.first().ruleName}")
            }
        }
    }

    fun simulateSpike() {
        val site = _uiState.value.selectedSite ?: return
        if (site.platform != PlatformType.DEMO) return
        DemoDataEngine.triggerSpike(site.id)
        viewModelScope.launch {
            refreshSite(site.id, evaluateAlerts = true)
            _toast.tryEmit("已模拟流量突增，正在检测告警规则")
        }
    }

    fun simulateDrop() {
        val site = _uiState.value.selectedSite ?: return
        if (site.platform != PlatformType.DEMO) return
        DemoDataEngine.triggerDrop(site.id)
        viewModelScope.launch {
            refreshSite(site.id, evaluateAlerts = true)
            _toast.tryEmit("已模拟流量骤降，正在检测告警规则")
        }
    }

    suspend fun testSiteConnection(site: SiteConfig): SiteSnapshot {
        return AnalyticsClient.fetchSnapshot(site)
    }

    fun upsertSite(site: SiteConfig) {
        val list = _uiState.value.sites.toMutableList()
        val idx = list.indexOfFirst { it.id == site.id }
        if (idx >= 0) list[idx] = site else list.add(site)
        storage.saveSites(list)
        val newSelected = if (_uiState.value.selectedSiteId.isBlank() || list.size == 1) site.id else _uiState.value.selectedSiteId
        _uiState.update { it.copy(sites = list, selectedSiteId = newSelected) }
        _toast.tryEmit(if (idx >= 0) "已更新站点「${site.name}」" else "已添加站点「${site.name}」")
        viewModelScope.launch { refreshSite(site.id, evaluateAlerts = false) }
    }

    fun deleteSite(siteId: String) {
        val list = _uiState.value.sites.filterNot { it.id == siteId }
        storage.saveSites(list)
        val nextSelected = if (_uiState.value.selectedSiteId == siteId) {
            list.firstOrNull()?.id.orEmpty()
        } else _uiState.value.selectedSiteId
        _uiState.update {
            it.copy(
                sites = list,
                selectedSiteId = nextSelected,
                snapshots = it.snapshots - siteId
            )
        }
        _toast.tryEmit("已删除站点")
    }

    fun upsertChannel(channel: AlertChannel) {
        val list = _uiState.value.channels.toMutableList()
        val idx = list.indexOfFirst { it.id == channel.id }
        if (idx >= 0) list[idx] = channel else list.add(channel)
        storage.saveChannels(list)
        _uiState.update { it.copy(channels = list) }
        _toast.tryEmit(if (idx >= 0) "已更新推送通道" else "已添加推送通道")
    }

    fun deleteChannel(channelId: String) {
        val list = _uiState.value.channels.filterNot { it.id == channelId }
        storage.saveChannels(list)
        _uiState.update { it.copy(channels = list) }
        _toast.tryEmit("已删除推送通道")
    }

    suspend fun testChannelPush(channel: AlertChannel): PushResult {
        val siteName = _uiState.value.selectedSite?.name ?: "示例站点"
        val res = AlertNotifier.pushToChannel(
            channel = channel,
            title = "【站脉测试】告警通道连通性检测",
            content = "这是一条来自「站脉监测」安卓应用的测试告警消息。收到即表示当前推送通道配置正常。",
            siteName = siteName,
            severity = "info"
        )
        return res
    }

    fun upsertRule(rule: AlertRule) {
        val list = _uiState.value.rules.toMutableList()
        val idx = list.indexOfFirst { it.id == rule.id }
        if (idx >= 0) list[idx] = rule else list.add(rule)
        storage.saveRules(list)
        _uiState.update { it.copy(rules = list) }
        _toast.tryEmit(if (idx >= 0) "已更新告警规则" else "已添加告警规则")
    }

    fun deleteRule(ruleId: String) {
        val list = _uiState.value.rules.filterNot { it.id == ruleId }
        storage.saveRules(list)
        _uiState.update { it.copy(rules = list) }
        _toast.tryEmit("已删除告警规则")
    }

    fun clearRecords() {
        storage.saveRecords(emptyList())
        _uiState.update { it.copy(records = emptyList()) }
        _toast.tryEmit("已清空告警记录")
    }

    fun updateRefreshInterval(sec: Int) {
        val next = _uiState.value.settings.copy(refreshIntervalSec = sec)
        storage.saveSettings(next)
        _uiState.update { it.copy(settings = next, countdownSec = sec) }
        startPolling()
        _toast.tryEmit("刷新间隔已设置为 ${sec} 秒")
    }

    fun updateBackgroundCheck(enabled: Boolean) {
        val next = _uiState.value.settings.copy(backgroundCheckEnabled = enabled)
        storage.saveSettings(next)
        BackgroundCheckWorker.setEnabled(getApplication(), enabled)
        _uiState.update { it.copy(settings = next) }
        _toast.tryEmit(if (enabled) "已开启后台定时巡检（每 15 分钟）" else "已关闭后台巡检")
    }

    fun updateThemeMode(mode: ThemeMode) {
        val next = _uiState.value.settings.copy(themeMode = mode)
        storage.saveSettings(next)
        _uiState.update { it.copy(settings = next) }
    }

    fun exportConfigJson(): String = storage.exportAllJson()

    fun importConfigJson(jsonText: String) {
        storage.importAllJson(jsonText)
            .onSuccess { msg ->
                val sites = storage.loadSites()
                _uiState.update {
                    it.copy(
                        sites = sites,
                        selectedSiteId = sites.firstOrNull()?.id.orEmpty(),
                        channels = storage.loadChannels(),
                        rules = storage.loadRules()
                    )
                }
                _toast.tryEmit(msg)
                manualRefresh()
            }
            .onFailure { e ->
                _toast.tryEmit("导入失败：${e.message}")
            }
    }

    fun resetAllDefaults() {
        storage.resetDefaults()
        val sites = storage.loadSites()
        val rules = storage.loadRules()
        val settings = AppSettings(selectedSiteId = sites.firstOrNull()?.id.orEmpty())
        storage.saveSettings(settings)
        BackgroundCheckWorker.setEnabled(getApplication(), false)
        _uiState.update {
            MainUiState(
                sites = sites,
                selectedSiteId = settings.selectedSiteId,
                channels = emptyList(),
                rules = rules,
                records = emptyList(),
                settings = settings,
                countdownSec = settings.refreshIntervalSec
            )
        }
        manualRefresh()
        _toast.tryEmit("已恢复默认配置")
    }

    fun showToast(msg: String) {
        _toast.tryEmit(msg)
    }
}
