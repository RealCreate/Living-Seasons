#!/usr/bin/env python3
"""Makes the pictures of the elder dragon's breath: racing fire that repeats on both sides, a star and a ring of light.

Run from anywhere: python3 tools/dragon/build_beam.py
Needs Pillow and numpy. They are only light and dark, on black: the game adds them to what is behind, in the color of the
fire (ElderBeam.java). In steps and large pixels, like everything else in the game.
"""
from pathlib import Path

import numpy as np
from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/livingseasons/textures/entity/dragon"


def noise(rng, wide, high, size):
    """Smooth noise that repeats, with so many hills across and down."""
    grid = rng.random((high, wide))
    y, x = np.meshgrid((np.arange(size) + 0.5) / size * high, (np.arange(size) + 0.5) / size * wide, indexing="ij")
    iy, ix = np.floor(y).astype(int), np.floor(x).astype(int)
    fy, fx = (f * f * (3 - 2 * f) for f in (y - iy, x - ix))
    at = lambda dy, dx: grid[(iy + dy) % high, (ix + dx) % wide]
    return (at(0, 0) * (1 - fx) + at(0, 1) * fx) * (1 - fy) + (at(1, 0) * (1 - fx) + at(1, 1) * fx) * fy


def save(name, light, steps=8):
    light = np.round(np.clip(light, 0, 1) * steps) / steps
    v = np.round(255 * light).astype(np.uint8)
    Image.fromarray(np.dstack([v, v, v, np.where(v > 0, 255, 0).astype(np.uint8)])).save(OUT / f"beam_{name}.png")


def coat(light, steps=6):
    """The same fire as color that covers: clear between the tongues."""
    light = np.round(np.clip(light * 1.5, 0, 1) * steps) / steps
    v = np.round(255 * (0.45 + 0.55 * light)).astype(np.uint8)
    a = np.round(235 * np.clip(light * 1.3, 0, 1)).astype(np.uint8)
    Image.fromarray(np.dstack([v, v, v, a])).save(OUT / "beam_coat.png")


def fire(size=64):
    """Long tongues along the beam, which is down in the picture."""
    rng = np.random.default_rng(7)
    a = noise(rng, 8, 2, size) * 0.5 + noise(rng, 16, 5, size) * 0.32 + noise(rng, 32, 11, size) * 0.18
    ridge = 1 - np.abs(noise(rng, 7, 3, size) - 0.5) * 2
    return np.clip((a - 0.36) * 2.1, 0, 1) * 0.65 + np.clip((ridge - 0.8) * 5, 0, 1) * 0.45


def middle(size):
    y, x = np.meshgrid((np.arange(size) + 0.5) / size * 2 - 1, (np.arange(size) + 0.5) / size * 2 - 1, indexing="ij")
    return np.hypot(x, y), np.arctan2(y, x)


def star(size=64):
    r, a = middle(size)
    glow = np.clip(1 - r, 0, 1) ** 2.6
    rays = np.zeros_like(r)
    for n, long, thin in ((4, 1.0, 26), (4, 0.72, 34), (7, 0.55, 30)):
        turn = {26: 0, 34: np.pi / 4, 30: 0.3}[thin]
        rays = np.maximum(rays, np.abs(np.cos((a + turn) * n / 2)) ** (thin * (0.4 + 3 * r)) * np.clip(1 - r / long, 0, 1))
    return np.clip(glow * 1.25 + rays * 0.9, 0, 1) * (r < 1)


def ring(size=64):
    r, a = middle(size)
    rng = np.random.default_rng(3)
    ragged = 0.03 * np.sin(a * 9 + 1) + 0.02 * np.sin(a * 23)
    far = r - 0.86 - ragged
    # Sharp outside, and fading inwards.
    return np.where(far > 0, np.clip(1 - far / 0.06, 0, 1), np.clip(1 + far / 0.34, 0, 1) ** 2.4) * (r < 1)


if __name__ == "__main__":
    save("fire", fire())
    coat(fire())
    save("star", star(), 12)
    save("ring", ring(), 10)
