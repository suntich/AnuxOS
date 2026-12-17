package com.example.model

enum class RootStatus {
    CHECKING,
    GRANTED,
    DENIED
}

enum class ContainerState {
    CHECKING,
    NOT_INSTALLED,
    INSTALLED_STOPPED,
    RUNNING
}

sealed interface InstallStage {
    data object Idle : InstallStage
    data class Downloading(
        val bytesRead: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long
    ) : InstallStage
    data object MovingArchive : InstallStage
    data class Extracting(val extractedKb: Long) : InstallStage
    data class Error(val message: String) : InstallStage
}

enum class LogLevel {
    INFO,
    SUCCESS,
    WARN,
    ERROR,
    CMD
}

data class LogEntry(
    val id: Long,
    val timestamp: String,
    val level: LogLevel,
    val message: String,
    val detail: String? = null
)

data class ConsoleOutputBlock(
    val id: Long,
    val command: String,
    val stdout: List<String> = emptyList(),
    val stderr: List<String> = emptyList(),
    val exitCode: Int? = null,
    val durationMs: Long? = null,
    val isRunning: Boolean = true
)

data class DiskUsageInfo(
    val containerUsedBytes: Long = 0L,
    val dataFreeBytes: Long = 0L,
    val dataTotalBytes: Long = 0L
)

data class DeviceEnvironmentInfo(
    val kernelVersion: String = "未知",
    val selinuxMode: String = "未知",
    val rootMethod: String = "未知",
    val toyboxAvailable: Boolean = false,
    val activeMountCount: Int = 0,
    val isInitialized: Boolean = false
)

data class RootfsPreset(
    val label: String,
    val description: String,
    val url: String
)
