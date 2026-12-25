# Linux 桌面功能验收

[交互设计](design.md) · [曲库与播放](design.svg) · [歌单交换](playlists.svg) · [写入失败与短窗口](recovery.svg) · [系统缩放与推荐页复验](display.md)

**无参重启后，Afterglow 保持暂停，点播放才从上次的 42 秒处继续。** 另一次 5 分钟定时结束后，进程正常退出并保存了 Cascade 的进度。歌单复验确认了两项修复，重复歌曲只高亮选中的那一行，写盘失败时保留编辑内容以便重试。

2026 年 12 月 14 日至 15 日（北京时间）在 Debian x86_64 上完成桌面功能验收。使用 `:desktop:createDistributable` 生成的应用、LibVLC 3.0.24 和隔离的 Xvfb `:97`，默认窗口 980 × 660。以 `2b693139` 为基线，按构建轮次保留观察结果。后续构建只对相关场景做了复验。

## 先看三组对照

| 操作 | 基线 | 修改后 |
|---|---|---|
| 选择音乐文件夹 | 深色曲库上弹出浅色 Swing 目录窗口 | Bento 目录面板，显示可编辑路径、Dawn 和 Dusk |
| 打开 Afterglow 的歌词 | 同目录有 01.lrc，基线显示无歌词 | 读到外置中文 LRC，第一行高亮 |
| 关闭窗口，再无参启动 | 0 首，底部无播放器 | 6 首，Afterglow 胶囊处于暂停状态 |

## 曲库与检索

| 复跑操作 | 观察结果 |
|---|---|
| 新配置无参启动，打开目录面板 | 初始 0 首。进入 Dawn 子目录，可用上级按钮返回。输入不存在的 `Missing`，显示“文件不可读”并禁用打开按钮。 |
| 选择 SymphonyQA 根目录 | 基线歌曲页 → 扫描后 6 首、12 分钟。对照右上角目录、排序图标与右侧索引的可读性。 |
| 以不存在的目录启动，再选择可用目录 | 错误面板列出失效路径，保留打开文件夹入口 → 重新选回曲库，6 首和暂停的 Bluehour 可见。 |
| 打开推荐页和专辑页 | 推荐页早期快照中曲库时长截成“1…”，后续修订见[显示复验](display.md)。三个专辑，Small Hours 用音符占位 → Field Notes 有 3 首，共 6 分钟。 |
| 按艺术家、类型、文件夹进入详情 | 三位艺术家 → Daylight Studio 有 Drift、Echoes。三种类型 → Acoustic 下仅 Fireflies。Dawn 与 Dusk 各 3 首 → Dusk 从 Drift 到 Fireflies。 |
| 按艺术家排序，再反转 | 排序菜单默认勾选曲名 → 升序分组 D、N、R → 降序分组 R、N、D。 |
| 打开搜索，输入曲名，再清空并选类型 | 基线搜索 → 全部歌曲。Drift 命中 1 首，Jazz 命中 Drift、Echoes 两首。 |
| 分别查看搜索快捷分类 | 最近添加 6 首、无损 6 首。点击播放器心形后，Afterglow 显示实心，收藏中只有 Afterglow。 |

## 播放、歌词与队列

| 复跑操作 | 观察结果 |
|---|---|
| 从空队列打开 Field Notes，点“播放队列” | 加入前没有胶囊 → 加入后出现 Afterglow，处于暂停状态。 |
| 在歌曲页播放全部，暂停并展开胶囊 | 基线胶囊 → 修改后胶囊。基线浮窗和胶囊重叠 → 展开时隐藏胶囊，浮窗内可见来源、序号、收藏、定时器、歌词、队列和音量。 |
| 在歌词面板拖动进度 | Afterglow 同时含内嵌的 `Embedded fallback` 与外置的 `Dawn/01.lrc`。实际打开外置中文歌词，拖至 00:43 时高亮“雨声落在木桥上”，对应 00:35 到 00:52 之间的行。 |
| 切换到无外置歌词的曲目 | Bluehour 使用内嵌时间轴，Drift 显示两行纯文本，Echoes 显示“无歌词”。 |
| 切换循环模式 | 列表循环 → 单曲循环 → 随机播放。截图记录按钮状态，随机顺序的恢复另见下节。 |
| 聚焦播放器，按 Ctrl + 方向键和 Ctrl + 空格 | 按 Ctrl + → 每次前进 5 秒，Ctrl + ← 后退 5 秒。前进至 00:10 → 后退至 00:05 → 继续播放至 00:07。 |
| 在第 1 首打开队列，将其保存为 QASix | 基线队列 → 当前 1/6、待播 5 首。保存框计入当前曲，共 6 首 → QASix 有 6 首、12 分钟。 |
| 移除待播的 Bluehour，点 Drift，再清空待播 | 总数降至 5，下一首为 Cascade → Drift 在 3/5，后面还有两首 → 保留当前与之前的曲目，Drift 为 3/3。 |

