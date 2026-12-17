package com.example.data

import android.content.Context
import android.content.Intent
import android.os.StatFs
import androidx.core.content.ContextCompat
import com.example.model.ConsoleOutputBlock
import com.example.model.ContainerState
import com.example.model.DeviceEnvironmentInfo
import com.example.model.DiskUsageInfo
import com.example.model.InstallStage
import com.example.model.LogEntry
import com.example.model.LogLevel
import com.example.model.RootStatus
import com.example.root.RootShellManager
import com.example.root.ShellExecResult
import com.example.service.ContainerForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class ContainerRepository(
    private val context: Context,
    private val rootShell: RootShellManager
) {
    companion object {
        const val CONTAINER_ROOT = "/data/local/linux/ubuntu"
        const val TMP_ARCHIVE_PATH = "/data/local/tmp/anux-rootfs.tar.gz"
        const val CONTAINER_HOSTNAME = "anux"
        private const val INIT_MARKER = "$CONTAINER_ROOT/.anux_initialized"
        private const val MAX_LOG_ENTRIES = 500
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val operationMutex = Mutex()
    private val logIdSeq = AtomicLong(1L)
    private val consoleIdSeq = AtomicLong(1L)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _rootStatus = MutableStateFlow(RootStatus.CHECKING)
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()

    private val _containerState = MutableStateFlow(ContainerState.CHECKING)
    val containerState: StateFlow<ContainerState> = _containerState.asStateFlow()

    private val _installStage = MutableStateFlow<InstallStage>(InstallStage.Idle)
    val installStage: StateFlow<InstallStage> = _installStage.asStateFlow()

    private val _diskUsage = MutableStateFlow(DiskUsageInfo())
    val diskUsage: StateFlow<DiskUsageInfo> = _diskUsage.asStateFlow()

    private val _envInfo = MutableStateFlow(DeviceEnvironmentInfo())
    val envInfo: StateFlow<DeviceEnvironmentInfo> = _envInfo.asStateFlow()

    private val _logs = MutableStateFlow<List<LogEntry>>(emptyList())
    val logs: StateFlow<List<LogEntry>> = _logs.asStateFlow()

    private val _consoleBlocks = MutableStateFlow<List<ConsoleOutputBlock>>(emptyList())
    val consoleBlocks: StateFlow<List<ConsoleOutputBlock>> = _consoleBlocks.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private var activeInstallJob: Job? = null

    init {
        appendLog(LogLevel.INFO, "AnuxOS 容器引擎已初始化", "目标容器路径: $CONTAINER_ROOT")
    }

    fun appendLog(level: LogLevel, message: String, detail: String? = null) {
        val entry = LogEntry(
            id = logIdSeq.getAndIncrement(),
            timestamp = timeFormat.format(Date()),
            level = level,
            message = message,
            detail = detail?.takeIf { it.isNotBlank() }
        )
        _logs.update { current ->
            (current + entry).takeLast(MAX_LOG_ENTRIES)
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
        appendLog(LogLevel.INFO, "日志已清空")
    }

    fun clearConsole() {
        _consoleBlocks.value = emptyList()
    }

    suspend fun refreshStatus(forceReopenRoot: Boolean = false) {
        withContext(Dispatchers.IO) {
            if (forceReopenRoot) {
                _rootStatus.value = RootStatus.CHECKING
            }
            val dataDisk = readDataPartitionStats()
            val hasRoot = rootShell.checkRoot(forceReopen = forceReopenRoot)
            _rootStatus.value = if (hasRoot) RootStatus.GRANTED else RootStatus.DENIED

            if (!hasRoot) {
                _containerState.value = ContainerState.NOT_INSTALLED
                _diskUsage.value = DiskUsageInfo(
                    containerUsedBytes = 0L,
                    dataFreeBytes = dataDisk.first,
                    dataTotalBytes = dataDisk.second
                )
                _envInfo.value = DeviceEnvironmentInfo(
                    kernelVersion = System.getProperty("os.version") ?: "未知",
                    selinuxMode = "需要 Root 权限",
                    rootMethod = "未授权",
                    toyboxAvailable = false,
                    activeMountCount = 0,
                    isInitialized = false
                )
                if (forceReopenRoot) {
                    appendLog(LogLevel.WARN, "Root 权限检测失败，请在 KernelSU 管理器中为 AnuxOS 授权")
                }
                return@withContext
            }

            if (forceReopenRoot) {
                appendLog(LogLevel.SUCCESS, "Root 权限已授权 (uid=0)")
            }

            val installedRes = rootShell.exec(
                "[ -d ${q(CONTAINER_ROOT)} ] && ( [ -e ${q("$CONTAINER_ROOT/bin/sh")} ] || [ -e ${q("$CONTAINER_ROOT/usr/bin/env")} ] )"
            )
            val isInstalled = installedRes.isSuccess

            val mounts = readContainerMounts()
            val state = when {
                !isInstalled -> ContainerState.NOT_INSTALLED
                mounts.isNotEmpty() -> ContainerState.RUNNING
                else -> ContainerState.INSTALLED_STOPPED
            }
            _containerState.value = state

            val containerBytes = if (isInstalled) {
                queryDirectoryBytes(CONTAINER_ROOT)
            } else {
                0L
            }

            _diskUsage.value = DiskUsageInfo(
                containerUsedBytes = containerBytes,
                dataFreeBytes = dataDisk.first,
                dataTotalBytes = dataDisk.second
            )

            val envRes = rootShell.exec(
                """
                echo "KVER=$(uname -r 2>/dev/null)"
                echo "SE=$(getenforce 2>/dev/null)"
                echo "TB=$(command -v toybox 2>/dev/null)"
                if [ -d /data/adb/ksu ] || command -v ksud >/dev/null 2>&1; then
                  echo "RM=KernelSU"
                else
                  echo "RM=su"
                fi
                if [ -f ${q(INIT_MARKER)} ]; then
                  echo "INIT=1"
                else
                  echo "INIT=0"
                fi
                """.trimIndent()
            )
            val kv = envRes.stdout.mapNotNull { line ->
                val idx = line.indexOf('=')
                if (idx > 0) line.substring(0, idx) to line.substring(idx + 1).trim() else null
            }.toMap()

            _envInfo.value = DeviceEnvironmentInfo(
                kernelVersion = kv["KVER"]?.ifBlank { "未知" } ?: "未知",
                selinuxMode = kv["SE"]?.ifBlank { "未知" } ?: "未知",
                rootMethod = kv["RM"]?.ifBlank { "su" } ?: "su",
                toyboxAvailable = !kv["TB"].isNullOrBlank(),
                activeMountCount = mounts.size,
                isInitialized = kv["INIT"] == "1"
            )
        }
    }

    fun startInstall(url: String) {
        if (activeInstallJob?.isActive == true) return
        activeInstallJob = repoScope.launch {
            installContainer(url)
        }
    }

    fun cancelInstall() {
        activeInstallJob?.cancel()
        activeInstallJob = null
        _installStage.value = InstallStage.Idle
        appendLog(LogLevel.WARN, "用户已取消 Rootfs 下载/安装任务")
    }

    private suspend fun installContainer(rawUrl: String) {
        operationMutex.withLock {
            _isBusy.value = true
            val cacheFile = File(context.cacheDir, "anux-rootfs.tar.gz")
            try {
                val url = rawUrl.trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    val msg = "无效的下载地址：$url（必须以 http:// 或 https:// 开头）"
                    _installStage.value = InstallStage.Error(msg)
                    appendLog(LogLevel.ERROR, msg)
                    return
                }

                if (!rootShell.checkRoot()) {
                    val msg = "安装中止：未获得 Root 权限"
                    _installStage.value = InstallStage.Error(msg)
                    appendLog(LogLevel.ERROR, msg)
                    return
                }

                val existingMounts = readContainerMounts()
                if (existingMounts.isNotEmpty()) {
                    val msg = "安装中止：检测到 $CONTAINER_ROOT 仍有活跃挂载，请先停止容器"
                    _installStage.value = InstallStage.Error(msg)
                    appendLog(LogLevel.ERROR, msg, existingMounts.joinToString("\n"))
                    return
                }

                appendLog(LogLevel.INFO, "开始下载 Rootfs 压缩包", url)
                _installStage.value = InstallStage.Downloading(0L, -1L, 0L)

                downloadFileWithProgress(url, cacheFile)

                appendLog(
                    LogLevel.SUCCESS,
                    "Rootfs 下载完成",
                    "缓存大小: ${formatBytes(cacheFile.length())}"
                )
                _installStage.value = InstallStage.MovingArchive

                val moveCmd = "mkdir -p /data/local/tmp && cp -f ${q(cacheFile.absolutePath)} ${q(TMP_ARCHIVE_PATH)} && rm -f ${q(cacheFile.absolutePath)}"
                appendLog(LogLevel.CMD, moveCmd)
                val moveRes = rootShell.exec(moveCmd)
                if (!moveRes.isSuccess) {
                    val msg = "移动压缩包到 /data/local/tmp 失败 (退出码 ${moveRes.code})"
                    appendLog(LogLevel.ERROR, msg, moveRes.formattedOutput())
                    _installStage.value = InstallStage.Error(msg)
                    return
                }

                appendLog(LogLevel.INFO, "正在解压 Rootfs 到 $CONTAINER_ROOT（toybox gzip + tar）")
                _installStage.value = InstallStage.Extracting(0L)

                val pollJob = repoScope.launch {
                    while (isActive) {
                        val kb = queryDirectoryKb(CONTAINER_ROOT)
                        _installStage.value = InstallStage.Extracting(kb)
                        delay(800)
                    }
                }

                val extractCmd =
                    "mkdir -p ${q(CONTAINER_ROOT)} && gzip -dc ${q(TMP_ARCHIVE_PATH)} | tar -xf - -C ${q(CONTAINER_ROOT)}"
                appendLog(LogLevel.CMD, extractCmd)
                val extractRes = try {
                    rootShell.exec(extractCmd)
                } finally {
                    pollJob.cancel()
                }

                if (!extractRes.isSuccess) {
                    val msg = "解压 Rootfs 失败 (退出码 ${extractRes.code})"
                    appendLog(LogLevel.ERROR, msg, extractRes.formattedOutput())
                    _installStage.value = InstallStage.Error(msg)
                    return
                }

                // Verify core shell/env exists inside extracted rootfs
                val verifyRes = rootShell.exec(
                    "[ -e ${q("$CONTAINER_ROOT/bin/sh")} ] || [ -e ${q("$CONTAINER_ROOT/usr/bin/env")} ]"
                )
                if (!verifyRes.isSuccess) {
                    val msg = "解压后校验失败：未在 $CONTAINER_ROOT 中找到 /bin/sh 或 /usr/bin/env"
                    appendLog(LogLevel.ERROR, msg, verifyRes.formattedOutput())
                    _installStage.value = InstallStage.Error(msg)
                    return
                }

                // Remove archive after successful extraction
                val cleanCmd = "rm -f ${q(TMP_ARCHIVE_PATH)}"
                appendLog(LogLevel.CMD, cleanCmd)
                val cleanRes = rootShell.exec(cleanCmd)
                if (!cleanRes.isSuccess) {
                    appendLog(LogLevel.WARN, "删除临时压缩包失败", cleanRes.formattedOutput())
                } else {
                    appendLog(LogLevel.INFO, "已清理临时压缩包: $TMP_ARCHIVE_PATH")
                }

                _installStage.value = InstallStage.Idle
                appendLog(LogLevel.SUCCESS, "Ubuntu Rootfs 安装完成")
                refreshStatus()
            } catch (ce: CancellationException) {
                runCatching { cacheFile.delete() }
                rootShell.exec("rm -f ${q(TMP_ARCHIVE_PATH)}")
                _installStage.value = InstallStage.Idle
                throw ce
            } catch (e: Exception) {
                runCatching { cacheFile.delete() }
                val msg = "安装失败：${e.message ?: e::class.java.simpleName}"
                appendLog(LogLevel.ERROR, msg, e.stackTraceToString().take(800))
                _installStage.value = InstallStage.Error(msg)
            } finally {
                _isBusy.value = false
            }
        }
    }

    private suspend fun downloadFileWithProgress(url: String, destination: File) {
        withContext(Dispatchers.IO) {
            if (destination.exists()) destination.delete()
            val request = Request.Builder().url(url).build()
            val call = okHttpClient.newCall(request)
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP 请求失败：${response.code} ${response.message}")
                }
                val body = response.body ?: throw IllegalStateException("响应体为空")
                val totalBytes = body.contentLength()
                var bytesReadTotal = 0L
                var lastSampleTime = System.currentTimeMillis()
                var lastSampleBytes = 0L
                var currentSpeed = 0L

                body.byteStream().use { input ->
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (!isActive) {
                                call.cancel()
                                throw CancellationException("下载已取消")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesReadTotal += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastSampleTime
                            if (elapsed >= 250L) {
                                currentSpeed = if (elapsed > 0) {
                                    ((bytesReadTotal - lastSampleBytes) * 1000L) / elapsed
                                } else {
                                    0L
                                }
                                lastSampleTime = now
                                lastSampleBytes = bytesReadTotal
                                _installStage.value = InstallStage.Downloading(
                                    bytesRead = bytesReadTotal,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = currentSpeed
                                )
                            }
                        }
                        output.flush()
                    }
                }
                _installStage.value = InstallStage.Downloading(
                    bytesRead = bytesReadTotal,
                    totalBytes = totalBytes,
                    speedBytesPerSec = currentSpeed
                )
            }
        }
    }

    suspend fun startContainer(dnsServer: String): Boolean {
        return operationMutex.withLock {
            _isBusy.value = true
            try {
                appendLog(LogLevel.INFO, "准备启动 AnuxOS 容器 ($CONTAINER_ROOT)")
                if (!rootShell.checkRoot()) {
                    appendLog(LogLevel.ERROR, "启动中止：未获得 Root 权限")
                    return@withLock false
                }

                val installedRes = rootShell.exec(
                    "[ -d ${q(CONTAINER_ROOT)} ] && ( [ -e ${q("$CONTAINER_ROOT/bin/sh")} ] || [ -e ${q("$CONTAINER_ROOT/usr/bin/env")} ] )"
                )
                if (!installedRes.isSuccess) {
                    appendLog(LogLevel.ERROR, "启动中止：容器尚未安装")
                    return@withLock false
                }

                val preMounts = readContainerMounts()
                if (preMounts.isNotEmpty()) {
                    appendLog(
                        LogLevel.WARN,
                        "检测到已有 ${preMounts.size} 个残留挂载，请先执行停止以清理挂载点",
                        preMounts.joinToString("\n")
                    )
                    refreshStatus()
                    return@withLock false
                }

                val r = CONTAINER_ROOT
                val steps = listOf(
                    "创建基础目录" to "mkdir -p ${q("$r/proc")} ${q("$r/sys")} ${q("$r/dev")} ${q("$r/tmp")} ${q("$r/etc")}",
                    "挂载 proc" to "mount -t proc proc ${q("$r/proc")}",
                    "挂载 sysfs" to "mount -t sysfs sysfs ${q("$r/sys")}",
                    "递归绑定宿主 /dev" to "mount --rbind /dev ${q("$r/dev")}",
                    "创建并挂载 /dev/shm (tmpfs 50%)" to "mkdir -p ${q("$r/dev/shm")} ${q("$r/mnt/sdcard")} && mount -t tmpfs -o size=50% tmpfs ${q("$r/dev/shm")}",
                    "挂载 /tmp (tmpfs)" to "mount -t tmpfs tmpfs ${q("$r/tmp")}",
                    "绑定共享存储 /storage/emulated/0" to "mount --bind /storage/emulated/0 ${q("$r/mnt/sdcard")}"
                )

                for ((label, cmd) in steps) {
                    appendLog(LogLevel.CMD, "[$label] $cmd")
                    val res = rootShell.exec(cmd)
                    if (!res.isSuccess) {
                        appendLog(
                            LogLevel.ERROR,
                            "启动中止：$label 失败 (退出码 ${res.code})",
                            res.formattedOutput()
                        )
                        refreshStatus()
                        return@withLock false
                    }
                    appendLog(LogLevel.INFO, "$label 成功")
                }

                val safeDns = dnsServer.trim().ifBlank { SettingsRepository.DEFAULT_DNS_SERVER }
                val networkConfigCmd = """
                    cat <<'EOF' > ${q("$r/etc/resolv.conf")}
                    nameserver $safeDns
                    EOF
                    cat <<'EOF' > ${q("$r/etc/hostname")}
                    $CONTAINER_HOSTNAME
                    EOF
                    cat <<'EOF' > ${q("$r/etc/hosts")}
                    127.0.0.1 localhost $CONTAINER_HOSTNAME
                    ::1 localhost ip6-localhost ip6-loopback
                    EOF
                """.trimIndent()
                appendLog(LogLevel.CMD, "写入 resolv.conf ($safeDns)、hostname ($CONTAINER_HOSTNAME) 与 hosts")
                val netRes = rootShell.exec(networkConfigCmd)
                if (!netRes.isSuccess) {
                    appendLog(
                        LogLevel.ERROR,
                        "启动中止：写入网络与主机名配置失败 (退出码 ${netRes.code})",
                        netRes.formattedOutput()
                    )
                    refreshStatus()
                    return@withLock false
                }
                appendLog(LogLevel.INFO, "网络与主机名配置写入成功")

                // First-boot initialization: aid_inet (gid 3003) for root and _apt
                val markerCheck = rootShell.exec("[ -f ${q(INIT_MARKER)} ]")
                if (!markerCheck.isSuccess) {
                    appendLog(LogLevel.INFO, "检测到首次启动，正在容器内配置 aid_inet (gid 3003) 网络组")
                    val initScript = """
                        if ! grep -q "^aid_inet:" /etc/group 2>/dev/null; then
                          groupadd -g 3003 aid_inet
                        fi
                        usermod -a -G aid_inet root
                        if id _apt >/dev/null 2>&1; then
                          usermod -a -G aid_inet _apt
                        fi
                    """.trimIndent()
                    val chrootInitCmd =
                        "chroot ${q(r)} /usr/bin/env -i PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin /bin/sh -c ${q(initScript)}"
                    appendLog(LogLevel.CMD, chrootInitCmd)
                    val initRes = rootShell.exec(chrootInitCmd)
                    if (!initRes.isSuccess) {
                        appendLog(
                            LogLevel.ERROR,
                            "启动中止：首次初始化 aid_inet 失败 (退出码 ${initRes.code})",
                            initRes.formattedOutput()
                        )
                        refreshStatus()
                        return@withLock false
                    }
                    val markRes = rootShell.exec("touch ${q(INIT_MARKER)}")
                    if (!markRes.isSuccess) {
                        appendLog(
                            LogLevel.ERROR,
                            "启动中止：写入初始化标记失败 (退出码 ${markRes.code})",
                            markRes.formattedOutput()
                        )
                        refreshStatus()
                        return@withLock false
                    }
                    appendLog(LogLevel.SUCCESS, "首次启动初始化完成：root 与 _apt 已加入 aid_inet (3003)")
                } else {
                    appendLog(LogLevel.INFO, "跳过首次初始化（已完成 aid_inet 配置）")
                }

                startForegroundService()
                refreshStatus()
                appendLog(LogLevel.SUCCESS, "AnuxOS 容器启动成功")
                true
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun stopContainer(): Boolean {
        return operationMutex.withLock {
            _isBusy.value = true
            try {
                appendLog(LogLevel.INFO, "正在停止 AnuxOS 容器...")
                if (!rootShell.checkRoot()) {
                    appendLog(LogLevel.ERROR, "停止失败：未获得 Root 权限")
                    return@withLock false
                }

                // Step 1: Kill all processes whose /proc/*/root points to $R
                val killScript = """
                    R=${q(CONTAINER_ROOT)}
                    KILLED=0
                    for p in /proc/[0-9]*; do
                      pid=${'$'}{p#/proc/}
                      target=$(readlink "${'$'}p/root" 2>/dev/null)
                      case "${'$'}target" in
                        "${'$'}R"|"${'$'}R"/*)
                          kill -TERM "${'$'}pid" 2>/dev/null
                          KILLED=$((KILLED + 1))
                          ;;
                      esac
                    done
                    if [ "${'$'}KILLED" -gt 0 ]; then
                      sleep 1
                      for p in /proc/[0-9]*; do
                        pid=${'$'}{p#/proc/}
                        target=$(readlink "${'$'}p/root" 2>/dev/null)
                        case "${'$'}target" in
                          "${'$'}R"|"${'$'}R"/*)
                            kill -KILL "${'$'}pid" 2>/dev/null
                            ;;
                        esac
                      done
                    fi
                    echo "KILLED_COUNT=${'$'}KILLED"
                """.trimIndent()
                appendLog(LogLevel.CMD, "终止容器内全部进程 (/proc/*/root -> $CONTAINER_ROOT)")
                val killRes = rootShell.exec(killScript)
                if (!killRes.isSuccess) {
                    appendLog(LogLevel.WARN, "终止进程步骤返回非零状态", killRes.formattedOutput())
                } else {
                    val countLine = killRes.stdout.firstOrNull { it.startsWith("KILLED_COUNT=") }
                    val count = countLine?.substringAfter("=") ?: "0"
                    appendLog(LogLevel.INFO, "容器进程清理完成（已向 $count 个进程发送终止信号）")
                }

                // Step 2: Read /proc/mounts and unmount longest paths first with umount -l
                val mounts = readContainerMounts()
                if (mounts.isEmpty()) {
                    appendLog(LogLevel.INFO, "未发现 $CONTAINER_ROOT 下的活跃挂载点")
                } else {
                    val sortedMounts = mounts.sortedByDescending { it.length }
                    appendLog(
                        LogLevel.INFO,
                        "发现 ${sortedMounts.size} 个挂载点，按路径长度从长到短依次卸载",
                        sortedMounts.joinToString("\n")
                    )
                    for (mp in sortedMounts) {
                        val umountCmd = "umount -l ${q(mp)}"
                        appendLog(LogLevel.CMD, umountCmd)
                        val umountRes = rootShell.exec(umountCmd)
                        if (!umountRes.isSuccess) {
                            appendLog(
                                LogLevel.WARN,
                                "卸载 $mp 返回非零 (退出码 ${umountRes.code})",
                                umountRes.formattedOutput()
                            )
                        }
                    }
                }

                // Step 3: Verify zero leftover mounts
                val remaining = readContainerMounts()
                if (remaining.isNotEmpty()) {
                    appendLog(
                        LogLevel.ERROR,
                        "卸载校验失败：仍有 ${remaining.size} 个残留挂载点！",
                        remaining.joinToString("\n")
                    )
                    refreshStatus()
                    return@withLock false
                }

                appendLog(LogLevel.SUCCESS, "卸载校验通过：/proc/mounts 中已无 $CONTAINER_ROOT 残留挂载")
                stopForegroundService()
                refreshStatus()
                true
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun deleteContainer(): Boolean {
        return operationMutex.withLock {
            _isBusy.value = true
            try {
                if (!rootShell.checkRoot()) {
                    appendLog(LogLevel.ERROR, "删除失败：未获得 Root 权限")
                    return@withLock false
                }
                val mounts = readContainerMounts()
                if (mounts.isNotEmpty()) {
                    appendLog(
                        LogLevel.ERROR,
                        "拒绝删除：检测到容器仍有活跃挂载点，请先停止容器！",
                        mounts.joinToString("\n")
                    )
                    return@withLock false
                }

                val cmd = "rm -rf ${q(CONTAINER_ROOT)}"
                appendLog(LogLevel.CMD, cmd)
                val res = rootShell.exec(cmd)
                if (!res.isSuccess) {
                    appendLog(LogLevel.ERROR, "删除容器目录失败", res.formattedOutput())
                    return@withLock false
                }
                appendLog(LogLevel.SUCCESS, "已彻底删除容器目录 $CONTAINER_ROOT")
                refreshStatus()
                true
            } finally {
                _isBusy.value = false
            }
        }
    }

    suspend fun executeConsoleCommand(rawCommand: String) {
        val command = rawCommand.trim()
        if (command.isBlank()) return

        val blockId = consoleIdSeq.getAndIncrement()
        val startMs = System.currentTimeMillis()
        _consoleBlocks.update { current ->
            current + ConsoleOutputBlock(
                id = blockId,
                command = command,
                isRunning = true
            )
        }

        if (!rootShell.checkRoot()) {
            finishConsoleBlock(
                blockId = blockId,
                extraErr = "错误：未获得 Root 权限，无法执行 chroot",
                exitCode = -1,
                durationMs = System.currentTimeMillis() - startMs
            )
            return
        }

        val stateRes = readContainerMounts()
        if (stateRes.isEmpty()) {
            finishConsoleBlock(
                blockId = blockId,
                extraErr = "错误：容器当前未运行（无活跃挂载），请先在概览页启动容器后再执行命令。",
                exitCode = -1,
                durationMs = System.currentTimeMillis() - startMs
            )
            return
        }

        val hasBash = rootShell.exec("[ -x ${q("$CONTAINER_ROOT/bin/bash")} ]").isSuccess
        val innerShell = if (hasBash) "/bin/bash" else "/bin/sh"
        val innerChrootCmd =
            "hostname $CONTAINER_HOSTNAME && exec chroot ${q(CONTAINER_ROOT)} /usr/bin/env -i " +
                "HOME=/root USER=root LOGNAME=root HOSTNAME=$CONTAINER_HOSTNAME TERM=xterm-256color " +
                "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin " +
                "$innerShell -c ${q(command)}"
        val fullCmd = "unshare -u /bin/sh -c ${q(innerChrootCmd)}"

        appendLog(LogLevel.CMD, "[控制台] $command")

        val result = rootShell.execStreaming(
            command = fullCmd,
            onStdoutLine = { line ->
                _consoleBlocks.update { list ->
                    list.map { block ->
                        if (block.id == blockId) block.copy(stdout = block.stdout + line) else block
                    }
                }
            },
            onStderrLine = { line ->
                _consoleBlocks.update { list ->
                    list.map { block ->
                        if (block.id == blockId) block.copy(stderr = block.stderr + line) else block
                    }
                }
            }
        )

        val elapsed = System.currentTimeMillis() - startMs
        _consoleBlocks.update { list ->
            list.map { block ->
                if (block.id == blockId) {
                    block.copy(
                        exitCode = result.code,
                        durationMs = elapsed,
                        isRunning = false
                    )
                } else {
                    block
                }
            }
        }
        if (!result.isSuccess) {
            appendLog(LogLevel.WARN, "控制台命令退出码 ${result.code}: $command", result.stderr.joinToString("\n"))
        }
    }

    private fun finishConsoleBlock(
        blockId: Long,
        extraErr: String,
        exitCode: Int,
        durationMs: Long
    ) {
        _consoleBlocks.update { list ->
            list.map { block ->
                if (block.id == blockId) {
                    block.copy(
                        stderr = block.stderr + extraErr,
                        exitCode = exitCode,
                        durationMs = durationMs,
                        isRunning = false
                    )
                } else {
                    block
                }
            }
        }
    }

    private suspend fun readContainerMounts(): List<String> {
        val res = rootShell.exec("cat /proc/mounts")
        if (!res.isSuccess) return emptyList()
        return res.stdout.mapNotNull { line ->
            val parts = line.split(' ')
            if (parts.size < 2) return@mapNotNull null
            val mountPoint = unescapeMountPath(parts[1])
            if (mountPoint == CONTAINER_ROOT || mountPoint.startsWith("$CONTAINER_ROOT/")) {
                mountPoint
            } else {
                null
            }
        }
    }

    private fun unescapeMountPath(raw: String): String {
        return raw
            .replace("\\040", " ")
            .replace("\\011", "\t")
            .replace("\\012", "\n")
            .replace("\\134", "\\")
    }

    private suspend fun queryDirectoryKb(path: String): Long {
        val res = rootShell.exec("du -sk ${q(path)} 2>/dev/null")
        val line = res.stdout.firstOrNull()?.trim() ?: return 0L
        val kbStr = line.split(Regex("\\s+")).firstOrNull() ?: return 0L
        return kbStr.toLongOrNull() ?: 0L
    }

    private suspend fun queryDirectoryBytes(path: String): Long {
        return queryDirectoryKb(path) * 1024L
    }

    private fun readDataPartitionStats(): Pair<Long, Long> {
        return try {
            val stat = StatFs("/data")
            stat.availableBytes to stat.totalBytes
        } catch (_: Exception) {
            0L to 0L
        }
    }

    private fun startForegroundService() {
        val intent = Intent(context, ContainerForegroundService::class.java).apply {
            action = ContainerForegroundService.ACTION_START
        }
        ContextCompat.startForegroundService(context, intent)
    }

    private fun stopForegroundService() {
        val intent = Intent(context, ContainerForegroundService::class.java)
        context.stopService(intent)
    }

    private fun q(value: String): String = RootShellManager.shellQuote(value)

    private fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.0f KB", kb)
        }
    }
}
