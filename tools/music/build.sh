#!/bin/sh
# Records all music of the mod into the sounds folder. Needs ffmpeg, fluidsynth and musescore-general-soundfont-lossless (apt), and numpy scipy soundfile pyfluidsynth (pip).
# ./build.sh records everything, ./build.sh battle thorn_stag or ./build.sh calm forest_2 only one song.
T=$(cd "$(dirname "$0")" && pwd); export T OUT="$T/../../src/main/resources/assets/livingseasons/sounds/music" PYTHONDONTWRITEBYTECODE=1; mkdir -p "$OUT" /tmp/m
one() { case $1 in battle) python3 "$T/battle.py" $2 "$OUT/battle_$2.ogg";; calm) python3 "$T/calm.py" $2 "$OUT/$2.ogg";; songs) python3 "$T/songs.py" $2;; esac; }
if [ $# -ge 2 ]; then one "$1" "$2"; exit; fi
{ for n in $(python3 "$T/battle.py"); do echo battle $n; done; for n in $(python3 "$T/calm.py"); do echo calm $n; done; for n in theme village forest snow desert jungle story victory; do echo songs $n; done; } | xargs -P4 -L1 "$0"
