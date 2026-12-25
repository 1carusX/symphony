"""回归 A-01 和 A-02。用法为 python tools/qa/check-android-player.py 设备序列号。

使用英文调试版和 create-library.sh 生成的专用曲库。在完整播放器中暂停
Field Notes 的任意一首，进度不超过一分钟，关闭睡眠定时器及曲终暂停。
脚本会短暂播放静音样本，最后保持暂停并撤销测试时开启的定时器。
使用 --media-only 只测系统媒体指令，应用须在前台且已暂停于同一测试曲目。
使用 --self-test 离线验证会话格式和暂停取样规则，无需连接设备。
"""

import argparse
from importlib import import_module
import re
import sys
import time


android = import_module("android-probe")
OPTION = "Pause on current song end"
TIMER = "Sleep timer: "
TARGET = f"Media button session is {android.APP}/"


def session(probe):
    probe.require()
    data = probe.shell("dumpsys", "media_session")
    return read_session(data)


def read_session(data):
    if TARGET not in data:
        raise RuntimeError("媒体键未指向 Symphony 调试版")
    for block in re.split(r"(?m)^\s*package=", data)[1:]:
        if block.splitlines()[0].strip() != android.APP or "active=true" not in block:
            continue
        song = re.search(r"description=(Afterglow|Bluehour|Cascade), River Archive, Field Notes", block)
        # Android 11、13 只显示数值，新版还会在数值前显示状态名。
        state = re.search(r"state=(PLAYING\(3\)|PAUSED\(2\)|[23]), position=(\d+)", block)
        if song and state:
            label = "PLAYING" if state[1] in ("3", "PLAYING(3)") else "PAUSED"
            return song[1], label, int(state[2])
    raise RuntimeError("未找到专用曲目的活动媒体会话")


def after_key(probe):
    for attempt in range(8):
        time.sleep(1.25 if attempt == 0 else 0.5)
        yield session(probe)


def media_result(before, expected, samples):
    song, previous, position = before
    paused = []
    for current, state, value in samples:
        if current != song:
            raise AssertionError(f"曲目由 {song} 变为 {current}")
        if state != expected:
            if previous == expected or paused:
                raise AssertionError(f"媒体状态从 {expected} 回退到 {state}")
            continue
        if state == "PLAYING":
            return value
        # 首次暂停先发布进度快照，原生暂停完成后才回写最终位置。
        # 重复暂停必须从第一份采样起就与上次稳定的位置完全相同。
        if previous == "PAUSED" and value != position:
            raise AssertionError(f"重复暂停改变了位置 {position} -> {value}")
        paused.append(value)
        if len(paused) >= 3 and paused[-3:] == [value] * 3:
            return value
    raise AssertionError(f"未等到 {song} 的稳定 {expected} 状态，暂停位置 {paused}")


def check_media(probe):
    before = session(probe)
    song, state, start = before
    if state != "PAUSED" or start > 60_000:
        raise RuntimeError("请先将测试曲目暂停在第一分钟内")
    positions = []
    try:
        for key, expected in (
            ("play", "PLAYING"), ("play", "PLAYING"),
            ("pause", "PAUSED"), ("pause", "PAUSED"),
            ("play-pause", "PLAYING"), ("play-pause", "PAUSED"),
        ):
            current = session(probe)
            if current[:2] != before[:2] or (before[1] == "PAUSED" and current != before):
                raise AssertionError(f"{key} 前媒体会话已变化 {before} -> {current}")
            # 派发前在设备端再次核对媒体键目标，避免控制别的应用。
            probe.shell(f"dumpsys media_session | grep -Fq '{TARGET}' && cmd media_session dispatch {key}")
            position = media_result(current, expected, after_key(probe))
            print(key, song, expected, position, flush=True)
            before = song, expected, position
            positions.append(position)
        # Android 在播放时上报基准位置，到暂停才更新。用暂停位置验证实际走时。
        if not start < positions[2] == positions[3] < positions[5]:
            raise AssertionError(f"播放未走时或重复暂停改变了位置 {positions}")
    finally:
        if session(probe)[:2] == (song, "PLAYING"):
            probe.shell(f"dumpsys media_session | grep -Fq '{TARGET}' && cmd media_session dispatch pause")


