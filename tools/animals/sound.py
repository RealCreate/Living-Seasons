#!/usr/bin/env python3
"""Cuts real recordings for the film. sound.py <folder with recordings, named by Freesound id> <out.wav per scene folder>"""
import subprocess
import sys
from pathlib import Path

import numpy as np

RATE = 48000
RAW, OUT = Path(sys.argv[1]), Path(sys.argv[2])
# Who recorded what. CC0 needs no credit but gets one, CC BY needs it.
CREDITS = {104655: ("dobroide", "CC BY 4.0"), 269223: ("dobroide", "CC BY 4.0"), 611453: ("Synge101", "CC0"), 519596: ("Nivatius", "CC0"), 519599: ("Nivatius", "CC0"),
    164882: ("timsc", "CC0"), 570988: ("TRP", "CC0"), 528191: ("fthgurdy", "CC0"), 528177: ("fthgurdy", "CC0"), 570301: ("ffdown", "CC0"), 517482: ("Artemis_R_Swann", "CC0"),
    372219: ("BeeProductive", "CC0"), 407490: ("mike_stranks", "CC0"), 101344: ("raoul_slayer", "CC0"), 513557: ("spurioustransients", "CC0"), 546479: ("invertedturtle", "CC0")}
# scene: (length, [(at, recording, from, to, low cut, high cut, loudness, speed)])
CHORUS = (0, 611453, 36, 50, 1300, 11000, .16, 1)
SCENES = {
    "deer_walk": (4.5, [(0, 611453, 36, 41, 1300, 11000, .3, 1)]),
    "deer_roar": (4, [(0, 611453, 44, 48.5, 1300, 11000, .08, 1), (1.0, 104655, .35, 2.5, 90, 5000, .8, 1)]),
    "deer_run": (3.2, [(0, 372219, 9, 12.5, 1900, 11000, .1, 1)]),
    "bear_walk": (3.5, [CHORUS, (.5, 519596, .9, 1.8, 70, 7000, .45, .95), (1.9, 519596, 4.1, 5.0, 60, 7000, .6, 1)]),
    "bear_rise": (5.2, [CHORUS, (.6, 519596, 7.9, 8.7, 60, 7000, .5, 1), (1.7, 519599, 9, 11.6, 50, 7000, .75, 1), (4.5, 519596, 4.1, 4.9, 60, 7000, .4, .9)]),
    "bear_sleep": (3.2, [(.2, 519596, .9, 1.75, 60, 3000, .3, .6), (1.8, 519596, 7.9, 8.6, 50, 2500, .3, .6)]),
    "squirrel": (4.5, [CHORUS, (.35, 164882, .9, 2.0, 1500, 11000, .3, 1), (2.3, 570988, 1, 3.2, 2500, 11500, .35, 1)]),
    "hedgehog": (5.4, [CHORUS, (0, 528191, .3, 2.3, 700, 11000, .3, 1), (2.15, 528177, .55, 1.75, 500, 11000, .45, 1), (4.7, 570301, 3.9, 4.6, 1500, 11000, .3, 1)]),
    "robin": (4.6, [(.95, 517482, .5, 2.0, 2500, 11500, .3, 1), (2.3, 372219, 3.2, 5.0, 1900, 11500, .55, 1)]),
    "geese": (4, [(0, 407490, 8, 12, 350, 9000, .6, 1)]),
    "stork": (5.2, [(0, 611453, 5, 10.2, 1500, 11000, .08, 1), (2.45, 269223, 5, 7.4, 450, 10000, .6, 1)]),
    "owl": (5, [(.8, 101344, 8.5, 9.8, 700, 11500, .5, 1)]),
    "cow": (8, [CHORUS, (.5, 513557, .02, 1.6, 90, 6000, .7, 1), (5.8, 546479, 0, 1.0, 90, 5000, .4, 1)]),
}


def cut(i, a, b, low, high, speed):
    f = f"highpass=f={low}:p=2,highpass=f={low}:p=2,lowpass=f={high},afftdn=nr=14:nt=w"
    if speed != 1:
        f += f",asetrate={int(RATE * speed)},aresample={RATE}"
    raw = subprocess.run(["ffmpeg", "-v", "error", "-ss", str(a), "-to", str(b), "-i", str(RAW / str(i)), "-ac", "1", "-ar", str(RATE), "-af", f"aresample={RATE}," + f, "-f", "f32le", "-"], capture_output=True, check=True).stdout
    x = np.frombuffer(raw, np.float32).copy()
    x /= max(1e-6, np.percentile(np.abs(x), 99.95))
    n = min(int(.06 * RATE), len(x) // 4)
    x[:n] *= np.linspace(0, 1, n)
    m = min(int(.25 * RATE), len(x) // 3)
    x[-m:] *= np.linspace(1, 0, m) ** 1.5
    return np.clip(x, -1.2, 1.2)


OUT.mkdir(parents=True, exist_ok=True)
for name, (length, clips) in SCENES.items():
    mix = np.zeros(round(length * RATE), np.float32)
    for at, i, a, b, low, high, loud, speed in clips:
        x, s = cut(i, a, min(b, a + (length - at) * speed), low, high, speed) * loud, round(at * RATE)
        x = x[:len(mix) - s]
        mix[s:s + len(x)] += x
    mix = np.tanh(mix * 1.05) * .9
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", "-", str(OUT / f"{name}.wav")], input=mix.tobytes(), check=True)
