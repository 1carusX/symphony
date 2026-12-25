#!/usr/bin/env bash
set -euo pipefail

# 仅由桌面的两个隔离会话调用。传入两块虚拟输出在 XWayland 像素空间的分界点。
[[ -n "$DISPLAY" && "$DISPLAY" != :0 && -n "$WAYLAND_DISPLAY" ]]
[[ "$XDG_RUNTIME_DIR" == "$HOME/run" && -S "$XDG_RUNTIME_DIR/$WAYLAND_DISPLAY" ]]
label=$1
edge=$2
[[ "$label" =~ ^[A-Za-z0-9_-]+$ && "$edge" =~ ^[0-9]+$ ]]
monitors=$(xrandr --listmonitors)
echo "$monitors"
grep -q '^Monitors: 2$' <<< "$monitors"
grep -q "+$edge+0 " <<< "$monitors"
xdotool mousemove 3 3
"$launcher" "$library" > "$HOME/desktop-mixed.log" 2>&1 &
player=$!
trap 'kill "$player" 2>/dev/null || true' EXIT
wid=$(timeout 30 xdotool search --sync --onlyvisible --pid "$player" --all --name '^Symphony Desktop$')
sleep 2
for stage in left right return; do
    xpos=128
    if [[ "$stage" == right ]]; then xpos=$((edge + 128)); fi
    xdotool windowmove "$wid" "$xpos" 140
    sleep 1.25
    geometry=$(xdotool getwindowgeometry --shell "$wid")
    x=$(awk -F= '/^X=/ { print $2 }' <<< "$geometry")
    width=$(awk -F= '/^WIDTH=/ { print $2 }' <<< "$geometry")
    [[ "$x" =~ ^[0-9]+$ && "$width" =~ ^[0-9]+$ ]]
    if [[ "$stage" == right ]]; then
        ((x >= edge))
    else
        ((x + width <= edge))
    fi
    echo "$stage x=$x"
    xwininfo -id "$wid" -tree | grep -E 'Content window|XCanvasPeer'
    xprop -id "$wid" _NET_FRAME_EXTENTS
    import -window "$wid" -strip "PNG24:$QA/desktop-shots/$label-dual-$stage.png"
done
kill "$player"
wait "$player" || true
trap - EXIT
