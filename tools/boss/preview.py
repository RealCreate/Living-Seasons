#!/usr/bin/env python3
"""A quick look at a model without the game: python3 tools/boss/preview.py <name> <out.png> [turn] [tilt]"""
import json
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

A = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons"


def turn(x, y, z):
    cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


def quads(name):
    j = json.loads((A / f"creatures/{name}.json").read_text())
    skin = np.array(Image.open(A / f"textures/entity/boss/{name}.png").convert("RGBA")).astype(float)
    glow = np.array(Image.open(A / f"textures/entity/boss/{name}_glow.png").convert("RGBA")).astype(float)
    where, out = {}, []
    for p in j["parts"]:
        R0, t0 = where.get(p.get("parent"), (np.eye(3), np.zeros(3)))
        R, t = R0 @ turn(*p["turn"]), t0 + R0 @ np.array(p["at"], float)
        where[p["name"]] = (R, t)
        for b in p["boxes"]:
            f, (w, h, d), (u, v) = np.array(b["from"], float), b["size"], b["uv"]
            X, Y, Z = np.eye(3)
            m = "mirror" in b
            # west is the side of low x; the skin of the front runs from low to high x
            for fw, fh, fx, fy, o, du, dv, n in ((d, h, u, v + d, f + Z * d, -Z, Y, -X), (w, h, u + d, v + d, f, X, Y, -Z), (d, h, u + d + w, v + d, f + X * w, Z, Y, X),
                                                 (w, h, u + 2 * d + w, v + d, f + X * w + Z * d, -X, Y, Z), (w, d, u + d, v, f + Z * d, X, -Z, -Y), (w, d, u + d + w, v, f + Y * h, X, Z, Y)):
                if fw * fh == 0:
                    continue
                N = R @ n
                light = 0.62 + 0.38 * max(0, N @ np.array([0.35, -0.8, -0.5]) / 1.0)
                for yy in range(fh):
                    for xx in range(fw):
                        c = skin[fy + yy, fx + xx]
                        if c[3] < 26:
                            continue
                        g = glow[fy + yy, fx + xx]
                        col = np.clip(c[:3] * light + g[:3] * (g[3] / 255), 0, 255)
                        k = [o + du * (xx + i) + dv * (yy + e) for i, e in ((0, 0), (1, 0), (1, 1), (0, 1))]
                        out.append((np.array([R @ q + t for q in k]), col, N, min(w, h, d) == 0))
    return out


def draw(name, yaw, tilt, size=700):
    q = quads(name)
    V = turn(np.radians(tilt), 0, 0) @ turn(0, np.radians(yaw), 0)
    P = np.array([e[0] for e in q]) @ V.T
    N = np.array([e[2] for e in q]) @ V.T
    lo, hi = P[..., :2].reshape(-1, 2).min(0), P[..., :2].reshape(-1, 2).max(0)
    s = (size - 30) / max(hi - lo)
    img = Image.new("RGB", (size, size), (150, 170, 190))
    pen = ImageDraw.Draw(img)
    for i in np.argsort(-P[..., 2].mean(1)):
        if N[i][2] > 0.02 and not q[i][3]:
            continue
        pen.polygon([tuple((p[:2] - (lo + hi) / 2) * s + size / 2) for p in P[i]], fill=tuple(int(x) for x in q[i][1]))
    print(name, "x", P[..., 0].min().round(), P[..., 0].max().round(), "high", round((hi - lo)[1]))
    return img


if __name__ == "__main__":
    names = sys.argv[1].split(",")
    sheet = Image.new("RGB", (700 * 3, 700 * len(names)))
    for r, n in enumerate(names):
        for i, (yaw, tilt) in enumerate(((35, 10), (0, 0), (90, 5))):
            sheet.paste(draw(n, yaw, tilt), (700 * i, 700 * r))
    sheet.save(sys.argv[2])
