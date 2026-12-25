"""复核桌面缩放测量表，或用 --images 从指定目录重新测量两版截图。"""

import argparse
import csv
from pathlib import Path
import re
import subprocess


TABLE = Path(__file__).resolve().parents[2] / "docs/acceptance/continuity/scale-measurements.tsv"
# 窗口倍率、内容倍率、额外字号倍率。运行中变更不应重置用户的窗口大小。
CASES = {
    "kde100": (1, 1, 1),
    "kde125": (1.25, 1.25, 1),
    "kde150": (1.5, 1.5, 1),
    "kde150-only": (1.5, 1.5, 1),
    "kde200": (2, 2, 1),
    "kde-live-start": (1, 1, 1),
    "kde-live": (1, 1.25, 1),
    "gnome125": (1, 1, 1.25),
    "gnome200": (2, 2, 1),
    "gnome250": (2, 2, 1.25),
    "gnome-xft": (2, 2, 1.25),
    "gnome-override": (1, 1, 1.25),
    "gnome-live-start": (1, 1, 1),
    "gnome-live": (1, 1, 1.25),
}

# 大于 100% 时，此版本 Mutter 给 XWayland 客户端提供 2 倍缓冲区。
# 截图是客户端原始像素，最终显示大小仍由合成器映射到各虚拟显示器。
MUTTER_CASES = {
    "mutter100": (1, 1),
    "mutter100-a11y": (1, 1.2),
    "mutter100-large": (1, 1.25),
    "mutter125": (2, 1),
    "mutter150": (2, 1),
    "mutter150-a11y": (2, 1.2),
    "mutter150-large": (2, 1.25),
    "mutter200": (2, 1),
}

# KWin 会改变外框和装饰占用。前两列是应用自行缩放时，修改前、后的客户区。
# 第三列为系统缩放的客户区，最后两列是应用自行缩放的原、新画面内容倍率。
KWIN_CASES = {
    "100": ((970, 630), (970, 630), (970, 630), 1, 1),
    "live": ((1213, 787), (1213, 787), (970, 629), 1, 1.25),
    "125": ((970, 630), (1215, 795), (970, 630), 1, 1.25),
    "150": ((970, 630), (1460, 960), (970, 630), 1, 1.5),
    "200": ((1952, 1292), (1952, 1292), (970, 630), 2, 2),
}


class RecordedMeasurements:
    def __init__(self, table):
        self.rows = {}
        with table.open(encoding="utf-8", newline="") as stream:
            for row in csv.DictReader(stream, delimiter="\t"):
                key = row["phase"], row["scene"]
                if key in self.rows:
                    raise ValueError(f"缩放场景重复 {key}")
                self.rows[key] = row
        if len(self.rows) != 76:
            raise ValueError("需要 32 组单屏和 6 组跨屏的双版本测量值")

    def measure(self, path, display):
        row = self.rows[path.parent.name, path.stem]
        if float(row["scale"]) != display:
            raise ValueError(f"测量倍率不符 {path.stem}")
        return tuple(tuple(map(int, row[k].split("x"))) for k in ("window", "title", "icon"))

    def pixels(self, path, *options):
        row = self.rows[path.parent.name, path.stem]
        if options and row["crop"] != f"{options[1]}-{options[3]}":
            raise ValueError(f"裁剪方向或偏移不符 {path.stem}")
        value = row["cropped" if options else "full"]
        if not re.fullmatch(r"[1-9]\d* [1-9]\d* [0-9a-f]{64}", value):
            raise ValueError(f"像素摘要无效 {path.stem}")
        return value


def image_size(path, *options):
    result = subprocess.check_output(
        ["magick", path, *options, "-format", "%w %h", "info:"], text=True
    )
    return tuple(int(part) for part in result.split())


def bounds(path, rect, scale):
    # 仅在内存中测量标题和图标所在区域的亮色前景，不修改归档图。
    width, height, x, y = (int(value * scale) for value in rect)
    return image_size(
        path, "-crop", f"{width}x{height}+{x}+{y}", "+repage",
        "-colorspace", "gray", "-threshold", "55%", "-trim",
    )


def measure(path, display):
    return (
        image_size(path),
        bounds(path, (130, 72, 110, 6), display),
        bounds(path, (51, 51, 22, 18), display),
    )


def check(name, metric, measured, expected, tolerance=0):
    if any(abs(actual - target) > tolerance for actual, target in zip(measured, expected, strict=True)):
        raise ValueError(f"{name} {metric} 实测 {measured}，预期 {expected} ± {tolerance}")


def pixels(path, *options):
    return subprocess.check_output(
        ["magick", path, *options, "-format", "%w %h %#", "info:"], text=True
    )