## 跨进程恢复与定时退出

1. 播放全部，收藏 Afterglow，拖动进度并切至随机模式，调低音量。关闭前的胶囊显示暂停，正常关闭窗口。会话文件记录 `positionMs=42666` 和 `volume=31`。
2. 使用同一配置目录无参启动，展开后仍是已收藏的 Afterglow，00:42，随机模式。启动保持暂停，音量值保留。点击播放后进度到 00:44，再次暂停在 00:45。队列为 1/6，待播从 Drift、Echoes、Bluehour 开始。
3. 另一次播放全部，设定 5 分钟、开启“结束时退出”、关闭“当前歌曲结束时暂停”。设定 5 分钟 → 剩余 04:57 → 剩余 02:47 → 剩余 00:05。记录的起止时间为 23:32:21 到 23:37:21，退出码为 0。
4. 本次会话保存 `positionMs=93452`。无参重启后胶囊显示 Cascade，展开为 3/6，01:33，暂停。毫秒值来自会话文件，界面按整秒显示。

定时器入口还覆盖了快捷 15 分钟角标及延长后剩余 19:44。长按打开30 分钟设置，再选45 分钟并切换“当前歌曲结束时暂停”。仅 5 分钟退出场景有完整的到时记录。

## 歌单编辑与 M3U 交换

本节各行可独立复跑。Evening 来自标准夹具，Reprise 与 Chorus 用于检查重复项，QASix 由完整队列保存。各轮对同一歌单做过不同操作，应沿同一行的证据核对数量。

| 复跑操作 | 观察结果 |
|---|---|
| 新建 Later，留空再输入名称 | 基线仅有新建入口 → 新建、导入并列。原命名框与当前命名框都禁用空名称提交。输入后列表新增 Later，0 首。 |
| 对比空态和详情操作 | 基线空歌单 Evening → Later 用主题色音符占位，空列表显示“没有内容”。对照基线两首歌详情与顶部删除入口，更多菜单集中管理、重命名、导出和删除。 |
| 在两首歌的 Reprise 里追加 Cascade | 基线勾选面板 → 可检索的管理面板 → 勾选后计数为 3。取消后仍为 2 首，再勾选并完成后显示 3 首。 |
| 在 QASix 中依次更换筛选条件 | AFTERglow 忽略大小写命中 1 首，无匹配时仍保留已选总数 6，River 命中艺术家 3 首，Northern 命中专辑 2 首。取消勾选 Drift，已选变为 5 → 取消编辑，详情仍为 6 首。 |
| 打开导入面板 | 列出 M3U 与 M3U8。选 `Evening.m3u`，预览名称 Evening，匹配 2 首。单独选只有失联条目的 `Unavailable.m3u`，提示无效的 M3U 文件。 |
| 选 `Chorus.m3u`，保留默认名称后完成 | 预览 3/4 首 → Chorus 和 QASix 分别有 3 首与 6 首 → 顺序为 Afterglow、Bluehour、Afterglow。缺失行不占位置，重复行保留。 |
| 给 Evening 加 Bluehour、重命名、连续导出两次 | 搜索 Blue 并勾选 Bluehour → 改名 Twilight → 选择曲库根目录。第一次生成 Twilight.m3u8，第二次生成 Twilight (2).m3u8。 |
| 在另一轮中删除 Twilight | 二次确认提示歌曲仍保留在曲库中 → 删除后只剩 Road。 |

两次导出的文件内容一致。按行依次为 `./Dawn/01.flac`、`./Dusk/04.flac`、`./Dawn/02.flac`，均为相对路径。在导出目录运行 `sha256sum Twilight.m3u8 "Twilight (2).m3u8"`，两份 SHA-256 均为 `c85ff54fb89765e82a08db7765ddcc8cdea797797606df4d37fadeafd906d1c9`。

