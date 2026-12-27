"""核对 JVM 测试、解包原生安装程序，并启动交付给用户的桌面程序。"""

import argparse
import os
import platform
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET
from pathlib import Path

from vlc_runtime import mounted_dmg, sha256

ROOT = Path(__file__).resolve().parents[2]
BUILD = ROOT / "desktop/build"
BINARIES = BUILD / "compose/binaries/main"
FORMATS = {
    "linux-x64": ["deb"],
    "windows-x64": ["msi", "exe"],
    "macos-arm64": ["dmg"],
    "macos-x64": ["dmg"],
}


def check_tests():
    totals = dict.fromkeys(["tests", "skipped", "errors", "failures"], 0)
    playback = {"VlcjAudioPlaybackIntegrationTest", "DesktopPlaybackIntegrationTest"}
    for path in (BUILD / "test-results/jvmTest").glob("TEST-*.xml"):
        suite = ET.parse(path).getroot()
        counts = {name: int(suite.attrib[name]) for name in totals}
        for name in totals:
            totals[name] += counts[name]
        name = suite.attrib["name"].split("[")[0].split(".")[-1]
        if name in playback and counts["tests"] and not counts["skipped"]:
            playback.remove(name)
    print("JUnit", totals, flush=True)
    if not totals["tests"] or totals["errors"] or totals["failures"] or playback:
        raise RuntimeError(f"桌面测试失败或播放测试缺失、被跳过 {playback}")


def extract_deb(package: Path, destination: Path) -> Path:
    def field(name):
        return subprocess.check_output(["dpkg-deb", "-f", package, name], text=True).strip()

    if field("Package") != "symphony-desktop" or field("Architecture") != "amd64":
        raise RuntimeError("Deb 包名或架构不正确")
    packages = [dep.strip().split()[0] for dep in field("Depends").split(",")]
    for dependency in ("libvlc5", "vlc-plugin-base"):
        if packages.count(dependency) != 1:
            raise RuntimeError(f"Deb 依赖缺失或重复 {dependency}")
    subprocess.run(["dpkg-deb", "-x", package, destination], check=True)
    return destination / "opt/symphony-desktop/bin/desktop"


def extract_msi(package: Path, destination: Path) -> Path:
    # 管理安装只解包文件，不向运行器的注册表写入产品安装记录。
    subprocess.run(
        ["msiexec.exe", "/a", package, "/qn", "/norestart", f"TARGETDIR={destination}"],
        check=True, timeout=180,
    )
    [launcher] = destination.rglob("Symphony.exe")
    return launcher


def check_runtime(runtime: Path, target: str):
    staged = BUILD / "desktop-resources" / target / "vlc-runtime"
    if not (staged / "SHA256SUMS").is_file():
        raise RuntimeError("缺少 VLC 归档校验信息")
    for source in staged.rglob("*"):
        if source.is_file():
            packed = runtime / source.relative_to(staged)
            if not packed.is_file() or packed.stat().st_size == 0:
                raise RuntimeError(f"安装包缺少运行库文件 {packed}")
    if (runtime / "SHA256SUMS").read_bytes() != (staged / "SHA256SUMS").read_bytes():
        raise RuntimeError("安装包内的 VLC 版本与测试版本不同")


def play_from_package(launcher: Path, target: str, temp: Path, env: dict[str, str]):
    # 读取启动器的实际类路径和资源目录。仅测试入口来自构建目录，播放器与依赖都来自安装包。
    root = launcher.parent if target == "windows-x64" else launcher.parent.parent
    [config] = root.rglob(f"{launcher.stem}.cfg")
    lines = config.read_text(encoding="utf-8-sig").splitlines()

    def paths(prefix: str) -> list[Path]:
        return [
            Path(line.removeprefix(prefix).replace("$APPDIR", str(config.parent))).resolve()
            for line in lines if line.startswith(prefix)
        ]

    [resources] = paths("java-options=-Dcompose.application.resources.dir=")
    jars = paths("app.classpath=")
    if not jars or not all(jar.is_file() for jar in jars):
        raise RuntimeError(f"安装包启动配置中缺少应用依赖 {config}")
    if target != "linux-x64":
        check_runtime(resources / "vlc-runtime", target)
    fixture = temp / "曲目 #1 100%.flac"
    shutil.copyfile(ROOT / "app/src/test/resources/audio.flac", fixture)
    classpath = os.pathsep.join(map(str, [*jars, BUILD / "classes/kotlin/jvm/test"]))
    subprocess.run(
        ["java", "--enable-native-access=ALL-UNNAMED", "-Dsymphony.vlc.dummy=true",
         "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8",
         f"-Dcompose.application.resources.dir={resources}", "-cp", classpath,
         "io.github.zyrouge.symphony.desktop.player.PlayerSmokeKt", "--verify-uri", fixture.as_uri()],
        check=True, timeout=45, cwd=temp, env=env,
    )
    print(f"安装包内的播放器和运行库解码通过 {target}", flush=True)


