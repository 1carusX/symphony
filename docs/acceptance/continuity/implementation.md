# 曲库、播放与显示适配的实现

[验收索引](README.md) · [交互与设计图](design.md) · [构建和测试](verification.md) · [缩放复验](display.md)

代码基线为 `2b693139`。本轮沿用已有 Bento 主题、网格、窗口分类和播放器形态。界面只接收展示数据、插槽及操作回调。SAF、Android 播放服务、XSettings、桌面文件系统和 LibVLC 各留在所属平台。未调整 Room schema、生产元数据解析优先级、TagLib 源码或依赖版本。

## 共享层

| 改动 | 约束与入口 |
|---|---|
| 歌词解析与展示 | `:core` 的 [TimedContent](../../../core/src/jvmSharedMain/kotlin/io/github/zyrouge/symphony/utils/TimedContent.kt) 处理 BOM、多个时间标签、十进制秒、正负偏移、同一时间的原文与译文以及纯文本。`:shared-ui` 的 [UiLyrics](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/model/UiLyrics.kt) 按播放位置二分查找，[PlayerLyrics](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/player/PlayerLyrics.kt) 负责滚动、高亮、空态和返回封面。两端分别提供歌词，保持[元数据约束](../../audio-metadata-invariants.md)。 |
| 播放器 | [PlayerPanelLayout](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/player/PlayerPanelLayout.kt) 共享标题、舞台和控制区的排版，[FloatingPlayerWindow](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/player/FloatingPlayerWindow.kt) 根据实际可用范围限制尺寸。侧栏占用由调用者传入。歌词与队列切换保留控制区，收起小窗后单击原标签能再次展开。 |
| 定时器 | [BentoSleepTimerDialog](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/player/BentoSleepTimerDialog.kt) 提供设置与运行中两种界面。共享层处理分钟选项、延长和停止按钮，平台负责时钟、到期暂停及退出。 |
| 歌单与确认 | [命名](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/PlaylistNameDialog.kt)、[管理歌曲](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/ManageSongsDialog.kt)、[更多操作](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/PlaylistMenuItems.kt)和[二次确认](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/BentoConfirmationDialog.kt)共用 Bento 组件。过滤候选时保持已选项与原始顺序。Android 提供存储、权限及导入导出操作，桌面提供写入失败反馈。 |
| 歌单可用数 | [PlaylistCount](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/PlaylistCount.kt) 区分可用和保存条目。仅当暂时缺歌时显示分母。管理面板从完整曲库计算，既支持无法解析的 ID，也支持单独保留的路径数量。详情歌单全部不可用时，禁用播放、随机与追加，保留查看及编辑。 |
| 卡片副标题 | [GroupTile](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/GroupTile.kt) 按当前字体、密度与可用宽度测量副标题。放不下时在最后一个分隔点换行，保留数字和单位。参见[窄卡片设计](group-subtitle.svg)和[换行测试](../../../shared-ui/src/jvmTest/kotlin/io/github/zyrouge/symphony/ui/components/GroupSubtitleTest.kt)。 |
| 重复项 | [playlistSourceIndex](../../../core/src/jvmSharedMain/kotlin/io/github/zyrouge/symphony/services/groove/PlaylistPosition.kt) 把展示下标映射到持久化歌单中同一首歌第几次出现的位置，兼容排序、倒序和失联项。[CollectionPage](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/CollectionPage.kt) 保留行身份，点选、删除和当前行高亮能对应到具体位置。 |
| 推荐页 | [网格](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/Grid.kt)和[曲库卡](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/ForYouTiles.kt)为八列布局留出双列宽度。统计按可用空间并排、分行或隐藏副标题。保留独立重扫热区。顶部播放卡可见比例达到 35% 时，底部胶囊隐藏。页尾避让实际胶囊空间。 |
| 可读性与语言 | 弹层和空态明确使用 Bento 前景色与背景色。`:i18n` 的 [Strings.kt](../../../i18n/src/commonMain/kotlin/io/github/zyrouge/symphony/i18n/Strings.kt) 与 18 个资源目录补齐 `PlaylistSaveFailed`。校验覆盖键和格式，截图覆盖中文和英文，没有逐一做其余语言的视觉检查。 |

