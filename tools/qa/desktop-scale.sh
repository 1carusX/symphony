#!/usr/bin/env bash
set -euo pipefail

# 在独立 X 服务器上验证桌面应用的系统缩放。参数依次为可执行文件、曲库、场景、截图名。
cd "$(dirname "$0")/../.."
launcher=$(realpath "$1")
library=$(realpath "$2")
scenario=$3
name=$4
[[ "$name" =~ ^[a-zA-Z0-9_-]+$ && -x "$launcher" && -d "$library" ]]
case "$scenario" in
    kde100|kde-live) desktop=KDE; window=1; dpi=96; factor=1 ;;
    kde125) desktop=KDE; window=1; dpi=120; factor=1.25 ;;
    kde150) desktop=KDE; window=1; dpi=144; factor=1.5 ;;
    kde150-only) desktop=KDE; window=1; dpi=96; factor=1.5 ;;
    kde200) desktop=KDE; window=2; dpi=96; factor=2 ;;
    gnome125) desktop=GNOME; window=1; dpi=120; factor=1 ;;
    gnome200) desktop=GNOME; window=2; dpi=96; factor=2 ;;
    gnome250|gnome-xft|gnome-override) desktop=GNOME; window=2; dpi=120; factor=2 ;;
    gnome-live) desktop=GNOME; window=1; dpi=96; factor=1 ;;
    *) echo '未知缩放场景' >&2; exit 2 ;;
esac

root=$PWD/.omo/qa
mkdir -p "$root/desktop-shots"
export QA_PROFILE
QA_PROFILE=$(mktemp -d "$root/density-$scenario-XXXXXX")
export XDG_SESSION_TYPE=x11 XDG_CURRENT_DESKTOP="$desktop"
export XDG_CONFIG_HOME="$QA_PROFILE/config" XDG_STATE_HOME="$QA_PROFILE/state" XDG_CACHE_HOME="$QA_PROFILE/cache"
mkdir -p "$XDG_CONFIG_HOME" "$XDG_STATE_HOME" "$XDG_CACHE_HOME"
unset WAYLAND_DISPLAY GDK_SCALE GDK_DPI_SCALE J2D_UISCALE _JAVA_OPTIONS JDK_JAVA_OPTIONS
export SKIKO_RENDER_API=SOFTWARE
export JAVA_TOOL_OPTIONS="-Duser.language=zh -Duser.country=CN -Duser.home=$QA_PROFILE"
if [[ "$scenario" == gnome-override ]]; then
    export JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dsun.java2d.uiScale=1"
fi
if [[ "$desktop" == KDE ]]; then
    printf '[KScreen]\nScaleFactor=%s\n' "$factor" > "$XDG_CONFIG_HOME/kdeglobals"
fi
unscaled=$((dpi * 1024))
if [[ "$scenario" == gnome-xft ]]; then unscaled=-1; fi
printf 'Gdk/WindowScalingFactor %s\nGdk/UnscaledDPI %s\nXft/DPI %s\n' \
    "$window" "$unscaled" "$((dpi * 1024 * window))" > "$QA_PROFILE/xsettings"
# xvfb-run 独占新显示器和认证文件，抓图不接触当前桌面。
xvfb-run -a -s '-screen 0 2560x1600x24 -nolisten tcp' bash -s -- \
    "$launcher" "$library" "$root/desktop-shots/$name" "$scenario" <<'RUN'
set -euo pipefail
xsettingsd -c "$QA_PROFILE/xsettings" >"$QA_PROFILE/settings.log" 2>&1 &
settings=$!
trap 'kill "$settings" 2>/dev/null || true' EXIT
for _ in {1..50}; do
    grep -q 'Took ownership of selection _XSETTINGS_S0' "$QA_PROFILE/settings.log" && break
    sleep 0.05
done
kill -0 "$settings"
grep -q 'Took ownership of selection _XSETTINGS_S0' "$QA_PROFILE/settings.log"
xdotool mousemove 1 1
"$1" "$2" >"$QA_PROFILE/symphony.log" 2>&1 &
player=$!
trap 'kill "$player" "$settings" 2>/dev/null || true' EXIT
wid=$(timeout 30 xdotool search --sync --onlyvisible --pid "$player" --all --name '^Symphony Desktop$')
sleep 2
xdotool getwindowgeometry "$wid"
if [[ "$4" == *-live ]]; then
    import -window "$wid" -strip "PNG24:$3-start.png"
    if [[ "$4" == kde-live ]]; then
        printf '[KScreen]\nScaleFactor=1.25\n' > "$QA_PROFILE/config/kdeglobals.new"
        mv "$QA_PROFILE/config/kdeglobals.new" "$QA_PROFILE/config/kdeglobals"
    else
        printf 'Gdk/WindowScalingFactor 1\nGdk/UnscaledDPI 122880\nXft/DPI 122880\n' > "$QA_PROFILE/xsettings"
        kill -HUP "$settings"
    fi
    sleep 1
    kill -0 "$settings"
    xdotool getwindowgeometry "$wid"
fi
import -window "$wid" -strip "PNG24:$3.png"
if [[ "$4" == kde150 || "$4" == gnome250 ]]; then
    # 依据当前窗口的实际大小点击排序按钮，保留应用弹出层。
    read -r x y w h < <(xdotool getwindowgeometry --shell "$wid" | awk -F= '/^(X|Y|WIDTH|HEIGHT)=/{printf "%s ", $2} END {print ""}')
    xdotool mousemove --window "$wid" "$((832 * w / 980))" "$((112 * h / 660))" click 1 mousemove 1 1
    sleep 0.7
    import -window root -crop "${w}x${h}+${x}+${y}" +repage -strip "PNG24:$3-sort.png"
fi
RUN