def check_mixed_displays(root, pixels):
    # 以同一客户端倍率、同一字号的单屏为参照。旧画面上移量由窗口装饰实测，
    # 两幅图分别去掉顶部与底部对应行后，剩余像素应完全相等。
    for wm, reference, offset in (("kwin", "kwin-client-150", 54), ("mutter", "mutter150-a11y", 74)):
        single = root / f"after/{reference}.webp"
        intact = pixels(single)
        shifted = pixels(single, "-gravity", "North", "-chop", f"0x{offset}")
        for stage in ("left", "right", "return"):
            name = f"{wm}-dual-{stage}"
            before = root / f"before/{name}.webp"
            if stage == "left":
                if pixels(before) != intact:
                    raise ValueError(f"{name} 原版起点与单屏不符")
            elif pixels(before, "-gravity", "South", "-chop", f"0x{offset}") != shifted:
                raise ValueError(f"{name} 原版偏移量与标题栏高度不符")
            if pixels(root / f"after/{name}.webp") != intact:
                raise ValueError(f"{name} 修复后画面与单屏不符")
            print(f"{name:19} 与 {reference} 全图像素一致")


def verify(root, measure, pixels):
    base, title, icon = measure(root / "before/kde100.webp", 1)
    check("基线", "窗口", base, (980, 660))
    print("场景                 窗口          标题         搜索图标")
    for name, (window, display, text) in CASES.items():
        before = measure(root / f"before/{name}.webp", 1)
        check(name, "原始窗口", before[0], base)
        check(name, "原始标题", before[1], title)
        check(name, "原始图标", before[2], icon)
        size, glyph, symbol = measure(root / f"after/{name}.webp", display)
        check(name, "窗口", size, tuple(i * window for i in base))
        # 两个汉字的笔画有像素取整误差，使用高度校验。图标应在两个方向同比缩放。
        check(name, "标题高度", [glyph[1]], [title[1] * display * text], tolerance=1)
        check(name, "图标", symbol, tuple(i * display for i in icon), tolerance=1)
        print(f"{name:19} {size!s:13} {glyph!s:12} {symbol!s}")

    glyphs_at_one = {}
    for name, (scale, text) in MUTTER_CASES.items():
        old_size, old_glyph, old_icon = measure(root / f"before/{name}.webp", scale)
        check(name, "原始窗口", old_size, (980, 623) if scale == 1 else (1960, 1284))
        check(name, "原始标题高度", [old_glyph[1]], [title[1] * scale], tolerance=1)
        check(name, "原始图标", old_icon, tuple(i * scale for i in icon), tolerance=1)
        size, glyph, symbol = measure(root / f"after/{name}.webp", scale)
        check(name, "窗口", size, old_size)
        # 字形包围盒按逻辑像素取整。先在 1 倍时同时验证字宽与字高，
        # 再核对同一文字设置在 2 倍缓冲区中的实际字形，避免把字号当作墨迹高度。
        if scale == 1:
            check(name, "标题", glyph, tuple(i * text for i in old_glyph), tolerance=1)
            glyphs_at_one[text] = glyph
        else:
            expected = tuple(i * scale for i in glyphs_at_one[text])
            check(name, "同字号下的标题", glyph, expected, tolerance=1)
        check(name, "图标", symbol, old_icon)
        print(f"{name:19} {size!s:13} {glyph!s:12} {symbol!s}")

    for mode in ("client", "system"):
        for name, (old_size, new_size, system_size, old_scale, new_scale) in KWIN_CASES.items():
            scene = f"kwin-{mode}-{name}"
            if mode == "system":
                old_scale = new_scale = 1
                old_size = new_size = system_size
            for phase, scale, target in (("before", old_scale, old_size), ("after", new_scale, new_size)):
                size, glyph, symbol = measure(root / f"{phase}/{scene}.webp", scale)
                check(scene, f"{phase} 窗口", size, target)
                check(scene, f"{phase} 标题", glyph, tuple(i * scale for i in title), tolerance=1)
                check(scene, f"{phase} 图标", symbol, tuple(i * scale for i in icon), tolerance=1)
            print(f"{scene:19} {size!s:13} {glyph!s:12} {symbol!s}")

    check_mixed_displays(root, pixels)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--images", type=Path, help="含 before、after 子目录及完整 WebP 的复测目录")
    args = parser.parse_args()
    if args.images:
        print("使用 ImageMagick 重新测量指定目录中的截图")
        verify(args.images, measure, pixels)
    else:
        print("复核历史窗口、文字、图标与跨屏像素摘要，未重新读取截图")
        recorded = RecordedMeasurements(TABLE)
        verify(Path(), recorded.measure, recorded.pixels)


if __name__ == "__main__":
    main()
