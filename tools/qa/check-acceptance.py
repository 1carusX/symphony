"""检查验收文档、精选图集、无损截图摘要与尺寸，并用 ImageMagick 7 排查红屏。"""

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
from pathlib import Path
import re
import shutil
import struct
import subprocess
from xml.etree import ElementTree


PROJECT = Path(__file__).resolve().parents[2]
ROOT = PROJECT / "docs/acceptance"
REVIEW = ROOT / "continuity/review.html"
EXPECTED = {"手机": (540, 1170), "平板": (1100, 800), "桌面": (980, 660)}
SAMPLE_SIDE = 64


def local_file(document, link):
    name = link.partition("#")[0]
    if not name or "://" in name:
        return None
    file = (document.parent / name).resolve()
    if not file.is_relative_to(PROJECT) or not file.is_file():
        raise ValueError(f"本地链接无效 {document.name} → {link}")
    return file


def screenshot_size(file):
    # 归档器去除元数据并仅保留一个 VP8L 块，宽度与高度各用 14 位表示。
    with file.open("rb") as stream:
        file_type, size, format_name, chunk, length, signature, dimensions = struct.unpack(
            "<4sI4s4sIBI", stream.read(25),
        )
    if (file_type, format_name, chunk, signature) != (b"RIFF", b"WEBP", b"VP8L", 0x2F):
        raise ValueError(f"无损 WebP 文件头不符合预期 {file}")
    if file.stat().st_size != size + 8 or size != 12 + length + length % 2:
        raise ValueError(f"文件不完整或出现额外数据块 {file}")
    return (dimensions & 0x3FFF) + 1, ((dimensions >> 14) & 0x3FFF) + 1


def review_cases(shots):
    html = REVIEW.read_text(encoding="utf-8")
    for link in re.findall(r'(?:src|href)="([^"]+)"', html):
        local_file(REVIEW, link)
    data = re.search(r'<script type="application/json" id="cases">(.*?)</script>', html, re.DOTALL)
    if not data:
        raise ValueError("缺少图集场景")
    entries = json.loads(data.group(1))
    if not entries or len(entries) != len({item["id"] for item in entries}):
        raise ValueError("图集为空或场景标识重复")
    if {item["group"] for item in entries} != set(EXPECTED):
        raise ValueError("图集平台不完整")
    seen = set()
    for item in entries:
        shot = local_file(REVIEW, item["image"])
        document = local_file(REVIEW, item["doc"])
        if shot not in shots or shot in seen or document != shot.parent / "README.md":
            raise ValueError(f"截图重复、缺失或报告不匹配 {item['id']}")
        if screenshot_size(shot) != EXPECTED[item["group"]]:
            raise ValueError(f"截图尺寸与平台不符 {shot}")
        seen.add(shot)
    if seen != shots:
        raise ValueError(f"图集未收录 {shots - seen}")


def check_manifests(shots):
    report = ROOT / "functional-20261215"
    for name in ("ui-closure", "playback-recovery"):
        directory = report / name
        manifest = (directory / "data/screens.sha256").read_text(encoding="utf-8").splitlines()
        files = sorted(file for file in shots if file.parent == directory)
        expected = [f"{hashlib.sha256(file.read_bytes()).hexdigest()}  {file.relative_to(PROJECT).as_posix()}"
                    for file in files]
        if not files or manifest != expected:
            raise ValueError(f"截图清单或摘要不符 {directory}")


def check_crash_screens(shots):
    if not shutil.which("magick"):
        raise ValueError("检查红屏需要 ImageMagick 7。如只检查结构，请用 --links-only")
    samples = SAMPLE_SIDE ** 2

    def inspect(shot):
        name = shot.relative_to(ROOT)
        try:
            result = subprocess.run(
                ["magick", "-limit", "thread", "1", "-regard-warnings", shot,
                 "-sample", f"{SAMPLE_SIDE}x{SAMPLE_SIDE}!", "-depth", "8", "RGB:-"],
                capture_output=True, timeout=60,
            )
        except (OSError, subprocess.TimeoutExpired) as exc:
            return f"{name} 无法检查红屏，{exc}"
        if result.returncode or result.stderr or len(result.stdout) != samples * 3:
            detail = result.stderr.decode(errors="replace").strip() or f"收到 {len(result.stdout)} 字节"
            return f"{name} 解码失败，{detail}"
        # ErrorComp 使用纯红色全屏背景。按原始像素采样，避免缩略图插值混入白色文字。
        rgb = iter(result.stdout)
        red = sum(r > 221 and g < 40 and b < 40 for r, g, b in zip(rgb, rgb, rgb, strict=True))
        if red > samples / 2:
            return f"{name} 疑似红底崩溃页，红色采样点 {red}/{samples}"

    with ThreadPoolExecutor(max_workers=4) as pool:
        errors = [error for error in pool.map(inspect, sorted(shots)) if error]
    if errors:
        raise ValueError("\n".join(errors))
    print(f"已解码 {len(shots)} 张精选截图，未检出红底崩溃页")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--links-only", action="store_true", help="只做结构检查，跳过像素扫描")
    args = parser.parse_args()
    links = set()
    documents = sorted(ROOT.rglob("*.md"))
    for document in documents:
        text = document.read_text(encoding="utf-8")
        for link in re.findall(r"\]\(([^)]+)\)", text):
            file = local_file(document, link)
            if file:
                links.add(file)
    drawings = set(ROOT.rglob("*.svg"))
    for drawing in drawings:
        ElementTree.parse(drawing)
    shots = {p for p in ROOT.rglob("*") if p.suffix.lower() in {".png", ".jpg", ".jpeg", ".webp"}}
    missing = (shots | drawings) - links
    if missing:
        raise ValueError(f"Markdown 未引用 {sorted(map(str, missing))}")
    check_manifests(shots)
    review_cases(shots)
    if args.links_only:
        print("仅检查链接、清单与截图结构，未扫描红屏")
    else:
        check_crash_screens(shots)
    print(f"{len(documents)} 篇文档，{len(drawings)} 张设计图，{len(shots)} 张精选截图")


if __name__ == "__main__":
    try:
        main()
    except (OSError, KeyError, ValueError, struct.error, ElementTree.ParseError) as error:
        raise SystemExit(f"验收资料检查失败\n{error}") from error
