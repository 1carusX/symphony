# Android 真机补测 · Pixel 10

[返回功能测试报告](../README.md) · [构建与安装包校验](build.txt) · [仪器测试](instrumentation.txt) · [播放状态采样](media.txt) · [历史采样时间表](screens.tsv)

2026 年 12 月 16 日，北京时间。**A-01 和 A-02 均已在同一台 Pixel 10 上复测通过。** 新包摘要、指令序列和实际曲终行为见[修复复测记录](../regression.md)。下表与原始采样记录保留修复前的测试环境。手机媒体流处于静音状态，本轮没有验证扬声器或耳机的实际听感。

| 测试对象 | 实测条件 |
|---|---|
| 手机 | Pixel 10，Android 17 / API 37，arm64-v8a，竖屏 1080 × 2424，420 dpi，英语。两条无线 ADB 连接经序列号比对为同一台设备 |
| 应用 | `io.github.zyrouge.symphony.debug`，2024.12.115-debug (115)，target 37，工作区 HEAD `80007701` 加未提交修改 |
| 版本确认 | Gradle 增量构建成功，arm64 调试包和 app 测试包均为最新。用 apksigner 验签，测试前后分别计算手机 base.apk 的 SHA-256，与本地两份产物逐一匹配。沿用相同的安装，未清数据或覆盖安装 |
| 曲库 | 已授权的 Music/SymphonyQA，6 首 120 秒静音 FLAC、外置 LRC、M3U。[原始文件摘要](fixtures.sha256)均与主机一致。另临时加入 4 首 18 秒合成音频 |
| 取证 | 应用内点按、滑动、输入和返回，结合界面节点、MediaSession 与同进程系统音频状态核对。74 次采样取 1080 × 2200 区域，左上角为 (0,160)。旧版原图已清理，仅保留采样编号、时间、场景和摘要 |

## 修复前的复现记录

### A-01 · P1 · 系统明确要求暂停时，已暂停的音乐会开始播放

**影响。** 外部控制器重复发送暂停指令时可能意外恢复播放。播放中重复发送播放指令会反向暂停。两首不同的曲目均复现，应用内播放和暂停按钮正常。P1 是本次测试按意外播放的影响给出的优先级。

**复现。** 点播 Afterglow 并暂停，确认系统媒体按键当前指向调试包。分别发送独立的 PLAY 和 PAUSE，每步等界面与播放器稳定。下表为第一轮的连续操作。时间戳对应[状态采样](media.txt)，位置是会话最近一次发布的毫秒值。

| 时间 | 指令和前态 | 期望 | 实测 |
|---|---|---|---|
| 00:49:38 | 暂停中发 PLAY | 继续 | 播放，89399 ms，MediaPlayer started |
| 00:49:44 | 播放中再发 PLAY | 继续 | **暂停，94393 ms**，MediaPlayer paused |
| 00:49:50 | 暂停中发 PAUSE | 保持暂停 | **恢复播放，94400 ms**，MediaPlayer started |
| 00:49:55 | 播放中再发 PAUSE | 暂停 | 暂停，99518 ms，MediaPlayer paused |

第二轮切到 Bluehour，首次 PAUSE 后暂停在 1894 ms，再次 PAUSE 后恢复播放。此时发 PLAY 又暂停在 7235 ms。两轮都未使用播放/暂停切换键。截图中的进度比会话事件值稍晚，播放中会继续走时。

以下命令用于复测，每次只在测试曲目和目标会话确认后执行。需要将 `SERIAL` 指向测试手机，并在每步后核对当前歌名、进度和状态。

```bash
for key in play play pause pause; do
  adb -s "$SERIAL" shell dumpsys media_session |
    grep -Fq 'Media button session is io.github.zyrouge.symphony.debug/' || break
  adb -s "$SERIAL" shell cmd media_session dispatch "$key"
  sleep 5
done
```

