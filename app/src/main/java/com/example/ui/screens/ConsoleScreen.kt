package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ConsoleOutputBlock
import com.example.model.ContainerState
import com.example.ui.AnuxUiState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAnuxColors

private val QUICK_COMMANDS = listOf(
    "uname -a && hostname",
    "cat /etc/os-release",
    "id && groups _apt",
    "cat /etc/resolv.conf",
    "apt update",
    "df -h",
    "ls -la /mnt/sdcard"
)

@Composable
fun ConsoleScreen(
    uiState: AnuxUiState,
    onRunCommand: (String) -> Unit,
    onClearConsole: () -> Unit,
    onStartContainer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val anuxColors = LocalAnuxColors.current
    val clipboard = LocalClipboardManager.current
    var commandInput by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isRunning = uiState.containerState == ContainerState.RUNNING

    LaunchedEffect(uiState.consoleBlocks.size, uiState.consoleBlocks.lastOrNull()?.stdout?.size) {
        if (uiState.consoleBlocks.isNotEmpty()) {
            listState.animateScrollToItem(uiState.consoleBlocks.lastIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 800.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "chroot 控制台",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = if (isRunning) {
                            "root@anux · unshare -u + chroot /usr/bin/env -i"
                        } else {
                            "容器当前未运行，请先启动容器"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isRunning) anuxColors.running else anuxColors.warning
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            val text = uiState.consoleBlocks.joinToString("\n\n") { block ->
                                buildString {
                                    appendLine("root@anux:~# ${block.command}")
                                    block.stdout.forEach { appendLine(it) }
                                    block.stderr.forEach { appendLine("[stderr] $it") }
                                    block.exitCode?.let { appendLine("[exit $it]") }
                                }
                            }
                            if (text.isNotBlank()) {
                                clipboard.setText(AnnotatedString(text))
                            }
                        },
                        enabled = uiState.consoleBlocks.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "复制终端输出"
                        )
                    }
                    IconButton(
                        onClick = onClearConsole,
                        enabled = uiState.consoleBlocks.isNotEmpty(),
                        modifier = Modifier.testTag("clear_console_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "清空控制台"
                        )
                    }
                }
            }

            if (!isRunning && uiState.containerState == ContainerState.INSTALLED_STOPPED) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = anuxColors.warningContainer,
                    border = BorderStroke(1.dp, anuxColors.warning.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "容器尚未挂载启动，无法执行 chroot",
                            style = MaterialTheme.typography.bodySmall,
                            color = anuxColors.warning,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = onStartContainer,
                            enabled = !uiState.isBusy,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("立即启动")
                        }
                    }
                }
            }

            // Quick commands row
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(QUICK_COMMANDS) { preset ->
                    AssistChip(
                        onClick = {
                            if (isRunning) {
                                onRunCommand(preset)
                            } else {
                                commandInput = preset
                            }
                        },
                        label = {
                            Text(
                                text = preset,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }

            // Terminal Output Area
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = anuxColors.terminalBg,
                border = BorderStroke(1.dp, anuxColors.terminalBorder),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("console_output_panel")
            ) {
                if (uiState.consoleBlocks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Terminal,
                                contentDescription = null,
                                tint = anuxColors.terminalPrompt.copy(alpha = 0.65f),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "输入 Linux 命令并在容器内执行",
                                style = MaterialTheme.typography.titleMedium,
                                color = anuxColors.terminalStdout
                            )
                            Text(
                                text = "示例：uname -a、apt update、id _apt、ls /mnt/sdcard\n点击上方快捷命令芯片可直接运行。",
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(14.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(uiState.consoleBlocks, key = { it.id }) { block ->
                                ConsoleBlockItem(
                                    block = block,
                                    onReuseCommand = { commandInput = block.command }
                                )
                            }
                        }
                    }
                }
            }

            // Recent History Chips
            if (uiState.commandHistory.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(uiState.commandHistory.take(6)) { hist ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.clickable { commandInput = hist }
                        ) {
                            Text(
                                text = hist,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .widthIn(max = 180.dp)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Command Input Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        Text(
                            text = "输入命令，如 apt update",
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    },
                    prefix = {
                        Text(
                            text = "# ",
                            fontFamily = JetBrainsMonoFontFamily,
                            color = anuxColors.terminalPrompt
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank()) {
                                val cmd = commandInput
                                commandInput = ""
                                onRunCommand(cmd)
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("console_command_input")
                )

                FilledIconButton(
                    onClick = {
                        if (commandInput.isNotBlank()) {
                            val cmd = commandInput
                            commandInput = ""
                            onRunCommand(cmd)
                        }
                    },
                    enabled = commandInput.isNotBlank(),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("console_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "执行命令"
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsoleBlockItem(
    block: ConsoleOutputBlock,
    onReuseCommand: () -> Unit
) {
    val anuxColors = LocalAnuxColors.current
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onReuseCommand),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "root@anux:~# ${block.command}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = anuxColors.terminalPrompt,
                modifier = Modifier.weight(1f)
            )
            if (block.exitCode != null) {
                val ok = block.exitCode == 0
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (ok) anuxColors.runningContainer else anuxColors.dangerContainer
                ) {
                    val durText = block.durationMs?.let { " · ${it}ms" } ?: ""
                    Text(
                        text = "exit ${block.exitCode}$durText",
                        fontFamily = JetBrainsMonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (ok) anuxColors.running else anuxColors.danger,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (block.isRunning) {
            LinearProgressIndicator(
                color = anuxColors.terminalPrompt,
                trackColor = anuxColors.terminalBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            )
        }

        if (block.stdout.isNotEmpty()) {
            Text(
                text = block.stdout.joinToString("\n"),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = anuxColors.terminalStdout
            )
        }

        if (block.stderr.isNotEmpty()) {
            Text(
                text = block.stderr.joinToString("\n"),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.5.sp,
                lineHeight = 17.sp,
                color = anuxColors.terminalStderr
            )
        }
    }
}
