"""将人工核对过的应用 PNG 截图按名称归档，保留原分辨率并验证每个像素。"""

import argparse
from concurrent.futures import ThreadPoolExecutor
import hashlib
from pathlib import Path
import re
import subprocess
import sys
from tempfile import TemporaryDirectory


ROOT = Path(__file__).resolve().parents[2] / "docs/acceptance/continuity"


def names(spec):
    source, _, target = spec.partition("=")
    target = target if "=" in spec else source
    if not all(re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9_-]*", name) for name in (source, target)):
        raise argparse.ArgumentTypeError("请提供不含扩展名的文件名或 原名=新名")
    return source, target


def inspect(path, expected_format):
    fields = subprocess.check_output(
        ["magick", "identify", "-ping", "-format", "%m %w %h %z\n", path], text=True,
    ).split()
    if len(fields) != 4 or fields[0] != expected_format or int(fields[3]) > 8:
        raise ValueError(f"{path.name} 必须是单帧、每通道至多 8 位的 {expected_format}")
    return int(fields[1]), int(fields[2])


def pixels(path):
    # 按行序散列所有 RGBA 字节，避免平板多张大图同时解码占满内存。
    with subprocess.Popen(["magick", path, "-depth", "8", "RGBA:-"], stdout=subprocess.PIPE) as task:
        digest = hashlib.file_digest(task.stdout, "sha256")
        if task.wait():
            raise ValueError(f"{path.name} 像素解码失败")
    return digest.digest()


def convert(source, target):
    if source.is_symlink() or not source.is_file():
        raise ValueError(f"{source.name} 必须为普通文件")
    size = inspect(source, "PNG")
    subprocess.run(
        [
            "magick", source, "-strip", "-define", "webp:lossless=true",
            "-define", "webp:method=4", "-define", "webp:exact=true", target,
        ],
        check=True,
    )
    if inspect(target, "WEBP") != size or pixels(source) != pixels(target):
        raise ValueError(f"{source.name} 无损校验失败，未归档")
    return size


def archive(input_directory, platform, phase, selected):
    output = ROOT / platform / phase
    other = ROOT / platform / ("before" if phase == "after" else "after")
    output.mkdir(parents=True, exist_ok=True)
    # 所有输入都校验成功后才替换点名的文件，保留其余证据。
    with TemporaryDirectory(dir=output) as temporary:
        def prepare(pair):
            source, target = pair
            name = f"{target}.webp"
            size = convert(input_directory / f"{source}.png", Path(temporary) / name)
            if platform != "desktop" and (other / name).is_file() and inspect(other / name, "WEBP") != size:
                print(f"请复查 {name} 的前后截图方向或尺寸", file=sys.stderr)
            return name, size

        with ThreadPoolExecutor(max_workers=3) as pool:
            ready = list(pool.map(prepare, selected))
        for name, (width, height) in ready:
            dest = output / name
            (Path(temporary) / name).replace(dest)
            print(f"{name}  {width}×{height}  {dest.stat().st_size} B")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input_directory", type=Path, help="只读取指定名字的 PNG 截图")
    parser.add_argument("platform", choices=("desktop", "phone", "tablet", "emulator"))
    parser.add_argument("phase", choices=("before", "after"))
    parser.add_argument("selected", nargs="+", type=names, metavar="NAME[=NEW_NAME]")
    args = parser.parse_args()
    if len({target for _, target in args.selected}) != len(args.selected):
        parser.error("同一批次不能指定重复的目标名称")
    try:
        archive(args.input_directory.resolve(), args.platform, args.phase, args.selected)
    except (ValueError, OSError, subprocess.SubprocessError) as exc:
        parser.error(str(exc))


if __name__ == "__main__":
    main()
