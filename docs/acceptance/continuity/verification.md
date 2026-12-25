# 构建、测试与设备核验记录

[验收索引](README.md) · [实现说明](implementation.md) · [桌面功能](desktop.md) · [缩放对照](display.md) · [歌单回归](playlists.md) · [Pixel](phone.md) · [小米平板](tablet.md) · [独立模拟平板](emulator.md)

验收日期为北京时间 2026 年 12 月 14 日至 15 日。比较基线是 `origin/main` 的 `2b6931392cf71bc778ccaf7c3908fb1d58388d35`。实现与测试使用工作区代码，不能用三个设计文档提交的 Git 哈希识别二进制。各阶段用文件摘要区分。没有推送远端。

## 主机测试

最后一次用 Wrapper 单独给六个目标加 `--rerun`，Gradle 的任务日志确认六项都实际执行，结果为 `BUILD SUCCESSFUL`。下表按各模块 `build/test-results` 下对应测试任务的 JUnit XML 求和。翻译目录校验、设备测试、脚本测试和人工截图均不计入 505。

| 任务 | 执行 | 失败 | 错误 | 跳过 |
|---|---:|---:|---:|---:|
| `:app:testDebugUnitTest` | 228 | 0 | 0 | 0 |
| `:core:jvmTest` | 80 | 0 | 0 | 0 |
| `:i18n:jvmTest` | 6 | 0 | 0 | 0 |
| `:shared-ui:jvmTest` | 62 | 0 | 0 | 0 |
| `:desktop:jvmTest` | 129 | 0 | 0 | 0 |
| **总计** | **505** | **0** | **0** | **0** |

- `:i18n:verifyI18n` 通过，18 个语言资源目录。`:i18n` 的 commonTest 在 JVM 执行。项目没有启用该模块的 Android host test。
- 歌单路径修正前，先以旧的保存算法跑新回归用例，复现 4 个失败。修正后 Android 24 项、共享 UI 6 项、桌面 12 项定向测试全通过。歌单可用数、窄卡片换行修正后又运行 35 项定向回归，Android 14 项、共享 UI 12 项、桌面 9 项均通过。接着对 KWin Wayland 修正运行桌面显示与模型的 16 项定向测试。跨屏修正后先运行桌面缩放与画布定位的 13 项定向测试，再重跑全套。独立的 [Android 操作探针](../../../tools/qa/android-probe.py)离线自测 12 项通过。
- 主机具备 `libvlc5` 和 `vlc-plugin-base`，Debian 版本均为 `2:3.0.24-dmo3`。[VlcjAudioPlaybackIntegrationTest](../../../desktop/src/jvmTest/kotlin/io/github/zyrouge/symphony/desktop/player/VlcjAudioPlaybackIntegrationTest.kt) 的 2 项、[DesktopPlaybackIntegrationTest](../../../desktop/src/jvmTest/kotlin/io/github/zyrouge/symphony/desktop/ui/adapters/DesktopPlaybackIntegrationTest.kt) 的 1 项均执行并通过。覆盖播放到末尾、暂停继续、恢复后定位、重复曲目、曲终暂停。使用真实引擎，不将静音素材的进度变化解释为听感验收。
- `:app:assembleDebug`、`:app:assembleDebugAndroidTest`、`:metaphony:assembleDebugAndroidTest`、`lintRelease`、`:desktop:patchDebDependencies` 和 `:desktop:packageAppImage` 均成功。整组目标复跑 305 个任务，其中 24 个执行，281 个已是最新。随后强制重跑上述六个校验及测试目标。
- Android Release Lint 的 app 报告有 **0 错误、8 警告**。包括语言配置、默认异常处理器、`AppScale.kt` 的 Resources 访问、4 个未使用资源及未启用资源压缩。Metaphony 报告为 `No issues found`。构建还提示 Kotlin 层级模板、Gradle 弃用项以及 Java 原生访问。此轮未升级工具链版本来消除这些警告。

