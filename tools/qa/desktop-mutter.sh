#!/usr/bin/env bash
set -euo pipefail

# 在临时 HOME、独立 D-Bus 和 Mutter 虚拟输出中抓取 XWayland 客户区。
# 参数为桌面启动器、测试曲库、文件名前缀。前缀区分不同版本。
cd "$(dirname "$0")/../.."
launcher=$(realpath "$1")
library=$(realpath "$2")
phase=$3
layout=${4:-single}
[[ "$layout" == single || "$layout" == mixed ]]
[[ -x "$launcher" && -d "$library" && "$phase" =~ ^[a-zA-Z0-9_-]+$ ]]

QA=$PWD/.omo/qa
GN=${GNOME_PREFIX:-"$QA/gnome/sysroot/usr"}
GN=$(realpath "$GN")
lib=$GN/lib/x86_64-linux-gnu
plugin=$lib/mutter-51/plugins/libdefault.so
[[ -f "$plugin" && -x "$GN/bin/mutter" && -x "$GN/libexec/gsd-xsettings" ]]
export PATH="$GN/bin:$GN/libexec:$PATH"
export LD_LIBRARY_PATH="$lib:$GN/lib/gnome-settings-daemon-51:$lib/mutter-51${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
export XDG_DATA_DIRS="$GN/share:/usr/local/share:/usr/share"
mkdir -p "$QA/desktop-shots" "$QA/gnome"
dir=$(mktemp -d "$QA/gnome/m-XXXXXX")
mkdir -p "$dir"/{config,state,cache,data,run,src/frames}
chmod 700 "$dir/run"
# 独立解包时，Mutter 仍按构建目录下的相对路径查找 X11 标题栏程序。
ln -s "$GN/libexec/mutter-x11-frames" "$dir/src/frames/mutter-x11-frames"
cd "$dir"
ulimit -c 0

run_mutter_checks() {
    set -euo pipefail
    echo "Wayland=$WAYLAND_DISPLAY X=$DISPLAY"
    test "$DISPLAY" != ":0"
    test -n "$WAYLAND_DISPLAY"
    xdotool getdisplaygeometry
    sleep 1
    gsd-xsettings > "$HOME/gsd.log" 2>&1 &
    gsd=$!
    trap 'kill "$gsd" 2>/dev/null || true' EXIT
    sleep 1
    kill -0 "$gsd"
    gsettings get org.gnome.mutter.wayland xwayland-scaling-factor
    gdctl show | grep -E 'Scale|Meta-0|Transform'
    export JAVA_TOOL_OPTIONS="-Duser.language=zh -Duser.country=CN -Duser.home=$HOME"
    export SYMPHONY_DESKTOP_LIBRARY="$library"
    if [[ "$layout" == mixed ]]; then
        gdctl set -L -M Meta-0 --primary --scale 1 -L -M Meta-1 --scale 1.5 --right-of Meta-0
        gsettings set org.gnome.desktop.interface text-scaling-factor 1.2
        sleep 1
        gdctl show | grep -E 'Scale|Meta-0|Meta-1|Transform'
        dump_xsettings | grep -E 'Gdk/|Xft/DPI'
        "$QA/../../tools/qa/desktop-mixed.sh" "$phase-mutter" 5760
        return
    fi
    for value in 100 125 150 200; do
        sc=$(awk -v n="$value" 'BEGIN{print n/100}')
        gdctl set -L -M Meta-0 --primary --scale "$sc"
        gsettings set org.gnome.desktop.interface text-scaling-factor 1.0
        sleep 0.8
        gdctl show | grep 'Scale'
        xdotool getdisplaygeometry
        dump_xsettings | grep -E 'Gdk/|Xft/DPI'
        xdotool mousemove 3 3
        "$launcher" "$library" > "$HOME/desktop-$value.log" 2>&1 &
        player=$!
        trap 'kill "$player" "$gsd" 2>/dev/null || true' EXIT
        wid=$(timeout 30 xdotool search --sync --onlyvisible --pid "$player" --all --name '^Symphony Desktop$')
        sleep 2
        xdotool getwindowgeometry "$wid"
        import -window "$wid" -strip "PNG24:$QA/desktop-shots/$phase-mutter$value.png"
        if [[ "$value" == 100 || "$value" == 150 ]]; then
            for text_scale in 1.20 1.25; do
                suffix=large
                if [[ "$text_scale" == 1.20 ]]; then suffix=a11y; fi
                gsettings set org.gnome.desktop.interface text-scaling-factor "$text_scale"
                sleep 1.2
                dump_xsettings | grep -E 'Gdk/|Xft/DPI'
                import -window "$wid" -strip "PNG24:$QA/desktop-shots/$phase-mutter$value-$suffix.png"
            done
        fi
        kill "$player"
        wait "$player" || true
        trap 'kill "$gsd" 2>/dev/null || true' EXIT
    done
}

# 显式白名单避免继承用户的 DISPLAY、会话总线或真实 GNOME 设置。
echo "测试日志在 $dir"
outputs=(--virtual-monitor=3840x2160)
if [[ "$layout" == mixed ]]; then
    outputs=(--virtual-monitor=2880x1620 --virtual-monitor=2880x1620)
fi
timeout 150 env -i PATH="$PATH" LD_LIBRARY_PATH="$LD_LIBRARY_PATH" XDG_DATA_DIRS="$XDG_DATA_DIRS" \
    QA="$QA" phase="$phase" launcher="$launcher" library="$library" layout="$layout" \
    HOME="$dir" XDG_CONFIG_HOME="$dir/config" XDG_RUNTIME_DIR="$dir/run" \
    XDG_STATE_HOME="$dir/state" XDG_CACHE_HOME="$dir/cache" XDG_DATA_HOME="$dir/data" \
    DBUS_SYSTEM_BUS_ADDRESS="unix:path=$dir/run/missing-system-bus" \
    LANG=C.UTF-8 LC_ALL=C.UTF-8 GSETTINGS_BACKEND=keyfile XDG_CURRENT_DESKTOP=GNOME \
    XDG_SESSION_TYPE=wayland GTK_USE_PORTAL=0 NO_AT_BRIDGE=1 LIBGL_ALWAYS_SOFTWARE=1 \
    GALLIUM_DRIVER=llvmpipe SKIKO_RENDER_API=SOFTWARE \
    dbus-run-session -- mutter --headless "${outputs[@]}" --wayland \
    --mutter-plugin="$plugin" -- bash -c "$(declare -f run_mutter_checks); run_mutter_checks"
if [[ "$layout" == mixed ]]; then
    for name in left right return; do
        test -s "$QA/desktop-shots/$phase-mutter-dual-$name.png"
    done
    exit 0
fi
for case_name in 100 100-a11y 100-large 125 150 150-a11y 150-large 200; do
    test -s "$QA/desktop-shots/$phase-mutter$case_name.png"
done
