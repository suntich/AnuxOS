package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ContainerRepository
import com.example.model.ContainerState
import com.example.model.InstallStage
import com.example.model.RootStatus
import com.example.ui.AnuxUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAnuxColors
import java.util.Locale

@Composable
fun HomeScreen(
    uiState: AnuxUiState,
    onRefresh: () -> Unit,
    onRetryRoot: () -> Unit,
    onInstallContainer: () -> Unit,
    onCancelInstall: () -> Unit,
    onStartContainer: () -> Unit,
    onStopContainer: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenLogs: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val anuxColors = LocalAnuxColors.current

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                HeaderRow(
                    isBusy = uiState.isBusy,
                    onRefresh = onRefresh
                )
            }

            item {
                HeroStatusCard(
                    uiState = uiState,
                    onRetryRoot = onRetryRoot,
                    onInstallContainer = onInstallContainer,
                    onStartContainer = onStartContainer,
                    onStopContainer = onStopContainer,
                    onOpenConsole = onOpenConsole
                )
            }

            item {
                AnimatedVisibility(visible = uiState.installStage !is InstallStage.Idle) {
                    InstallProgressCard(
                        stage = uiState.installStage,
                        onCancel = onCancelInstall,
                        onOpenLogs = onOpenLogs
                    )
                }
            }

            if (uiState.rootStatus == RootStatus.DENIED) {
                item {
                    RootDeniedCard(onRetryRoot = onRetryRoot)
                }
            }

            item {
                DiskUsageCard(
                    containerUsedBytes = uiState.diskUsage.containerUsedBytes,
                    dataFreeBytes = uiState.diskUsage.dataFreeBytes,
                    dataTotalBytes = uiState.diskUsage.dataTotalBytes,
                    containerState = uiState.containerState
                )
            }

            item {
                BackgroundGuardsCard(
                    isBatteryWhitelisted = uiState.guards.isBatteryWhitelistGranted,
                    isNotificationGranted = uiState.guards.isNotificationGranted,
                    onRequestBatteryWhitelist = onRequestBatteryWhitelist,
                    onRequestNotificationPermission = onRequestNotificationPermission
                )
            }

            item {
                EnvironmentSpecsCard(uiState = uiState)
            }

            item {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun HeaderRow(
    isBusy: Boolean,
    onRefresh: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "AnuxOS",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "PHASE 1",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Text(
                text = "Root Linux 容器管理器 · Ubuntu arm64",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        IconButton(
            onClick = onRefresh,
            enabled = !isBusy,
            modifier = Modifier.testTag("refresh_status_button")
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "刷新容器与 Root 状态",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HeroStatusCard(
    uiState: AnuxUiState,
    onRetryRoot: () -> Unit,
    onInstallContainer: () -> Unit,
    onStartContainer: () -> Unit,
    onStopContainer: () -> Unit,
    onOpenConsole: () -> Unit
) {
    val anuxColors = LocalAnuxColors.current
    val isRunning = uiState.containerState == ContainerState.RUNNING
    val glowColor by animateColorAsState(
        targetValue = when (uiState.containerState) {
            ContainerState.RUNNING -> anuxColors.running
            ContainerState.INSTALLED_STOPPED -> MaterialTheme.colorScheme.secondary
            ContainerState.NOT_INSTALLED -> anuxColors.warning
            ContainerState.CHECKING -> MaterialTheme.colorScheme.primary
        },
        label = "heroGlow"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "runningPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isRunning) glowColor.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                glowColor.copy(alpha = if (isRunning) 0.16f else 0.08f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.15f),
                            radius = size.maxDimension * 0.7f
                        )
                    )
                }
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                // Status Pills Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Root Badge
                    val (rootText, rootBg, rootFg) = when (uiState.rootStatus) {
                        RootStatus.GRANTED -> Triple(
                            "Root: 已授权",
                            anuxColors.runningContainer,
                            anuxColors.running
                        )
                        RootStatus.DENIED -> Triple(
                            "Root: 未授权",
                            anuxColors.dangerContainer,
                            anuxColors.danger
                        )
                        RootStatus.CHECKING -> Triple(
                            "Root: 检测中",
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = rootBg,
                        modifier = Modifier.testTag("root_status_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = rootFg,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = rootText,
                                style = MaterialTheme.typography.labelMedium,
                                color = rootFg
                            )
                        }
                    }

                    // Container State Badge
                    val (stateText, stateBg, stateFg) = when (uiState.containerState) {
                        ContainerState.RUNNING -> Triple(
                            "运行中",
                            anuxColors.runningContainer,
                            anuxColors.running
                        )
                        ContainerState.INSTALLED_STOPPED -> Triple(
                            "已安装未运行",
                            MaterialTheme.colorScheme.secondaryContainer,
                            MaterialTheme.colorScheme.secondary
                        )
                        ContainerState.NOT_INSTALLED -> Triple(
                            "未安装",
                            anuxColors.warningContainer,
                            anuxColors.warning
                        )
                        ContainerState.CHECKING -> Triple(
                            "检测中",
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = stateBg,
                        modifier = Modifier.testTag("container_status_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .alpha(if (isRunning) pulseAlpha else 1f)
                                    .clip(CircleShape)
                                    .background(stateFg)
                            )
                            Text(
                                text = stateText,
                                style = MaterialTheme.typography.labelMedium,
                                color = stateFg
                            )
                        }
                    }
                }

                // Title & Path
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = when (uiState.containerState) {
                            ContainerState.RUNNING -> "Ubuntu 容器正在运行"
                            ContainerState.INSTALLED_STOPPED -> "Ubuntu 容器已就绪"
                            ContainerState.NOT_INSTALLED -> "等待部署 Linux Rootfs"
                            ContainerState.CHECKING -> "正在检查容器状态…"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${ContainerRepository.CONTAINER_ROOT}  ·  hostname: ${ContainerRepository.CONTAINER_HOSTNAME}",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Primary Actions
                val installing = uiState.installStage is InstallStage.Downloading ||
                    uiState.installStage is InstallStage.MovingArchive ||
                    uiState.installStage is InstallStage.Extracting

                when {
                    uiState.rootStatus != RootStatus.GRANTED -> {
                        Button(
                            onClick = onRetryRoot,
                            enabled = !uiState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("retry_root_button")
                        ) {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("重新检测 / 请求 KernelSU Root 权限")
                        }
                    }

                    uiState.containerState == ContainerState.NOT_INSTALLED -> {
                        Button(
                            onClick = onInstallContainer,
                            enabled = !uiState.isBusy && !installing,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("install_container_button")
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (installing) "正在安装 Rootfs…" else "下载并安装 Ubuntu Rootfs")
                        }
                    }

                    uiState.containerState == ContainerState.INSTALLED_STOPPED -> {
                        Button(
                            onClick = onStartContainer,
                            enabled = !uiState.isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("start_container_button")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("启动容器")
                        }
                    }

                    uiState.containerState == ContainerState.RUNNING -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStopContainer,
                                enabled = !uiState.isBusy,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = anuxColors.dangerContainer,
                                    contentColor = anuxColors.danger
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("stop_container_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("停止容器")
                            }

                            FilledTonalButton(
                                onClick = onOpenConsole,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("open_console_button")
                            ) {
                                Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("打开控制台")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstallProgressCard(
    stage: InstallStage,
    onCancel: () -> Unit,
    onOpenLogs: () -> Unit
) {
    val anuxColors = LocalAnuxColors.current
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("install_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (stage) {
                is InstallStage.Downloading -> {
                    val hasTotal = stage.totalBytes > 0
                    val progress = if (hasTotal) {
                        (stage.bytesRead.toFloat() / stage.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("正在下载 Rootfs (.tar.gz)", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = if (hasTotal) "${(progress * 100).toInt()}%" else formatBytes(stage.bytesRead),
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (hasTotal) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val sizeText = if (hasTotal) {
                            "${formatBytes(stage.bytesRead)} / ${formatBytes(stage.totalBytes)}"
                        } else {
                            formatBytes(stage.bytesRead)
                        }
                        val speedText = if (stage.speedBytesPerSec > 0) {
                            "${formatBytes(stage.speedBytesPerSec)}/s"
                        } else {
                            "连接中…"
                        }
                        Text(
                            text = "$sizeText  ·  $speedText",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("取消")
                        }
                    }
                }

                is InstallStage.MovingArchive -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("正在将压缩包移至 /data/local/tmp …", style = MaterialTheme.typography.titleMedium)
                    }
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }

                is InstallStage.Extracting -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.FolderZip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("解压中（toybox gzip + tar）", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = if (stage.extractedKb > 0) formatBytes(stage.extractedKb * 1024L) else "进行中",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    LinearProgressIndicator(
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "正在解压到 ${ContainerRepository.CONTAINER_ROOT}，完成后将自动删除临时压缩包。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                is InstallStage.Error -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = anuxColors.danger,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "安装失败",
                            style = MaterialTheme.typography.titleMedium,
                            color = anuxColors.danger
                        )
                    }
                    Text(
                        text = stage.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedButton(
                        onClick = onOpenLogs,
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("查看详细错误日志")
                    }
                }

                InstallStage.Idle -> Unit
            }
        }
    }
}

@Composable
private fun RootDeniedCard(onRetryRoot: () -> Unit) {
    val anuxColors = LocalAnuxColors.current
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = anuxColors.dangerContainer.copy(alpha = 0.6f)),
        border = BorderStroke(1.dp, anuxColors.danger.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "需要 KernelSU Root 授权",
                style = MaterialTheme.typography.titleMedium,
                color = anuxColors.danger
            )
            Text(
                text = "AnuxOS 需要 Root 权限来解压 rootfs 至 /data/local/linux/ubuntu 并执行 proc/sysfs/dev 挂载与 chroot。请在 KernelSU 管理器中允许本应用获取超级用户权限后点击重新检测。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            OutlinedButton(
                onClick = onRetryRoot,
                modifier = Modifier.height(48.dp)
            ) {
                Text("重新检测 Root")
            }
        }
    }
}

