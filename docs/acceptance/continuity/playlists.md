# 歌单回归 · 重复项、键盘与失联文件

[验收索引](README.md) · [桌面功能](desktop.md) · [Android 手机](phone.md) · [实现](implementation.md)

2026 年 12 月 15 日，北京时间。在 Debian 上把三次构建的 Deb 分别解包到隔离目录，使用真实启动器、Xvfb、LibVLC 和同一套六首静音 FLAC。每版使用新的临时配置和曲库副本，客户区 980 × 660。本页保留各轮操作和计数结果。最后一节专门对照可用数和保存数。

| 版本 | Debian 包 SHA-256 |
|---|---|
| 修复前的上一轮候选 | `67987ca27171c4a2680e6ea8e821dce4f46ff42abece246ebef96b971ef66fa8` |
| 队列与键盘修复后 | `3a357960b412b194a9641d5f78c7b2008da6252f4fa8f9e565a948f03fa8856f` |
| 歌单计数修复后 | `eaf6ff7ead8aa7a6fabcad664db88e76039b332a2e3c7b518f95a2b6fa7c7cbe` |

## 在重复曲目后追加待播

歌单 Reprise 按顺序放入 Afterglow、Bluehour、Afterglow。选第三行，点击一次「播放队列」追加同一歌单。再单击底部暂停。两次启动都保存了 6 项队列，`index=2`，即第 3 项。查看标题颜色和封面位置的均衡器。

| 操作 | 修复前 | 队列与键盘修复后 |
|---|---|---|
| 选择第 3 行 | 高亮第 3 行 | 高亮第 3 行 |
| 追加待播后 | 高亮错误地回到第 1 行 | 第 3 行继续高亮 |
| 点击胶囊暂停 | 仍标记第 1 行 | 暂停后仍标记第 3 行 |

[共享行定位逻辑](../../../shared-ui/src/commonMain/kotlin/io/github/zyrouge/symphony/ui/view/CollectionPage.kt)以当前项之前和当前项的顺序判断。随机播放导致部分原序项消失时，只有仍能确定是哪一次出现才按位置高亮。原始序号不足以区分时沿用首个匹配项。[测试](../../../shared-ui/src/jvmTest/kotlin/io/github/zyrouge/symphony/ui/view/CollectionPageTest.kt)还覆盖清空、替换待播和无效下标。

## 按钮有焦点时按 Ctrl + 空格

重新点击第三行，追加一次。保留按钮焦点，按 Ctrl + 空格，再点击胶囊展开。旧版会再次追加 3 首，界面仍处于播放状态。新版保持 6 首并暂停。保存的会话文件再次核对了曲目总数和当前下标。

| 操作 | 修复前 | 队列与键盘修复后 |
|---|---|---|
| 追加一次 | 按键前 | 按键前 |
| Ctrl + 空格 | 仍在播放 | 已暂停 |
| 打开浮窗 | 第 3 首，共 9 首，仍在播放 | 第 3 首，共 6 首，已暂停 |

[桌面窗口](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/Main.kt)在焦点按钮前处理播放快捷键。普通空格和按词移动另外验证。在管理歌曲搜索框输入 Field Notes，三首匹配。按 Ctrl + ← 后键入 Next，输入框变为 Field NextNotes，插入位置在 Notes 之前。

## 计数调整前的失联文件

桌面歌单 Offline 的三项路径依次为 `Dawn/01.flac`、`Dawn/07.flac`、`Dawn/03.flac`。第二个文件在本次隔离曲库中最初不存在。

1. 详情显示 2 首、4 分钟。管理面板计入 3 条保存路径，可见的已选项是 Afterglow 和 Cascade。该处的 3 是已保存总数。
2. 清空搜索，不改勾选，按完成。详情仍为 2 首。检查 `playlists.properties`，3 条路径及顺序保留。
3. 当前曲库有 6 首、12 分钟。仅在这轮专用副本里补入一个两分钟的 `Dawn/07.flac`，标题为 Return。点推荐页重扫后，曲库为 7 首、14 分钟。
4. 打开 Offline，三首依次为 Afterglow、Return、Cascade。无须重新勾选 Return。常规六首曲库未改动。

Android 使用 SAF 文档路径。旧实现将可见歌曲 ID 直接转换成路径覆盖歌单，导致失联项丢失。先用原逻辑运行 [AndroidPlaylistPathsTest](../../../app/src/test/java/io/github/zyrouge/symphony/services/groove/AndroidPlaylistPathsTest.kt) 与 AddToPlaylistDialogTest，10 项中 4 个新回归用例失败。更改为按原路径和已选次序逐项合并后全部通过。测试覆盖直接确认、取消可见项、追加、重复项、收藏、路径别名和扫描令新 ID 失效。真机证据见 [Pixel 的 QAReturn 记录](phone.md)。

## 可用数与已保存条目

按[事先绘制的计数设计](availability.svg)改动后，仍用同一份 Offline 路径和六首曲库。卡片、标题和面板把 2/3 读成“可用两首，共保存三首”。歌曲分区与队列操作只统计当下可用的两首。

| 位置 | 改动前 | 改动后 |
|---|---|---|
| 歌单卡片 | 3 首 | 2/3 首，相邻完整歌单仍为 3 首 |
| 详情 | 仅显示 2 首 | 标题 2/3 首、4 分钟，列表 2 首 |
| 管理歌曲 | 显示 3 首，能看到两首已选 | 2/3 首，两首已选 |

1. 临时勾选 Bluehour，面板变为 3/4。撤销勾选，点击完成，标题保持 2/3。检查保存文件，路径依次是 01、07、03。
2. 曲库原有 6 首。在本次测试副本补入 Return，重扫得到 7 首、14 分钟。卡片和标题恢复成单个 3，Return 出现在第二行。

另开一份隔离配置，把 Offline 的三个位置都指向不存在的文件，保留另一张可以正常播放的 Reprise。

1. Offline 显示 0/3。打开 Reprise，点第三行，再用 Ctrl + 空格暂停在第三首 Afterglow。
2. 进入 Offline。依次点击播放、随机、加入队列的禁用区域，底栏未变。管理面板可以正常打开，计数为 0/3，取消退出。
3. 播放器仍是 Afterglow，进度为第 3 项，共 3 项。队列面板显示已到末尾。退出后 `session.properties` 保留 01、02、01 的顺序，`index=2`，`positionMs=758`。
