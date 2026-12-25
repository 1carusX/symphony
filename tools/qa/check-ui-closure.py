"""用已归档的无损图和表格复核本轮 UI 验收，不读取构建输出或本地临时目录。"""

import csv
import hashlib
import re
import subprocess
from collections import Counter
from functools import cache
from itertools import product
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
REPORT = ROOT / "docs/acceptance/functional-20261215/ui-closure"
DATA = REPORT / "data"


def require(condition, message):
    if not condition:
        raise ValueError(message)


def rows(name):
    with (DATA / name).open(encoding="utf-8", newline="") as stream:
        return list(csv.DictReader(stream, delimiter="\t"))


def check_archive():
    body = (REPORT / "README.md").read_text(encoding="utf-8")
    manifest = []
    for file in sorted(REPORT.glob("*.webp")):
        require(f"]({file.name})" in body, f"未引用截图 {file.name}")
        digest = hashlib.sha256(file.read_bytes()).hexdigest()
        manifest.append(f"{digest}  {file.relative_to(ROOT).as_posix()}")
    expected = (DATA / "screens.sha256").read_text(encoding="utf-8").splitlines()
    require(manifest and manifest == expected, "正式截图清单或文件摘要不一致")
    print(f"正式截图 {len(manifest)} 张，引用和 SHA-256 一致")


def rgb(name, box):
    require(re.fullmatch(r"[a-z0-9-]+\.webp", name), f"无效截图名 {name}")
    x, y, width, height = box
    raw = subprocess.check_output([
        "magick", REPORT / name, "-crop", f"{width}x{height}+{x}+{y}",
        "+repage", "-depth", "8", "rgb:-",
    ])
    require(len(raw) == width * height * 3, f"截图区域越界 {name} {box}")
    return raw


def check_search():
    # 取相邻两行色块内部的竖线，两端各包含一个非背景像素。
    for name, x, y in [("linux-amber.webp", 145, 295), ("android-search.webp", 52, 319)]:
        strip = rgb(name, (x, y, 1, 10))
        bg = strip[3:6]
        require(strip[3:-3] == bg * 8 and bg not in (strip[:3], strip[-3:]), f"行距异常 {name}")
    samples = rows("android-search.tsv")
    require([r["曲数"] for r in samples] == ["6", "6", "2", "0", "1"], "筛选数量异常")
    key = "RGB 区域 1100×648+0+92 SHA-256"
    require(samples[0][key] == samples[1][key], "点击空白后界面变化")
    for index, name in [(0, "android-search.webp"), (2, "android-jazz.webp"), (4, "android-filter.webp")]:
        digest = hashlib.sha256(rgb(name, (0, 92, 1100, 648))).hexdigest()
        require(digest == samples[index][key], f"筛选区域与记录不符 {name}")
    print("两端搜索行距 8 px，Android 筛选区域与点击记录一致")


@cache
def luminance(color):
    channels = (v / 255 for v in color)
    linear = [v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4 for v in channels]
    return sum(c * weight for c, weight in zip(linear, (0.2126, 0.7152, 0.0722)))


def measure(name, box):
    raw = rgb(name, box)
    counts = Counter(zip(*[iter(raw)] * 3))
    # 已合成截图中以占比最大的色值为背景，取完整笔画避开抗锯齿边缘。
    bg = counts.most_common(1)[0][0]

    def contrast(pixel):
        dark, light = sorted((luminance(pixel), luminance(bg)))
        return (light + 0.05) / (dark + 0.05)

    fg = max(counts, key=contrast)
    return bytes(bg).hex().upper(), bytes(fg).hex().upper(), counts[fg], contrast(fg)


