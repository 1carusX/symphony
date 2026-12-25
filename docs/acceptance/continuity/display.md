# Linux 显示缩放与推荐页复验

[验收索引](README.md) · [可读性设计](readability.svg) · [卡位设计](library-tile.svg) · [桌面功能](desktop.md) · [实现](implementation.md)

**本机 KDE 的全局缩放是 150%，旧版应用拿到的默认窗口变换只有 1 倍。** 补齐这个差额后，列表标题的字形高度从 34 px 增至 51 px。GNOME 则额外区分大号文字。把文字设为 120% 时，1 倍客户端里标题从 34 px 增至 40 px，搜索图标保持 17 px。

| 同一曲库，KDE 150% | 修改前 | 修改后 |
|---|---|---|
| 打开歌曲页 | 旧版首窗 980 × 660 | 新版首窗 1470 × 990 |
| 点右上角排序 | 旧版排序菜单 | 新版菜单跟随缩放 |

本页保留历史测量值。截图清理前已逐项核对[单屏与跨屏数据](scale-measurements.tsv)，下文像素值来自测试时的窗口或窗口管理器。

## 本机诊断

本机为 KDE Plasma X11，分辨率 3840 × 2160。`kdeglobals` 的 `[KScreen] ScaleFactor` 为 1.5，`kcmfonts` 的 `forceFontDPI` 与 `xrdb` 的 `Xft.dpi` 均为 144。JBR 25 通过 XToolkit 读到 `Gdk/WindowScalingFactor=1`、`Gdk/UnscaledDPI=147456`，默认变换为 1，`Toolkit.screenResolution` 为 136。仅按屏幕物理 DPI 推算会偏离用户选择。

在实际 KDE 会话前台启动过两版，KWin 下的客户区由 **970 × 630** 变为 **1460 × 960**。本机没有截取整个个人桌面。上表与可控 X11 对照使用独立显示器，少了 KWin 装饰占用。两组记录分开核对。