旧版将 onPlay 和 onPause 都转给了 [RadioShorty.playPause](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioShorty.kt#L7)。修复后的 [RadioSession](../../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioSession.kt#L75) 分别调用 resume 和 pause，切换键仍能双向切换。

### A-02 · P2 · 定时器点 Cancel 后，“本曲结束时暂停”仍生效

**复现。** 暂停 Bluehour，长按处于关闭状态的计时器。初始开关关闭 → 开启 Pause on current song end → 点 Cancel → 长按重新打开。开关仍为开启。再次取消，拖到 109596 ms 后播放至曲尾，播放器切到下一首 Drift 并在 00:00 暂停。开关随后自动复位。未启动倒计时，待播中已移除 Cascade，所以 Drift 是正确的下一首。

旧版点击开关就通过 [Android 适配层](../../../../app/src/main/java/io/github/zyrouge/symphony/ui/view/player/SleepTimerDialog.kt#L67) 写入 Radio。修复后的[共享对话框](../../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/player/BentoSleepTimerDialog.kt#L116) 只在点 Done 后提交变更，取消或返回均保留原值。

## 界面风格与交互

| 场景 | 手机上的操作与可核查结果 |
|---|---|
| 紧凑布局 | QAReturn 详情与列表均为 3 首、6 分钟。详情左右边距各 42 px、卡片间距 32 px、播放卡高 221 px，符合 420 dpi 下 16/12/84 dp 的取整。Manage songs 两行完整 |
| 主题及层级 | 系统深色切至浅色，艺术家页背景、文字、胶囊随之切换，随后恢复 System。深色详情实测背景、卡面、强调色、前景为 #1B1315、#2B2124、#FFB2C6、#F2DEE3，匹配 [Bento 令牌](../../../../app/src/test/resources/bento-tokens.json) |
| 推荐与播放器 | 顶部显示 Now playing 卡，底部胶囊隐藏。滚到底部后胶囊出现，Albums、Songs 入口完整可见。播放胶囊含边线 996 × 168 px。封面、歌词和队列三种画面的主播放键边界一致，未见跳位 |
| 曲库分类 | 歌曲共 6 首，专辑、艺术家分别显示 2、1、3 首，曲风为 Acoustic 1、Ambient 3、Jazz 2。各组加总一致 |
| 输入和筛选 | dRiFt命中 Drift 1 首，叠加 Ambient 显示空态，改选 Jazz 恢复 1 首。清除关键词后 Jazz 有 Drift、Echoes，选择 All genres 恢复 6 首 |
| 新建与保存 | 空名的 Done 禁用，输入 QAPixel16 后启用，取消退出。队列保存弹窗显示含当前曲共 6 首，取消后仍有 5 首待播。仅验证输入、计数和取消，未新建持久歌单 |
| 收藏与队列 | 收藏后图标填充，取消收藏后恢复空心。5 首待播移除 Cascade 后变为 4 首，保留 Bluehour、Drift、Echoes、Fireflies 的相对顺序，当前 Afterglow 仍停在 01:29 |
| 定时器 | 单击得到 15m，长按显示 14:51，点 Stop 后角标消失。未等待完整 15 分钟。取消操作的独立问题见 A-02 |

## 播放与恢复

| 场景 | 观察结果 |
|---|---|
| 自然切歌与暂停 | Afterglow 从 01:51 走到 01:56，随后自然切到 Bluehour。暂停时和稍后复查均为 00:00。待播剩 4 首，点上一首回到 Afterglow |
| 系统切歌 | Next 切至 Bluehour，暂停在 4558 ms。Previous 返回 Afterglow，暂停在 4247 ms。待播数量随之从 3 首回到 4 首 |
| 歌词与定位 | 在封面、歌词、队列间切换，均为暂停的 00:36。外置 LRC 高亮“雨声落在木桥上”。再次打开歌词，拖动进度条从 36644 到 89399 ms 后高亮“月亮在树梢停留”，符合文件 01:28 时间戳。另查 Bluehour 内嵌歌词、Drift 无时间戳歌词、Echoes 无歌词提示 |
| 进程重建 | Bluehour 暂停后回到系统桌面，等 2 秒再停止调试包进程并启动。PID 从 5001 变为 13021。胶囊和重建后的队列均恢复 Bluehour，前后同为 43982 ms，待播仍是 Drift、Echoes、Fireflies。来源从 Search results 回退为 Queue。继续播放后再暂停为 52441 ms，确认实际从保存位置继续 |
| 重扫 | Echoes 暂停后从设置页重扫，前和后均为 6 首、3113 ms、暂停。复用已有 SAF 授权，未触发系统重新授权 |
| 真机仪器 | [8/8 通过](instrumentation.txt)，逐项核对状态码 0 及 OK。覆盖 Metaphony 和系统元数据读取器、标签、码率和时长单位。只运行手机已安装且校验匹配的 app 测试包，未将模拟器的 5 项 JNI 测试计入 |

### 四种编码配置连续播放

在专用目录内临时加入 [4 个合成音阶样本](formats.txt)，每首 18 秒、双声道、44.1 kHz，峰值约 −54 至 −53 dB。重扫后曲库增至 10 首，搜索 QA16 只返回 4 首。点播第一首后不再手动切歌。下表时间为截图后的系统采样时间，不能用来精确测量曲间间隙。

| 北京时间 | 文件 | 实测 |
|---|---|---|
| 01:33:22 | QA16A.mp3，CBR 128 kbps | PLAYING，MediaPlayer started |
| 01:33:40 | QA16B.mp3，VBR 质量 3 | PLAYING，MediaPlayer started |
| 01:34:00 | QA16C.m4a，AAC | PLAYING，MediaPlayer started |
| 01:34:18 | QA16D.ogg，Vorbis | PLAYING，MediaPlayer started |
| 01:34:38 | 无循环时队尾自然结束 | 返回 QA16A，PAUSED，0 ms，播放器空闲 |

前两轮探针会将换曲时的短暂 PAUSED 误判为结束。表中只采用修正后的完整一轮，要求四个标题均出现 PLAYING，回到首曲并持续暂停才结束。[采样摘录](media.txt)中 positionMs 是系统会话最近一次事件的位置，连播时可一直为 0。状态与实际曲目、音频服务和屏幕一起核对。停止后会话标记 active=false，残留标题不代表仍在播放。

**现场恢复。** 已停止播放，计时器关闭，主题恢复跟随系统，收藏恢复 0 首。仅清理本次新建目录内摘要匹配的 4 份样本，确认临时目录不存在。重扫后为 6 首，返回歌单页。原有 8 份曲库文件摘要复核一致。未改系统音量、未操作正式版。

**未覆盖。** 手机媒体流始终按原设置静音，音频服务记录为 streamVolume。已验证播放状态、解码输出配置和时间推进，未验证扬声器或蓝牙实际出声、音质和无缝衔接。该轮未实测锁屏界面、来电或音频焦点抢占、耳机断开、新授权、横屏、长时间稳定性和中文系统界面。中文收藏标题的修复及后续验证单列在[跨端 UI 验收报告](../ui-closure/README.md#收藏歌单)中。
