package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AnuxApplication
import com.example.data.AppSettings
import com.example.model.ConsoleOutputBlock
import com.example.model.ContainerState
import com.example.model.DeviceEnvironmentInfo
import com.example.model.DiskUsageInfo
import com.example.model.InstallStage
import com.example.model.LogEntry
import com.example.model.RootStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SystemGuardsState(
    val isBatteryWhitelistGranted: Boolean = false,
    val isNotificationGranted: Boolean = true
)

data class AnuxUiState(
    val rootStatus: RootStatus = RootStatus.CHECKING,
    val containerState: ContainerState = ContainerState.CHECKING,
    val installStage: InstallStage = InstallStage.Idle,
    val diskUsage: DiskUsageInfo = DiskUsageInfo(),
    val envInfo: DeviceEnvironmentInfo = DeviceEnvironmentInfo(),
    val settings: AppSettings = AppSettings(),
    val isBusy: Boolean = false,
    val guards: SystemGuardsState = SystemGuardsState(),
    val logs: List<LogEntry> = emptyList(),
    val consoleBlocks: List<ConsoleOutputBlock> = emptyList(),
    val commandHistory: List<String> = emptyList()
)

private data class CoreStatusTuple(
    val rootStatus: RootStatus,
    val containerState: ContainerState,
    val installStage: InstallStage,
    val diskUsage: DiskUsageInfo,
    val envInfo: DeviceEnvironmentInfo
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AnuxApplication
    private val containerRepo = app.containerRepository
    private val settingsRepo = app.settingsRepository

    private val _guards = MutableStateFlow(readSystemGuards(application))
    private val _commandHistory = MutableStateFlow<List<String>>(emptyList())

    private val coreTupleFlow = combine(
        containerRepo.rootStatus,
        containerRepo.containerState,
        containerRepo.installStage,
        containerRepo.diskUsage,
        containerRepo.envInfo
    ) { root, state, install, disk, env ->
        CoreStatusTuple(root, state, install, disk, env)
    }

    private val auxFlow = combine(
        settingsRepo.settingsFlow,
        containerRepo.isBusy,
        _guards,
        containerRepo.logs,
        containerRepo.consoleBlocks
    ) { settings, busy, guards, logs, console ->
        AuxTuple(settings, busy, guards, logs, console)
    }

    private data class AuxTuple(
        val settings: AppSettings,
        val isBusy: Boolean,
        val guards: SystemGuardsState,
        val logs: List<LogEntry>,
        val consoleBlocks: List<ConsoleOutputBlock>
    )

    val uiState: StateFlow<AnuxUiState> = combine(
        coreTupleFlow,
        auxFlow,
        _commandHistory
    ) { core, aux, history ->
        AnuxUiState(
            rootStatus = core.rootStatus,
            containerState = core.containerState,
            installStage = core.installStage,
            diskUsage = core.diskUsage,
            envInfo = core.envInfo,
            settings = aux.settings,
            isBusy = aux.isBusy,
            guards = aux.guards,
            logs = aux.logs,
            consoleBlocks = aux.consoleBlocks,
            commandHistory = history
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AnuxUiState()
    )

    init {
        refreshAll(forceReopenRoot = false)
    }

    fun refreshAll(forceReopenRoot: Boolean = false) {
        refreshSystemGuards()
        viewModelScope.launch {
            containerRepo.refreshStatus(forceReopenRoot = forceReopenRoot)
        }
    }

    fun refreshSystemGuards() {
        _guards.value = readSystemGuards(getApplication())
    }

    fun startInstall() {
        val url = uiState.value.settings.rootfsUrl
        containerRepo.startInstall(url)
    }

    fun cancelInstall() {
        containerRepo.cancelInstall()
    }

    fun startContainer() {
        val dns = uiState.value.settings.dnsServer
        viewModelScope.launch {
            containerRepo.startContainer(dns)
        }
    }

    fun stopContainer() {
        viewModelScope.launch {
            containerRepo.stopContainer()
        }
    }

    fun deleteContainer() {
        viewModelScope.launch {
            containerRepo.deleteContainer()
        }
    }

    fun runConsoleCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isBlank()) return
        _commandHistory.value = (listOf(trimmed) + _commandHistory.value.filterNot { it == trimmed }).take(20)
        viewModelScope.launch {
            containerRepo.executeConsoleCommand(trimmed)
        }
    }

    fun clearConsole() {
        containerRepo.clearConsole()
    }

    fun clearLogs() {
        containerRepo.clearLogs()
    }

    fun updateRootfsUrl(url: String) {
        viewModelScope.launch {
            settingsRepo.updateRootfsUrl(url)
        }
    }

    fun updateDnsServer(dns: String) {
        viewModelScope.launch {
            settingsRepo.updateDnsServer(dns)
        }
    }

    fun updateDarkTheme(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.updateDarkTheme(enabled)
        }
    }

    fun resetSettings() {
        viewModelScope.launch {
            settingsRepo.resetDefaults()
        }
    }

    private fun readSystemGuards(context: Context): SystemGuardsState {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryExempt = pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return SystemGuardsState(
            isBatteryWhitelistGranted = batteryExempt,
            isNotificationGranted = notifGranted
        )
    }
}