[Java 2D 文档](https://docs.oracle.com/en/java/javase/25/troubleshoot/java-2d-properties.html)说明了 Linux X11 默认缩放对倍率和取整的限制。[GNOME 的 XSettings 发布逻辑](https://github.com/GNOME/gnome-settings-daemon/blob/master/plugins/xsettings/gsd-xsettings-manager.c#L693-L695)提供独立的窗口和文字信息。[GNOME 大号文字说明](https://help.gnome.org/gnome-help/a11y-font-size.html)给出的默认倍率为 1.2。

## 适配规则

- **KDE X11** 优先读 `$XDG_CONFIG_HOME/kdeglobals`，未指定时用 `~/.config`。只读取 `[KScreen]` 内的全局倍率，缺失或无效时才参考 XSettings。Plasma 已将缩放映射到字体 DPI 时，只应用一次。监听配置文件创建、修改、替换和删除。
- **KDE Wayland** 仅对 XWayland 客户端补足 `kwinrc` 里 KWin 指定的倍率。检测系统代为缩放、原生 Wayland 和旧 X11 配置，详见[两种模式的前后图](#kde-wayland-的两种缩放方式)。
- **GNOME** 用 `Gdk/WindowScalingFactor` 判断窗口倍率。文字倍率取 `Gdk/UnscaledDPI ÷ 1024 ÷ 96`。只有前者已知且独立 DPI 不可用时，才从 `Xft/DPI` 中扣除窗口倍率。监听属性变更。大号文字不会扩大图标和留白。
- **用户设置** 在 Compose 启动前识别 `sun.java2d.uiScale`、`sun.java2d.uiScale.enabled=false` 与 `J2D_UISCALE`。显式设置窗口倍率后，GNOME 的文字偏好仍生效。应用内“内容缩放”和“字体缩放”继续作为各自的相对倍率，默认 100% 即跟随系统。
- **窗口与布局** 界面密度取运行时密度和桌面目标值中的较大者，再乘应用内容倍率。文字倍率取系统文字倍率或原始字体倍率，再乘应用字体倍率。初次打开只补足 AWT 未处理的差额，宽高最多占可用工作区的 95% 和 90%。运行中变更设置时不主动重设窗口，布局断点按新的逻辑尺寸计算。

适配集中在 [DesktopDisplayScale.kt](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/DesktopDisplayScale.kt)、[Main.kt](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/Main.kt) 与 [DesktopApp.kt](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/DesktopApp.kt)。[11 个独立测试](../../../desktop/src/jvmTest/kotlin/io/github/zyrouge/symphony/desktop/ui/DesktopDisplayScaleTest.kt)覆盖重复缩放、无效值、显式覆盖、小屏限制和不同桌面会话。共享 Bento 组件无需识别桌面环境。

## X11 可控对照

使用 Xvfb 2560 × 1600、xsettingsd、独立配置目录与软件渲染。每次运行打包后的真实程序。表中格式为 **客户区宽 × 高 · 标题字形高度 / 搜索图标高度**，单位为 px。旧版所有组合在该环境均为 980 × 660。动态两组各在一个进程内取两张图。

| 会话及设置 | 修改前 | 修改后 |
|---|---|---|
| KDE 100% | 980 × 660 · 34 / 17 | 980 × 660 · 34 / 17 |
| KDE 125% | 980 × 660 · 34 / 17 | 1225 × 825 · 42 / 21 |
| KDE 150%，DPI 144 | 980 × 660 · 34 / 17 | 1470 × 990 · 51 / 26 |
| KDE 150%，GTK 仍为 96 DPI | 980 × 660 · 34 / 17 | 1470 × 990 · 51 / 26 |
| KDE 200%，GDK 2× | 980 × 660 · 34 / 17 | 1960 × 1320 · 68 / 34 |
| KDE 运行中改比例，起始 100% | 980 × 660 · 34 / 17 | 980 × 660 · 34 / 17 |
| 同一进程，原子替换配置为 125% | 980 × 660 · 34 / 17 | 980 × 660 · 42 / 21 |
| GNOME 显示 100%，文字 125% | 980 × 660 · 34 / 17 | 980 × 660 · 42 / 17 |
| GNOME 显示 200%，文字 100% | 980 × 660 · 34 / 17 | 1960 × 1320 · 68 / 34 |
| GNOME 显示 200%，文字 125% | 980 × 660 · 34 / 17 | 1960 × 1320 · 85 / 34 |
| 上一行的组合，独立 DPI 为 −1，Xft 为 240 DPI | 980 × 660 · 34 / 17 | 1960 × 1320 · 85 / 34 |
| 上一组显示与字号，Java2D 显式 1× | 980 × 660 · 34 / 17 | 980 × 660 · 42 / 17 |
| GNOME 运行中改字号，起始 100% | 980 × 660 · 34 / 17 | 980 × 660 · 34 / 17 |
| 同一进程，文字改为 125% | 980 × 660 · 34 / 17 | 980 × 660 · 42 / 17 |

GNOME 显示 200% 与文字 125% 时的原排序菜单 · 同位置点击后的新菜单。两组菜单为鼠标命中和弹层位置检查，不纳入标题像素测量。

## KDE Wayland 的两种缩放方式

在本机单独运行 KWin 6.7.4、XWayland 24.1.15 和 `kscreen-doctor`。单个虚拟输出 Virtual-0 为 3840 × 2160。独立 HOME、D-Bus、状态目录和设置目录，测试中故意保留 `[KScreen] ScaleFactor=1.5`，模拟从 X11 切换过来。应用走 XToolkit。

[源代码中的模式选择](https://github.com/KDE/kwin/blob/v6.7.4/src/workspace.cpp#L567-L580)使用 `kdeglobals` 中的 `[KScreen] XwaylandClientsScale`。由应用自行缩放时，KWin 将当前输出中的最大倍率[写入 kwinrc](https://github.com/KDE/kwin/blob/v6.7.4/src/main.cpp#L289-L317) 的 `[Xwayland] Scale`。系统代为缩放时，KWin 删除该键。应用仅在 KDE Wayland 且 AWT 使用 `sun.awt.X11.XToolkit` 时读取该值。显示倍率缺失、无效或明确关闭时使用运行时密度，原生 Wayland 工具包也不读取该值。

下表均为 **XWayland 客户区宽 × 高 · 标题字形高度 / 图标高度**，单位为 px。两种模式分别从 100% 开始，在同一进程切换到 125% 后取图。接下来关闭窗口，在 125%、150%、200% 三档各重新打开一次。两版使用相同的六首曲库和独立配置。这里的修复前是已修复 KDE X11 和 GNOME、尚未补齐 KWin 分数缩放的版本。

| 缩放方与显示设置 | X 显示空间 | 修改前 | 修改后 |
|---|---|---|---|
| 应用 · 100% | 3840 × 2160 | 970 × 630 · 34 / 17 | 970 × 630 · 34 / 17 |
| 应用 · 运行中 100% → 125% | 3840 × 2160 | 1213 × 787 · 34 / 17 | 1213 × 787 · 42 / 21 |
| 应用 · 125% | 3840 × 2160 | 970 × 630 · 34 / 17 | 1215 × 795 · 42 / 21 |
| 应用 · 150% | 3840 × 2160 | 970 × 630 · 34 / 17 | 1460 × 960 · 51 / 26 |
| 应用 · 200% | 3840 × 2160 | 1952 × 1292 · 68 / 34 | 1952 × 1292 · 68 / 34 |
| 系统 · 100% | 3840 × 2160 | 970 × 630 · 34 / 17 | 970 × 630 · 34 / 17 |
| 系统 · 运行中 100% → 125% | 3072 × 1728 | 970 × 629 · 34 / 17 | 970 × 629 · 34 / 17 |
| 系统 · 125% | 3072 × 1728 | 970 × 630 · 34 / 17 | 970 × 630 · 34 / 17 |
| 系统 · 150% | 2560 × 1440 | 970 × 630 · 34 / 17 | 970 × 630 · 34 / 17 |
| 系统 · 200% | 1920 × 1080 | 970 × 630 · 34 / 17 | 970 × 630 · 34 / 17 |

150% 时，系统代为缩放模式下的 970 × 630 客户区映射到物理输出约为 1455 × 945，标题约 51 px。图表里的 34 px 是合成前像素。应用自行缩放时直接绘制 1460 × 960 和 51 px。两种方式的外框占用和取整略有差异。使用 200% 时旧程序已被运行时放大，新版没有再次放大。

在运行期间切换倍率时，应用不会重设用户的窗口大小。KWin 在自行缩放模式下会改变客户区像素数。切换前后两个版本的窗口外框都会变大。旧版内容仍用 34 px 标题，导致一屏多出一行。修复后内容随之更新为 42 px。应用截图来自 XWayland 客户区，没有用这些图片评价物理面板清晰度。

## 独立 GNOME Mutter 会话

在 Debian 上独立解包 Mutter 51、gnome-settings-daemon 与所需依赖，启动独立 D-Bus、临时 HOME、keyfile 后端、真实 `gsd-xsettings` 和 Mutter Wayland 合成器，虚拟输出为 3840 × 2160。用 `gdctl` 调显示缩放，在程序运行中用 `gsettings` 切换 `text-scaling-factor`。应用走 XToolkit 和 XWayland 24.1.15。没有修改本机 GNOME 配置。

| 显示与文字设置 | GDK 缓冲区倍率 | 修改前，标题 / 图标 | 修改后，标题 / 图标 |
|---|---|---|---|
| 100% · 默认文字 | 1× | 34 / 17 | 34 / 17 |
| 100% · 大号文字 120% | 1× | 34 / 17 | 40 / 17 |
| 100% · 文字 125% | 1× | 34 / 17 | 42 / 17 |
| 125% · 默认文字 | 2× | 68 / 34 | 68 / 34 |
| 150% · 默认文字 | 2× | 68 / 34 | 68 / 34 |
| 150% · 大号文字 120% | 2× | 68 / 34 | 80 / 34 |
| 150% · 文字 125% | 2× | 68 / 34 | 84 / 34 |
| 200% · 默认文字 | 2× | 68 / 34 | 68 / 34 |

1 倍时客户区为 980 × 623，2 倍时为 1960 × 1284。此版本 Mutter 在 125%、150%、200% 三档分别给出 6144 × 3456、5120 × 2880、3840 × 2160 的 X 显示空间，三档都发布 2 倍缓冲区。**这些截图是合成前的客户端像素。** 例如 150% 档，1960 × 1284 的客户区乘以 3840 / 5120，对应输出上约 1470 × 963。再次乘 1.5 会让窗口过大。原本已取得正确窗口倍率的场景，修改前后窗口与图标尺寸一致。

本次覆盖了 Mutter 虚拟显示器和 GNOME 设置服务。没有在实体 GNOME Shell、实体 KDE Wayland 会话或原生 Wayland JVM 上验收，也没有据此评价最终显示器的清晰度。

## 两块虚拟显示器之间移动同一窗口

两块输出均为 2880 × 1620。左屏设为 100%，右屏设为 150%。每组只启动一次应用，在标题栏装饰和屏幕边界都稳定后，依次把窗口放到左屏、右屏、再移回左屏。期间不调整窗口大小。两列分别是 KWin 分数缩放修正后的版本与跨屏修正后的版本，包及主 JAR 摘要见下方。客户端截图在合成之前采集，物理显示器最后输出的像素大小、实际拖动过程中的瞬态和显卡加速路径均未测量。

| 会话及位置 | 修复前 | 修复后 |
|---|---|---|
| KWin 左屏起点 | 完整 | 完整 |
| KWin 右屏 | 顶部少了 54 px，底部出现空条 | 完整 |
| KWin 回到左屏 | 仍然错位 | 与起点一致 |
| Mutter 左屏起点，文字 120% | 完整 | 完整 |
| Mutter 右屏 | 顶部少了 74 px，底部出现空条 | 完整 |
| Mutter 回到左屏 | 仍然错位 | 与起点一致 |

| 实测值 | KWin 6.7.4 | Mutter 51 |
|---|---|---|
| XWayland 的两屏分界，窗口实际所在的 X 坐标按 `xwininfo` 记录 | 4320，128 → 4448 → 128 | 5760，128 → 5888 → 128 |
| 两屏统一的客户区倍率、尺寸 | 1.5 倍，1460 × 960 | 2 倍，1960 × 1284 |
| 客户区标题与搜索图标高度 | 51 px、26 px | 80 px、34 px |
| `_NET_FRAME_EXTENTS` 中的顶部装饰高度 | 54 px | 74 px |
| 修正前 `XCanvasPeer` 的局部纵坐标 | 54 → 0 → 0 | 74 → 0 → 0 |
| 修正后同一画布的局部纵坐标 | 54 → 54 → 54 | 74 → 74 → 74 |

本次打包的 JBR 25.0.4.1+1-b329.142 使用 XToolkit。对照本机 JBR 的 `src.zip`，在 `XComponentPeer.updateGraphicsData` 调用 [XWindow.syncBounds](https://github.com/JetBrains/JetBrainsRuntime/blob/jbr25/src/java.desktop/unix/classes/sun/awt/X11/XWindow.java) 时，原生子窗按局部坐标定位，漏掉了中间 Swing 容器的偏移。实际窗口装饰高度不变，同屏移动不复现，跨屏后手动调整大小会恢复。这个结果限于本次运行时与渲染路径。

[桌面端修正](../../../desktop/src/jvmMain/kotlin/io/github/zyrouge/symphony/desktop/ui/X11CanvasPosition.kt)在图形配置变更处理完后，用公开 AWT 接口比较画布实际位置与布局给出的位置。仅在两者不一致时重新定位。没有硬编码标题栏高度，也不重置窗口或播放器。[两项单元测试](../../../desktop/src/jvmTest/kotlin/io/github/zyrouge/symphony/desktop/ui/X11CanvasPositionTest.kt)覆盖父容器偏移、隐藏画布与无需调整的位置。

验证时对修复前的起点去掉顶部装饰高度，对错位图去掉同等高度的底部空条，剩余像素完全相同。新版六张全图解码后的尺寸和像素摘要分别与 KWin 单屏和 Mutter 单屏一致。该结果只描述 XWayland 客户区，实际输出的缩放由各自的合成器完成。

## 推荐页与背景

同样使用独立客户区。此表的“早期”是开发过程截图。最后一列来自解包后的 Debian 应用。推荐页验证条件为 6 首、3 张专辑、总时长 12 分钟。

| 界面或逻辑尺寸 | 早期观察 | 复验结果 |
|---|---|---|
| 歌曲与设置 | 歌曲页和设置页的卡片与底色接近 | 歌曲页与设置页改用 Bento 的 `bg` 底色，卡片仍用 `surface` |
| 四列 448 × 780 | 修改前 | 时长和重扫键完整 |
| 六列 680 × 750 | 修改前 → 中间版“辑”落单 | 歌曲数和专辑数分行，单位完整 |
| 八列 980 × 660 | 单列只有约 91 dp，时长被截为“1…” | 双列约 197 dp，12 分钟完整 → 点重扫后仍为 6 首，Bluehour 暂停 |
| 平板宽度 1190 × 758 | 修改前 → 中间版强制换行 | 空间足够时两项统计同排 |
| 纵向滚动 | 顶部播放卡离开后出现胶囊 | 向上返回后隐藏胶囊，沿用播放卡可见比例 35% 的阈值 |

## 复现与证据边界

缩放对照的前版是加入桌面倍率适配前的打包版本，新版来自[构建记录](verification.md)中解包的 Debian 应用。应用主 JAR 位于 `lib/app/`，旁边还有同名前缀的 Compose 依赖。不同构建间也有底色和布局调整，因此测量以固定区域内的字形和图标为准，不按整图差异推算倍率。桌面功能页使用的最初基线另见 [desktop.md](desktop.md)。

| 版本 | 应用主 JAR | SHA-256 |
|---|---|---|
| 缩放前 | `desktop-jvm-aac5f2477c1150d2224d77de15b1273.jar` | `19b7e20ee403d6ea86d3cea7ca266b15c1f5a2ba800f58f6d40aebfae39fd6e2` |
| 缩放后 | `desktop-jvm-f6c9d3f43427d4a8921fce5f86509f74.jar` | `19761a52286b395cdfc4a250f25aaae85c1c972a324d341eda7b35e79a785bc8` |
| 队列及快捷键修复后 | `desktop-jvm-e45aba64e28648928bacf6fe965f6f58.jar` | `efd17cb70ee91d5c6a9d1405589b661d09ebd387250109253af21fe2cded3134` |
| 计数与窄卡片修复后 | `desktop-jvm-71f83e91af9fa4d0329f2977fc878e.jar` | `fcdffbadf8639f892eca1a3755e3a99c233a364cea968065cc86190211ff738d` |
| KWin 分数缩放修复后 | `desktop-jvm-8785adc219f5183f2da7b3a1a45b557.jar` | `16fba2ec6263576665ae283610aaf8db0cbf792afce985256ad633a159ef3f8c` |
| 跨屏修复后 | `desktop-jvm-d33549aee0171d6f44ea3c8e94bd8739.jar` | `3e5f387ee863bce291f1e5097500327b42352c4447a6a943675f19ef27cb766e` |

[队列、快捷键、计数](playlists.md)和[窄卡片换行](group-subtitle.svg)分别合入后，用三个阶段的 Debian 包独立解包并启动。每轮 22 张缩放图和 2 张排序菜单图的原始 PNG 与首次缩放验收版逐字节相同，测量结果一致。计数和窄卡片两轮桌面主 JAR 相同，共享 UI JAR 有变动。窄卡片修复后的 `shared-ui-jvm-bdf4cf4177d625e8ae3a3c16c4ee33dd.jar` 摘要为 `81e6cdb40473c9b526c1e13c74025cdb2ac1f408e41bafca465c5043b08f4613`。推荐页卡位的专项记录来自首次缩放验收版。

KWin 所用 Debian 包的 SHA-256 分别为 `c0771dc8678c1459c1e50344d844dc5ffba28ef2b350d3027425cea171e0c816` 和 `40a0c286cf5fbf693b8cf06b7301b5735c69671fe7ef7f8875ff137387a08675`。第一次同时执行两种 Wayland 虚拟会话检查，外层命令以 143 退出，截图虽已产生，仍按独立会话分开复验。分开后两次命令均正常退出。KWin 两种配置共 20 张截图再次运行后逐字节相同。KWin 分数缩放修复包复跑的 16 张独立 X11 原图和 8 张 Mutter 原图也全部与前三轮一致。

跨屏修正后的 Debian 包 SHA-256 为 `7e94188a5a165990379973fb30055668381f7ee14761b93eca7076f35ad9577e`。使用上面的 `40a0c286…` 做前版。新包另行复跑 16 张可控 X11 图、8 张 Mutter 图及 10 张 KWin 单屏图，分别与前轮对应的 PNG 逐字节相同。单屏参照的像素签名已记入测量表。

从仓库根目录运行以下第一条命令，使用[测量表](scale-measurements.tsv)复核 32 组窗口、字形、图标和 6 组跨屏偏移。默认只读数值和像素签名。字形轮廓取整允许 1 px 误差。另有 2 组菜单由当时的人工检查确认。

如需从新截图测量，给脚本传入 `--images <目录>`。该目录需包含 `before` 和 `after` 两个子目录，文件按表中场景名保存为 WebP。此模式使用 ImageMagick 7。

```bash
uv run --offline --no-project python tools/qa/check-desktop-scale.py
./gradlew :desktop:createDistributable
tools/qa/create-library.sh
# 使用本机独立解包的 Xvfb、xdotool 时需要这两行。若已全局安装可跳过。
export PATH="$PWD/.omo/qa/tools/usr/bin:$PATH"
export LD_LIBRARY_PATH="$PWD/.omo/qa/tools/usr/lib/x86_64-linux-gnu${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
launcher="$PWD/desktop/build/compose/binaries/main/app/desktop/bin/desktop"
tools/qa/desktop-scale.sh "$launcher" .omo/qa/SymphonyQA kde150 reviewed-kde150
tools/qa/desktop-mutter.sh "$launcher" .omo/qa/SymphonyQA reviewed
tools/qa/desktop-kwin.sh "$launcher" .omo/qa/SymphonyQA reviewed
tools/qa/desktop-kwin.sh "$launcher" .omo/qa/SymphonyQA reviewed mixed
tools/qa/desktop-mutter.sh "$launcher" .omo/qa/SymphonyQA reviewed mixed
```

[可控 X11 脚本](../../../tools/qa/desktop-scale.sh)依赖 Xvfb、xsettingsd、xdotool 与 ImageMagick。[Mutter 脚本](../../../tools/qa/desktop-mutter.sh)还需 `dump_xsettings`、XWayland、Mutter 51、`gsd-xsettings` 与编译好的 GSettings schema。`GNOME_PREFIX` 可指向独立解包的 `usr`，默认使用 `.omo/qa/gnome/sysroot/usr`。[KWin 脚本](../../../tools/qa/desktop-kwin.sh)依赖 `kwin_wayland`、`kscreen-doctor`、`kreadconfig6`、`dbus-run-session`、`jq` 和 XWayland。KWin 单屏只允许 Virtual-0，双屏只允许 Virtual-0 和 Virtual-1。[跨屏脚本](../../../tools/qa/desktop-mixed.sh)在上述独立会话内部调用，还需 `xrandr`、`xwininfo` 和 `xprop`。新截图写入 `.omo/qa/desktop-shots`，不会改动已归档证据。详见[像素检查器](../../../tools/qa/check-desktop-scale.py)。
