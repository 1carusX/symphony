"""离线检查 Android 调试 APK 内的 Symphony 类是否存在重复定义。"""

import argparse
from collections import defaultdict
from pathlib import Path
import re
import struct
import sys
import zipfile
import zlib


PROJECT = b"Lio/github/zyrouge/symphony/"


def project_classes(data):
    # 标准小端 DEX 的文件头为 112 字节。041 起支持容器，不能沿用旧偏移规则。
    if not re.fullmatch(rb"dex\n0(?:35|37|38|39|40)\x00", data[:8]) or len(data) < 112:
        raise ValueError("文件头无效或不支持此 DEX 版本")
    if struct.unpack_from("<III", data, 32) != (len(data), 112, 0x12345678):
        raise ValueError("文件大小、头长度或字节序异常")
    if zlib.adler32(memoryview(data)[12:]) != struct.unpack_from("<I", data, 8)[0]:
        raise ValueError("DEX 校验和不匹配")

    def table(offset, stride):
        count, start = struct.unpack_from("<II", data, offset)
        end = start + count * stride
        if count and (start < 112 or start % 4 or end > len(data)):
            raise ValueError(f"偏移 {offset} 处的表超出范围或未对齐")
        return memoryview(data)[start:end]

    strings = table(56, 4)
    types = table(64, 4)
    definitions = table(96, 32)
    # 只有 class_defs 表示类定义。多个 DEX 引用同一类型是正常现象。
    for (type_id,) in struct.iter_unpack("<I28x", definitions):
        string_id = struct.unpack_from("<I", types, type_id * 4)[0]
        pos = struct.unpack_from("<I", strings, string_id * 4)[0]
        # 跳过 ULEB128 编码的 UTF-16 长度，直接比较完整描述符，保留嵌套类和 lambda。
        for _ in range(5):
            pos += 1
            if data[pos - 1] < 128:
                break
        else:
            raise ValueError("类名长度编码无效")
        end = data.find(b"\0", pos)
        if end <= pos + 2 or data[pos:pos + 1] != b"L" or data[end - 1:end] != b";":
            raise ValueError("类描述符无效")
        if data.startswith(PROJECT, pos):
            yield data[pos:end]


def inspect_apk(path):
    locations = defaultdict(list)
    with zipfile.ZipFile(path) as apk:
        names = [name for name in apk.namelist() if re.fullmatch(r"classes[0-9]*\.dex", name)]
        if "classes.dex" not in names or len(names) != len(set(names)):
            raise ValueError("缺少 classes.dex 或 DEX 文件名重复")
        for name in sorted(names, key=lambda item: (len(item), item)):
            try:
                for descriptor in project_classes(apk.read(name)):
                    locations[descriptor].append(name)
            except (IndexError, struct.error) as error:
                raise ValueError(f"{name} 的类名偏移或索引越界") from error
            except ValueError as error:
                raise ValueError(f"{name} 解析失败，{error}") from error
    if not locations:
        raise ValueError("未找到 Symphony 项目类，请检查包名或混淆设置")
    duplicates = {key: files for key, files in locations.items() if len(files) > 1}
    print(f"{path}  {len(names)} 个 DEX，{len(locations)} 个项目类，{len(duplicates)} 个重复类")
    for descriptor, files in sorted(duplicates.items()):
        name = descriptor[1:-1].decode("utf-8", errors="backslashreplace").replace("/", ".")
        print(f"  {name}  {', '.join(files)}")
    return bool(duplicates)


def main():
    parser = argparse.ArgumentParser(
        description=__doc__,
        epilog="退出码 0 表示通过，1 表示发现重复类，2 表示有输入或解析错误。",
    )
    parser.add_argument("apk", nargs="+", type=Path, help="一个或多个本地调试 APK，分别检查")
    status = 0
    for path in parser.parse_args().apk:
        try:
            if inspect_apk(path):
                status = max(status, 1)
        except (OSError, ValueError, EOFError, RuntimeError, zipfile.BadZipFile, zlib.error) as error:
            print(f"{path} 检查失败，{error}", file=sys.stderr)
            status = 2
    return status


if __name__ == "__main__":
    sys.exit(main())
