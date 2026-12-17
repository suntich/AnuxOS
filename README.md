# AnuxOS — Android Root Linux 容器管理器（第一阶段）

<p align="center">
  <b>AnuxOS</b> 是一个基于 Android Root (KernelSU) 与 chroot 技术的高性能 Linux 容器工作站管理器，旨在让移动设备原生运行完整的 Linux 发行版（如 Ubuntu arm64）。
</p>

---

## 📌 第一阶段定位与功能范围

本阶段（Phase 1）专注于**「容器生命周期与底层系统管理」**，不包含任何图形桌面/X11/VNC窗口显示功能：
1. **设备状态首页**：实时监测 Root 授权状态（已授权/未授权）、容器状态（未安装/已安装未运行/运行中）、`/data` 磁盘占用以及内核与 SELinux 环境参数。
2. **Rootfs 智能下载与解压**：支持自定义或使用预设镜像源（如 Ubuntu 24.04/22.04 LTS 官方与国内清华源）下载 `.tar.gz` 压缩包到 `/data/local/tmp`，通过 Root 调用 `toybox gzip -dc | tar -xf - -C /data/local/linux/ubuntu` 高效解压并自动清理临时文件。
3. **严格校验的挂载引擎**：
   - 依次挂载 `proc`、`sysfs`、`--rbind /dev`、`/dev/shm`（tmpfs 50%）、`/tmp`、`/storage/emulated/0`（绑定至 `/mnt/sdcard`）。
   - 写入 `/etc/resolv.conf`（默认 `223.5.5.5`，可在设置中修改）、`/etc/hostname` (`anux`) 与 `/etc/hosts`。
   - 首次启动自动在容器内创建 `aid_inet` 组 (`gid 3003`) 并将 `root` 与 `_apt` 加入该组，确保 `apt` 具备完整网络访问能力。
   - 每一步操作严格检查返回值，失败时中止并输出真实的错误日志。
4. **安全卸载与清理**：停止时自动扫描 `/proc/*/root` 指向容器的活跃进程并安全终止 (`TERM` -> `KILL`)，按路径长短倒序逆向执行 `umount -l`，并最后验证 `/proc/mounts` 确认无残留挂载。
5. **常驻后台保活服务**：启动容器时同步拉起带有「停止」按钮的常驻前台服务（`FOREGROUND_SERVICE_SPECIAL_USE`），引导用户加入电池白名单，防止系统强杀后台。
6. **chroot 交互控制台**：在容器内通过 `unshare -u chroot` 执行 Linux 命令，支持实时流式输出 `stdout` / `stderr`、退出码、耗时、快捷命令芯片及命令历史。

---

## 📱 已测设备基准事实
- **机型**：一加 Ace 3V（骁龙 7+ Gen 3，Android 14，内核 6.1 GKI）
- **Root 方案**：KernelSU
- **SELinux 状态**：Enforcing（保持不变）
- **内核支持**：`mnt/uts/net` 命名空间、`overlayfs`、`FUSE`、`binfmt_misc`、`memfd`
- **系统环境**：Android `toybox`（提供 `tar`、`unshare`、`mount`、`umount`、`gzip`）

---

## 🚀 技术栈
- **语言**：Kotlin 2.x
- **UI 框架**：Jetpack Compose + Material 3 (Obsidian & Luminous Mint-Cyan 沉浸式暗色美学)
- **Root 交互**：libsu (`com.github.topjohnwu.libsu`)，原生支持 KernelSU `--mount-master`
- **异步处理**：Kotlin Coroutines & StateFlow
- **本地存储**：JetDataStore Preferences

---

## 📦 GitHub Actions 自动编译发布 (v0.01beta)

本项目已配置 GitHub Actions 自动构建流水线 (`.github/workflows/release.yml`)。每当代码更新推送到 GitHub 主分支或打上 Tag 时，Action 将自动：
1. 配置 JDK 17 与 Android SDK 构建环境。
2. 运行 `./gradlew assembleDebug` 编译生成未签名 APK。
3. 自动创建或更新 `v0.01beta` Release 并上传编译好的 APK 文件供用户下载安装。