Android 与共享 UI 原先都在同一包下声明了 `NewPlaylistDialog.kt`，生成同名 JVM 文件类。设备上保存队列和新建歌单会出现 `NoSuchMethodError`。共享实现改为 `PlaylistNameDialog.kt`，Android 保留薄适配器。[UiClassCollisionTest](../../../app/src/test/java/io/github/zyrouge/symphony/ui/UiClassCollisionTest.kt) 用来防止同类冲突。

## Linux 桌面

### Linux 显示和文字大小

[DesktopDisplayScale](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/DesktopDisplayScale.kt) 分别计算系统显示倍率、系统文字倍率和应用内相对偏好。首窗只补足 AWT 未处理的比例，布局断点与 Bento 组件使用同一份密度。KDE 区分 X11、KWin 让应用自行缩放和 KWin 代为缩放。GNOME 额外响应大号文字，不改变图标。相关配置读取、监听及 AWT 窗口逻辑只放在 `:desktop`。

[X11CanvasPosition](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/X11CanvasPosition.kt) 在 XToolkit 切换图形配置后核对画布与父容器的相对位置，仅修正错位的可见画布。窗口关闭时移除监听。详见[缩放与跨屏实测](display.md)。

### 启动、扫描与恢复

[Main](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/Main.kt) 优先使用命令行目录，其次是 `SYMPHONY_DESKTOP_LIBRARY`，无参数时恢复上次可用目录。用户可通过 [DesktopFolderDialog](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/DesktopFolderDialog.kt) 浏览子目录、返回上级或输入路径。目录读取与曲库扫描分离，取消面板不修改曲库。

[DesktopSessionController](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/adapters/DesktopSessionController.kt) 取消旧扫描，在 IO 线程读取，回到界面线程后检查任务仍有效才发布。目录失效时保留原曲库与队列并给出可恢复的入口。切换到不同目录后停止旧队列。同一目录重扫后重新核对曲目、队列与封面缓存。

| 数据 | 位置与写入行为 |
|---|---|
| [会话](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/library/DesktopSessionStore.kt) | `$XDG_STATE_HOME/symphony/session.properties`，默认 `~/.local/state/symphony/`。记录目录、收藏、音量、循环、当前序号、进度、队列及随机前的原始位置。每 10 秒检查一次，内容变化才写入。关闭时同步做最后一次保存，旧的后台写入不能覆盖退出状态。 |
| [歌单](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/library/DesktopPlaylistStore.kt) | `$XDG_CONFIG_HOME/symphony/playlists.properties`，默认 `~/.config/symphony/`。兼容旧版逐行路径。遇到文件名内换行时，改用文件名不能包含的 NUL 分隔。新建、改名、删除和编辑仅在落盘成功后更新界面，失败保留原状态和可重试的输入。 |
| [设置](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/DesktopSettingsStore.kt) | 同一配置目录下的 `settings.properties`。保留主题、色相、语言、内容和字体倍率。倍率范围 0.85 至 1.5，兼容旧版中间值，损坏或越界时回退为 1。系统显示比例每次从桌面会话读取。 |

[AtomicFileWrite](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/AtomicFileWrite.kt) 先写入临时文件再替换目标。[DesktopUiLibraryController](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/adapters/DesktopUiLibraryController.kt) 维护曲库、收藏和歌单。[DesktopUiPlaybackController](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/adapters/DesktopUiPlaybackController.kt) 恢复时只建立暂停的队列和位置。点击播放才开始解码。丢失文件时只保留仍可用的位置，若当前项丢失则重置进度。用原始下标还原随机队列，避免把多次入队的同一首歌合并。

### 播放、歌词与交换歌单

