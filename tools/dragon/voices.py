#!/usr/bin/env python3
"""The voices of the wild dragons. voices.py <folder with recordings, named by Freesound id>
Each is made of real animals on top of each other: slowed down until they sound as large as a dragon, and with the echo of
open land. The recordings are those of tools/animals/game_sounds.py. Writes the .ogg files, their part of sounds.json and CREDITS.txt."""
import json
import re
import subprocess
import sys
from pathlib import Path

import numpy as np

RATE = 44100
RAW = Path(sys.argv[1])
ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "src/main/resources/assets/livingseasons"
# who: what: (loudness, how far it carries, echo, [one sound: [(recording, from, to, speed, gain, starts at)]])
VOICES = {
    # A trumpet from far up: swans, with the hiss of wind.
    "galewing": {
        "call": (.8, 64, .5, [[(223697, 1.5, 2.9, .55, 1, 0), (539299, 1.6, 3.1, .5, .18, 0)], [(223697, 6.1, 7.95, .6, 1, 0)], [(574430, 24.0, 24.7, .5, 1, 0), (574430, 35.1, 35.8, .55, .8, .9)]]),
        "cry": (.8, 32, .3, [[(223697, .22, 1.02, .75, 1, 0)], [(574430, 35.1, 35.8, .8, 1, 0)]]),
        "roar": (1, 72, .5, [[(223697, 1.5, 2.9, .42, 1, 0), (437933, 8.3, 10.0, .8, .5, 0), (539299, 8.2, 9.7, .45, .4, .1)]])},
    # The deep hoot of a giant owl, and its scream.
    "rimefeather": {
        "call": (.85, 64, .6, [[(479588, 2.6, 5.05, .6, 1, 0)], [(479588, 6.6, 9.0, .55, 1, 0)], [(181357, 23.6, 24.4, .45, 1, 0)]]),
        "cry": (.75, 32, .3, [[(101344, 23.6, 24.9, .6, 1, 0)], [(181357, 52.0, 52.6, .5, 1, 0)]]),
        "roar": (1, 72, .45, [[(101344, 8.7, 10.1, .5, 1, 0), (519599, 9, 11.0, .8, .6, 0)]])},
    # The growl of crocodiles under the roar of a bear.
    "ashmane": {
        "call": (.95, 64, .45, [[(437933, 8.3, 10.9, .7, 1, 0)], [(437933, 15.1, 18.2, .75, 1, 0), (104655, .35, 2.9, .6, .4, .2)], [(437933, 23.1, 25.6, .65, 1, 0)]]),
        "cry": (.9, 32, .25, [[(519599, 9.2, 10.4, .8, 1, 0)], [(437933, 25.7, 27.2, .95, 1, 0)]]),
        "roar": (1, 72, .5, [[(519599, 9, 11.6, .6, 1, 0), (437933, 8.3, 10.9, .55, .8, .05), (104655, 18.5, 21.1, .55, .5, .1)]])},
    # Half laugh, half bark: a kookaburra and the bark of a deer.
    "dunestrider": {
        "call": (.7, 64, .4, [[(61510, 3.0, 4.6, .6, 1, 0)], [(61510, 7.6, 9.0, .55, 1, 0)], [(203593, 11.5, 11.95, .6, 1, 0), (203593, 17.3, 17.85, .65, .9, .8)]]),
        "cry": (.75, 32, .25, [[(203593, 3.1, 3.6, .7, 1, 0)], [(203593, 8.0, 8.5, .75, 1, 0)]]),
        "roar": (.95, 72, .4, [[(61510, 10.2, 12.0, .42, 1, 0), (437933, 15.1, 17.0, .9, .6, 0), (539299, 14.5, 16.5, .6, .35, 0)]])},
    # A hill that hums: moose, an octave down.
    "mossback": {
        "call": (.9, 64, .5, [[(486554, .85, 2.1, .5, 1, 0)], [(486554, 2.65, 3.6, .45, 1, 0)], [(486554, 4.1, 5.5, .5, 1, 0)]]),
        "cry": (.85, 32, .3, [[(486554, 13.3, 14.1, .55, 1, 0)], [(486554, 6.45, 7.2, .6, 1, 0)]]),
        "roar": (1, 72, .5, [[(486554, .85, 2.1, .4, 1, 0), (437933, 23.1, 25.6, .6, .7, .1)]])},
    # The screech of a barn owl, slowed down to a breath, over soft hoots.
    "duskveil": {
        "call": (.75, 64, .6, [[(101344, 17.7, 19.0, .45, 1, 0), (479588, 2.6, 5.05, .8, .5, .5)], [(181357, 58.0, 58.6, .4, 1, 0), (181357, 40.4, 41.1, .45, .8, 1.3)], [(101344, 97.9, 99.2, .42, 1, 0)]]),
        "cry": (.7, 32, .3, [[(181357, 23.6, 24.4, .7, 1, 0)], [(181357, 40.4, 41.1, .65, 1, 0)]]),
        "roar": (1, 72, .5, [[(101344, 23.6, 24.9, .4, 1, 0), (539299, 8.2, 9.7, .5, .45, 0), (519596, 4.1, 5.0, .5, .6, .2)]])},
    # Snorts and grunts, with the rattle of quills: a stork that claps its bill.
    "quillcrest": {
        "call": (.85, 64, .35, [[(519596, .9, 1.8, .7, 1, 0), (269223, 5, 6.4, .8, .35, .3)], [(519596, 7.9, 8.7, .65, 1, 0)], [(269223, 8, 10.0, .7, .7, 0), (486554, 13.3, 14.1, .7, .8, .4)]]),
        "cry": (.8, 32, .2, [[(519596, 4.1, 5.0, .95, 1, 0)], [(486554, 6.45, 7.2, .85, 1, 0)]]),
        "roar": (1, 72, .4, [[(519599, 9, 11.0, .75, 1, 0), (269223, 5, 7.4, .9, .6, 0)]])},
    # Deep chirps and the hiss of something hot.
    "emberlash": {
        "call": (.85, 64, .4, [[(511430, 2.26, 3.04, .4, 1, 0), (539299, 1.7, 3.0, .6, .3, .4)], [(511430, 3.48, 4.08, .38, 1, 0)], [(437933, 25.7, 28.5, 1.1, 1, 0)]]),
        "cry": (.8, 32, .25, [[(511430, .68, 1.18, .5, 1, 0)], [(511430, 2.26, 3.04, .6, 1, 0)]]),
        "roar": (1, 72, .45, [[(437933, 15.1, 18.2, .9, 1, 0), (539299, 14.5, 16.5, .55, .7, 0), (511430, 3.48, 4.08, .35, .6, .2)]])},
    # Stone on stone: a stag and a seal, far down.
    "cragback": {
        "call": (.95, 64, .5, [[(104655, .35, 2.9, .5, 1, 0)], [(499564, .12, 1.2, .45, 1, 0)], [(104655, 6.7, 8.7, .45, 1, 0)]]),
        "cry": (.9, 32, .3, [[(499564, 2.0, 2.65, .5, 1, 0)], [(499564, 7.35, 8.0, .5, 1, 0)]]),
        "roar": (1, 72, .5, [[(104655, 18.5, 21.1, .45, 1, 0), (519599, 9, 11.6, .5, .7, .1)]])},
    # Two voices that answer each other: a heron and a goose.
    "twinreed": {
        "call": (.75, 64, .5, [[(65264, 1.05, 2.0, .6, 1, 0), (423346, 3.4, 4.9, .6, .8, 1.1)], [(423346, 5.5, 7.1, .55, 1, 0), (65264, 2.86, 3.7, .65, .8, 1.6)], [(65264, 3.9, 4.35, .55, 1, 0), (407490, 5.6, 6.7, .6, .8, .7)]]),
        "cry": (.75, 32, .3, [[(65264, 4.7, 5.2, .7, 1, 0), (407490, 5.6, 6.7, .8, .6, .2)], [(423346, 1.3, 2.5, .8, 1, 0)]]),
        "roar": (1, 72, .45, [[(65264, 1.05, 2.0, .42, 1, 0), (407490, 7.4, 8.9, .5, .9, .15), (437933, 8.3, 10.0, .8, .5, 0)]])},
}