### 红屏回归检查

1. 用 [APK 检查脚本](../../../tools/qa/check-android-dex.py)读取标准 DEX 的 `class_defs`。基线 arm64 与 x86_64 包均检出 3 个重复的项目类，分别为 `NewPlaylistDialogKt` 和两个合成 lambda。都在 `classes8.dex` 和 `classes21.dex` 各出现一次。两个包都返回退出码 1。对本次生成的 5 个 debug APK 分别检查，每包 28 个 DEX、2,907 个项目类、0 个重复定义。此脚本检查未混淆的项目类。它不替代运行时调用验证，不检查全部方法签名，也不支持 DEX 041 容器。
2. 重跑 [RadioQueueReadTest](../../../app/src/test/java/io/github/zyrouge/symphony/services/radio/RadioQueueReadTest.kt) 的 4 项和 [RadioQueueIndexTest](../../../app/src/test/java/io/github/zyrouge/symphony/services/radio/RadioQueueIndexTest.kt) 的 11 项，15 项实际执行，均无失败或跳过。读取测试在 `get(0)` 时强制清空列表，要求返回空值。并发用例另用 1 个线程清空并重建 20,000 次，3 个线程各读取 20,000 次。实机或模拟器的连续点播不保证每次都命中这个时序。
3. [ADB 探针](../../../tools/qa/android-probe.py)识别调试包本身的 `ErrorActivity`。批量执行时用 `--batch`，前台崩溃、指令失败或没有执行任何指令均返回非零状态。ADB 子进程不再继承探针的输入。12 项离线自测包括完整类名、简写类名和输入隔离。另一个临时测试夹具使用了旧版坐标模拟，首次复跑缺少节点数据，补齐测试节点的所属包、名称、边界和点击状态后，文件选择器与权限提示的保护用例通过。
4. 历史验收发现四次旧版红底崩溃，复测结果见[故障记录](README.md#红底错误页的判断)。当前[归档检查](../../../tools/qa/check-acceptance.py)对精选截图逐张解码，采样 64 × 64 个点。RGB 满足 R > 221、G < 40、B < 40 的点超过一半时标为疑似全屏崩溃。这个规则只覆盖 [ErrorComp](../../../app/src/main/java/io/github/zyrouge/symphony/ui/components/ErrorComp.kt) 一类的红底画面，其他错误须结合日志判断。

```bash
uv run --offline --no-project python tools/qa/check-android-dex.py app/build/outputs/apk/debug/*.apk
./gradlew :app:testDebugUnitTest --tests '*RadioQueueReadTest' --tests '*RadioQueueIndexTest' --rerun
uv run --offline --no-project python tools/qa/android-probe.py --self-test
uv run --offline --no-project python tools/qa/check-acceptance.py
```

## 环境与复跑

Debian Linux x86_64，Gradle Wrapper 9.9.1，用 JBR 25.0.4.1 启动 Gradle，Android Studio JBR 21 也在工具链查找路径内。保留系统运行时。部分仓库在下载阶段有 TLS 与连接中断，本机使用临时 Gradle 初始化文件缩小 Google 仓库查找范围，缓存齐备后离线复跑。仓库未改远端依赖地址。

Android 编译平台为 37.1，target 37，min 28。使用 SDK 内置的 `sdkmanager` 补充命令行工具、平台、Build Tools 37.0.0、NDK 30.0.16248370 和 CMake 4.1.2。较大的安装包遇到连接中断时，依据官方 SDK 索引校验下载文件及 ZIP 完整性，并通过本地缓存交回 `sdkmanager` 完成安装。最终命令行工具为 24.0。TagLib 和两层嵌套子模块保持仓库锁定版本 `c1c60ebe`、`df857efc`、`c4ad4af0`，没有修改子模块源码。

下列命令从项目根目录运行。需要 JDK 25、对应的 Android SDK 及 LibVLC 3。首次下载依赖需要正常的仓库访问。配置好缓存后可以加 `--offline`。此处省略本机的临时下载配置。

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
git submodule update --init --recursive
./gradlew :i18n:verifyI18n --rerun :app:testDebugUnitTest --rerun \
    :core:jvmTest --rerun :i18n:jvmTest --rerun \
    :shared-ui:jvmTest --rerun :desktop:jvmTest --rerun
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest \
    :metaphony:assembleDebugAndroidTest lintRelease \
    :desktop:patchDebDependencies :desktop:packageAppImage
uv run --offline --no-project python tools/qa/android-probe.py --self-test
uv run --offline --no-project python tools/qa/check-desktop-scale.py
```

## 当前构建产物

文件位于各模块忽略的 build 目录，重新构建可能改变摘要。下列摘要对应实际核验过的文件。

| 产物 | 相对路径 | SHA-256 |
|---|---|---|
| Linux amd64 | `desktop/build/compose/binaries/main/deb/symphony-desktop_0.1.0_amd64.deb` | `7e94188a5a165990379973fb30055668381f7ee14761b93eca7076f35ad9577e` |
| Android arm64 调试包 | `app/build/outputs/apk/debug/app-arm64-v8a-debug.apk` | `efca0b242eaafe419e6089bbf66ed1f6c6b088a616d06cd3c81184c0cad61d02` |
| Android x86_64 调试包 | `app/build/outputs/apk/debug/app-x86_64-debug.apk` | `b6a26aeb50d973d57ce0a3ce0f87ca4a30fc5ec85f12e85fd40bc2be19038248` |
| 应用仪器测试包 | `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk` | `0f01ede19b3aade3614b23ae8a1c71bebb8b70db9670e229dc6193146c357f79` |
| Metaphony 仪器测试包 | `metaphony/build/outputs/apk/androidTest/debug/metaphony-debug-androidTest.apk` | `18ec999f2e61b440e686bf92e67543fff92944b2e7832976687bbcf77fb4fe85` |

### Linux 启动与打包

桌面程序在本机 KDE 前台启动过，并另外在隔离显示器中复跑各项交互。`dpkg-deb -f` 确认 LibVLC 运行库与插件依赖各出现一次。重复执行依赖修补任务后最终 Deb 摘要不变。用 `dpkg-deb -x` 解包并实际运行 `opt/symphony-desktop/bin/desktop`，没有把 Deb 安装到系统。中途曾在打包任务重建输出目录时从该目录直接启动，运行时找不到 `tzdb.dat`。之后等待打包结束并使用单独的解包目录复验，正常启动。此项目中 `packageAppImage` 生成 `desktop/build/compose/binaries/main/app/desktop` 应用目录，未生成独立的 `.AppImage` 文件。

[桌面冒烟脚本](../../../tools/qa/desktop-smoke.sh)在独立的 Xvfb、配置和状态目录调用 `:desktop:smokeUi`。等待窗口就绪，抓取曲库，再由 AWT Robot 点击首行。只有两帧截图与本次会话文件中的播放进度、首曲路径、队列数量和下标一致才报告成功。最终复验的会话文件为 `queue.0=…/Dawn/01.flac`、`index=0`、6 项、`positionMs=1501`。此前的超时路径会成功退出，现已改成失败退出。

| 点击前 | 点击后 |
|---|---|
| 曲库已扫描出 6 首歌曲 | Afterglow 正在播放，底部出现胶囊 |

复跑可使用 `tools/qa/create-library.sh` 和 `tools/qa/desktop-smoke.sh`。外部工具路径及隔离窗口操作见[桌面记录](desktop.md)。最新包完成了[缩放测量](display.md)。[重复项、快捷键与失联文件复验](playlists.md)单列各自使用的 Debian 包。

## Android 安装和仪器测试

调试包为 `io.github.zyrouge.symphony.debug`，`versionName=2024.12.115-debug`、`versionCode=115`、`arm64-v8a`。使用无线 ADB 指定设备。通过 `am start -W`、前台 Activity、包管理器更新时间、设备上 `base.apk` 的 SHA-256 和应用截图交叉确认。一般采用保留数据的覆盖安装。Pixel 第二轮为复测首次启动，在核实只有 QA 测试数据后重置过本轮调试包，随后重新授权演示目录。小米平板保留调试数据。未触碰正式版。

| 设备 | 实际执行 | 结果及边界 |
|---|---|---|
| Pixel 10 | 覆盖安装、比对 APK、执行两个测试包、冷启动 | 第八轮安装返回 `Success`，设备端摘要匹配。启动 `Status: ok`，`COLD`，`TotalTime=935 ms`。应用元数据 `OK (8 tests)`，耗时 0.185 秒，Metaphony `OK (5 tests)`，耗时 0.044 秒。仅移除本轮新装的两个测试辅助包。[分轮操作记录](phone.md) |
| 小米 Pad 7 Pro | 调试应用覆盖安装、前台操作、截图 | 窄卡片版于 01:56:45 更新，安装返回 `Success`，设备端摘要匹配。启动 `Status: ok`，`LaunchState: UNKNOWN (0)`，`WaitTime=634 ms`。系统在另一次安装辅助 APK 时返回 `INSTALL_FAILED_USER_RESTRICTED`，没有更改系统安全设置或绕过限制。未运行该设备上的两组仪器测试。[分轮操作和截图](tablet.md) |

歌单计数改动前，Pixel 的 `lastUpdateTime` 是 2026-12-15 01:19:51，小米平板是 01:24:58。两台设备各有一条调试版 MainActivity 前台记录，`base.apk` 均与 `a2e44beeb9989752f912648a6595fe6500e156857dd3469389ee2527d623cbbb` 逐一比对一致。

可用数版本在 Pixel 和小米平板分别于 01:45:53、01:45:55 完成保留数据的更新。两个设备的 `base.apk` 均与 `9bfc23c90747839a10fcbdc7f275ee1b65392c5d9d8dd17b2e7f2c85d6ffb2b9` 相同。小米启动 `Status: ok`，`WaitTime=182 ms`。Pixel 后续安装应用仪器包出现超时，检查时前台为 `PlayProtectDialogsActivity`。未代替用户处理提示，未再次执行两组测试，未把安装本体等同于验收通过。Pixel 在此阶段停留在可用数版本。小米平板第七轮核对了 2/3、原样保存和恢复，第八轮核对了三列下的[窄卡片换行](tablet.md#第八轮覆盖升级实测)。

12 月 15 日 09:02:03，Pixel 在系统提示消失后保留数据更新至 `efca0b24…`。重新核对两台设备的 APK 摘要一致。分别在 [Pixel](phone.md#同一调试包的新建歌单复验) 与 [小米平板](tablet.md#第八轮后在同一版本复测手工新建) 创建 QAAuditNew，打开详情后确认 0 首。没有继续在真机安装辅助包。按要求后续仅使用 SymphonyReview。

两台真机在前次文件核对时的 6 个 FLAC、1 个 LRC 和 1 个 M3U 分别匹配演示原件，未遗留 `Dawn/02.flac.qa-hold`。两机均未检出本次测试辅助包。独立模拟器以 x86_64 构建复验首次启动并通过 13 项仪器测试，详见[截图、命令结果与退出限制](emulator.md)。

两台设备在 `rows` 轮均核对了 `0ab9ac4f0179c95d6b05c4216930093e6aa8f92c87ba86100808cfb4ccac7ff0`。当时 Pixel 与平板包管理器更新时间分别为 01:01:23 与 01:01:34，`am start -W` 分别返回 965 ms 和 0 ms，平板复用了前台实例。两台设备的 `topResumedActivity` 都匹配调试包的 `MainActivity`。此轮用于推荐卡和页尾复验，各轮安装包和截图以对应平台记录为准。

### 仪器测试排障

首次 Pixel 测试中，app 有 7/8 项失败，Metaphony 有 5/5 项失败。修复测试数据来源和文件描述符用法后再跑。

- [应用测试](../../../app/src/androidTest/java/io/github/zyrouge/symphony/services/groove/AudioMetadataSourcesInstrumentedTest.kt)通过 instrumentation 的测试上下文加载 assets，使用目标应用缓存及解析器。之前从目标应用找测试资源会提示缺少文件。
- [Metaphony 测试](../../../metaphony/src/androidTest/java/me/zyrouge/symphony/metaphony/AudioMetadataParserTest.kt)复用 `app/src/test/resources`。压缩包资源的文件描述符还带区段偏移，测试先写独立临时文件，再用 `detachFd()` 将其交给 JNI。只修正测试夹具和断言，保留生产逻辑。
- 依据样本标签与字节结构确认标题为 `Demo Audio`，ID3v2.4 的两位艺术家分开，三类音频均长 1 秒。FLAC 剩余音频数据 162 字节、Ogg 剩余 279 字节，期望 1 和 2 kbps。MP3 的 Info 记录 40 帧、16926 字节，期望 130 kbps。同时校验采样率、声道、曲序、专辑、流派和嵌入封面。

为保留调试应用与 SAF 授权，在指定真机上安装测试 APK 后直接执行 AndroidJUnitRunner，未使用可能重新安装目标应用的 Gradle connected 任务。以下展示已授权的测试设备上实际使用的命令形式。`SERIAL` 取自对应设备的 `adb devices -l`。新安装测试包需要设备允许，确认已有同名辅助包时不覆盖。

```bash
adb="$ANDROID_HOME/platform-tools/adb"
pkg=io.github.zyrouge.symphony.debug
"$adb" -s "$SERIAL" install -t -r app/build/outputs/apk/debug/app-arm64-v8a-debug.apk
"$adb" -s "$SERIAL" shell pm path "$pkg"
"$adb" -s "$SERIAL" shell dumpsys package "$pkg" | grep -E 'firstInstallTime|lastUpdateTime|versionName'
"$adb" -s "$SERIAL" install -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
"$adb" -s "$SERIAL" shell am instrument -w -r "$pkg.test/androidx.test.runner.AndroidJUnitRunner"
"$adb" -s "$SERIAL" install -t metaphony/build/outputs/apk/androidTest/debug/metaphony-debug-androidTest.apk
"$adb" -s "$SERIAL" shell am instrument -w -r me.zyrouge.symphony.metaphony.test/androidx.test.runner.AndroidJUnitRunner
"$adb" -s "$SERIAL" shell am start -W -n "$pkg/io.github.zyrouge.symphony.MainActivity"
```

## 证据与限制

- [生成曲库](../../../tools/qa/create-library.sh)含 6 首两分钟静音 FLAC、外置 LRC 和 M3U。专用桌面副本与 Android 调试目录使用该套素材。失联测试只改动已确认身份的测试素材。普通曲库中未进行删除、重命名或覆盖测试。
- 参考[平板操作偏差](tablet.md)，脚本误点过两次“欢迎参与贡献”横幅，系统收到打开上游贡献页面的请求。没有操作或抓取外部页面，无法确认网页是否加载。之后的探针在每次动作前检查前台和目标控件，拒绝含糊、失焦及已知外部入口。
- [归档脚本](../../../tools/qa/archive-shots.py)使用原始 PNG，剥离元数据，按无损 WebP 编码，核对单帧、分辨率和解码后的 RGBA 摘要。只纳入应用界面。设备配对信息、系统选择器和个人桌面画面不进入归档。
- 截图记录可见行为。定时、文件保存、跨进程恢复、原始序号与播放进度还结合时间、文件和自动化断言判断。各平台报告明确标注修改批次及未覆盖项，不能把多轮累计结果解释为最后一个包的全部手工回归。