def open_timer(probe, running=False):
    probe.execute("hide-ime")
    icons = [n for n in probe.nodes("app") if android.label(n).startswith(TIMER)]
    if len(icons) != 1 or (android.label(icons[0]) == TIMER + "off") == running:
        raise RuntimeError("睡眠定时器入口或运行状态不符合预期")
    x, y = android.bounds(icons[0])
    probe.execute(f"long {x} {y}")


def expect_option(probe, enabled):
    page = android.AppPage(probe.nodes("app"))
    row, = [n for n in page.nodes if android.label(n) == OPTION]
    switch = page.owner(row, ["checkable"])
    if switch is None or switch.get("checked") != str(enabled).lower():
        raise AssertionError(f"曲终暂停应为 {enabled}")


def check_timer(probe):
    open_timer(probe)
    expect_option(probe, False)
    for dismiss in ("press Cancel", "key BACK"):
        probe.execute(f"press {OPTION}")
        expect_option(probe, True)
        probe.execute(dismiss)
        open_timer(probe)
        expect_option(probe, False)
        print(dismiss, "保留关闭状态")
    for enabled in (True, False):
        probe.execute(f"press {OPTION}")
        expect_option(probe, enabled)
        probe.execute("press Done")
        open_timer(probe, running=True)
        probe.execute("press Stop")
        open_timer(probe)
        expect_option(probe, enabled)
        print("Done", "曲终暂停", enabled)
    probe.execute("press Cancel")


def self_test():
    import unittest

    class Tests(unittest.TestCase):
        playing = ("Bluehour", "PLAYING", 30569)
        snapshot = ("Bluehour", "PAUSED", 56726)
        final = ("Bluehour", "PAUSED", 57136)

        def test_session_formats(self):
            for code, state in ((2, "PAUSED"), (3, "PLAYING")):
                for label in (str(code), f"{state}({code})"):
                    data = (f"{TARGET}test\npackage={android.APP}\nactive=true\n"
                            f"state={label}, position=42\ndescription=Bluehour, River Archive, Field Notes")
                    self.assertEqual(read_session(data), ("Bluehour", state, 42))
                    with self.assertRaises(RuntimeError):
                        read_session(data.replace(TARGET, "other"))
                    with self.assertRaises(RuntimeError):
                        read_session(data.replace("active=true", "active=false"))

        def test_paused_position_settles_after_native_reply(self):
            samples = [self.playing, self.snapshot] + [self.final] * 3
            self.assertEqual(media_result(self.playing, "PAUSED", samples), 57136)
            self.assertEqual(media_result(self.final, "PAUSED", [self.final] * 3), 57136)

        def test_repeated_pause_forbids_even_temporary_changes(self):
            for value in (self.snapshot, self.playing, ("Cascade", "PAUSED", 57136)):
                with self.assertRaises(AssertionError):
                    media_result(self.final, "PAUSED", [value] + [self.final] * 3)

        def test_transient_or_missing_pause_fails(self):
            for samples in ([self.playing] * 8, [self.snapshot, self.playing], [self.final, self.snapshot] * 4):
                with self.assertRaises(AssertionError):
                    media_result(self.playing, "PAUSED", samples)

        def test_play_can_be_delayed_but_must_not_toggle(self):
            self.assertEqual(media_result(self.final, "PLAYING", [self.final, self.playing]), 30569)
            with self.assertRaises(AssertionError):
                media_result(self.playing, "PLAYING", [self.final, self.playing])

    result = unittest.TextTestRunner().run(unittest.defaultTestLoader.loadTestsFromTestCase(Tests))
    if not result.wasSuccessful():
        raise SystemExit(1)


if __name__ == "__main__":
    if sys.argv[1:] == ["--self-test"]:
        self_test()
        raise SystemExit(0)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("--media-only", action="store_true", help="只验证 A-01，跳过定时器界面")
    options = parser.parse_args()
    options.device = "emulator" if options.serial.startswith("emulator-") else "phone"
    options.phase = "after"
    device = android.Probe(options)
    if options.media_only:
        check_media(device)
        print("A-01 通过")
        raise SystemExit(0)
    labels = {android.label(n) for n in device.nodes("app")}
    if not {"Close player", "Play", TIMER + "off", "River Archive · Field Notes"} <= labels:
        raise SystemExit("请打开已暂停的专用测试曲目，确认定时器已关闭")
    check_media(device)
    check_timer(device)
    print("A-01、A-02 通过")
