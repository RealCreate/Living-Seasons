#!/usr/bin/env python3
"""Draws the gates of village walls, a grate of beams and one of iron, and writes their models. Run it from anywhere."""
import json
from pathlib import Path

from PIL import Image

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons"
LOOKS = {
    "village_gate": (((150, 108, 64), (128, 90, 52), (102, 70, 40), (74, 50, 28)), (112, 116, 124), (66, 70, 78)),
    "village_portcullis": (((132, 138, 148), (104, 110, 120), (78, 83, 93), (54, 58, 67)), (170, 176, 186), (40, 43, 51)),
}


def write(path, what):
    path = ASSETS / (path + ".json")
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(what, indent="\t") + "\n")


def sheet(name):
    """Left half: a beam standing up. Right half: one lying across. The middle rows of both carry a nail."""
    tones, nail, dark = LOOKS[name]
    im = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            a, b = (x % 8, y) if x < 8 else (y % 8, x)
            k = (a * 5 + b * 3 + a * b) % 11
            c = tones[0] if a % 4 == 0 else tones[3] if a % 4 == 3 else tones[2] if k == 0 else tones[0] if k == 5 else tones[1]
            im.putpixel((x, y), (*c, 255))
    for x, y in ((1, 7), (5, 7), (9, 1), (13, 1), (9, 5), (13, 5)):
        im.putpixel((x, y), (*nail, 255))
        im.putpixel((x + 1, y), (*nail, 255))
        im.putpixel((x, y + 1), (*dark, 255))
        im.putpixel((x + 1, y + 1), (*dark, 255))
    path = ASSETS / "textures/block" / (name + ".png")
    im.save(path)


def bar(a, b, uv):
    return {"from": a, "to": b, "faces": {s: {"texture": "#all", "uv": uv} for s in ("north", "south", "east", "west", "up", "down")}}


def models(name, thick):
    lo, hi = 8 - thick / 2, 8 + thick / 2

    def shape(bottom):
        out = []
        for x in (2, 10):
            w = 4 if thick == 4 else 3
            out.append(bar([x, bottom, lo], [x + w, 16, hi], [0, 0, 4, 16 - bottom]))
            if bottom:
                # The points at the lower end.
                out.append(bar([x + 1, bottom - 3, 8 - 0.8], [x + w - 1, bottom, 8 + 0.8], [1, 0, 3, 3]))
        y = 11 if bottom else 5
        out.append(bar([0, y, lo + 0.5], [16, y + 3, hi - 0.5], [8, 0, 16, 3]))
        return out

    base = {"parent": "block/block", "textures": {"all": "livingseasons:block/" + name, "particle": "livingseasons:block/" + name}}
    write("models/block/" + name, {**base, "elements": shape(0)})
    write("models/block/" + name + "_up", {**base, "elements": shape(10)})
    write("models/block/" + name + "_gone", {"textures": {"particle": "livingseasons:block/" + name}})
    variants = {}
    for axis, turn in (("x", {}), ("z", {"y": 90})):
        for is_open in ("false", "true"):
            for top in ("false", "true"):
                model = name + ("" if is_open == "false" else "_up" if top == "true" else "_gone")
                variants[f"axis={axis},open={is_open},top={top}"] = {"model": "livingseasons:block/" + model, **turn}
    write("blockstates/" + name, {"variants": variants})


for name in LOOKS:
    sheet(name)
    models(name, 4 if name == "village_gate" else 3)