- [DesktopPlayer](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/DesktopPlayer.kt) 连接共享播放器和桌面音量、快捷键、收藏、保存队列等操作。[VlcjAudioPlayer](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/player/VlcjAudioPlayer.kt) 处理媒体切换与异步事件，旧播放器事件不能改变新曲状态。[DesktopSleepTimer](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/player/DesktopSleepTimer.kt) 管理到时操作以及当前曲结束时暂停。
- [DesktopLyrics](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/library/DesktopLyrics.kt) 优先尝试同目录同名的 `.lrc`。不可读、超过 2 MiB、无效 UTF-8 或无有效歌词时回退内嵌文本。桌面与 Android 共享解析和绘制，各自保留文件与缓存访问方式。
- [DesktopM3u](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/library/DesktopM3u.kt) 导入 UTF-8 的 M3U 或 M3U8，最多 4 MiB。在已扫描的绝对路径集合中匹配相对路径、本地绝对路径和 `file:` URI。保留重复及顺序，预览匹配数，拒绝空结果。歌单行不触发网络访问。
- 导出以目标目录的实际路径为基准，写 UTF-8 相对路径。先检查全部曲目是否可读、可表示，再用 `CREATE_NEW` 新建 `.m3u8`，同名自动编号。写入异常时清理本次新建的残缺文件。
- 显示适配仅在 `:desktop` 注入密度和逻辑窗口信息，KDE X11 读取全局比例，KDE Wayland 只在 XToolkit 下补偿 KWin 发布的 XWayland 倍率。首窗、动态变更、Java2D 覆盖和 GNOME 文字倍率的算法及数值见[显示验收](display.md)。

## Android

### 播放错误与队列存档

- [RadioPlayer](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioPlayer.kt) 在专用线程串行调用 Android 播放器。界面、媒体会话和队列存档读取进度快照。只有启动成功且请求仍有效时才发布播放状态。准备过程中暂停会撤回启动请求。
- [Radio](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/Radio.kt) 在输出设备不可用或媒体服务失联时保留当前曲目与进度，释放预加载实例，等用户重试。文件无法读取时移除坏项，后继曲目由一个入口选择。暂停恢复失败只会尝试恢复其他可用项，保持暂停。
- [QueueCheckpoints](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/QueueCheckpoints.kt) 在选曲、编辑队列、定位、暂停和生命周期切换时提交快照。正常播放按曲目进度每 15 秒再保存一次。后台写入按顺序进行，积压时只保留最新请求。显式停止清空存档，退出应用保留进度。强停只能恢复最后一次已写完的快照。
- [RadioQueue.Serialized](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioQueue.kt) 继续兼容旧的五列和六列记录。可选第七列保存来源显示名，使用 UTF-8 与 Base64 编码。旧记录没有来源时沿用队列标签。显示名取自点播时刻，不跟随后续改名或切换语言自动翻译。

### 媒体通知与前台服务

