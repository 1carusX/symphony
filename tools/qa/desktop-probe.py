"""在独立 Xvfb 上向真实的 Symphony 窗口发送手势，截取窗口及上层弹窗。"""

import ctypes
import os
from pathlib import Path
import re
import shlex
import subprocess
import sys
import time


QA = Path(__file__).resolve().parents[2] / ".omo/qa"
SHOTS = QA / "desktop-shots"


def run(*args):
    return subprocess.check_output(args, text=True).strip()


def xdo(*args):
    return run("xdotool", *map(str, args))


def window():
    ids = xdo("search", "--onlyvisible", "--name", "^Symphony Desktop$").split()
    if len(ids) != 1:
        raise RuntimeError("需要且只能有一个 Symphony Desktop 窗口")
    return ids[0]


def close(window_id):
    # Xvfb 无窗口管理器，通过 WM_DELETE_WINDOW 让应用按正常退出路径写入会话。
    lib = ctypes.CDLL("libX11.so.6")
    lib.XOpenDisplay.restype = ctypes.c_void_p
    display = ctypes.c_void_p(lib.XOpenDisplay(None))
    if not display:
        raise RuntimeError("无法访问虚拟显示器")

    class Message(ctypes.Structure):
        _fields_ = [
            ("type", ctypes.c_int),
            ("serial", ctypes.c_ulong),
            ("send_event", ctypes.c_int),
            ("display", ctypes.c_void_p),
            ("window", ctypes.c_ulong),
            ("message_type", ctypes.c_ulong),
            ("format", ctypes.c_int),
            ("data", ctypes.c_long * 5),
            ("padding", ctypes.c_long * 24),
        ]

    try:
        event = Message()
        event.type = 33
        event.window = int(window_id)
        event.message_type = lib.XInternAtom(display, b"WM_PROTOCOLS", 0)
        event.format = 32
        event.data[0] = lib.XInternAtom(display, b"WM_DELETE_WINDOW", 0)
        lib.XSendEvent(display, event.window, 0, 0, ctypes.byref(event))
        lib.XFlush(display)
    finally:
        lib.XCloseDisplay(display)


def execute(command):
    action, *args = shlex.split(command)
    if action == "wait":
        time.sleep(float(args[0]))
        return
    wid = window()
    if action == "info":
        print(xdo("getwindowgeometry", wid))
    elif action == "focus":
        # 无窗口管理器时直接聚焦 AWT 的键盘代理，外层窗口可能收不到 Ctrl 组合键。
        children = run("xwininfo", "-id", wid, "-children")
        proxy = re.search(r'(0x[0-9a-f]+) "FocusProxy"', children)
        xdo("windowfocus", proxy.group(1) if proxy else wid)
    elif action == "size":
        xdo("windowmove", wid, 0, 0, "windowsize", wid, *args)
    elif action in ("tap", "right", "move", "long"):
        xdo("mousemove", "--window", wid, *args)
        if action == "long":
            xdo("mousedown", 1, "sleep", 0.85, "mouseup", 1)
        elif action != "move":
            xdo("click", 3 if action == "right" else 1)
    elif action == "drag":
        x, y, end_x, end_y = map(int, args)
        xdo("mousemove", "--window", wid, x, y, "mousedown", 1)
        try:
            for step in range(1, 21):
                xdo("mousemove", "--window", wid, x + (end_x - x) * step // 20, y + (end_y - y) * step // 20)
                time.sleep(0.015)
        finally:
            xdo("mouseup", 1)
    elif action == "wheel":
        turns = int(args[0])
        xdo("click", "--repeat", abs(turns), 5 if turns > 0 else 4)
    elif action == "key":
        xdo("key", "--clearmodifiers", *args)
    elif action == "type":
        xdo("type", "--clearmodifiers", "--delay", 30, "--", " ".join(args))
    elif action == "shot":
        name, = args
        if not re.fullmatch(r"[a-zA-Z0-9_-]+", name):
            raise ValueError(name)
        geo = dict(line.split("=") for line in xdo("getwindowgeometry", "--shell", wid).splitlines())
        crop = "{WIDTH}x{HEIGHT}+{X}+{Y}".format(**geo)
        time.sleep(0.55)
        run("import", "-window", "root", "-crop", crop, "+repage", "-strip", f"PNG24:{SHOTS / name}.png")
    elif action == "close":
        close(wid)
    else:
        raise ValueError(action)
    time.sleep(0.15)


def main():
    if os.environ.get("DISPLAY") != ":97" or os.environ.get("XAUTHORITY") != str(QA / "xauth"):
        raise SystemExit("请在本项目隔离的 Xvfb :97 中执行")
    SHOTS.mkdir(exist_ok=True, parents=True)
    for line in sys.stdin:
        if line.strip() == "quit":
            return
        try:
            for command in line.strip().split(";"):
                if command.strip():
                    execute(command)
        except (ValueError, RuntimeError, subprocess.CalledProcessError) as error:
            print(f"失败 {error}")
        print("完成", flush=True)


if __name__ == "__main__":
    main()
