# Symphony 跨端 UI 验收

[返回功能测试报告](../README.md) · [前轮真机与播放回归](../regression.md) · [构建 SHA-256](data/builds.sha256) · [主机测试统计](data/host-tests.tsv)

本页保留 UI 收尾构建的实测结果。应用端对系统音频服务失联、前台强停和播放来源的后续修复见[播放恢复验收](../playback-recovery/README.md)。

本轮于北京时间 2026-12-24 至 25 日执行。以 `80007701` 和工作区现有修改构建 Android 调试包与 Linux 桌面应用。三名子代理分别核查 Android 展示与交互、Linux 实际窗口、共享主题与布局。主测试核对打包产物、执行模拟器验收并复核测量结果。

**原报告两项 P3 和浅色主题对比度已修复。** 收尾时还解决了 Android 曲风顺序随扫描改变、宽屏搜索末行的底部留白和大字号播放卡重叠三个问题。下表区分窗口实测、共享组件离屏渲染和颜色计算。

| 检查项 | 修复前 | 本轮验收 |
|---|---|---|
| 宽屏曲风标签 | 换行后无垂直间隙 | 60 个 Linux 主题下横纵均为 8 px，Android 平板实测行距 8 px，两端点空白都不触发筛选 |
| Android 内置收藏 | 中文搜索显示“收藏”，歌单显示“Favorites” | 默认歌单按语言显示，保留用户命名和真实存储内容 |
| 浅色实心按钮 | 主、副标题最低 2.74∶1、2.44∶1 | 常态最低 5.42∶1、5.13∶1，包含交互态的浅色文字样本最低 4.54∶1 |
| 宽屏长列表 | 左右两栏忽略底部预留空间 | 传入 96 dp 或 120 dp，两列末项均能完整滚至预留区上方 |
| 大字号播放卡 | 长标题碰到徽标，部分窗口播放键被压缩 | 1.5 倍中英文样本无重叠，紧凑卡和大图卡的播放键分别保持 44 dp 和 56 dp |

