package com.example.root

import com.example.BuildConfig
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class ShellExecResult(
    val code: Int,
    val stdout: List<String>,
    val stderr: List<String>
) {
    val isSuccess: Boolean get() = code == 0

    fun formattedOutput(): String {
        val parts = mutableListOf<String>()
        if (stdout.isNotEmpty()) {
            parts.add("STDOUT:\n" + stdout.joinToString("\n"))
        }
        if (stderr.isNotEmpty()) {
            parts.add("STDERR:\n" + stderr.joinToString("\n"))
        }
        if (parts.isEmpty()) {
            parts.add("(无输出，退出码: $code)")
        } else {
            parts.add("退出码: $code")
        }
        return parts.joinToString("\n")
    }
}

class RootShellManager {

    private val shellInitMutex = Mutex()

    companion object {
        fun configureLibsu() {
            Shell.enableVerboseLogging = BuildConfig.DEBUG
            Shell.setDefaultBuilder(
                Shell.Builder.create()
                    .setFlags(Shell.FLAG_MOUNT_MASTER)
                    .setTimeout(30)
            )
        }

        fun shellQuote(value: String): String {
            return "'" + value.replace("'", "'\"'\"'") + "'"
        }
    }

    private suspend fun getOrCreateRootShell(forceReopen: Boolean = false): Shell =
        shellInitMutex.withLock {
            withContext(Dispatchers.IO) {
                if (forceReopen) {
                    runCatching { Shell.getCachedShell()?.close() }
                }
                var shell = Shell.getShell()
                if (!shell.isRoot) {
                    // Fallback in case a su binary rejects --mount-master
                    runCatching { shell.close() }
                    shell = Shell.Builder.create()
                        .setTimeout(30)
                        .build()
                }
                shell
            }
        }

    suspend fun checkRoot(forceReopen: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val shell = getOrCreateRootShell(forceReopen = forceReopen)
        if (!shell.isRoot) return@withContext false
        val result = shell.newJob().add("id -u").exec()
        result.isSuccess && result.out.firstOrNull()?.trim() == "0"
    }

    suspend fun exec(command: String): ShellExecResult = withContext(Dispatchers.IO) {
        val shell = getOrCreateRootShell()
        if (!shell.isRoot) {
            return@withContext ShellExecResult(
                code = -1,
                stdout = emptyList(),
                stderr = listOf("未获得 Root 权限（KernelSU 授权未开启或已拒绝）")
            )
        }
        val stdout = mutableListOf<String>()
        val stderr = mutableListOf<String>()
        val result = shell.newJob()
            .add(command)
            .to(stdout, stderr)
            .exec()
        ShellExecResult(
            code = result.code,
            stdout = stdout,
            stderr = stderr
        )
    }

    suspend fun execStreaming(
        command: String,
        onStdoutLine: (String) -> Unit,
        onStderrLine: (String) -> Unit
    ): ShellExecResult = withContext(Dispatchers.IO) {
        val shell = getOrCreateRootShell()
        if (!shell.isRoot) {
            val msg = "未获得 Root 权限"
            onStderrLine(msg)
            return@withContext ShellExecResult(-1, emptyList(), listOf(msg))
        }
        val stdoutList = mutableListOf<String>()
        val stderrList = mutableListOf<String>()

        val outCallback = object : CallbackList<String>() {
            override fun onAddElement(e: String) {
                stdoutList.add(e)
                onStdoutLine(e)
            }
        }
        val errCallback = object : CallbackList<String>() {
            override fun onAddElement(e: String) {
                stderrList.add(e)
                onStderrLine(e)
            }
        }

        val result = shell.newJob()
            .add(command)
            .to(outCallback, errCallback)
            .exec()

        ShellExecResult(
            code = result.code,
            stdout = stdoutList,
            stderr = stderrList
        )
    }
}
