#!/usr/bin/env bash
set -euo pipefail

# 只启动独立的 KWin 虚拟输出。参数为桌面启动器、测试曲库和用于区分版本的文件名前缀。
cd "$(dirname "$0")/../.."
launcher=$(realpath "$1")
library=$(realpath "$2")
phase=$3
layout=${4:-single}
[[ "$layout" == single || "$layout" == mixed ]]
[[ -x "$launcher" && -d "$library" && "$phase" =~ ^[a-zA-Z0-9_-]+$ ]]
QA=$PWD/.omo/qa
mkdir -p "$QA/desktop-shots"
root=$(mktemp -d "$QA/kwin-XXXXXX")
echo "测试日志在 $root"
ulimit -c 0
cd "$root"

# KWin 启动会话进程时提供新的 DISPLAY。临时会话不继承宿主的显示、D-Bus 和配置目录。
cat > "$root/session" <<'SESSION'
#!/usr/bin/env bash
set -euo pipefail
exec > "$HOME/checks.log" 2>&1
[[ -n "$DISPLAY" && "$DISPLAY" != :0 && -n "$WAYLAND_DISPLAY" ]]
[[ "$XDG_RUNTIME_DIR" == "$HOME/run" && -S "$XDG_RUNTIME_DIR/$WAYLAND_DISPLAY" ]]
# 部分系统上的 KWin 会移除 LD_LIBRARY_PATH，仅为本次测试工具恢复它。
export LD_LIBRARY_PATH="$QA_LIBDIR"
export JAVA_TOOL_OPTIONS="-Duser.language=zh -Duser.country=CN -Duser.home=$HOME"
export SYMPHONY_DESKTOP_LIBRARY="$library"
outputs=$(kscreen-doctor -j | jq -r '.outputs | map(.name) | sort | join(",")')
if [[ "$layout" == mixed ]]; then
    [[ "$outputs" == Virtual-0,Virtual-1 ]]
    kscreen-doctor output.Virtual-0.enable output.Virtual-0.scale.1 output.Virtual-0.position.0,0 \
        output.Virtual-1.enable output.Virtual-1.scale.1.5 output.Virtual-1.position.2880,0
    sleep 1
    kscreen-doctor -j | jq -er '.outputs | sort_by(.name) | select(map(.scale) == [1, 1.5]) |
        .[] | [.name, .scale, .pos.x, .pos.y, .size.width, .size.height] | @tsv'
    kreadconfig6 --file kwinrc --group Xwayland --key Scale
    exec "$QA/../../tools/qa/desktop-mixed.sh" "$phase-kwin" 4320
fi
[[ "$outputs" == Virtual-0 ]]

set_virtual_scale() {
    local scale=$1
    kscreen-doctor "output.Virtual-0.scale.$scale"
    sleep 0.9
    kscreen-doctor -j | jq -er --argjson expected "$scale" '
        .outputs[0] | select(.name == "Virtual-0" and .scale == $expected) |
        [.name, .scale, .size.width, .size.height] | @tsv'
    printf 'KWin Xwayland Scale=%s，X 显示空间 ' \
        "$(kreadconfig6 --file kwinrc --group Xwayland --key Scale --default absent)"
    xdotool getdisplaygeometry
    xdotool mousemove 3 3
}

save_client() {
    xdotool getwindowgeometry "$wid" | grep Geometry
    import -window "$wid" -strip "PNG24:$QA/desktop-shots/$phase-kwin-$mode-$1.png"
}

for value in 100 125 150 200; do
    set_virtual_scale "$(awk -v n="$value" 'BEGIN { print n/100 }')"
    "$launcher" "$library" > "$HOME/desktop-$value.log" 2>&1 &
    player=$!
    trap 'kill "$player" 2>/dev/null || true' EXIT
    wid=$(timeout 30 xdotool search --sync --onlyvisible --pid "$player" --all --name '^Symphony Desktop$')
    sleep 2
    save_client "$value"
    if [[ "$value" == 100 ]]; then
        # 在同一进程里改变比例，再用新的进程检查初次打开时的客户区。
        set_virtual_scale 1.25
        sleep 0.6
        save_client live
    fi
    kill "$player"
    wait "$player" || true
    trap - EXIT
done
SESSION
chmod u+x "$root/session"

modes=(client system)
outputs=(--width 3840 --height 2160)
if [[ "$layout" == mixed ]]; then
    modes=(client)
    outputs=(--width 2880 --height 1620 --output-count 2)
fi
for mode in "${modes[@]}"; do
    dir=$root/$mode
    mkdir -p "$dir"/{config,state,cache,data,run}
    chmod 700 "$dir/run"
    clients=true
    if [[ "$mode" == system ]]; then clients=false; fi
    # 故意留一份 X11 的 150% 设置，确认 Wayland 会话不会继承它。
    printf '%s\n' '[KScreen]' 'ScaleFactor=1.5' "XwaylandClientsScale=$clients" > "$dir/config/kdeglobals"
    timeout 120 env -i PATH="$PATH" QA_LIBDIR="${LD_LIBRARY_PATH:-}" QA="$QA" \
        phase="$phase" launcher="$launcher" library="$library" mode="$mode" layout="$layout" \
        HOME="$dir" XDG_CONFIG_HOME="$dir/config" XDG_RUNTIME_DIR="$dir/run" \
        XDG_STATE_HOME="$dir/state" XDG_CACHE_HOME="$dir/cache" XDG_DATA_HOME="$dir/data" \
        DBUS_SYSTEM_BUS_ADDRESS="unix:path=$dir/run/missing-system-bus" \
        LANG=C.UTF-8 LC_ALL=C.UTF-8 XDG_CURRENT_DESKTOP=KDE XDG_SESSION_TYPE=wayland \
        GTK_USE_PORTAL=0 NO_AT_BRIDGE=1 LIBGL_ALWAYS_SOFTWARE=1 GALLIUM_DRIVER=llvmpipe \
        SKIKO_RENDER_API=SOFTWARE KWIN_COMPOSE=Q \
        dbus-run-session -- kwin_wayland --no-lockscreen --no-global-shortcuts --no-kactivities \
            --virtual "${outputs[@]}" --xwayland --exit-with-session "$root/session" \
            > "$dir/kwin.log" 2>&1
    cat "$dir/checks.log"
    if [[ "$layout" == mixed ]]; then
        for name in left right return; do
            test -s "$QA/desktop-shots/$phase-kwin-dual-$name.png"
        done
        continue
    fi
    for name in 100 live 125 150 200; do
        test -s "$QA/desktop-shots/$phase-kwin-$mode-$name.png"
    done
done