**验收结论。** 本轮指定的三项 UI 修复通过。526 项主机测试、13 项 Android 13 仪器测试均通过。Linux、Android 13 的播放交互复核通过。[Android 11 独立模拟器](#android-11-播放异常)两次播放均遇到系统音频服务崩溃，首次还出现应用无响应。Android 11 的播放与暂停未通过。当前包未上真机。另记录了[窄屏省略和前台强停的限制](#播放卡和交互)。

| Android 平板 · 简中 · 1100 × 800 | Linux 桌面 · 英文 · 980 × 660 |
|---|---|
| ![Android 绿色浅色歌曲页](android-green.webp) | ![Linux 绿色浅色歌曲页](linux-green.webp) |

两端使用相同的绿色浅色预设和六首测试曲目。导航位置、操作按钮与排序入口相同。Android 歌曲行提供更多菜单，桌面端右上角有打开目录的入口。两端的列表底色与时长文字对比度见[主题对比度](#主题对比度)。

## 搜索标签

在 980 × 660、缩放 1 倍、英文界面下，用测试曲库中的 Acoustic、Ambient、Jazz 复查。旧版在 x=145 的首行末像素为 y=295，次行从 296 开始。[新版浅色](linux-amber.webp)中，296 至 303 共 8 行都是背景，次行从 304 开始。对 x=140、143、145、147、150、152、154 逐列测量，60 套主题皆相同。横向间隙仍为 8 px。

点击 [Jazz](linux-jazz.webp) 能筛到 Drift、Echoes。明暗两种模式下再点行间空白，选中状态和结果均不变。为排除输入框光标闪烁，只对 y≥66 的 582,120 个像素计算[操作前后摘要](data/transitions.tsv)。[共享搜索页](../../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/components/SearchPage.kt)在手机和短横屏继续使用单行横向滚动。

宽屏的曲风栏和结果栏现在各自使用平台传入的底部留白。[离屏用例](../../../../desktop/src/jvmTest/kotlin/io/github/zyrouge/symphony/desktop/ui/SearchPageLayoutTest.kt)用 60 种曲风和 30 首歌，滚到末尾后读取可点击区域边界。11 组[旧布局](data/search-before.txt)与[新布局](data/search-after.txt)对照显示，768 × 600 和 1024 × 700 的双栏末项从 0 dp 提升到传入的 96 dp，1.5 倍字号下的 120 dp 同样生效。767 × 600、390 × 844、844 × 390 保持单栏，桌面默认的 0 dp 不变。[反向验证](data/search-tests.txt)中，旧版有 2 项失败，只修行距时仍有 1 项失败，最终 5 项通过。

Android 平板以 1100 × 800、160 dpi 运行。复验过程中，同一曲库的 Acoustic 与 Ambient 曾互换位置。[Android 搜索](../../../../app/src/main/java/io/github/zyrouge/symphony/ui/view/Search.kt#L73)现在沿用曲风页的名称排序和大小写设置，排序键相同时再按原文比较。仅调整标签展示，不更改歌曲顺序。重新安装后，[全部歌曲](android-search.webp)的筛选项依次为 Acoustic、Ambient、Jazz。

在 x=44、47、50、51、52、55、58、61 处，y=320 至 327 均为背景。点 (51, 323) 后，剔除状态栏、输入框和系统任务栏，剩余 1100 × 648 个像素完全一致。[选择 Jazz](android-jazz.webp)后剩 Drift、Echoes，叠加“收藏”时有 0 首并显示空状态，去掉曲风后[仅剩 Afterglow](android-filter.webp)。[点击坐标及区域摘要](data/android-search.tsv)

## 收藏歌单

Android 曾在搜索和歌单中显示不同的收藏标题。修复后按内置 ID 和存储名 `Favorites` 两个条件识别默认标题，使用[展示层翻译](../../../../app/src/main/java/io/github/zyrouge/symphony/ui/adapters/AndroidUiModels.kt#L63)。推荐、列表、详情、菜单、加入歌单、重命名预填、导出建议名和新建队列来源共用该规则。Linux 中文收藏筛选也显示“收藏”。

[3 项回归](../../../../app/src/test/java/io/github/zyrouge/symphony/ui/adapters/PlaylistDisplayTitleTest.kt)覆盖简中与英文切换、同名自建歌单、内置歌单改名。没有迁移数据库。内置歌单改回字面名 `Favorites` 会恢复默认翻译。已有队列保存的是点播时的来源文字，切换语言不会重写它。

Android 13 平板使用系统文件选择器，仅授权 `Music/SymphonyQA`。扫描后显示两个子目录、六首歌。对 [Afterglow](android-green.webp) 打开添加到播放列表，选“收藏”并完成。播放列表、[详情](android-favorites.webp)和更多菜单标题均为“收藏”，计数从 0 变为 1，详情时长为 2 分钟。重命名弹窗预填“收藏”，未修改时提交按钮禁用。关闭弹窗后没有改名。

覆盖安装本轮最终 APK 后，保留同一个库和歌单。切换应用语言到英语时，列表和详情的标题均变为 Favorites，计数、时长和歌曲未变。在详情页切回简中后，标题恢复为“收藏”。

歌曲菜单的简中动作从“添加喜爱”“移除喜爱”统一为“收藏歌曲”和“取消收藏”。5 份 APK 与桌面资源包都含 [18 套对应资源](data/languages.tsv)，逐一解码核对，收藏名称和两项动作在同一语言下完全一致。Linux 实测播放器的无障碍名称和描述随收藏状态变化。980 × 660 与 460 × 800 的筛选结果随收藏增减，计数 0 → 1 → 0 → 1。正常退出后再次启动仍为 1，取消后为 0。[桌面操作与无障碍记录](data/desktop-favorites.tsv)

## Android 设备与证据边界

本轮 ADB 未发现在线真机。使用 Android SDK 软件模拟器运行同一工作区对应架构的 APK。12 月 16 日的 [Pixel 10 记录](../pixel/README.md)及更早的小米平板记录仅作为历史对照。面向实体手机的 arm64 调试包已构建，尚未在真机安装本轮版本。

Android 13 x86_64 使用只读的 SymphonyReview。调试包与两套测试 APK 的设备端 SHA-256 均与构建产物一致。[应用 8 项、Metaphony 5 项仪器测试](data/android-tests.txt)全部通过，覆盖音频元数据与 JNI。界面和交互另外操作验收。首次启动期间出现 System UI 和 Pixel Launcher 无响应弹窗。关闭干扰的后台服务并等待系统稳定后再取样，剔除系统弹窗和加载过渡画面。结束验收并主动关闭模拟器时，宿主 QEMU 返回 139。该退出码来自模拟器进程。纯软件模拟速度不用于评估启动耗时或动画流畅度。

同一个 Android 13 模拟器调整为 540 × 1170、240 dpi（360 × 780 dp）。配置切换稳定后，导航从侧栏切换到顶部标签，搜索变为单栏，四个曲风选项在同一行。收藏仍有 1 首，点 Jazz 后只剩 Drift、Echoes。缩窄至 480 × 1068、240 dpi（320 × 712 dp）时，向左滑动曲风行可以完整露出末项 Jazz 并选中，结果仍为上述两首，暂停的 Bluehour 保持不变。清除筛选并将结果滚到底，六首歌中的末项完整露出。

Android 11 x86 单独使用 SymphonyQAPhone，540 × 1170、240 dpi、三键导航。首次安装遇到系统进程重启和包管理服务不可用。重试安装成功，[设备包、八份测试文件和系统记录](data/android11.txt)与本轮构建和测试库对应。模拟器 System UI 弹出无响应提醒，选“等待”后继续。实测启动欢迎页、空曲库、英文设置滚动、选择浅色、打开媒体文件夹和系统目录选择器。此后模拟器进程以 143 退出。Android 11 未运行仪器测试。

只读恢复同一个 Android 11 模拟器后，调试包运行到媒体目录弹窗时出现一次应用无响应。[系统事件与主线程栈](data/android11-anr.txt)记录 `FocusEvent(hasFocus=false)` 等待 5,007 ms，两个采样窗口的总 CPU 占用为 99% 和 100%。取栈时主线程已在 `MessageQueue.nativePollOnce` 等待，栈中没有定位到应用代码的阻塞点。选择“等待”后可继续进入系统文件选择器。单次记录无法确认根因，该项保留为稳定性风险，需在真机上复核。

恢复后系统文件选择器点击目录无反应。切到列表视图，用方向键和回车进入 Music/SymphonyQA，仅授权该目录。返回应用后曲库从 0 更新到 6 首。英文单栏搜索依次显示 Acoustic、Ambient、Jazz。点 Jazz 后显示 Drift 与 Echoes。360 dp 英文下 Recently added 显示为 Recently add…，计数仍完整可见。

## 主题对比度

按 sRGB 相对亮度计算 `(较亮值 + 0.05) / (较暗值 + 0.05)`，先在对应背景合成透明层。普通文字要求至少 4.5∶1，功能图标至少 3∶1。颜色计算为合成和通道取整留出余量，文字目标为 4.55∶1。禁用态和装饰线保留原有层级。下表为 20 套浅色预设各自取最低值，最低值可能来自不同配色。

| 前景与状态 | 修复前 | 修复后 |
|---|---:|---:|
| 强调色按钮主标题 | 2.7408 | 5.4225 |
| 强调色按钮副标题 | 2.4444 | 5.1334 |
| 主标题叠加悬停层 | 2.5408 | 4.6799 |
| 副标题叠加悬停层 | 2.2661 | 4.5504 |
| 功能图标叠加悬停与图标底色 | 2.2561 | 3.6912 |
| 歌曲行强调文字 | 2.2780 | 4.5511 |
| 时长、提示等弱化文字在 surface 上 | 3.9616 | 5.1665 |
| 删除文字在菜单交互层上 | 1.9644 | 4.5504 |

[色板解析](../../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/theme/bento/Colors.kt)统一处理预设色和壁纸色。只校正低于目标的颜色，悬停和按压计算复用实际组件的透明度。[常驻测试](../../../../shared-ui/src/jvmTest/kotlin/io/github/zyrouge/symphony/ui/components/BentoReadabilityTest.kt)覆盖 4 套方案 × 5 种主色 × 3 种模式，以及 4 × 360 × 3 组整度壁纸色。另按 0.01° 步长[扫描 432,000 组壁纸色和 48 个边界值](data/wallpaper.txt)，其中已包含整度数据。壁纸色为计算验证。

**Linux 实际窗口。** 在隔离 Xvfb 中分别启动 60 套预设。每套核对歌曲页、播放悬停、随机播放悬停、搜索和无损筛选五种状态。在每个文字矩形内取背景色与笔画实色计算对比度，排除抗锯齿边缘像素。共 300 个界面状态、[780 个文字采样](data/desktop.tsv)均达标。浅色最低 4.5417∶1，深色与纯黑最低均为 4.5187∶1。额外复核删除菜单常态 5.2519∶1、悬停 4.5231∶1，队列计数、时长和非当前歌词 4.8492∶1，当前歌词 12.4128∶1。[控件采样明细](data/controls.tsv)

**固定背景与封面。** [亮底专项](../../../../shared-ui/src/jvmTest/kotlin/io/github/zyrouge/symphony/ui/components/BentoCoverContrastTest.kt)按纯白封面验收。播放徽标从 2.85∶1 提升至 4.74∶1，正文区域按真实文字高度绘制遮罩，标题最低 6.01∶1、艺人最低 4.68∶1。10 种曲风渐变的最亮端最低从 1.99∶1 提升至 4.55∶1。[异常页测试](../../../../app/src/test/java/io/github/zyrouge/symphony/ui/components/ErrorCompTest.kt)确认红底白字从 4.00∶1 提升至 5.04∶1，未在设备上主动触发崩溃。[合成值与渐变端点](data/covers.txt)

**跨端同色复核。** 鲜艳方案的绿色浅色主题下，[Android 平板](android-green.webp)和 [Linux](linux-green.webp)“播放全部”底色均为 `#197748`，主标题 `#FAFFFC`、副标题 `#EBFDF4`，实测 5.5051∶1 和 5.2705∶1。“随机播放”主副标题分别为 8.2825∶1 和 5.0961∶1。

切换到[浅色、着色、琥珀](android-amber.webp)后，“播放全部”底色为 `#83622A`，主副标题分别为 5.5219∶1 和 5.2996∶1，“随机播放”分别为 10.4645∶1 和 5.1360∶1。两种配色下这八个文字样本的背景、文字实色和对比度均与 Linux 相同。歌曲时长的前景色相同，Android 歌曲行位于整块列表卡片上，Linux 歌曲行透出页面底色，绿色与琥珀两组的时长对比度分别为 5.2778 对 5.7157、5.2325 对 5.6596，均达标。[Android 采样坐标、像素与桌面对照](data/android-colors.tsv)

Android 11 [英文设置页](android11-settings.webp)使用浅色、着色、玫红配置，Light、Tinted、Re-scan 三个区域均为 `#9B314B` 底色、`#FFFAFB` 字色，实测 6.9239∶1。[歌曲页](android11-rose.webp) Play all 主副标题为 6.9239∶1 和 5.2532∶1，Shuffle play 为 11.2477∶1，和 Linux 对应按钮相同。手机上 Shuffle play 分成两行，歌曲时长为 5.4221∶1。

## 播放卡和交互

Android 13 手机尺寸下，采用测试库内已有的静音 FLAC 和配套 LRC。下表中系统状态来自调试包的 [MediaSession 六次采样](data/android-playback.tsv)。状态 3 为播放，2 为暂停。播放时的位置表示系统收到上一次状态更新时的基准值，暂停后的位置用于核对实际推进量。

| 操作 | UI 与系统状态 |
|---|---|
| 点 Afterglow，再用迷你播放器暂停 | 状态 3 → 2，位置 7,032 ms。播放器显示 00:07，歌词页高亮 00:05.50 开始的行 |
| 点歌词区域 | 按[播放器设计](../../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/player/PlayerStage.kt#L26)切回封面，仍在 7,032 ms |
| 再开歌词，点进度条 | 保持暂停，跳至 46,750 ms。[歌词](phone-lyrics.webp)高亮 00:35 至 00:52 区间的行，显示 00:46 |
| 查看待播，再按下一首 | 待播 5 → 4，Bluehour 开始播放，系统标题随之切换，暂停后为 8,939 ms |

队列数量来自应用内“接下来播放”，系统会话未发布队列条目。模拟器使用软件执行并关闭声音输出，以上进度不作为实时性能和音频质量指标。

暂停 Bluehour 后，将歌曲列表滚到底，末行 Fireflies完整显示在迷你播放器上方。沿 x=294 测量，列表卡片底色止于 y=965，胶囊实色从 y=998 开始。切回[为你推荐](phone-home.webp)，顶部卡片保留 Bluehour 和已播放进度，底部胶囊隐藏。缩窄到 320 dp 后卡片仍能容纳徽标、标题、歌手、进度条和三个控制键。

**重启边界。** 两条路径使用同一 APK 和曲库。重新启动后，搜索中的 Acoustic 仍在 Ambient 前，收藏仍有 1 首。[进程和系统会话日志](data/android-restart.txt)

- 先回系统桌面，确认调试应用进入后台，再结束进程并启动。进程号 13744 → 14002，Bluehour 仍暂停，重启前后均为 8,920 ms。接下来的四首仍为 Cascade、Drift、Echoes、Fireflies。播放来源从“全部歌曲”回退到“播放队列”，与前轮真机的来源回退现象一致。
- 另一轮在前台暂停于 8,939 ms 后直接执行 `am force-stop`，未先进入后台。重启后没有恢复该轮新建的队列，系统会话未激活。当时只在 Activity 暂停或销毁、应用销毁时保存。前台强停路径不保证保存。后续构建增加了[队列和进度保存时机](../playback-recovery/README.md#p2--前台强停与播放来源)。

**窄屏边界。** 歌曲页“播放全部”在 360 dp 下完整显示，320 dp 下以“播放…”省略。长歌手名和专辑名可省略，播放卡标题与控制键未重叠。五首待播列表需要滚动，在 320 dp 下分别验证了列表顶部的 Bluehour和底部的 Fireflies都可完整露出。

大图卡和紧凑卡为纯白测试封面的离屏渲染。按实际可用空间分配标题高度，保留歌手、进度和播放控件。空间不足时标题省略，宽度足够时保留双行。[布局用例](../../../../desktop/src/jvmTest/kotlin/io/github/zyrouge/symphony/desktop/ui/ForYouNowPlayingLayoutTest.kt)覆盖 0.85、1、1.15、1.3、1.5 倍字号。另对 6 个网格尺寸、5 档字号、2 档密度、有无歌手共 [120 组离屏布局](data/card-layouts.txt)逐一核对。

Linux 上，360 × 720 和 460 × 800 的长英文标题在 1.5 倍字号下曾压住徽标。新版标题实色像素起点从 y=161 移至 218，徽标结束于 y=187。中文 375 × 812、600 × 900 也已分离，最小留出 25 个像素。750 × 880 的 1.3 倍中文长标题保留两行。[窗口测量](data/cover.tsv)

桌面端另在 460 × 800、940 × 460、980 × 660、1460 × 930 检查分类导航、搜索与收藏交集、专辑、艺术家、曲风、文件夹、歌单、设置切换、[歌曲列表](linux-green.webp)、播放暂停、切歌、保存队列、[定位到 00:45 后的歌词](linux-lyrics.webp)及定时弹窗取消。测试使用独立配置和[静音曲库](../pixel/fixtures.sha256)。界面冒烟确认六首队列、第一首 Dawn/01.flac 和最终包 1,501 ms 的非零进度。首次虚拟显示连接失败的轮次未计入结果，换独立显示后完整复跑。

## Android 11 播放异常

**两次播放均未通过。** 首次点 Jazz 筛选中的 Drift 后，歌曲行、胶囊与系统会话均指向 Drift。随后系统音频服务崩溃，应用在尝试切换下一首时主线程被阻塞。[完整时间线、调用栈和重启复测记录](data/android11-playback.txt)

| 北京时间 | 记录 |
|---|---|
| 01:06:28 | 调试包媒体会话为播放态，曲目 Drift |
| 01:06:29 | 系统 audioserver 因 IAudioFlinger 调用超时收到 SIGABRT |
| 01:06:33 | 系统创建音轨失败，MediaPlayer 上报错误 (1, -19) |
| 01:06:53 至 01:07:15 | 点击暂停，调试包收到 5,002 ms 的触摸事件超时，系统导航栏也超时。确认了调试包无响应弹窗 |
| 01:09:31 至 01:11:21 | 发送系统暂停后会话仍为播放态，更新基准未变。两次查询均找不到 media.audio_flinger 和 media.audio_policy |
| 01:12:48 至 01:15:45 | 重启模拟器。确认两项音频服务和 media.player 均已恢复，重新启动应用 |
| 01:20:13 至 01:20:32 | 在歌曲页选择 Afterglow。01:20:28 新的 audioserver 再因 IAudioFlinger 超时收到 SIGABRT |
| 01:20:32 和 01:21:13 | 两次均找不到前述两项音频服务。会话均显示 Afterglow 正在播放，更新基准一直为 513170 |

[旧包调用栈](data/android11-playback.txt)从 Radio 的错误回调进入 `RadioQueue.remove`。移除当前曲目时会同步切到预备好的下一首，主线程在 `RadioPlayer.changeSpeed` 读取播放参数时等待系统 Binder 返回。系统音频故障早于暂停操作。会话未更新，无法证明实际播放进度，也不能据此判定音频文件有问题。

**重启对照。** 第二次选择了在 Android 13 播放过的曲目，跳过搜索和 Jazz 筛选。两次故障涉及的 IAudioFlinger 命令号分别为 1 和 22。故障可在不同曲目和入口出现，现有证据不足以推断真机表现。第二次服务失效后没有重复点暂停或切歌。主动关闭测试模拟器后，宿主进程返回 138。

**当时发现的应用问题。** 当系统音频服务不可用时，当前错误恢复路径仍在主线程启动下一首。代码检查还发现，移除当前曲目后又会执行 `onSongFinish`，存在重复请求的风险。采样栈停在第一次请求，未证实第二次请求实际发生。本轮未改动这段播放逻辑。后续修复与复验见[播放恢复报告](../playback-recovery/README.md)。

## 证据归档与清理

本轮保留 14 张无损 WebP，包括手机 4 张、平板 6 张和 Linux 桌面 4 张。Android 13 的平板和手机图均在最后一次搜索排序修改后取得。Android 11 两张图只用于核对浅色主题。桌面图采集于简中收藏动作译文调整前，未展示变更的动作。更新语言包后，复跑了完整主题矩阵和收藏无障碍检查。

[验收精选](../../continuity/review.html)另收录 2 张播放恢复后的队列画面。早期版本、异常现场和操作过程的截图已清理，测量表和故障日志保留。

[离线验收脚本](../../../../tools/qa/check-ui-closure.py)读取[正式截图摘要](data/screens.sha256)和本目录的证据文件。脚本从无损图复算两端搜索行距、三张 Android 搜索图的内容摘要和 17 处文字对比度，再检查桌面 60 套主题的采样表、测试统计及模拟器安装摘要。该检查不依赖临时目录，也不会重新启动应用。已在临时副本验证，截图摘要、点击记录、Android 笔画颜色、桌面对比度、主机失败数和设备 APK 摘要被分别改错时，六项均能检出。

## 构建与复跑

Debian x86_64、JBR 25、Gradle Wrapper 9.9.1、系统 LibVLC 3。全量 JUnit XML 汇总为 **526 项通过，0 失败、0 错误、0 跳过**。Android 主机测试 232、core 80、i18n 6、shared-ui 66、desktop 142，其中 6 项为实际使用 LibVLC 的集成测试。翻译目录、调试构建和桌面打包通过。`lintRelease` 为 0 错误、8 条既有警告。未运行 Linux 安装包安装或 Android 发布包测试。

```bash
./gradlew --offline :desktop:createDistributable :app:assembleDebug \
  :app:assembleDebugAndroidTest :metaphony:assembleDebugAndroidTest
./gradlew --offline :i18n:verifyI18n --rerun :app:testDebugUnitTest --rerun \
  :core:jvmTest --rerun :i18n:jvmTest --rerun :shared-ui:jvmTest --rerun \
  :desktop:jvmTest --rerun lintRelease
bash tools/qa/desktop-smoke.sh --offline
sha256sum -c docs/acceptance/functional-20261215/ui-closure/data/builds.sha256
uv run --offline --no-project python tools/qa/check-ui-closure.py
uv run --offline --no-project python tools/qa/check-acceptance.py
```

摘要校验针对本轮产物。自行重新编译时，签名和打包环境可能改变文件摘要。桌面冒烟需要 Xvfb、xdotool、ImageMagick 与 LibVLC。像素测量只代表采样区域和对应窗口配置，无法推断任意图片、设备或显示设置下的所有状态。静音曲库可以验证解码与播放进度，未验收扬声器、蓝牙或主观听感。