def layer(i, a, b, speed):
    f = f"aresample={RATE},highpass=f=45:p=2,lowpass=f=9000,afftdn=nr=18:nt=w,asetrate={int(RATE * speed)},aresample={RATE}"
    lead = min(a, .4)
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(a - lead), "-to", str(b), "-i", str(RAW / str(i)), "-ac", "1", "-af", f, "-f", "f32le", "-"], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, np.float32).copy()[int(lead / speed * RATE):]
    x /= max(1e-6, np.percentile(np.abs(x), 99.9))
    n, m = min(int(.05 * RATE), len(x) // 5), min(int(.35 * RATE), len(x) // 3)
    x[:n] *= np.linspace(0, 1, n)
    x[-m:] *= np.linspace(1, 0, m) ** 1.5
    return x


def voice(layers, echo):
    parts = [(layer(i, a, b, speed) * gain, int(at * RATE)) for i, a, b, speed, gain, at in layers]
    tail = int(1.3 * RATE)
    x = np.zeros(max(len(p) + at for p, at in parts) + tail, np.float32)
    for p, at in parts:
        x[at:at + len(p)] += p
    t = np.arange(tail) / RATE
    room = np.random.default_rng(7).standard_normal(tail) * np.exp(-t * 4.2) * (t > .03)
    # Far walls give back the low parts.
    room = np.convolve(room, np.ones(24) / 24, "same")
    n = len(x) + tail
    wet = np.fft.irfft(np.fft.rfft(x, n) * np.fft.rfft(room, n), n)[:len(x)]
    x = x + wet / max(1e-6, np.abs(wet).max()) * np.abs(x).max() * echo * .5
    x[-tail // 3:] *= np.linspace(1, 0, tail // 3)
    return np.tanh(x / np.percentile(np.abs(x), 99.95) * 1.1) * .95


out, entries, lines = ASSETS / "sounds/wild_dragon", {}, {}
out.mkdir(parents=True, exist_ok=True)
for who, all_ in VOICES.items():
    for what, (loud, far, echo, sounds) in all_.items():
        files = []
        for k, layers in enumerate(sounds):
            file = f"{who}_{what}{k + 1}"
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "3", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact",
                str(out / f"{file}.ogg")], input=voice(layers, echo).astype(np.float32).tobytes(), check=True)
            files.append({"name": f"livingseasons:wild_dragon/{file}", "volume": loud, "attenuation_distance": far})
            for i, *_ in layers:
                lines.setdefault(i, set()).add(who)
        entries[f"wild_dragon.{who}.{what}"] = {"sounds": files, "subtitle": f"subtitles.livingseasons.wild_dragon.{who}.{what}"}
path = ASSETS / "sounds.json"
old = {k: v for k, v in json.loads(path.read_text()).items() if not k.startswith("wild_dragon.")}
path.write_text(json.dumps(old | entries, indent=2) + "\n")
known = {int(i): (a, b) for i, a, b in re.findall(r'(\d+): \("([^"]+)", "(CC[^"]+)"\)', (ROOT / "tools/animals/game_sounds.py").read_text())}
(out / "CREDITS.txt").write_text("The voices in this folder are made of recordings of real animals, shared on freesound.org. They were slowed down, mixed and given an echo (tools/dragon/voices.py).\n\n"
    + "".join(f"{' and '.join(sorted(lines[i]))}: recording {i} by {known[i][0]}, {known[i][1]}, https://freesound.org/s/{i}/\n" for i in sorted(lines))
    + "\nCC BY 4.0: https://creativecommons.org/licenses/by/4.0/\nCC0: https://creativecommons.org/publicdomain/zero/1.0/\n")
