#!/usr/bin/env python3
"""Makes the calls of the Harvestwing and its flock out of real turkeys: recordings of Jarred Gibb on Freesound (CC0), numbers below.
build_voice.py <folder with the recordings, named by number>. Needs ffmpeg."""
import json
import subprocess
import sys
from pathlib import Path

A = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons"
OUT = A / "sounds/entity"
OUT.mkdir(parents=True, exist_ok=True)
raw = Path(sys.argv[1])
TRIM = "aformat=channel_layouts=mono,aresample=44100,highpass=120,silenceremove=start_periods=1:start_threshold=-42dB"
END = "loudnorm=I=-15:TP=-1.5:LRA=11,aresample=44100"
sounds = json.loads((A / "sounds.json").read_text())


def make(name, graph, inputs):
    args = [x for i in inputs for x in ("-i", str(raw / str(i)))]
    subprocess.run(["ffmpeg", "-v", "error", "-y", *args, "-filter_complex", graph, "-map", "[o]", "-ac", "1", "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", str(OUT / f"{name}.ogg")], check=True)


# The young ones as they are.
for n, i in enumerate((233120, 233121, 233123, 233126), 1):
    make(f"young_turkey_{n}", f"[0]{TRIM},{END}[o]", [i])
# The great one: slowed down to the size of a house, with a second voice an octave lower under it, and the woods answering.
for n, i in enumerate((233120, 233123, 233126), 1):
    make(f"harvestwing_{n}", f"[0]{TRIM},asplit[a][b];[a]asetrate=44100*.56,aresample=44100[a1];[b]asetrate=44100*.56,aresample=44100,rubberband=pitch=.5,lowpass=1500,volume=1.6[b1];"
         f"[a1][b1]amix=2:normalize=0,bass=g=5:f=140,apad=pad_dur=1.4,aecho=.9:.5:90|170|310|520:.35|.28|.2|.13,afade=t=out:st=2.4:d=0.8,atrim=0:3.2,{END}[o]", [i])
for key, name, n in (("entity.harvestwing.gobble", "harvestwing", 3), ("entity.young_turkey.gobble", "young_turkey", 4)):
    sounds[key] = {"sounds": [f"livingseasons:entity/{name}_{i + 1}" for i in range(n)], "subtitle": f"subtitles.livingseasons.{key}"}
(A / "sounds.json").write_text(json.dumps(dict(sorted(sounds.items())), indent=2) + "\n")
