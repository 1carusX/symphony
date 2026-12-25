# P1、P2 修复复测

2026-12-16，北京时间 · [原报告](README.md) · [真机复现步骤](pixel/README.md) · [指令、开关与播放采样](regression-samples.txt)

**原报告中的 1 项 P1 和 2 项 P2 在本次环境复测通过。** Android 使用 Pixel 10，桌面使用 Debian x86_64 的系统 LibVLC 3.0.24。两端只检查控制行为、播放状态与进度，未验收听感。

## Android 真机

Pixel 10，Android 17 / API 37，英语，沿用已授权的 6 首静音 FLAC。先用旧包复现，再用 `adb install -r` 保留数据覆盖安装工作区构建的 arm64-v8a 调试版。安装包与手机 base.apk 的 SHA-256 一致，均为 `4fc8b33d39590faa64fb021874c113d9333133d02cf60b3681f9ab1a7b72bdb8`。[旧包摘要](pixel/build.txt)及截图仍对应首轮测试。

### A-01 · P1 · 明确播放和暂停

[RadioSession](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioSession.kt#L75) 分别调用 resume 和 pause。[Radio.resume](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/Radio.kt#L203) 在播放器已就绪且处于暂停状态时才启动播放。

从暂停的 Afterglow 开始，顺序发送以下系统媒体按键。每步核对 MediaSession 和同进程的 MediaPlayer。

| 指令 | 旧包 | 修复包 |
|---|---|---|
| PLAY → PLAY | 播放 → 暂停 | 播放 → 播放 |
| PAUSE → PAUSE | 恢复播放 → 暂停 | 暂停 → 暂停，两次均为 13051 ms |
| PLAY_PAUSE → PLAY_PAUSE | 播放 → 暂停 | 播放 → 暂停，位置推进到 16910 ms |

另在 Cascade 上连续发 4 次 PLAY，仍在播放。再连续发两组各 4 次 PAUSE，两组均停在 7923 ms。应用内点播放再暂停，进度到 11917 ms。播放中会话报告的是基准位置，实际走时结合后续暂停位置确认。

### A-02 · P2 · 睡眠定时器

[共享弹窗](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/player/BentoSleepTimerDialog.kt#L119) 将曲终暂停留在弹窗内编辑。只有点 Done 且值发生变化时才写入播放器。

| 操作 | 修复包实测 |
|---|---|
| 关闭时打开开关，再点 Cancel 或按系统返回 | 两次重开均关闭。Afterglow 从 109466 ms 播完后，Bluehour 继续播放至手动暂停的 8896 ms |
| 打开开关并点 Done | 出现 30 分钟倒计时。手动停止倒计时后，曲终暂停仍开启 |
| 已开启时关闭开关，再点 Cancel | 重开仍开启。Bluehour 从 109658 ms 播完后，Cascade 暂停在 0 ms，开关自动复位 |
| 分别确认开启、关闭 | 两次停止倒计时并重开，开关均与确认值一致 |

桌面端在独立 Xvfb 中复核 Cancel、Esc、Done 和反向取消。确认后切至 Bluehour 暂停在 00:00，开关复位。取消后切至 Cascade 继续播放至 00:03。未等待完整 30 分钟。真机测试结束时已停止播放和倒计时，重启应用回到播放列表页。

## 桌面播放

原报告的短 MP3 时长 P2 由 [VlcjAudioEngine](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/player/VlcjAudioEngine.kt#L37) 在解复用阶段处理。MP3、Ogg 和 OGA 优先使用 avformat。其余扩展名仍使用原路径。

| 样本 | 修复前 | 修复后 |
|---|---|---|
| 仓库的 3 份 1 秒 MP3 | 初次播放均为 2132 ms | 播放和暂停时均为 1000 ms，定位到 650 ms 后自然结束 |
| 重封装 MP3 | 1071 ms | 1000 ms |
| 15 秒及带大封面的 180 秒 CBR、VBR | 长曲作为对照 | 分别为 15000 和 180000 ms。长曲定位到 178200 ms 后均采到 179885 ms，随后自然结束 |
| 180 秒 Ogg/Vorbis | 定位到 178200 ms 后约 20 ms 即结束 | 采到 179881 ms，约 1.9 秒后结束 |

首轮的 Ogg 进度疑点在长曲复核中定位为提前结束。[19 份样本](regression-samples.txt)均通过时长、暂停恢复、末尾定位与自然结束检查，包括无 Xing 头 MP3、Ogg/Opus、Ogg/FLAC、独立 FLAC 和 M4A。最大采样位置受采样间隔影响。

**适用范围**　本机 `vlc-plugin-base` 提供 avformat。缺少该插件时允许 VLC 自动选择解复用器，原偏差可能重现。[精简 AppImage 插件清单](../../../desktop/packaging/bundle-vlc-runtime.sh) 未列入 avformat，本次未构建或验收 AppImage。

## 复跑

主机 JUnit 共 508 项，app 228、core 80、i18n 6、shared-ui 62、desktop 132，无失败或跳过。翻译校验、调试构建和桌面界面冒烟通过。Android lint 为 0 错误、8 条警告。Pixel 上另有 8 项音频元数据仪器测试通过，播放器行为由独立真机操作验证。

在仓库根目录运行。真机脚本要求英文调试版、[专用曲库](../../../tools/qa/create-library.sh)和已打开的完整播放器。暂停 Field Notes 中的任意一首，进度不超过一分钟，关闭定时器及曲终暂停。将 `SERIAL` 指向该设备。

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
./gradlew :desktop:jvmTest --tests '*VlcjAudioPlaybackIntegrationTest' --rerun
uv run --offline --no-project python -B tools/qa/check-android-player.py "$SERIAL"
```

[真机脚本](../../../tools/qa/check-android-player.py)覆盖明确指令、切换键、取消、返回和双向确认。另按上表在曲尾前约 10 秒播放至换曲，核查下一首的播放状态与一次性复位。
