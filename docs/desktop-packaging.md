# 桌面端构建与验收

## 获取安装包

在 GitHub Actions 的 Desktop 工作流选择对应提交的成功构建，登录对仓库有读取权限的账号后，从 Artifacts 下载目标平台的归档。解压后获取安装包和同目录的 `SHA256SUMS`。两种 Mac 安装包的文件名中包含各自的架构。

| 系统 | Actions 产物 | 原生构建任务 | 播放运行库 |
| --- | --- | --- | --- |
| Debian / Ubuntu x64 | `symphony-desktop-deb` | `:desktop:patchDebDependencies` | 由 apt 安装 LibVLC 3 和基础插件 |
| Windows x64 | `symphony-desktop-windows-x64` | `:desktop:packageMsi :desktop:packageExe` | 内置 Windows x64 LibVLC |
| macOS Apple Silicon | `symphony-desktop-macos-arm64` | `:desktop:packageDmg` | 内置 arm64 LibVLC |
| macOS Intel | `symphony-desktop-macos-x64` | `:desktop:packageDmg` | 内置 x86_64 LibVLC |

Windows 的 MSI 和 EXE 安装相同的应用，任选一个即可。Windows 安装程序未配置发布者签名，Mac 应用尚未使用 Developer ID 签名及公证，系统可能提示来源未验证。CI 产物用于测试，不会自动创建 Release。Linux 的独立 AppImage 脚本不在该矩阵内。

JDK 25 的 [Mac 打包器](https://github.com/openjdk/jdk25u/blob/master/src/jdk.jpackage/macosx/classes/jdk/jpackage/internal/CFBundleVersion.java)要求版本号首段大于零。Mac 包单独使用 `1.0.0`，Linux 与 Windows 沿用 `0.1.0`。跨平台核对同一批构建时，请以 Actions 的提交 SHA 为准。

## 桌面使用差异

| 系统 | 设置和歌单 | 播放会话 | 播放 / 暂停 | 定位与音量 |
| --- | --- | --- | --- | --- |
| Linux | `$XDG_CONFIG_HOME/symphony` | `$XDG_STATE_HOME/symphony` | Ctrl + 空格 | Ctrl + 方向键 |
| Windows | `%APPDATA%\Symphony` | `%LOCALAPPDATA%\Symphony` | Ctrl + 空格 | Ctrl + 方向键 |
| macOS | `~/Library/Application Support/Symphony` | 与设置同目录 | ⌘P | ⌘ + 方向键 |

左右键定位 5 秒，上下键调整 5% 音量。macOS 保留 ⌘空格供 Spotlight 使用。Windows 的目录选择器可直接切换到其他盘符。导出 M3U8 时优先写入跨平台相对路径，跨盘时使用本地文件 URI。

Linux 缺省目录沿用 `~/.config/symphony` 和 `~/.local/state/symphony`。需要使用独立测试配置时，将 `SYMPHONY_DATA_HOME` 指向绝对路径，应用只在其 `config` 和 `state` 子目录保存数据。

## 在本机打包

在目标系统上使用项目的 Gradle Wrapper。使用 JDK 25 启动 Gradle，项目会选择 JetBrains JDK 25 守护进程和 JDK 21 编译工具链。Windows 需有 WiX，macOS 需有 Xcode 命令行工具。Windows 和 macOS 打包还需 Python 3.11+、curl 和首次联网下载运行库。可以用 `-PdesktopPython=解释器路径` 指定 Python。

桌面工作流设置 `ORG_GRADLE_PROJECT_desktopOnly=true`，等效于命令行的 `-PdesktopOnly=true`。该选项排除 Android 应用和 JNI 模块，避免为桌面任务下载 NDK。共享代码和测试音频仍直接使用仓库中的原文件。运行 Android 任务时省略此选项。

```sh
# Debian / Ubuntu
sudo apt-get install dpkg fakeroot libvlc5 vlc-plugin-base xvfb xauth
./gradlew -PdesktopOnly=true -PdesktopCi=true :desktop:jvmTest :desktop:patchDebDependencies
xvfb-run -a python3 -B desktop/packaging/verify_desktop.py linux-x64

# macOS 原生架构，Intel 机器将末尾参数换成 macos-x64
./gradlew -PdesktopOnly=true -PdesktopCi=true :desktop:jvmTest :desktop:packageDmg
python3 -B desktop/packaging/verify_desktop.py macos-arm64
```

```powershell
# Windows x64
.\gradlew.bat -PdesktopOnly=true -PdesktopCi=true :desktop:jvmTest :desktop:packageMsi :desktop:packageExe
python -B desktop/packaging/verify_desktop.py windows-x64
```

原始产物位于 `desktop/build/compose/binaries/main`。验收通过后，带校验文件的产物位于 `desktop/build/verified/<平台-架构>`。Desktop 工作流对影响桌面端的推送、PR 及手动运行生效，各任务使用本机架构构建。每个分支按平台和架构分别取消旧任务。单个目标排队或失败时，其他目标仍能独立打包和上传。不同目标不共享原生工具链和 VLC 归档缓存。

Apple Silicon 默认使用 `macos-26`。如果运行页面提示 ARM64 容量不足，且任务未被运行器接收，可在 Actions 里重新运行失败任务。新版工作流进入默认分支后，也可在 **Desktop → Run workflow** 中将 `macos_arm_runner` 选为 `macos-15` 发起一次新构建。两个选项都在 ARM64 机器上执行完整测试和打包。

## 播放运行库

Windows 和 macOS 的打包任务会运行 `:desktop:prepareVlcRuntime`。它使用[固定归档摘要](../desktop/packaging/vlc-checksums.sha256)核对 VideoLAN 官方文件，仅提取动态库和本地音频插件，附上许可证及[来源说明](../desktop/packaging/VLC-NOTICES.md)。离线打包可将原始 ZIP 或 DMG 预放到 `desktop/build/videolan` 后加 `--offline`。缓存命中时同样要验证 SHA-256。

从源码运行 `:desktop:run` 可以使用已安装的同架构 VLC 3。可通过环境变量 `SYMPHONY_VLC_PATH` 指定动态库所在目录，Windows 指向包含 `libvlc.dll` 的目录，Mac 指向 `VLC.app/Contents/MacOS/lib`。JVM 属性 `symphony.vlc.path` 的优先级最高，其后依次是环境变量、安装包资源、VLCJ 系统发现。

## 验收边界

- `-PdesktopCi=true` 强制执行 LibVLC 播放集成测试。无声卡环境使用静音输出插件，测试解码、播放进度、短 MP3 时长、Ogg 定位、暂停恢复和队列状态。正常运行保留系统音频输出。
- 验收脚本检查 JUnit XML，拒绝播放集成套件缺失或跳过。它解开 Deb、执行 MSI 管理解包或只读挂载 DMG，按启动器配置核对应用依赖和播放运行库。
- 解码检查通过本机 JDK 执行测试入口，加载安装包中的 JAR 和对应平台的 LibVLC。含中文、空格、井号和百分号的 FLAC 文件必须开始播放并自然结束。随后脚本启动包内的原生启动器，等待应用扫描曲库并在隔离目录写出会话。
- Windows 的启动及解码检查使用 MSI 解包的应用。脚本另行检查 EXE 文件头，CI 使用 7-Zip 验证 EXE 内嵌安装文件的完整性。
- 手动发布验收仍需检查实际安装、卸载或升级、实体扬声器、系统权限弹窗、不同 DPI 的显示器切换和快捷键。自动测试无法替代这些检查。