def check_colors():
    desktop = rows("desktop.tsv")
    expected = set(product(
        ("light", "dark", "black"), ("tinted", "neutral", "vivid", "contrast"),
        ("rose", "blue", "green", "amber", "violet"),
    ))
    actual = {(r["mode"], r["scheme"], r["hue"]) for r in desktop}
    require(expected == actual and len(desktop) == len(expected), "预设组合缺失或重复")
    for r in desktop:
        require(r["horizontalGapPx"] == r["verticalGapPx"] == "8", f"标签间距异常 {r['profile']}")
    ratios = [float(v) for r in desktop for k, v in r.items() if k.endswith("Ratio")]
    require(len(ratios) == 780 and all(4.5 <= n <= 21 for n in ratios), "桌面文字测量表异常")
    print(f"桌面 60 套预设、{len(ratios)} 个记录，文字对比度最低 {min(ratios):.4f}")

    fields = {
        "播放全部": "playTitle",
        "曲数与时长": "playSubtitle",
        "随机播放": "shuffleTitle",
        "随机顺序": "shuffleSubtitle",
        "歌曲时长": "duration",
    }
    by_profile = {r["profile"]: r for r in desktop}
    android = rows("android-colors.tsv")
    pairs = {(r["截图"], r["元素"]) for r in android}
    expected_pairs = set(product(("android-green.webp", "android-amber.webp"), fields))
    # 手机的随机播放按钮只有主标题。
    expected_pairs.update(("android11-rose.webp", label) for label in fields if label != "随机顺序")
    # Android 11 设置页的三项选中与操作文字使用相同的强调色按钮角色。
    for title in ("Light", "Tinted", "Re-scan"):
        expected_pairs.add(("android11-settings.webp", title))
        fields[title] = "playTitle"
    require(len(android) == len(expected_pairs) and pairs == expected_pairs, "Android 取样项目缺失或重复")
    for r in android:
        box = tuple(map(int, r["取样范围(x,y,w,h)"].strip("()").split(",")))
        bg, fg, count, ratio = measure(r["截图"], box)
        where = f"{r['截图']} {r['元素']}"
        require(("#" + bg, "#" + fg, str(count)) == (r["背景"], r["笔画"], r["笔画像素"]), where)
        require(ratio >= 4.5 and f"{ratio:.4f}" == r["对比度"], f"对比度不符 {where}")
        linux = by_profile[r["profile"]]
        field = fields[r["元素"]]
        require(linux[field + "Hex"] == r["笔画"] and linux[field + "Ratio"] == r["Linux对比度"], where)
        if field != "duration":
            background = "accent" if field.startswith("play") else "tonal"
            require(linux[background] == r["背景"], f"按钮背景跨端数据不符 {where}")
            require(float(r["Linux对比度"]) == float(r["对比度"]), f"按钮跨端数据不符 {where}")
    print(f"Android {len(android)} 处文字已从原图复算，三种浅色主题的按钮与桌面记录一致")


def check_tests():
    counts = Counter()
    for r in rows("host-tests.tsv"):
        require(all(r[k] == "0" for k in ("failures", "errors", "skipped")), r["suite"])
        counts[r["module"]] += int(r["tests"])
    require(counts == {"app": 232, "core": 80, "i18n": 6, "shared-ui": 66, "desktop": 142}, counts)
    log = (DATA / "android-tests.txt").read_text(encoding="utf-8")
    builds = (DATA / "builds.sha256").read_text(encoding="utf-8").splitlines()
    hashes = {Path(name).name: digest for digest, name in (line.split(maxsplit=1) for line in builds)}
    apks = ["app-x86_64-debug.apk", "app-debug-androidTest.apk", "metaphony-debug-androidTest.apk"]
    for apk, line in zip(apks, log.splitlines()[:3], strict=True):
        _, local, device = line.split()
        require(hashes[apk] == local == device, f"模拟器 APK 摘要不符 {apk}")
    phone = (DATA / "android11.txt").read_text(encoding="utf-8").splitlines()
    require(phone[2:4] == [hashes["app-x86-debug.apk"]] * 2, "Android 11 APK 摘要不符")
    require(re.findall(r"^OK \((\d+) tests\)$", log, re.M) == ["8", "5"], "仪器测试记录不完整")
    print(f"主机 {counts.total()} 项，Android 仪器测试 8 + 5 项")


if __name__ == "__main__":
    try:
        check_archive()
        check_search()
        check_colors()
        check_tests()
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError) as error:
        raise SystemExit(f"跨端验收数据检查失败\n{error}") from error
