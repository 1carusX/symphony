# Symphony 功能测试报告

**[浏览 16 张验收精选](../continuity/review.html)** · [UI 验收](ui-closure/README.md) · [播放恢复](playback-recovery/README.md)

仅保留 UI 收尾和播放恢复两轮的关键画面，包含手机 6 张、平板 6 张、桌面 4 张。历史测试保留文字、测量和运行记录。

首测与真机复测于 2026-12-15 至 16 日完成，12 月 24 至 25 日补充 UI 验收及 Android 播放恢复测试。时间按北京时间记录。工作区基线 `80007701`，含未提交修改，构建环境为 Debian x86_64。

**12 月 25 日 Android 播放恢复。** [P1、P2 修复与验收](playback-recovery/README.md)覆盖音频服务失联、坏文件切换、前台强停、播放来源和通知启动。Android 11 的系统音频服务两次崩溃，应用都自动暂停并保留队列。同一 APK 在对照环境中通过续播和 6 条媒体指令验证。前台强停后，Android 11 恢复搜索队列和 44,000 ms 暂停点，Android 13 恢复全部歌曲队列和 43,750 ms 暂停点。主机 543 项通过，两台模拟器各通过 18 项仪器测试。窗口焦点超时仍待排查，新包尚未在真机上验证。

**两项 P3 和浅色主题对比度已修复。** 宽屏搜索标签换行间距为 8 dp。Android 默认收藏歌单按应用语言显示。20 套浅色预设的实心按钮主副标题最低对比度分别提升至 5.42∶1 和 5.13∶1。[跨端 UI 验收报告](ui-closure/README.md)包含复测截图、像素测量、播放记录及构建摘要。

