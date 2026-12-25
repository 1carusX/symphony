"""在指定 Android 设备上操作 Symphony 调试包，截图仅存入工作区临时目录。

先用 info 查看当前页，再用 press 为你推荐 或 press "For you" 选择唯一控件。
文件选择器入口须用 open-saf 添加文件夹 等命令明确指定，后续使用 saf 和 pick。
用 --self-test 离线验证定位与拦截规则，无需设备。
脚本输入使用 --batch，首个失败将中止剩余命令并返回非零状态。
"""

import argparse
from functools import cache
from pathlib import Path
import re
import shlex
import subprocess
import sys
import time
import unicodedata
from xml.etree import ElementTree


APP = "io.github.zyrouge.symphony.debug"
ACTIVITY = f"{APP}/io.github.zyrouge.symphony.MainActivity"
DOCUMENTS = {"com.android.documentsui", "com.google.android.documentsui"}
PERMISSIONS = {"com.android.permissioncontroller", "com.google.android.permissioncontroller"}
PROJECT = Path(__file__).resolve().parents[2]
ROOT = PROJECT / ".omo/qa"


def rectangle(node):
    match = re.fullmatch(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds", ""))
    if not match:
        raise ValueError("无法确认控件边界")
    return tuple(map(int, match.groups()))


def bounds(node):
    x, y, right, bottom = rectangle(node)
    return (x + right) // 2, (y + bottom) // 2


def label(node):
    return (node.get("text") or node.get("content-desc") or "").strip()


def normalized(text):
    return " ".join(unicodedata.normalize("NFKC", text).casefold().split())


def names(node):
    return {normalized(node.get(key, "")) for key in ("text", "content-desc")} - {""}


def word_key(text):
    return re.sub(r"\W+", "", normalized(text))


@cache
def protected_labels():
    # 直接使用项目各语言的文案，不依赖测试设备的系统语言或标点样式。
    blocked = {
        "ConsiderContributing", "ReportAnIssue", "Github", "Discord", "Reddit",
        "PlayStore", "FDroid", "IzzyOnDroid", "ShareSong", "Equalizer", "CheckForUpdates",
    }
    pickers = {"ImportPlaylist", "Export", "AddFolder"}
    player = {"ClosePlayer", "Queue", "Lyrics", "More"}
    labels = set()
    picker_labels = set()
    player_labels = set()
    found = set()
    resources = PROJECT / "i18n/src/commonMain/composeResources"
    for path in resources.glob("values*/strings.xml"):
        controls = set()
        for item in ElementTree.parse(path).iterfind("string"):
            key = item.get("name")
            if key in player:
                controls.add(normalized("".join(item.itertext())))
            if key in blocked or key in pickers:
                value = word_key("".join(item.itertext()))
                if value:
                    (labels if key in blocked else picker_labels).add(value)
                    found.add(key)
        if len(controls) == len(player):
            player_labels.add(frozenset(controls))
    if not (blocked | pickers) <= found:
        raise RuntimeError("缺少外部跳转文案，拒绝操作")
    return labels, picker_labels, player_labels


class AppPage:
    """只从当前调试包的一次界面快照中选择控件，不复用上页的定位结果。"""

    def __init__(self, nodes):
        self.nodes = [node for node in nodes if node.get("package") == APP]
        self.parents = {child: node for node in self.nodes for child in node}

    def lineage(self, node):
        while node is not None:
            yield node
            node = self.parents.get(node)

    def usable(self, node):
        for ancestor in self.lineage(node):
            left, top, right, bottom = rectangle(ancestor)
            if (ancestor.get("enabled") != "true" or ancestor.get("visible-to-user") == "false"
                    or ancestor.get("displayed") == "false" or right <= max(0, left) or bottom <= max(0, top)):
                return False
        return True

    @staticmethod
    def contains(node, point):
        left, top, right, bottom = rectangle(node)
        return left <= point[0] < right and top <= point[1] < bottom

    def owner(self, node, actions):
        # Compose 通常把文字放在子节点，把点击动作放在整行或卡片上。
        for parent in self.lineage(node):
            if any(parent.get(key) == "true" for key in actions):
                return parent
        return None

    def player_backdrop(self, node, target):
        # 手机播放器有两个全屏兄弟图层，前一个只含关闭遮罩，后一个只含底部面板。
        layer = self.parents.get(node)
        host = self.parents.get(layer)
        if (host is None or len(host) != 2 or host[0] is not layer or len(layer) != 1
                or len(host[1]) != 1 or len(node) or node.get("clickable") != "true"
                or node.get("long-clickable") == "true" or node.get("scrollable") == "true"):
            return False
        screen = rectangle(self.nodes[0])
        for item in (host, layer, node, host[1]):
            if (item.get("class") != "android.view.View" or names(item) or item.get("resource-id")
                    or rectangle(item) != screen or not self.usable(item)):
                return False
        panel = host[1][0]
        left, top, right, bottom = rectangle(panel)
        if (panel.get("class") != "android.view.View" or panel not in self.lineage(target)
                or (left, right, bottom) != (screen[0], screen[2], screen[3]) or top <= screen[1]):
            return False
        # 还要确认四个播放器操作都属于此面板，避免将普通对话框识别成播放器。
        controls = {
            name for child in panel.iter()
            if child in self.parents and self.usable(child) and self.owner(child, ["clickable"]) is not None
            for name in names(child)
        }
        return any(labels <= controls for labels in protected_labels()[2])

    def locate(self, action, args):
        selecting = action in {"press", "open-saf"}
        query = normalized(" ".join(args)) if selecting else ""
        actions = ["clickable"]
        if action in {"long", "swipe"}:
            actions.append("long-clickable")
        if action == "swipe" and args[:2] != args[2:4]:
            actions.append("scrollable")

        expected = None
        if selecting:
            matches = [
                node for node in self.nodes
                if query in names(node) and self.usable(node) and self.owner(node, actions) is not None
            ]
            if len(matches) != 1:
                raise ValueError(f"找到 {len(matches)} 个可操作的同名节点，要求唯一匹配")
            expected = self.owner(matches[0], actions)
            point = bounds(matches[0])
        else:
            point = tuple(args[:2])
        if not all(0 <= value <= 8192 for value in point):
            raise ValueError("控件坐标超出范围")

        # 坐标命令与语义命令共用检查。多层嵌套只接受最内层，重叠的兄弟控件拒绝。
        hits = {
            node for node in self.nodes
            if self.contains(node, point) and any(node.get(key) == "true" for key in actions)
        }
        targets = hits - {p for node in hits for p in self.lineage(self.parents.get(node))}
        if len(hits) == len(targets) == 2:
            a, b = targets
            if self.player_backdrop(a, b):
                targets.remove(a)
            elif self.player_backdrop(b, a):
                targets.remove(b)
        if len(targets) != 1:
            raise ValueError("点击位置没有唯一可辨识的控件")
        target, = targets
        if (not self.usable(target) or (expected is not None and target is not expected)
                or not all(self.contains(p, point) for p in self.lineage(target))):
            raise ValueError("目标不可用、被遮挡或超出可见范围")

        if not any(names(node) and self.owner(node, actions) is target and self.usable(node)
                   for node in self.nodes):
            raise ValueError("目标缺少可辨识的文字或无障碍说明")
        self.check_links(point, hits, query if action == "open-saf" else None)
        return point

    def check_links(self, point, hits, picker_query):
        blocked, pickers, _ = protected_labels()
        containers = {
            node for node in hits if node.get("clickable") == "true" or node.get("long-clickable") == "true"
        }
        picker = False
        for node in self.nodes:
            labels = names(node)
            if not labels:
                continue
            # 保护整块可点击区域，包括图标和无字的留白。即使长按或原地滑动也不得绕过。
            if containers.intersection(self.lineage(node)) or self.contains(node, point):
                keys = {word_key(value) for value in labels}
                if (any(term in key for key in keys for term in blocked)
                        or any(re.search(r"(?:https?|mailto|market|intent):", s) for s in labels)):
                    raise ValueError("拒绝外部链接、分享、均衡器或联网操作")
                picker |= any(term in key for key in keys for term in pickers)
        if picker != (picker_query is not None) or (picker and word_key(picker_query) not in pickers):
            raise ValueError("文件选择器入口只接受 open-saf 和唯一的入口名称")


class AppCrash(RuntimeError):
    """崩溃页和正常页面同属调试包，不能继续交互或归为成功截图。"""


class Probe:
    def __init__(self, options):
        self.serial = options.serial
        if options.device == "emulator" and not re.fullmatch(r"emulator-\d+", self.serial):
            raise ValueError("虚拟机归档只接受模拟器序列号")
        # 无 KVM 的软件模拟器首次启动 UIAutomator 会较慢，真机仍用原超时。
        self.timeout = 120 if options.device == "emulator" else 18
        self.output = ROOT / f"{options.device}-{options.phase}"
        self.output.mkdir(parents=True, exist_ok=True)
        self.model = self.shell("getprop", "ro.product.model")

    def adb(self, *args):
        return subprocess.check_output(
            ["adb", "-s", self.serial, *map(str, args)], timeout=self.timeout,
            stdin=subprocess.DEVNULL, stderr=subprocess.PIPE,
        )

    def shell(self, *args):
        return self.adb("shell", *args).decode(errors="replace").strip()

    def foreground(self):
        data = self.shell("dumpsys", "window", "displays", "|", "grep", "mCurrentFocus")
        focus = re.search(r"mCurrentFocus=Window\{\S+ u\d+ ([\w.]+)/([\w.$]+)", data)
        if focus:
            package = focus.group(1)
            if package == APP:
                if focus.group(2).split(".")[-1] == "ErrorActivity":
                    raise AppCrash("调试包进入 ErrorActivity，本次操作未通过")
                return "app"
            if package in DOCUMENTS:
                return "saf"
            if package in PERMISSIONS:
                return "permission"
            return "other"
        # 部分平板的 Compose 弹出菜单标题没有包名，必须同时核对焦点窗口和顶层活动。
        token = re.search(r"mCurrentFocus=Window\{([0-9a-fA-F]+) u\d+ ", data)
        if token and self.app_popup(token.group(1)):
            return "app"
        return "other"

    def app_popup(self, token):
        windows = self.shell("dumpsys", "window", "windows")
        match = re.search(
            rf"Window #\d+ Window\{{{token}\b.*?(?=\n\s*Window #|\Z)",
            windows,
            re.DOTALL,
        )
        if not match:
            return False
        fields = match.group().split()
        owner = re.search(r"\bmOwnerUid=(\d+)\b", match.group())
        if not owner or f"package={APP}" not in fields or not re.search(r"\bty=APPLICATION_SUB_PANEL\b", match.group()):
            return False
        packages = self.shell("cmd", "package", "list", "packages", "-U", APP)
        if f"package:{APP} uid:{owner.group(1)}" not in packages.splitlines():
            return False
        activity = self.shell("dumpsys", "activity", "activities", "|", "grep", "-m1", "topResumedActivity=")
        focus = self.shell("dumpsys", "window", "displays", "|", "grep", "mCurrentFocus")
        return f" {APP}/" in activity and f"mCurrentFocus=Window{{{token} " in focus

    def require(self, target="app"):
        actual = self.foreground()
        if actual != target:
            raise RuntimeError(f"当前前台为 {actual}，要求 {target}，已停止本行")

    def require_caller(self):
        source = self.shell("dumpsys", "activity", "activities", "|", "grep", "-m1", "launchedFromPackage=")
        if f"launchedFromPackage={APP}" not in source.split():
            raise RuntimeError("系统界面并非由调试版直接打开")

    def keyboard_visible(self):
        data = self.shell("dumpsys", "input_method", "|", "grep", "-m1", "mInputShown=")
        flag = re.search(r"\bmInputShown=(true|false)\b", data)
        if not flag:
            raise RuntimeError("未确认软键盘状态")
        return flag.group(1) == "true"

    def nodes(self, target):
        self.require(target)
        data = self.adb("exec-out", "uiautomator", "dump", "/dev/tty")
        self.require(target)
        start = data.find(b"<hierarchy")
        end = data.find(b"</hierarchy>")
        if start < 0 or end < 0:
            raise RuntimeError("未取得稳定的界面节点")
        packages = {"app": {APP}, "saf": DOCUMENTS, "permission": PERMISSIONS}[target]
        tree = ElementTree.fromstring(data[start:end + len(b"</hierarchy>")])
        return [node for node in tree.iter("node") if node.get("package") in packages]

    def dismiss_notifications(self):
        nodes = self.nodes("permission")
        prompt = " ".join(label(node).casefold() for node in nodes)
        if "symphony" not in prompt or not ("notification" in prompt or "通知" in prompt):
            raise RuntimeError("未确认调试版的通知权限请求")
        # 再次询问通知权限时，系统的“不允许”按钮会使用第二个标识。
        denials = [
            node for node in nodes
            if node.get("resource-id", "").endswith((
                ":id/permission_deny_button",
                ":id/permission_deny_and_dont_ask_again_button",
            )) and node.get("enabled") == "true"
        ]
        if len(denials) != 1:
            raise RuntimeError("未找到唯一的通知权限拒绝按钮")
        self.require("permission")
        self.require_caller()
        self.shell("input", "tap", *bounds(denials[0]))

    def saf(self, token=None):
        # 不输出个人目录。只有测试目录内显示了已知子目录，才允许选择该目录。
        nodes = self.nodes("saf")
        names = {label(node).casefold() for node in nodes}
        choices = {
            "drawer": {"show roots", "show navigation drawer", "显示根目录", "显示根文件夹"},
            "device": {self.model.casefold(), "internal storage", "内部存储空间", "内部存储", "xiaomi pad 7 pro"},
            "music": {"music"},
            "qa": {"symphonyqa"},
        }
        if {"symphonyqa", "dawn", "dusk"} <= names:
            choices["use"] = {"use this folder", "使用此文件夹", "使用该文件夹"}
            choices["evening"] = {"evening.m3u"}
            if any(
                node.get("class") == "android.widget.EditText"
                and re.fullmatch(r"(QA|Test)[A-Za-z0-9_-]*\.m3u", label(node))
                for node in nodes
            ):
                choices["save"] = {"save", "保存"}
        # 新版 DocumentsUI 将应用名放在标题，将授权目录名放在正文。
        prompt = " ".join(names)
        if "symphonyqa" in prompt and "symphony" in prompt.replace("symphonyqa", ""):
            choices["allow"] = {"allow", "允许"}
        available = {}
        for node in nodes:
            if node.get("enabled") != "true":
                continue
            for key, words in choices.items():
                if label(node).casefold() in words and label(node):
                    available.setdefault(key, set()).add(bounds(node))
        if token is None:
            print(available)
            return
        if len(available.get(token, ())) != 1:
            raise ValueError("未找到唯一的安全目标")
        self.require("saf")
        self.require_caller()
        self.shell("input", "tap", *next(iter(available[token])))

    def execute(self, part):
        action, *args = shlex.split(part)
        if action == "wait" and len(args) == 1 and 0 <= float(args[0]) <= 90:
            time.sleep(float(args[0]))
            return
        if action == "status":
            print(self.foreground(), self.shell("wm", "size"))
            return
        if action == "start":
            self.shell("am", "start", "-W", "-n", ACTIVITY)
            return
        if action == "dismiss-notifications":
            self.dismiss_notifications()
            return
        if action == "saf" or (action == "pick" and len(args) == 1):
            self.saf(None if action == "saf" else args[0])
            return
        if action == "info":
            for node in self.nodes("app"):
                if label(node):
                    print(*bounds(node), label(node).replace("\n", " ")[:90])
            return
        self.require()
        if action in {"ime", "hide-ime"}:
            visible = self.keyboard_visible()
            print("软键盘", visible)
            if action == "hide-ime" and visible:
                self.require()
                self.shell("input", "keyevent", "KEYCODE_BACK")
        elif action == "shot" and len(args) == 1 and re.fullmatch(r"[\w-]{1,64}", args[0]):
            time.sleep(0.55)
            self.require()
            if self.keyboard_visible():
                raise RuntimeError("键盘仍在显示，请先执行 hide-ime")
            data = self.adb("exec-out", "screencap", "-p")
            self.require()
            if not data.startswith(b"\x89PNG\r\n\x1a\n") or not data.endswith(b"IEND\xaeB\x60\x82"):
                raise RuntimeError("截图无效")
            name = args[0] + ".png"
            (self.output / name).write_bytes(data)
            print(name)
        elif ((action in {"press", "open-saf"} and args)
              or (action in {"tap", "long", "swipe"} and len(args) == (5 if action == "swipe" else 2))):
            if action in {"tap", "long", "swipe"}:
                args = list(map(int, args))
                if not all(0 <= value <= 8192 for value in args):
                    raise ValueError("坐标或时长超出范围")
            coords = AppPage(self.nodes("app")).locate(action, args)
            self.require()
            if action == "long":
                self.shell("input", "swipe", *coords, *coords, "800")
            elif action == "swipe":
                self.shell("input", "swipe", *args)
            else:
                self.shell("input", "tap", *coords)
        elif action == "key" and len(args) == 1 and args[0] in {"BACK", "ENTER", "DEL", "ESCAPE", "MOVE_END"}:
            # 回车可能激活焦点所在的外链，只允许在应用输入框中提交。
            if args[0] == "ENTER":
                page = AppPage(self.nodes("app"))
                focused = [node for node in page.nodes if node.get("focused") == "true" and page.usable(node)]
                if len(focused) != 1 or focused[0].get("class") != "android.widget.EditText":
                    raise ValueError("仅允许在唯一聚焦的输入框中按回车")
                self.require()
            self.shell("input", "keyevent", "KEYCODE_" + args[0])
        elif action == "type" and re.fullmatch(r"[A-Za-z0-9 ._-]{1,60}", " ".join(args)):
            self.shell("input", "text", " ".join(args).replace(" ", "%s"))
        else:
            raise ValueError("不支持的指令或参数")


def self_test():
    """用模拟的 Compose 父容器和文字子节点验证实际命令路径。"""
    import unittest
    from unittest.mock import patch

    def row(text, box="[28,363][237,538]", *, description="", text_box=None, **flags):
        attrs = {"package": APP, "enabled": "true", "bounds": box}
        parent = ElementTree.Element("node", {**attrs, "clickable": "true", **flags})
        ElementTree.SubElement(parent, "node", {
            **attrs, "bounds": text_box or box, "text": text, "content-desc": description,
        })
        return parent

    def player_window():
        attrs = {"package": APP, "enabled": "true", "class": "android.view.View", "bounds": "[0,0][1080,2424]"}
        host = ElementTree.Element("node", attrs)
        layer = ElementTree.SubElement(host, "node", attrs)
        ElementTree.SubElement(layer, "node", {**attrs, "clickable": "true"})
        front = ElementTree.SubElement(host, "node", attrs)
        panel = ElementTree.SubElement(front, "node", {**attrs, "bounds": "[0,1577][1080,2424]"})
        panel.extend([
            row("Close player", "[933,1630][1059,1756]"),
            row("Lyrics", "[130,2188][370,2314]"),
            row("Queue", "[425,2188][665,2314]"),
            row("More", "[750,2188][990,2314]"),
            row("Sleep timer: off", "[901,2008][1027,2134]", **{"long-clickable": "true"}),
        ])
        return host

    class OfflineProbe(Probe):
        def __init__(self, *rows):
            self.tree = ElementTree.Element("hierarchy")
            self.tree.extend(rows)
            self.commands = []
            self.focus = "app"

        def foreground(self):
            return self.focus

        def adb(self, *args):
            if args != ("exec-out", "uiautomator", "dump", "/dev/tty"):
                raise AssertionError("离线测试不允许调用设备")
            return ElementTree.tostring(self.tree, encoding="utf-8")

        def shell(self, *args):
            self.commands.append(args)

    class Tests(unittest.TestCase):
        def test_crash_activity_is_not_an_app_page(self):
            probe = Probe.__new__(Probe)
            for name in (".ErrorActivity", "io.github.zyrouge.symphony.ErrorActivity"):
                probe.shell = lambda *args: f"mCurrentFocus=Window{{abcdef u0 {APP}/{name}}}"
                with self.subTest(name=name), self.assertRaises(AppCrash):
                    probe.require()
            probe.shell = lambda *args: f"mCurrentFocus=Window{{abcdef u0 {ACTIVITY}}}"
            probe.require()

        def test_adb_cannot_consume_probe_commands(self):
            probe = Probe.__new__(Probe)
            probe.serial = "test"
            probe.timeout = 5
            with patch("subprocess.check_output", return_value=b"") as adb:
                probe.shell("getprop", "ro.product.model")
            self.assertEqual(adb.call_args.kwargs["stdin"], subprocess.DEVNULL)

        def reject(self, probe, *commands):
            for command in commands:
                with self.subTest(command=command), self.assertRaises((ValueError, RuntimeError)):
                    probe.execute(command)
            self.assertEqual(probe.commands, [])

        def test_same_position_different_pages(self):
            home = OfflineProbe(row("为你推荐", text_box="[72,396][194,520]"))
            home.execute("press 为你推荐")
            self.assertEqual(home.commands, [("input", "tap", 133, 458)])
            for text in ("欢迎参与贡献！", "Consider contributing!"):
                settings = OfflineProbe(row(text, "[66,344][3134,477]", text_box="[180,385][620,440]"))
                self.reject(settings, "press 为你推荐", f"press {text}", "tap 133 458",
                            "long 133 458", "swipe 133 458 133 458 800", "tap 3010 400")

        def test_exact_label_and_description(self):
            page = OfflineProbe(row("", description="For you", text_box="[72,396][194,520]"))
            self.reject(page, "press For")
            for command in ('press "For you"', "press For you", "tap 133 458"):
                page.execute(command)
            self.assertEqual(page.commands, [("input", "tap", 133, 458)] * 3)

        def test_duplicates_and_unusable_controls(self):
            self.reject(OfflineProbe(row("更多"), row("更多", "[300,100][410,160]")), "press 更多")
            self.reject(OfflineProbe(row("播放"), row("暂停")), "press 播放", "tap 133 458")
            for item in (row(""), row("播放", enabled="false"), row("播放", clickable="false"),
                         row("播放", **{"visible-to-user": "false"}), row("播放", "[0,0][0,0]")):
                self.reject(OfflineProbe(item), "press 播放", "tap 133 458")

        def test_player_controls_over_empty_backdrop(self):
            page = OfflineProbe(player_window())
            page.execute("press Queue")
            page.execute("long 964 2071")
            self.assertEqual(page.commands, [
                ("input", "tap", 545, 2251),
                ("input", "swipe", 964, 2071, 964, 2071, "800"),
            ])

        def test_player_requires_a_complete_localized_control_set(self):
            host = player_window()
            for button, title in zip(host[1][0], ("关闭播放器", "歌词", "播放队列", "更多")):
                button[0].set("text", title)
            page = OfflineProbe(host)
            page.execute("press 播放队列")
            self.assertEqual(page.commands, [("input", "tap", 545, 2251)])
            host[1][0][0][0].set("text", "Close player")
            self.reject(OfflineProbe(host), "press 播放队列", "tap 545 2251")

        def test_player_backdrop_does_not_excuse_other_overlaps(self):
            def reverse_layers(host):
                host[:] = list(reversed(host))

            for edit in (
                lambda host: host[0][0].set("text", "GitHub"),
                lambda host: host[0][0].set("bounds", "[0,100][1080,2424]"),
                lambda host: host[0][0].append(row("More")),
                lambda host: host[1][0][0][0].set("text", "Other"),
                lambda host: host[1][0].append(row("Other", "[425,2188][665,2314]")),
                lambda host: host[1][0][2][0].set("content-desc", "Share song"),
                reverse_layers,
            ):
                host = player_window()
                edit(host)
                self.reject(OfflineProbe(host), "press Queue", "tap 545 2251")

        def test_external_actions(self):
            for text in ("反馈问题", "GitHub", "Play Store", "Share song", "均衡器",
                         "检查更新", "https://example.org", "考虑\n欢迎参与贡献！"):
                self.reject(OfflineProbe(row("更多", description=text)),
                            "press 更多", "tap 133 458", "long 133 458", "open-saf 更多")
            nested = row("更多", "[66,344][3134,477]")
            nested.append(row("欢迎参与贡献！", "[180,385][620,440]"))
            self.reject(OfflineProbe(nested), "tap 133 458", "press 更多")

        def test_picker(self):
            page = OfflineProbe(row("添加文件夹", text_box="[72,396][194,520]"))
            self.reject(page, "press 添加文件夹", "tap 133 458", "long 133 458")
            page.execute("open-saf 添加文件夹")
            self.assertEqual(page.commands, [("input", "tap", 133, 458)])
            self.reject(OfflineProbe(row("为你推荐")), "open-saf 为你推荐")
            self.reject(OfflineProbe(row("添加文件夹", description="GitHub")), "open-saf 添加文件夹")

        def test_enter(self):
            self.reject(OfflineProbe(row("欢迎参与贡献", focused="true")), "key ENTER")
            field = row("QA", focused="true")
            field.set("class", "android.widget.EditText")
            page = OfflineProbe(field)
            page.execute("key ENTER")
            self.assertEqual(page.commands, [("input", "keyevent", "KEYCODE_ENTER")])

        def test_lost_focus(self):
            page = OfflineProbe(row("歌曲"))
            snapshot = page.nodes

            def leave_app(target):
                nodes = snapshot(target)
                page.focus = "other"
                return nodes

            page.nodes = leave_app
            self.reject(page, "press 歌曲", "tap 133 458")

    result = unittest.TextTestRunner().run(unittest.defaultTestLoader.loadTestsFromTestCase(Tests))
    if not result.wasSuccessful():
        raise SystemExit(1)


def main():
    if sys.argv[1:] == ["--self-test"]:
        self_test()
        return
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("serial")
    parser.add_argument("device", choices=("phone", "tablet", "emulator"))
    parser.add_argument("phase", choices=("before", "after"))
    parser.add_argument("--batch", action="store_true")
    args = parser.parse_args()
    probe = Probe(args)
    print("已就绪", flush=True)
    executed = 0
    for line in sys.stdin:
        if line.strip() == "quit":
            break
        try:
            for part in line.split(";"):
                if part.strip():
                    probe.execute(part)
                    executed += 1
                    time.sleep(0.22)
            if args.batch:
                # 即使最后一条是点击，也要能识别它打开的崩溃页。
                probe.foreground()
        except AppCrash as exc:
            raise SystemExit(str(exc)) from exc
        except (RuntimeError, ValueError, ElementTree.ParseError) as exc:
            if args.batch:
                raise SystemExit(f"停止 {exc}") from exc
            print("停止", exc)
        except subprocess.SubprocessError as exc:
            if args.batch:
                raise SystemExit(f"ADB 执行失败 {type(exc).__name__}") from exc
            print("ADB 执行失败", type(exc).__name__)
        print("完成", flush=True)
    if args.batch and not executed:
        raise SystemExit("未执行任何命令")


if __name__ == "__main__":
    main()