### 重复项应按位置选中

在本次测试用的三行歌单里，首尾两行都是 Afterglow。核对当前曲名无法区分它们，需同时检查行高亮、队列位置与待播项。

- **早期表现**　在 Reprise 的三行列表点第 3 行，播放器到 3/3，队列到末尾。第一轮 Chorus 问题图能看到第 1 行与第 3 行一同高亮。Reprise 的三张图只能证明点播位置和待播数。
- **修复复验**　只有第 3 行高亮。切换随机后高亮仍在第 3 行，当前为随机队列 1/3，后面仍有另一首 Afterglow 和 Bluehour。关闭随机后回到原队列 3/3，没有待播项。
- **单独移除**　在 Reprise 中打开第 3 行的移除菜单，仅剩第 1 行 Afterglow 与第 2 行 Bluehour。

### 重扫及文件失联

1. 在 Chorus 第 3 行暂停。临时放入第七首 Grove，使用一个新专辑名，从设置中重新扫描。6 首、3 张专辑、12 分钟 → 7 首、4 张专辑、14 分钟，歌曲页总数同步变为 7。
2. 移出 Grove 后再次重扫。恢复 6 首、3 张专辑、12 分钟，Afterglow 仍在 3/3，保持暂停与收藏。
3. 暂时将测试副本中的 `Dawn/01.flac` 移出曲库，再扫一次。只剩 5 首、10 分钟。当前回退到 Bluehour，1/1、00:00，暂停，Chorus 只显示可用的 Bluehour。
4. 此时导出 Chorus。第一轮错误只显示歌单名与目标目录，修复后明确显示“文件不可读”和缺失的 Dawn/01.flac 路径。目标目录未产生只有一首的残缺歌单。还原原文件并重扫，歌单恢复为原来的 3 行，胶囊仍停在 Bluehour。

### 歌单写入失败与重试

仅在下方的独立临时配置中制造故障。先保证应用可读取原数据，再让 `$XDG_CONFIG_HOME/symphony/playlists.properties` 这个路径被同名目录占用。已有测试文件时先移至临时备份，解除故障时移开目录、还原备份。每个写操作前重新制造相同故障，核对错误界面，再恢复路径并重试或取消。

| 操作 | 观察结果 |
|---|---|
| 第二轮问题复现 | 新建 Safekeep，写入失败却出现歌单卡片 → 重启后卡片消失。 |
| 新建并重试 | 显示存储错误，名称保留且背后没有新增卡片 → 解除故障，原地点击完成 → Safekeep 成功创建，0 首。 |
| 改名、删除 | 改名失败，输入框保留 SafekeepAgain。取消后再试删除，确认框保留 Safekeep 及错误提示。 |
| 筛选并添加两首 | 失败后 River 筛选和两项勾选都保留 → 解除故障，原地重试 → 成功保存 Afterglow、Bluehour。 |
| 直接移除一首 | 错误提示 → 关闭后原两首仍在。恢复正常路径，关闭并重新启动，Safekeep 仍为 2 首。 |

该方式验证路径冲突引起的失败。磁盘实际耗尽、应用崩溃中断写入，以及导入歌单时写入失败，均无单独的界面复验记录。

## 窗口尺寸、播放器形态与外观

| 窗口或操作 | 观察结果 |
|---|---|
| 980 × 660，在歌单中切换浮窗 | 打开第 3 项的歌词 → 收起为小浮窗 → 重新打开歌词。曲名、00:00 位置、3/3 和首行一致。 |
| 420 × 810，窄竖窗 | 基线歌曲页 → 当前歌曲页。基线小面板 → 当前小面板，基线展开 → 当前封面。在歌词和队列间切换，播放、定时和音量仍在下方。 |
| 900 × 430，短横窗 | 基线封面被压缩，底部胶囊与浮窗重叠 → 封面与控制并排 → 歌词与控制并排 → 收起小浮窗。恢复 980 × 660 后小浮窗仍完整。 |
| 700 × 390，Bluehour 暂停 | 第二轮仍给不存在的侧栏留空 → 复验时左右留白对称，歌词和队列按钮可显示文字。 |
| 480 × 320，Bluehour 暂停 | 见下方同尺寸对照。继续将窗口缩至 400 × 10，再还原至 480 × 320，面板恢复，画面与调整前相同。此项只检查尺寸还原后的布局。 |