[通知管理器](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioNotificationManager.kt)在冷启动恢复暂停队列时只发普通媒体通知。实际开始播放后，先记录通知，再请求前台服务。[服务回调](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioNotificationService.kt)只取最新状态。如果等待时已暂停或停止，先满足前台服务启动要求，随即退出服务。暂停保留通知，停止移除通知。详见[通知故障和复测记录](../functional-20261215/playback-recovery/README.md#本轮发现并修复的通知服务异常)。

### 手动重扫

1. [Groove.rescan](../../../app/src/main/java/io/github/zyrouge/symphony/services/groove/Groove.kt) 只处理手动重扫。初始化未完成或正在扫描时忽略重复操作。停止前保存队列、来源和可恢复进度，临时保留胶囊所占空间。
2. [RescanQueue](../../../app/src/main/java/io/github/zyrouge/symphony/services/groove/RescanQueue.kt) 使用原文档 URI 和路径匹配重新扫描后的 ID，按位置恢复原始队列和当前顺序。失联项剔除，当前曲丢失或时长缩短后进度越界则归零，全部失联时不给出空播放器。
3. [Radio](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/Radio.kt) 接受仍有效的恢复请求，期间发生的新队列操作优先。重扫完成保持暂停。切换扫描目录或主动清理缓存继续使用原有流程。
4. [Base](../../../app/src/main/java/io/github/zyrouge/symphony/ui/view/Base.kt) 在恢复期间仅保留底部占位，避免设置页滚动位置被短暂清空的队列带动。[推荐页](../../../app/src/main/java/io/github/zyrouge/symphony/ui/view/home/ForYou.kt) 同步播放卡的可见状态。手机设置页原有的 256 px 偏移在复验中降为 0。

### 数据和界面

- [RadioQueue](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioQueue.kt) 校验读取下标，保留重复曲目的原始顺序。[RadioObservatory](../../../app/src/main/java/io/github/zyrouge/symphony/services/radio/RadioObservatory.kt) 发布当前与原始队列的列表快照和位置，避免 UI 追踪后续原地变化。
- [MediaExposer](../../../app/src/main/java/io/github/zyrouge/symphony/services/groove/MediaExposer.kt) 单次扫描按文档提供方与文档 ID 去重，合并父子目录授权中重复出现的同一文档。发布到各索引前再检查歌曲 ID。下次扫描重新建立集合。歌单和队列不做这种去重。
- [ResolvedPlaylist](../../../app/src/main/java/io/github/zyrouge/symphony/ui/adapters/ResolvedPlaylist.kt) 在 Android 端按歌单和曲库内容解析可用条目。标题、推荐、卡片和管理面板复用数量与首张可用封面，详情歌曲行和播放队列只取可用项。
- 管理歌曲、批量添加及收藏切换通过[歌单仓库](../../../app/src/main/java/io/github/zyrouge/symphony/services/groove/repositories/PlaylistRepository.kt)合并可见选择。原来无法解析的路径仍留在歌单，只有明确取消的可见歌曲才移除。保留重复项和原路径拼写。遇到过期歌单或失效的新 ID，放弃本次写入。[回归记录](playlists.md)包含列表定位、播放器快捷键和失联文件的验证。
- [AndroidPlaylistPaths](../../../app/src/main/java/io/github/zyrouge/symphony/services/groove/AndroidPlaylistPaths.kt) 处理 SAF 单文件和目录选择器返回不同路径形式的情况，包括小米设备上的 `primary:/storage/emulated/0/…`。仅查询已索引路径，保留原文档 ID 和歌单文件。原本空白的 Evening 重新得到两首曲目。
- 艺术家与专辑艺术家分别使用 [ArtistIndex](../../../app/src/main/java/io/github/zyrouge/symphony/services/groove/repositories/ArtistIndex.kt)，歌曲和专辑按 ID 去重，列表和详情由同一索引计数。
- [欢迎面板](../../../app/src/main/java/io/github/zyrouge/symphony/ui/components/IntroductoryDialog.kt) 改用 Bento 面板、开关与固定完成按钮，适应手机和横屏平板。Android 继续通过系统 SAF 获取用户授权。平台的服务、导航、分享与媒体会话留在 `:app`。
- Android 设备测试夹具读取方式和断言修订只影响 `androidTest`。真实的生产解析器、TagLib 子模块和 JNI 合约保持原状，细节见[测试记录](verification.md)。

## 已知边界

- 桌面保存的是本地路径。重命名文件、换盘或更换挂载点后不会通过同名文件猜测曲目。进程异常终止时可能丢失最近一次成功检查点之后的进度。
- 当前桌面播放器没有接入 Android 独有的系统媒体会话、系统均衡器等功能。速度和音调未做桌面音频引擎验收。静音素材可核对解码和播放位置，无法验证听感。
- 原验收中，浅色实心按钮的部分绿色和琥珀色搭配低于 4.5∶1。后续已修正[色值基线](../../../app/src/test/resources/bento-tokens.json)，[BentoReadabilityTest](../../../shared-ui/src/jvmTest/kotlin/io/github/zyrouge/symphony/ui/components/BentoReadabilityTest.kt) 现覆盖全部模式及壁纸色。修复前后的数值和实际界面测量见[跨端 UI 验收报告](../functional-20261215/ui-closure/README.md#主题对比度)。
