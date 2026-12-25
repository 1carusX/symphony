# Android 播放异常与进度恢复验收

[功能测试总表](../README.md) · [上轮故障时间线](../ui-closure/README.md#android-11-播放异常) · [主机测试统计](data/host-tests.tsv) · [构建摘要](data/builds.sha256)

本轮于北京时间 2026-12-25 在 Debian x86_64 测试，基于 `80007701` 与工作区改动构建。沿用原有界面和音频元数据实现。本页记录的 P1、P2 来自上轮 UI 验收，12 月 16 日的[媒体按键与定时器问题](../regression.md)单独保留。

**P1 和 P2 的应用侧修复已通过回归。** Android 11 的系统音频服务两次崩溃，应用都自动暂停并保留原队列。同一调试包在对照环境中完成续播、换曲和媒体键测试。Android 11 和 13 均找回前台强停前已保存的暂停点与来源。另修复了暂停恢复时启动前台服务导致的崩溃。

## 验收结果

| 范围 | 结果 | 证据 |
|---|---|---|
| 主机、构建、Lint | 543 项通过，0 项跳过。R8 通过。Lint 有 8 条既有警告 | [各套件明细](data/host-tests.tsv) · [产物摘要](data/builds.sha256) |
| Android 13 仪器测试 | 应用 13/13、Metaphony 5/5 通过 | [安装摘要和运行结果](data/android13.txt) |
| Android 11 仪器测试 | 应用 13/13、Metaphony 5/5 通过 | [安装摘要和运行结果](data/android11.txt) |
| Android 11 音频失联与强停 | 系统服务崩溃后保留 Drift 和 Echoes，能手动定位。重启应用恢复 44,000 ms 和搜索来源，系统音频仍不可用 | [日志](data/android11-drift.txt) · [队列和会话](data/android11-drift.tsv) |
| Android 11 歌曲页点播 | 点播 Afterglow 时系统音频服务再次崩溃，应用暂停，保留全部 6 首，可手动定位到 30,000 ms | [事件](data/android11-afterglow.txt) · [队列和会话](data/android11-afterglow.tsv) |
| Android 11 同包对照 | Afterglow、Bluehour 和 Drift 均能播放并推进进度，6 条系统媒体指令通过 | [混音器和服务](data/android11-control.txt) · [队列采样](data/android11-control.tsv) · [指令与复测](data/android11-pause.txt) |
| Android 13 前台强停 | 新进程恢复第 2 首、43,750 ms、全部 6 首的顺序和来源。主动停止后再启动的队列为空 | [队列和会话](data/android13-session.tsv) · [进程与服务](data/android13-foreground.txt) |
| Android 13 媒体操作 | 独立派发的 6 条播放、暂停、切换指令均符合预期。原脚本受系统等待框影响中止 | [系统指令记录](data/android13-controls.txt) |
| 暂停恢复时前台服务超时 | 旧实现触发崩溃。修复后两次恢复仍能操作，继续播放时服务进入前台 | [异常栈](data/notification-before.txt) · [复测过程](#本轮发现并修复的通知服务异常) |

**真机范围。** 本轮 ADB 未检测到可用真机。历史 [Pixel 10 记录](../pixel/README.md)对应 12 月 16 日的旧包。当前 ARM64 调试包已构建并核对摘要，尚未在真机上验证扬声器、耳机、蓝牙切换或后台持续播放。

## Android 实操过程

| Android 11 · 恢复搜索队列 | Android 13 · 恢复全部歌曲队列 |
|---|---|
| ![重启后 Drift 暂停在 44 秒，下一首为 Echoes](android11-after.webp) | ![重启后 Bluehour 暂停在 43 秒，待播 4 首](foreground-after.webp) |

### Android 11 · Jazz 筛选后音频服务崩溃

使用上轮专用 `x86` 设备的工作副本，540 × 1170、240 dpi、三键导航、英文界面。覆盖安装当前调试包，仅授权 `Music/SymphonyQA`。当次测试使用软件模拟，关闭宿主音频和模拟器的硬件音频输出。系统日志使用虚拟机时间，[队列和会话表](data/android11-drift.tsv)使用主机采样时间。两者均为北京时间，虚拟机时钟有偏差，时间顺序按各自的记录核对。

1. 6 首歌按 Jazz 筛到 Drift 和 Echoes。点播 Drift 后系统会话短暂为播放态。设备时间 10:51:43，系统 `audioserver` 因 IAudioFlinger 命令 22 超时收到 SIGABRT。10:51:49，调试包的媒体线程 3357 收到 `MediaPlayer (1, -19)`。此次是系统实际报错。详见[系统日志和操作记录](data/android11-drift.txt)。
2. 应用自动暂停在 Drift，未删除歌曲或切到 Echoes。没有观察到有效播放进度。打开播放器时系统导航栏发生一次 5,006 ms 的触摸超时，进程是 `com.android.systemui`。选择等待后继续。播放阶段没有查到 Symphony 的无响应、崩溃或错误页记录。
3. `media.audio_flinger` 和 `media.audio_policy` 都查不到时，仍能手动定位、查看队列和重试原曲。存档与媒体会话均到 44,000 ms。点击重试后没有恢复播放，系统会话仍为暂停。核对媒体键目标后再发送系统暂停键。
4. 仍处在前台时直接强停进程 3330。进程消失后，存档还在，系统会话消失。新进程 4607 在相同系统故障下恢复了两首歌、来源 Search results、顺序和 44,000 ms 暂停点。当时对比 Android 11 强停前后的队列页，仅顶部露出的底层页面有差异。从 y=68 至底部的 595,080 个像素完全相同。

### Android 11 · 歌曲页直接点播

退出专用模拟器再启动，不加载快照。核对了三份安装包和八份测试文件，均与前次一致。启动应用前磁盘仍保留搜索队列，启动后恢复 Drift，暂停在 44,000 ms。启动阶段有一次[窗口获焦超时](data/android11-focus.txt)，选择等待后操作。此次点播前，三项音频服务都已注册。

从歌曲页点播第一首 Afterglow。设备时间 11:05:25，另一个 `audioserver` 因 IAudioFlinger 命令 1 超时崩溃，11:05:29 应用媒体线程 2972 收到 `(1, -19)`。应用暂停在 Afterglow，保留全部 6 首，来源切换到 All songs。仍能打开播放器并手动定位到 30 秒。[系统日志](data/android11-afterglow.txt)和[队列采样](data/android11-afterglow.tsv)未显示点播后应用无响应或跳歌。

两条入口均能触发系统音频异常。自动暂停和保留队列已在现场验证。故障时两首歌都没有可确认的自然走时，44 秒和 30 秒来自手动定位。

### Android 11 · 同包对照和媒体键

第三轮仍用同一工作副本，应用、仪器测试包和曲库文件的摘要都相同。这次启用虚拟音频输出，并等系统负载下降再打开应用。重启过程、负载和音频配置都有变化，无法断定前两次系统故障由哪一项引起。

1. **续播和换曲。** 恢复上轮 Afterglow 的 30,000 ms 暂停点。点击继续播放后，磁盘进度推进到 60,110 ms。发送暂停前检查媒体键目标时显示 Afterglow，完成后已到下一首 Bluehour，停在 13,697 ms。主机查询有延迟，无法确定具体换曲时刻。
2. **六条系统媒体指令。** Bluehour 从 9,500 ms 开始，连续两次播放都保持播放，两次暂停都为 54,822 ms，接着两次切换先播放再暂停，停在 78,344 ms。[早期失败、独立取样与 A-01 复跑记录](data/android11-pause.txt)保留了完整过程。本轮未重跑 A-02 定时器交互。
3. **同一搜索队列。** Jazz 筛选后再点播 Drift，来源和顺序摘要与第一次故障时一致。播放中存档推进到 15,092 ms。点击迷你播放器暂停后，存档和系统会话均为 79,630 ms。再次打开播放器，位置和会话更新时间未变。详见[16 次队列及会话采样](data/android11-control.tsv)。
4. **Android 混音器。** [AudioFlinger 记录](data/android11-control.txt)显示主输出线程累计写入帧数从 15,169,968 增至 16,751,088，暂停后采样为 19,179,376。活动音轨数为 0 → 1 → 0，中间唯一的活动音轨属于调试包进程 2776。三次采样的音频进程均为 389，结束时三项服务仍可查到。对照时段的日志未见应用崩溃、无响应或音频服务重启。暂停后轨道的 `Underruns` 字段为 5,744，未验证连续输出质量。

**为什么调整采样。** 旧脚本固定等 1.25 秒后只读一次，会把暂停期间的中间位置当作最终位置。单独发一次暂停，先读到 56,726 ms，随后稳定在 57,136 ms。再发一次暂停，连续三次位置和更新时间均未变。同一 APK 复跑时，[脚本](../../../../tools/qa/check-android-player.py)在每条指令后最多读取 8 次，首次暂停要求连续三次位置相同，重复暂停从第一份样本起就必须与前次稳定值完全一致。

### Android 13 · 前台强停和来源

测试使用 `x86_64` 调试包，540 × 1170、240 dpi、英文界面。仅通过系统文件选择器授权 `Music/SymphonyQA`。核对了[应用存档及系统会话](data/android13-session.tsv)和[前台窗口、进程事件及服务记录](data/android13-foreground.txt)。

1. 新包启动时保留了前一版 Bluehour 的 8,923 ms 暂停点。打开队列后点击进度条，新的存档和系统会话均更新到 43,750 ms。
2. 在 `MainActivity` 仍为前台、系统会话已暂停、当前曲目及进度与存档一致时，直接执行 `am force-stop`。系统事件记录进程 4926 被终止，从启动到强停未见 `onPause`。进程消失后存档仍在，媒体会话已消失。
3. 在同一开机周期重启调试包。歌曲页选中第二首，进程 5291 和新媒体会话均已建立。恢复后仍暂停在 43,750 ms，来源为 All songs。队列共 6 首，下标为 1，后面依次是 Cascade、Drift、Echoes、Fireflies。当时对比 Android 13 强停前后的队列页，排除顶部 36 px 系统栏后，剩余 612,360 个像素全部相同。
4. 点击继续后，`RadioNotificationService` 进入前台，启动计数为 1，通知编号 69421。播放中读到磁盘进度 73,892 ms，系统仍报告播放中。通过系统媒体键暂停后，暂停界面、会话与存档均指向同一首，后两者均为 79,922 ms。会话播放时的 `position` 是基准值，不能直接当成实时进度。

**媒体键和主动停止**。系统等待框反复取得窗口焦点，要求应用窗口始终持有焦点的原脚本中止。这次改在专用模拟器上独立派发六条媒体指令。每条都校验前台 Activity、系统媒体键目标、曲名、歌手和专辑，只允许测试应用或系统等待框位于最前。重复播放保持播放，重复暂停都停在 56,540 ms，后两次切换先播放再暂停。系统停止后存档清空，媒体会话停用，前台播放服务移除。再次启动仍没有恢复旧队列。[六条指令和停止记录](data/android13-controls.txt)。

### 本轮发现并修复的通知服务异常

较早的调试包在播放并暂停第二首后，通过前台校验强停了进程 3113。重启应用时模拟器中断。重启虚拟机后，应用未运行时磁盘存档仍为 8,923 ms。进程 2282 恢复了曲目和暂停点，约 39 秒后进入应用错误页。这次不计为成功的同一开机周期复测。

[主线程栈](data/notification-before.txt)显示 `ForegroundServiceDidNotStartInTimeException`。恢复到暂停时就请求了前台服务，系统在期限内没有收到前台通知。原代码先发送启动请求、后保存首条通知，取消时还会丢失待发通知。栈能确认启动超时，无法确定当次错过期限的具体原因。

[通知管理](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioNotificationManager.kt)现在为冷启动的暂停队列发布普通媒体通知。实际开始播放后才请求前台服务。先记录通知，再发请求。等待期间保留最新状态。服务收到已取消的请求也会[先满足系统的前台要求并立即停止](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioNotificationService.kt)。同时修正了播放、暂停操作的通知标签。新包在两次暂停恢复后均超过原报错时间点，仍能继续操作。

## P1 · 音频服务异常恢复

旧包在 Android 11 软件模拟器播放 Drift 时，系统 audioserver 先崩溃。收到 `MediaPlayer (1, -19)` 后，应用把当前曲目当坏文件移除，立即切到预加载的下一首。主线程在读取播放参数时等待 Binder，导致暂停操作超时。移除和结束回调还各有一条切歌路径，[现场栈](../ui-closure/data/android11-playback.txt)只证实第一次请求已经阻塞。

- [RadioPlayer](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioPlayer.kt) 将原生播放器的创建、准备、播放、进度查询、变速、音频焦点请求和释放放到同一条工作线程。界面、队列和系统会话读取进度快照。默认倍速不读写播放参数。
- [错误分类](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/PlaybackFailure.kt)将输出失联、服务超时和播放参数被拒与文件错误分开。[Radio](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/Radio.kt) 收到输出故障后暂停，保留曲目和进度，取消预加载，等用户重试。文件确实打不开时，只由结束处理选择后继曲目。
- 播放请求仍有效且底层成功启动后才发布播放态。准备期间的暂停、切歌和旧播放器迟到的回调不会启动新曲目。[媒体会话](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioSession.kt)取消过期的封面更新，避免旧状态覆盖新状态。

## P2 · 前台强停与播放来源

[旧包实测](../ui-closure/README.md#播放卡和交互)中，先退后台再结束进程可以恢复暂停点，来源显示为“播放队列”。前台直接强停后，新队列未恢复。原实现只在生命周期回调中保存，存档没有来源字段。

- [队列存档](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioQueue.kt)继续读取旧的五列与六列记录。新记录可选第七列保存点播时的显示名，支持分隔符、换行和 Unicode。旧记录和来源损坏的记录仍可恢复歌曲。保存的是当时的名称，之后重命名歌单或更换语言不会改写历史来源。
- [进度保存](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/QueueCheckpoints.kt)覆盖选曲、队列编辑、暂停、定位和生命周期切换。播放进度每推进 15 秒再保存一次，普通歌词进度更新不会触发整队列写入。后台依次提交，积压时保留最新请求。主动停止清空存档，退出应用保留存档。
- 强停无法保证最后一次磁盘写入完成。恢复点以已写完的快照为准。连续播放时还要考虑进度采样间隔。首次启动、手动重扫的临时空队列不能覆盖有效存档。

## 自动化检查

新增 [播放故障分类](../../../../app/src/test/java/io/github/zyrouge/symphony/services/radio/PlaybackFailureTest.kt)、[存档时机与慢写入](../../../../app/src/test/java/io/github/zyrouge/symphony/services/radio/QueueCheckpointsTest.kt)、[来源与旧数据兼容](../../../../app/src/test/java/io/github/zyrouge/symphony/services/radio/RadioQueueSourceTest.kt)以及[通知启动时序](../../../../app/src/test/java/io/github/zyrouge/symphony/services/radio/PlaybackServiceStartTest.kt)共 17 个主机用例。其中 3 个来源用例先在旧实现失败，随后通过。阻塞写入时连续提交 100 次进度，分别以保留和显式清空结束，两次最终结果均符合预期。

主机共 79 个测试套件，543 项通过，0 失败、0 错误、0 跳过。app 249 项、core 80 项、i18n 6 项、shared-ui 66 项、desktop 142 项。包含 6 项实际使用 LibVLC 的测试。翻译校验、调试包和两套仪器包构建通过，`lintRelease` 为 0 错误、8 条既有警告。R8 混淆压缩通过。5 个调试 APK 各含 28 个 DEX、2,944 个项目类，未发现重复定义。未构建正式签名包。

[设备测试](../../../../app/src/androidTest/java/io/github/zyrouge/symphony/services/radio/RadioRecoveryInstrumentedTest.kt)使用独立设置、测试包内的一秒静音 FLAC 和不存在的文件。阻塞和错误注入只涉及应用的播放线程与回调，不终止系统服务。其他操作使用[原测试曲库](../pixel/fixtures.sha256)。

以下五项属于应用仪器测试，已计入应用总数。

| 场景 | 对照结果 |
|---|---|
| 媒体线程被锁存器阻塞 | 在放行前完成点播、暂停和 420 ms 定位。仍选中重复曲目的第三项，来源和顺序正确。放行后不自动启动 |
| 播放输出失联 | 向已准备的播放器回调送入 `(1, -19)` 及重复的服务故障。两首都保留，停在首曲 380 ms。手动重试只重开该曲，旧错误回调不影响新播放器 |
| 文件不存在 | 真实打开缺失的首曲失败，只选择一次第二首，尊重曲终暂停 |
| 暂停恢复时文件全失联 | 没有有效曲目时清除本次失败的存档，不再重试 |
| 随机队列主动停止 | 先验证随机前的位置映射和来源，再停止。队列与存档均清空 |

### 测试环境的限制

- 两台设备均为软件模拟器。Android 13 和前两次 Android 11 实操使用 `-no-audio`。Android 11 另做了虚拟输出对照。启动命令指定 `-audio alsa`，配置了隔离的空输出，模拟器仍报告 `pa` 驱动初始化失败。宿主侧未观察到该空输出收到音频流。静音样本和系统计数可以验证 Android 内部的播放器和混音器状态，无法确认宿主出声、实际听感或精确播放速率。
- Android 13 初始化期间出现过共享存储挂载超时、System UI 无响应和模拟器进程意外退出（退出码 139）。退出前没有完成的仪器运行不计入通过数，测试曲库和安装包均复核过摘要。为减轻负载，本轮专用虚拟设备暂停了部分预装后台应用，未改动实体设备。
- 在导入曲库前，打开媒体目录设置时，[Android 11](data/android11-focus.txt) 和 [Android 13](data/android13-focus.txt) 分别出现 5,004 ms 和 12,605 ms 的窗口失焦事件超时。第二次启动 Android 11 模拟器后，调试包首次启动又有一次 5,003 ms 的获焦事件超时，当时尚未点播。上述三次事后主线程栈均在 `MessageQueue.nativePollOnce`，没有播放器调用，原因待查。点击等待后可继续选择目录。Android 11 在应用启动前也遇到过 System UI 无响应。上述事件与播放时的系统音频故障分开记录。

## 证据留存与复测方法

[两张恢复结果截图及其 SHA-256](data/screens.sha256)已逐像素核验。强停前和操作过程的图片已清理。下方命令只核验保留的文件，进程、队列和暂停点的历史对照见上文采样记录。

```bash
sha256sum -c docs/acceptance/functional-20261215/playback-recovery/data/screens.sha256
```

先执行 Android 队列和错误恢复测试，再构建调试包及仪器测试包。以下离线命令要求已缓存项目依赖。

```bash
./gradlew --offline :app:testDebugUnitTest \
  --tests 'io.github.zyrouge.symphony.services.radio.*' \
  --tests 'io.github.zyrouge.symphony.services.groove.RescanQueueTest'
./gradlew --offline :i18n:verifyI18n --rerun :app:testDebugUnitTest --rerun \
  :core:jvmTest --rerun :i18n:jvmTest --rerun :shared-ui:jvmTest --rerun \
  :desktop:jvmTest --rerun :app:assembleDebug :app:assembleDebugAndroidTest \
  :metaphony:assembleDebugAndroidTest lintRelease
./gradlew --offline :app:minifyReleaseWithR8
uv run --offline --no-project python -B tools/qa/check-android-player.py --self-test
uv run --offline --no-project python -B tools/qa/android-probe.py --self-test
uv run --offline --no-project python -B tools/qa/check-android-dex.py app/build/outputs/apk/debug/*.apk
```

以下命令用于已装好对应架构调试包和测试包的专用设备，`ANDROID_SERIAL` 应指向该设备。

```bash
adb -s "${ANDROID_SERIAL:?}" shell am instrument -w \
  -e class io.github.zyrouge.symphony.services.radio.RadioRecoveryInstrumentedTest \
  io.github.zyrouge.symphony.debug.test/androidx.test.runner.AndroidJUnitRunner
adb -s "${ANDROID_SERIAL:?}" shell am instrument -w \
  io.github.zyrouge.symphony.debug.test/androidx.test.runner.AndroidJUnitRunner
adb -s "${ANDROID_SERIAL:?}" shell am instrument -w \
  me.zyrouge.symphony.metaphony.test/androidx.test.runner.AndroidJUnitRunner
```

手工复测时仅授权 `Music/SymphonyQA`。点播静音样本，选中另一首后暂停或定位。保持应用在前台，分别记录曲目、进度、来源与待播顺序。直接强停调试包再启动，确认进程已更换，曲目和来源一致，位置合理且保持暂停。主动清空或点停止后再次启动，确认旧队列没有复活。

在 Field Notes 的前三首之一暂停于第一分钟内，用[媒体控制回归脚本](../../../../tools/qa/check-android-player.py)核对重复播放、重复暂停和切换。脚本会短暂播放已授权的静音样本并恢复暂停。

```bash
uv run --offline --no-project python tools/qa/check-android-player.py "${ANDROID_SERIAL:?}" --media-only
```