| 第二轮，左侧留空 88 像素 | 修复后，左右各留 8 像素 |
|---|---|
| 480 × 320 的 Bluehour，左侧多余留白挤压音量条 | 同曲同尺寸，封面和音量条获得更多空间 |

应用内外观单独复跑。打开跟随系统、玫瑰色的外观面板，改为浅色、高对比、蓝色。进入语言列表，切换为英文，将字体和内容均设为 1.15×。英文浅色播放器仍显示播放与音量控制，重启后设置页保留英文、浅色和放大的布局。

## 复跑环境与取证

依赖项目构建环境、LibVLC 3、FFmpeg、Xvfb、xauth、xdotool、xwininfo、ImageMagick 和 Python（示例通过 uv 运行）。以下命令在仓库根目录执行。先确认 `:97` 未被占用。基线和待测包分别使用独立的临时配置，验证重启时沿用同一配置。本机 Xvfb 和 xdotool 位于 `.omo/qa/tools`，已通过系统安装时可跳过两条路径设置。

```bash
./gradlew :desktop:createDistributable
bash tools/qa/create-library.sh
export PATH="$PWD/.omo/qa/tools/usr/bin:$PATH"
export LD_LIBRARY_PATH="$PWD/.omo/qa/tools/usr/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
touch .omo/qa/xauth
xvfb-run -n 97 -f "$PWD/.omo/qa/xauth" -s "-screen 0 1600x1000x24 -nolisten tcp" bash --noprofile --norc -i
```

在新开的隔离终端中复制[测试曲库](../../../tools/qa/create-library.sh)，添加两份额外的 M3U 文件。原测试目录为 `/tmp/SymphonyQA`，以下示例使用新副本，便于多轮复跑。

```bash
profile=$(mktemp -d "$PWD/.omo/qa/desktop-run.XXXXXX")
export XDG_CONFIG_HOME="$profile/config" XDG_STATE_HOME="$profile/state" XDG_CACHE_HOME="$profile/cache"
mkdir -p "$XDG_CONFIG_HOME" "$XDG_STATE_HOME" "$XDG_CACHE_HOME"
unset SYMPHONY_DESKTOP_LIBRARY WAYLAND_DISPLAY
export JAVA_TOOL_OPTIONS="-Duser.home=$profile -Duser.language=zh -Duser.country=CN"
export SKIKO_RENDER_API=SOFTWARE
library="$profile/SymphonyQA"
cp -R .omo/qa/SymphonyQA "$library"
printf '%s\n' '#EXTM3U' Dawn/01.flac Dawn/02.flac Dawn/01.flac Dawn/missing.mp3 > "$library/Chorus.m3u"
printf '%s\n' '#EXTM3U' missing.mp3 > "$library/Unavailable.m3u"
launcher="$PWD/desktop/build/compose/binaries/main/app/desktop/bin/desktop"
"$launcher" > "$profile/launch.log" 2>&1 &
```

- 保持一个可见的 Symphony Desktop 窗口。在同一终端运行 `uv run --no-project python tools/qa/desktop-probe.py`。向[探针](../../../tools/qa/desktop-probe.py)逐行输入 `size 980 660`、`focus`、`shot start`。按截图位置用 `tap X Y`、`long X Y`、`drag X1 Y1 X2 Y2` 和 `type 文本` 交互。快捷键可输入 `key ctrl+Right`、`key ctrl+Left`、`key ctrl+space`。
- 首次选目录可从用户主目录进入 SymphonyQA。跳过选目录步骤时用 `"$launcher" "$library"` 启动。正常关闭用探针的 `close` 发送 `WM_DELETE_WINDOW`，再用 `quit` 退出探针。等应用进程退出，检查 `$XDG_STATE_HOME/symphony/session.properties`，无参启动同一程序。
- 取证时使用[归档脚本](../../../tools/qa/archive-shots.py)核对尺寸和 RGBA 像素。早期截图已清理，后续桌面画面见[跨端验收](../functional-20261215/ui-closure/README.md)。

**覆盖边界**　六首 FLAC 均为 120 秒静音素材。可以验证解码、位置变化和切歌，无法评价听感与实体音频输出。Xvfb 验证窗口内容与交互，不涵盖原生 Wayland、真实多屏切换、Deb 或 AppImage 安装流程。