@Composable
private fun DiskUsageCard(
    containerUsedBytes: Long,
    dataFreeBytes: Long,
    dataTotalBytes: Long,
    containerState: ContainerState
) {
    val usedRatio = if (dataTotalBytes > 0L) {
        ((dataTotalBytes - dataFreeBytes).toFloat() / dataTotalBytes.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("disk_usage_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "磁盘占用",
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Text(
                    text = if (containerState == ContainerState.NOT_INSTALLED) {
                        "未安装"
                    } else {
                        formatBytes(containerUsedBytes)
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            LinearProgressIndicator(
                progress = { usedRatio },
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "/data 可用 ${formatBytes(dataFreeBytes)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "总容量 ${formatBytes(dataTotalBytes)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun BackgroundGuardsCard(
    isBatteryWhitelisted: Boolean,
    isNotificationGranted: Boolean,
    onRequestBatteryWhitelist: () -> Unit,
    onRequestNotificationPermission: () -> Unit
) {
    val anuxColors = LocalAnuxColors.current
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = 1.dp,
            color = if (!isBatteryWhitelisted) anuxColors.warning.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("background_guards_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "后台保活与权限引导",
                style = MaterialTheme.typography.titleMedium
            )

            // Battery Optimization Whitelist Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isBatteryWhitelisted) Icons.Default.BatteryChargingFull else Icons.Default.BatteryAlert,
                        contentDescription = null,
                        tint = if (isBatteryWhitelisted) anuxColors.running else anuxColors.warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (isBatteryWhitelisted) "已加入电池白名单" else "建议加入电池优化白名单",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = if (isBatteryWhitelisted) {
                                "系统不会在后台限制 AnuxOS 前台服务"
                            } else {
                                "防止 ColorOS/Android 强杀容器后台服务"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!isBatteryWhitelisted) {
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onRequestBatteryWhitelist,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("battery_whitelist_button")
                    ) {
                        Text("去设置")
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "已授权",
                        tint = anuxColors.running,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Notification Permission Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (isNotificationGranted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff,
                        contentDescription = null,
                        tint = if (isNotificationGranted) anuxColors.running else anuxColors.warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = if (isNotificationGranted) "常驻通知权限已开启" else "需要通知权限显示停止按钮",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "容器运行时通知栏显示「AnuxOS」与「停止」按钮",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (!isNotificationGranted) {
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onRequestNotificationPermission,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("notification_permission_button")
                    ) {
                        Text("授权")
                    }
                } else {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "已开启",
                        tint = anuxColors.running,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EnvironmentSpecsCard(uiState: AnuxUiState) {
    val env = uiState.envInfo
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "运行时环境与内核参数",
                style = MaterialTheme.typography.titleMedium
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EnvTile(
                    icon = Icons.Default.Memory,
                    label = "内核 / SELinux",
                    value = "${env.kernelVersion.substringBefore("-")} · ${env.selinuxMode}",
                    modifier = Modifier.weight(1f)
                )
                EnvTile(
                    icon = Icons.Default.Shield,
                    label = "Root / Shell",
                    value = "${env.rootMethod} · ${if (env.toyboxAvailable) "toybox" else "sh"}",
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EnvTile(
                    icon = Icons.Default.Dns,
                    label = "DNS / 主机名",
                    value = "${uiState.settings.dnsServer} · anux",
                    modifier = Modifier.weight(1f)
                )
                EnvTile(
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    label = "挂载 / 初始化",
                    value = "${env.activeMountCount} 个挂载 · ${if (env.isInitialized) "aid_inet 已就绪" else "待初始化"}",
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EnvTile(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

fun formatBytes(bytes: Long): String {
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
