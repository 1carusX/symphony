#!/usr/bin/env bash
set -euo pipefail

# 在隔离的目录中合成静音测试音乐。封面取自项目已有资源。
cd "$(dirname "$0")/../.."
library=.omo/qa/SymphonyQA
mkdir -p "$library"/{Dawn,Dusk}
touch "$library/.nomedia"

track() {
    local song="$1" title="$2" artist="$3" album="$4" genre="$5" cover="$6" lyrics="$7"
    local -a args=(-f lavfi -i anullsrc=r=44100:cl=stereo)
    if [[ -n "$cover" ]]; then
        args+=(-i "media/$cover.png" -map 0:a -map 1:v -c:v copy -disposition:v attached_pic)
    fi
    ffmpeg -nostdin -hide_banner -loglevel error -y "${args[@]}" -t 120 -c:a flac \
        -metadata title="$title" -metadata artist="$artist" -metadata album_artist="$artist" \
        -metadata album="$album" -metadata genre="$genre" -metadata date=2026 \
        -metadata lyrics="$lyrics" "$library/$song.flac"
}

track Dawn/01 Afterglow 'River Archive' 'Field Notes' Ambient icon-opaque 'Embedded fallback'
track Dawn/02 Bluehour 'River Archive' 'Field Notes' Ambient icon-opaque $'[00:00.00]A blue window\n[00:05.25]A distant train\n[00:12.50]A new day'
track Dawn/03 Cascade 'River Archive' 'Field Notes' Ambient icon-opaque ''
track Dusk/04 Drift 'Daylight Studio' 'Northern Lights' Jazz icon-gray-light $'One slow turn\nAcross the sky'
track Dusk/05 Echoes 'Daylight Studio' 'Northern Lights' Jazz icon-gray-light ''
track Dusk/06 Fireflies 'Night Walk' 'Small Hours' Acoustic '' ''

cat > "$library/Dawn/01.lrc" <<'LRC'
[00:00.00]灯影落在河岸
[00:05.50]晚风翻过第一页
[00:12.00]一列火车穿过原野
[00:21.00]河面映着夜空
[00:35.00]雨声落在木桥上
[00:52.00]灯火渐远
[01:09.00]沿着小路回家
[01:28.00]月亮在树梢停留
[01:46.00]天边露出微光
LRC
printf '#EXTM3U\nDawn/01.flac\nDusk/04.flac\n' > "$library/Evening.m3u"
printf '%s\n' "$library"