def smoke(launcher: Path, temp: Path, target: str):
    # 新会话在成功扫描曲库后的第一个检查点才会写盘，避免只检查进程存活。
    data = temp / "user data"
    session = data / "state/session.properties"
    env = dict(os.environ, SYMPHONY_DATA_HOME=str(data), SKIKO_RENDER_API="SOFTWARE")
    env.pop("SYMPHONY_VLC_PATH", None)
    play_from_package(launcher, target, temp, env)
    with subprocess.Popen([launcher, ROOT / "app/src/test/resources"], cwd=temp, env=env) as app:
        try:
            deadline = time.monotonic() + 90
            while time.monotonic() < deadline:
                if app.poll() is not None:
                    raise RuntimeError(f"桌面应用提前退出，返回码 {app.returncode}")
                if session.is_file() and b"root=" in session.read_bytes():
                    print(f"启动及曲库扫描通过 {launcher}", flush=True)
                    return
                time.sleep(0.5)
            raise TimeoutError(f"桌面应用未保存曲库会话 {session}")
        finally:
            if app.poll() is None:
                app.terminate()
                try:
                    app.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    app.kill()


def verify(target: str, packages: dict[str, Path], temp: Path):
    if target == "linux-x64":
        smoke(extract_deb(packages["deb"], temp / "image"), temp, target)
    elif target == "windows-x64":
        with packages["exe"].open("rb") as stream:
            if stream.read(2) != b"MZ":
                raise RuntimeError("Windows EXE 格式不正确")
        launcher = extract_msi(packages["msi"], temp / "image")
        smoke(launcher, temp, target)
    else:
        with mounted_dmg(packages["dmg"]) as mount:
            [app] = mount.glob("*.app")
            launcher = app / "Contents/MacOS/Symphony"
            subprocess.run(["lipo", launcher, "-verify_arch",
                            "arm64" if target.endswith("arm64") else "x86_64"], check=True)
            smoke(launcher, temp, target)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=FORMATS)
    target = parser.parse_args().target
    arch = {"x86_64": "x64", "amd64": "x64", "arm64": "arm64"}[platform.machine().lower()]
    system = {"Darwin": "macos", "Linux": "linux", "Windows": "windows"}[platform.system()]
    if target != f"{system}-{arch}":
        raise RuntimeError(f"运行器系统或架构与目标不符 {target}")
    check_tests()
    packages = {}
    for ext in FORMATS[target]:
        [path] = (BINARIES / ext).glob(f"*.{ext}")
        if path.stat().st_size < 1024 * 1024:
            raise RuntimeError(f"安装包尺寸异常 {path}")
        packages[ext] = path
    with tempfile.TemporaryDirectory() as temp:
        verify(target, packages, Path(temp))
    output = BUILD / "verified" / target
    if output.exists():
        shutil.rmtree(output)
    output.mkdir(parents=True)
    with (output / "SHA256SUMS").open("w", encoding="utf-8", newline="\n") as checksums:
        for ext, package in packages.items():
            name = package.name if ext == "deb" else f"{package.stem}-{target}.{ext}"
            shutil.copyfile(package, output / name)
            print(f"{sha256(output / name)}  {name}", file=checksums)
            print(name, package.stat().st_size, "bytes")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