**上轮 UI 构建**通过 526 项主机测试、Android 13 模拟器 13 项仪器测试和 Linux 60 套主题的窗口验收。Android 另按平板与 320、360 dp 两档手机宽度复核。该包未上真机。Android 13 正常退后台后重建进程，曲目和暂停位置均恢复。前台直接强停时新队列可能丢失，详见[播放与重启边界](ui-closure/README.md#播放卡和交互)。

**上轮 UI 构建在 Android 11 模拟器上的播放与暂停未通过。** 浅色设置、六首扫描和 Jazz 筛选已验证。媒体目录弹窗曾发生焦点超时。播放 Drift 时系统音频服务超时崩溃，应用切换下一首时无响应。重启模拟器后从歌曲页直接播放 Afterglow，系统音频服务再次崩溃。详见[时间线和调用栈](ui-closure/README.md#android-11-播放异常)。

**12 月 16 日复测通过。** Pixel 10 上的系统媒体指令 P1、定时器取消 P2，以及 Linux 桌面短 MP3 时长 P2 已修复。桌面端一并验证了 Ogg 曲尾定位。详见[修复前后对照与复跑方法](regression.md)。该轮真机使用英语，结果对应当时的安装包。

[Pixel 10 真机完整报告](pixel/README.md) · [构建与设备摘要](pixel/build.txt) · [真机采样时间表](pixel/screens.tsv) · [播放状态采样](pixel/media.txt)

## 首轮测试对象与证据边界

Symphony 是离线音乐播放器。Android 通过 SAF 读取本地曲库，使用 Metaphony 和系统元数据读取器，播放由 Radio 与 MediaPlayer 管理。Linux 桌面端扫描文件目录，使用 Jaudiotagger 解析标签，VLCJ 驱动 LibVLC。两端复用 core、Bento 组件和翻译资源，文件授权、播放引擎和会话存储分别验证。

三个子代理分别负责界面视觉、桌面实际操作、音频引擎。主代理负责全量回归、Android 仪器测试、版本核对和结果复核。

| 范围 | 本轮结果 | 证据与限制 |
|---|---|---|
| 主机 | app 228、core 80、i18n 6、shared-ui 62、desktop 129 | [70 个测试套件汇总](suites.txt)，按 JUnit XML 统计。翻译完整性检查另行通过，Android assembleDebug 已是最新 |
| 桌面 | Gradle 界面与播放冒烟通过，额外操作见下表 | Xvfb、软件渲染、980 × 660、英文深色主题。扩展操作使用现有应用目录，其中 desktop、core、shared-ui、i18n 四个 JAR 的 SHA-256 均与本轮构建产物一致 |
| Pixel 10 · Android 17 | app 仪器测试 8/8 | [运行记录](pixel/instrumentation.txt)。工作区 arm64 调试包、测试包与手机已安装 APK 的 SHA-256 在测试前后分别一致，保留原安装和数据 |
| 真机界面和交互 | 深浅主题、推荐页、搜索、分类、收藏、歌词、队列及重扫通过 | [实测记录](pixel/README.md)。定时器取消行为见 A-02 |
| 真机播放 | FLAC、MP3 CBR/VBR、AAC/M4A、Ogg/Vorbis 均进入播放，进程重建后仍暂停在 43982 ms | 重启前与重启后的待播顺序一致。重复系统播放指令见 A-01。媒体流静音，未验收听感 |
| 前轮模拟器 | app 8/8、Metaphony 5/5，界面被系统弹窗阻挡 | [运行记录](instrumentation.txt)及 System UI 无响应弹窗。Android 13 x86_64，独立保留这次测试历史，未计入真机通过数 |

模拟器 SymphonyReview 已安装的两个测试包与本地测试包摘要一致，但应用本体 SHA-256 为 `bfdcb5fb232842ab5b046662ad5091d77522c36e1ad80833d6edb8e5f86e0568`，本地 x86_64 调试包为 `b6a26aeb50d973d57ce0a3ce0f87ca4a30fc5ec85f12e85fd40bc2be19038248`。保留模拟器现有安装，13 项结果单列，不作为当前 APK 的验收结论。

## 首轮发现与处理状态

### A-01 · P1 · Android 系统播放和暂停指令会反向操作（已修复）

旧包在 Afterglow 和 Bluehour 上均复现。播放中再发明确的 PLAY 会暂停，暂停中再发 PAUSE 会恢复播放。两次均通过界面、MediaSession 和 MediaPlayer 交叉确认。暂停状态 → 再次发 PAUSE 后恢复播放 → 发 PLAY 后反而暂停。新包重复播放和暂停均保持目标状态，切换键仍能双向切换。详见[操作记录与代码定位](pixel/README.md)。

### A-02 · P2 · Android 定时器点取消仍保留曲终暂停（已修复）

旧包打开“本曲结束时暂停”后点 Cancel，再次进入仍开启。实际播放至曲尾后，下一首停在 00:00。新包取消后下一首继续播放，确认开启后下一首停在 00:00，开关自动复位。

### 1. P2 · 短 MP3 的播放时长明显偏长（系统 LibVLC 复测通过）

使用 LibVLC 3.0.24 依次播放仓库的 audio.mp3、audio-id3v2.3.mp3、audio-id3v2.4.mp3。每 50 ms 采样一次，三者均进入 Playing 并自然结束，采样最大位置 891 ms，引擎报告总长均为 **2132 ms**。ffprobe 均为 1.000 秒，FFmpeg 解码为 48 kHz 单声道 16 位 PCM 各 96,000 字节，也对应 1 秒。最大采样位置受采样频率影响，不能当作精确播放时长。

| 对照样本 | 引擎时长 | 结果 |
|---|---:|---|
| 原 MP3 仅保留音频流并重封装 | 1071 ms | 偏差缩小，尚未隔离标签、封面与容器索引的影响 |
| 合成 15 秒、128 kbps CBR | 15074 ms | 未复现同等偏差 |
| 合成 15 秒、VBR 质量 3 | 15047 ms | 未复现同等偏差 |
| 1 秒 FLAC、M4A、OGG | 各 1000 ms | OGG 两轮均未采到非零进度，需较长样本复测 |

[播放采样记录](playback.txt) · [控制器 refresh](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/adapters/DesktopUiPlaybackController.kt#L327)

控制器采用引擎返回的正时长，进度条和恢复定位可能受影响。首轮确认了引擎读数偏差。修复后，原件和重封装件播放与暂停时均读到 1000 ms，长曲定位结果见[桌面端复测](regression.md#桌面播放)。

### 2. P3 · 桌面搜索页曲风标签换行后上下紧贴（已修复）

在英文界面打开搜索，曲库包含 Acoustic、Ambient、Jazz。Jazz 换到第二行后，x=145 处上一行最后一个像素在 y=295，下一行从 y=296 开始，垂直间距为 0。水平间距为 8 px。

[SearchPage.kt](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/SearchPage.kt#L203) 的宽屏 FlowRow 已统一使用横纵 8 dp 间距，窄屏继续横向滚动。在 1 倍缩放下，60 组主题的行距均实测为 8 px。点击间隙不会选中曲风。[最新实测](ui-closure/README.md#搜索标签)

### 3. P3 · Android 内置收藏歌单中文名称不统一（已修复）

修复前，简体中文下的搜索页显示“收藏”，播放列表和详情页显示“Favorites”。问题来自历史平板截图与当时的源码核对。

[播放列表仓库](../../../app/src/main/java/io/github/zyrouge/symphony/services/groove/repositories/PlaylistRepository.kt#L261)识别内置 ID 和默认名称，[展示层](../../../app/src/main/java/io/github/zyrouge/symphony/ui/adapters/AndroidUiModels.kt#L63)再使用当前语言的翻译。用户改名和自建同名歌单保持原样。[最新实测](ui-closure/README.md#收藏歌单)

## 首轮桌面操作记录

| 步骤 | 观察结果与证据 |
|---|---|
| 扫描并点击第一首 | 6 首 FLAC → Afterglow 正在播放，会话索引 0，位置 1501 ms |
| 混合大小写搜索，再按曲风筛选 | dRiFt 仅命中 Drift，Jazz 命中 Drift、Echoes |
| Ctrl + 空格暂停，收藏并定位 | 暂停于 00:02，00:41 外置 LRC 高亮“雨声落在木桥上”，收藏计数从 0 变为 1 |
| 打开队列并切歌 | 第 1/6 首，待播 5 首 → Bluehour 第 2/6 首，待播 4 首 |
| 暂停后删除待播的 Cascade | 第 2/5 首，待播 3 首，当前曲目保持不变，00:16 内嵌歌词显示 A new day |
| 正常关闭后无参重启 | [保存值 16826 ms、索引 1](session.txt)，恢复为暂停的 Bluehour 00:16，队列顺序保持 Drift、Echoes、Fireflies |
| 缺失文件与不支持的格式 | 分别返回 FileNotFound、UnsupportedFormat，随后有效 MP3 可再次播放到结束 |

**视觉核对。** 播放截图中背景、卡面、当前行、强调色、胶囊、选中导航的采样值依次为 `#1B1315`、`#2B2124`、`#392D30`、`#FFB2C6`、`#43373A`，均匹配 [Bento 深色玫瑰主题](../../../app/src/test/resources/bento-tokens.json)。封面、歌词、队列三张原图从 (583,481) 开始的 352 × 93 主控制区像素一致。

**播放覆盖。** 两项 VlcjAudioPlaybackIntegrationTest 和一项 DesktopPlaybackIntegrationTest 均实际执行，包含暂停继续、恢复后进度超过 5100 ms、重复曲目重新开始和曲终暂停。音频状态与时间轴验证不能证明扬声器出声、音质或无爆音。

## 复跑与后续验收

使用项目 Gradle Wrapper 9.9.1、JDK 25、Android SDK 和 LibVLC 3。下列命令在仓库根目录执行。桌面脚本需 X11、xdotool 和截图工具，使用隔离的 Xvfb。仪器测试前将 SERIAL 设为目标设备序列号，核对已安装主包及对应测试包。独立 Metaphony 测试在模拟器执行，最新结果见[仪器测试记录](ui-closure/data/android-tests.txt)。

```bash
export ANDROID_HOME="$HOME/Android/Sdk"
./gradlew --offline :i18n:verifyI18n --rerun :app:testDebugUnitTest --rerun \
  :core:jvmTest --rerun :i18n:jvmTest --rerun :shared-ui:jvmTest --rerun \
  :desktop:jvmTest --rerun :app:assembleDebug
./gradlew --offline :app:assembleDebug :app:assembleDebugAndroidTest :metaphony:assembleDebugAndroidTest
./gradlew :desktop:smokePlayback
bash tools/qa/desktop-smoke.sh
adb -s "$SERIAL" shell am instrument -w -r io.github.zyrouge.symphony.debug.test/androidx.test.runner.AndroidJUnitRunner
adb -s "$SERIAL" shell am instrument -w -r me.zyrouge.symphony.metaphony.test/androidx.test.runner.AndroidJUnitRunner
```

12 月 16 日真机复用了已授权的测试目录，未覆盖首次 SAF 授权、锁屏界面、来电与音频焦点、耳机断开或中文界面。后续在模拟器补验了首次 SAF 授权和简中界面。两端均未进行主观听音。未复验发布包、跨屏缩放和长时间稳定性。
