#!/usr/bin/env python3
"""Packs the boulder shapes that sea rocks are built from into one small file.

    build_boulders.py "<Huge Boulder Pack Redux - Dannypan.zip>"

The shapes are from Dannypan's boulder pack, CC BY 4.0 (see CREDITS.txt next to the output). Only the outline is kept, one bit per
block; SeaRocks.java picks the blocks. File: gzip of [count], then per boulder [size, number, width, height, length, bits],
where bits run over y, then z, then x.
"""
import gzip
import os
import re
import struct
import sys
import zipfile

SIZES = (20, 30, 40)
OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "data", "livingseasons", "boulders", "shapes.bin.gz")

class Nbt:
    def __init__(self, data):
        self.data, self.at = data, 0

    def number(self, code):
        value = struct.unpack_from(">" + code, self.data, self.at)[0]
        self.at += struct.calcsize(code)
        return value

    def take(self, n):
        self.at += n
        return self.data[self.at - n:self.at]

    def text(self):
        return self.take(self.number("H")).decode("utf-8", "replace")

    def value(self, kind):
        if kind <= 6:
            return self.number(" bhiqfd"[kind])
        if kind == 7:
            return self.take(self.number("i"))
        if kind == 8:
            return self.text()
        if kind == 9:
            inner = self.number("b")
            return [self.value(inner) for _ in range(self.number("i"))]
        if kind == 10:
            out = {}
            while (inner := self.number("b")) != 0:
                name = self.text()
                out[name] = self.value(inner)
            return out
        return [self.number("i" if kind == 11 else "q") for _ in range(self.number("i"))]

def shape(data):
    nbt = Nbt(gzip.decompress(data))
    kind = nbt.number("b")
    nbt.text()
    root = nbt.value(kind)
    root = root.get("Schematic", root)
    blocks = root.get("Blocks", root)
    air = {i for name, i in blocks["Palette"].items() if name == "minecraft:air"}
    full, value, shift = [], 0, 0
    for byte in blocks.get("Data") or blocks.get("BlockData"):
        value |= (byte & 127) << shift
        shift += 7
        if byte < 128:
            full.append(value not in air)
            value = shift = 0
    return root["Width"], root["Height"], root["Length"], full

def main():
    found = []
    with zipfile.ZipFile(sys.argv[1]) as z:
        for name in z.namelist():
            m = re.search(r"/Schematic/Stone/Undecorated/stone_size_(\d+)_boulder_(\d+)\.schem$", name)
            if m and int(m[1]) in SIZES:
                found.append((int(m[1]), int(m[2]), shape(z.read(name))))
    out = bytearray([len(found)])
    for size, number, (w, h, l, full) in sorted(found):
        out += bytes([size, number, w, h, l])
        bits = bytearray((len(full) + 7) // 8)
        for i, solid in enumerate(full):
            if solid:
                bits[i >> 3] |= 1 << (i & 7)
        out += bits
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, "wb") as f:
        f.write(gzip.compress(bytes(out), 9, mtime=0))
    print(f"{len(found)} boulders, {os.path.getsize(OUT)} bytes")

if __name__ == "__main__":
    main()
