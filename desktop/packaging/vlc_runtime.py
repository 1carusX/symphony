"""为 Windows 与 macOS 安装包提取固定版本的 LibVLC 和本地音频插件。"""

import argparse
import hashlib
import shutil
import subprocess
import sys
import tempfile
import zipfile
from contextlib import contextmanager
from pathlib import Path

HERE = Path(__file__).resolve().parent
CHECKSUMS = HERE / "vlc-checksums.sha256"
ARCHIVES = {
    "windows-x64": ("win64", "-win64.zip"),
    "macos-x64": ("macosx", "-intel64.dmg"),
    "macos-arm64": ("macosx", "-arm64.dmg"),
}

# 官方二进制包把 avformat 解复用器放在 avcodec 插件里。只复制本地播放所需的插件。
AUDIO_PLUGINS = """
    filesystem cache_read cache_block prefetch skiptags taglib
    es wav aiff mp4 ogg flacsys asf caf rawaud
    avcodec faad flac mpg123 opus vorbis speex araw adpcm g711 aes3 lpcm spdif
    packetizer_a52 packetizer_dts packetizer_mpegaudio packetizer_flac
    packetizer_mpeg4audio packetizer_mlp packetizer_copy
    audio_format simple_channel_mixer trivial_channel_mixer float_mixer integer_mixer
    samplerate scaletempo speex_resampler ugly_resampler adummy
""".split()


def sha256(path: Path) -> str:
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def archive_for(target: str, cache: Path, offline: bool) -> Path:
    platform, suffix = ARCHIVES[target]
    [(digest, name)] = [
        line.split() for line in CHECKSUMS.read_text().splitlines() if line.endswith(suffix)
    ]
    version = name.removeprefix("vlc-").removesuffix(suffix)
    archive = cache / name
    if archive.is_file() and sha256(archive) == digest:
        return archive
    if offline:
        raise RuntimeError(f"离线构建缺少通过校验的运行库 {archive}")
    cache.mkdir(parents=True, exist_ok=True)
    url = f"https://download.videolan.org/pub/videolan/vlc/{version}/{platform}/{name}"
    with tempfile.TemporaryDirectory(dir=cache) as temp:
        incoming = Path(temp) / name
        subprocess.run(
            ["curl", "-fsSL", "--proto", "=https", "--retry", "3", "--connect-timeout", "20",
             "--max-time", "600", "-o", str(incoming), url],
            check=True,
        )
        if sha256(incoming) != digest:
            raise RuntimeError(f"{name} SHA-256 校验失败")
        incoming.replace(archive)
    return archive


@contextmanager
def mounted_dmg(archive: Path):
    # 只读挂载到独立目录，避免与已经打开的同名镜像互相影响。
    with tempfile.TemporaryDirectory() as temp:
        mount = Path(temp) / "image"
        subprocess.run(
            ["hdiutil", "attach", "-readonly", "-nobrowse", "-mountpoint", str(mount), str(archive)],
            check=True,
        )
        try:
            yield mount
        finally:
            subprocess.run(["hdiutil", "detach", str(mount)], check=True)


@contextmanager
def unpack(archive: Path):
    if archive.suffix == ".zip":
        with tempfile.TemporaryDirectory() as temp, zipfile.ZipFile(archive) as package:
            for entry in package.namelist():
                if entry.endswith(("/libvlc.dll", "/libvlccore.dll", "_plugin.dll")):
                    package.extract(entry, temp)
            [root] = Path(temp).glob("vlc-*")
            yield root
    elif sys.platform == "darwin":
        with mounted_dmg(archive) as mount:
            yield mount / "VLC.app/Contents/MacOS"
    else:
        # 允许在 Linux 构建机上检查两种 Mac 归档的实际目录结构。
        with tempfile.TemporaryDirectory() as temp:
            subprocess.run(
                ["7z", "x", "-y", "-o" + temp, str(archive),
                 "*/VLC.app/Contents/MacOS/lib/*", "*/VLC.app/Contents/MacOS/plugins/*"],
                check=True, stdout=subprocess.DEVNULL,
            )
            [root] = Path(temp).glob("*/VLC.app/Contents/MacOS")
            yield root


def prepare(target: str, archive: Path, output: Path):
    windows = target.startswith("windows")
    ext = "dll" if windows else "dylib"
    outputs = ["mmdevice", "wasapi", "directsound", "waveout"] if windows else ["auhal"]
    required = {f"lib{name}_plugin.{ext}" for name in AUDIO_PLUGINS + outputs}
    with unpack(archive) as source:
        libraries = Path() if windows else Path("lib")
        plugins = {path.name: path for path in (source / "plugins").rglob(f"*_plugin.{ext}")}
        if missing := required - plugins.keys():
            raise RuntimeError(f"{archive.name} 缺少必要的插件 {sorted(missing)}")
        if output.exists():
            shutil.rmtree(output)
        (output / libraries).mkdir(parents=True)
        for library in ("libvlc", "libvlccore"):
            # 直接复制动态库内容，打包过程不依赖对符号链接的支持。
            name = libraries / f"{library}.{ext}"
            shutil.copyfile(source / name, output / name)
        for name in sorted(required):
            path = plugins[name]
            destination = output / path.relative_to(source)
            destination.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(path, destination)
    for license_name in ("LGPL-2.1.txt", "GPL-2.txt"):
        shutil.copyfile(HERE / "legal" / license_name, output / license_name)
    shutil.copyfile(HERE / "VLC-NOTICES.md", output / "VLC-NOTICES.md")
    (output / "SHA256SUMS").write_text(f"{sha256(archive)}  {archive.name}\n")
    print(f"{target}: {archive.name}, {len(required)} 个插件")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=ARCHIVES)
    parser.add_argument("--build-dir", type=Path, default=HERE.parent / "build")
    parser.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    archive = archive_for(args.target, args.build_dir / "videolan", args.offline)
    output = args.build_dir / "desktop-resources" / args.target / "vlc-runtime"
    prepare(args.target, archive, output)


if __name__ == "__main__":
    # Windows 在 Gradle 的重定向管道中可能默认使用 CP1252，无法输出中文。
    sys.stdout.reconfigure(encoding="utf-8")
    main()
