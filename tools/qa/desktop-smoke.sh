#!/usr/bin/env bash
set -euo pipefail

# 复用 Gradle 冒烟入口。每轮独占一个虚拟显示器、配置和证据目录，杜绝上一轮的完成标记。
cd "$(dirname "$0")/../.."
test -f .omo/qa/SymphonyQA/Dawn/01.flac || tools/qa/create-library.sh
evidence=$(mktemp -d "$PWD/.omo/qa/smoke-XXXXXX")
echo "证据目录 $evidence"
export SKIKO_RENDER_API=SOFTWARE XDG_CURRENT_DESKTOP=SymphonyQA XDG_SESSION_TYPE=x11
unset WAYLAND_DISPLAY GDK_SCALE GDK_DPI_SCALE J2D_UISCALE
xvfb-run -a -s '-screen 0 1280x900x24 -nolisten tcp' bash -s -- "$evidence" "$@" <<'RUN'
set -euo pipefail
evidence=$1
shift
./gradlew --console=plain :desktop:smokeUi -PuiSmokeDir="$PWD/.omo/qa/SymphonyQA" \
    -PuiSmokeEvidenceDir="$evidence" "$@" > "$evidence/gradle.log" 2>&1 &
gradle=$!
trap 'kill "$gradle" 2>/dev/null || true' EXIT

capture() {
    local name=$1 marker="$evidence/t5-$1.marker" window
    for _ in {1..1200}; do
        if [[ -s "$marker" ]]; then break; fi
        if ! kill -0 "$gradle" 2>/dev/null; then
            tail -30 "$evidence/gradle.log" >&2
            exit 1
        fi
        sleep 0.1
    done
    test -s "$marker"
    window=$(xdotool search --onlyvisible --name '^Symphony Desktop$')
    [[ "$window" =~ ^[0-9]+$ ]]
    import -window "$window" -strip "PNG24:$evidence/$name.png"
    test -s "$evidence/$name.png"
    touch "$evidence/t5-$name.done"
}

capture library
capture playing
# 等待后台检查点写入。仅凭 UI 进程成功退出，不能判断第一次点击有没有开始播放。
state="$evidence/state/symphony/session.properties"
for _ in {1..250}; do
    if [[ -s "$state" ]] && grep -Eq '^positionMs=[1-9][0-9]*$' "$state"; then break; fi
    sleep 0.1
done
grep -q '^index=0$' "$state"
grep -q '^queue[.]0=.*/Dawn/01[.]flac$' "$state"
test "$(grep -c '^queue[.][0-9]' "$state")" = 6
grep -E '^positionMs=[1-9][0-9]*$' "$state"
touch "$evidence/t5-exit.signal"
wait "$gradle"
trap - EXIT
tail -4 "$evidence/gradle.log"
RUN
