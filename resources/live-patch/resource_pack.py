#!/usr/bin/env python3
"""Build a seekable resource pack with original Ember Road textures."""
import argparse
import base64
import json
import math
from pathlib import Path
import shutil

HEADER = 4096
SIZE = 16
SURFACES = {
    "Lantern Post": ("planks", [(87, 52, 33), (163, 102, 55), (216, 162, 83)]),
    "Fork in the road": ("leaves", [(70, 91, 44), (112, 130, 65), (167, 143, 81)]),
    "Cinder hound": ("fractures", [(74, 44, 41), (137, 72, 48), (240, 130, 61)]),
    "Ruined kiln": ("brick", [(81, 56, 51), (137, 84, 67), (183, 126, 99)]),
    "Kiln warden": ("plates", [(63, 65, 73), (117, 120, 127), (196, 171, 124)]),
    "The ember fades": ("fractures", [(46, 45, 54), (77, 70, 77), (152, 92, 69)]),
    "Beacon restored": ("rays", [(100, 58, 40), (192, 116, 57), (246, 190, 103)]),
}


def surface_pixel(kind, x, y):
    if kind == "planks":
        return 0 if y % 5 == 0 else 2 if (x + y // 5 * 3) % 9 == 0 else 1
    if kind == "leaves":
        return 2 if (x - 2*y) % 9 == 0 else (x//3 + y//2) % 2
    if kind == "fractures":
        return 2 if (x + 3*y + y//3) % 11 == 0 else (x//4 + y//3) % 2
    if kind == "brick":
        return 0 if y % 4 == 0 or (x + 3*(y//4)) % 8 == 0 else 2 if y % 4 == 1 else 1
    if kind == "plates":
        return 0 if x % 8 == 0 or y % 8 == 0 else 2 if x % 8 == y % 8 == 2 else 1
    distance = math.hypot(x - 7.5, y - 7.5)
    return 2 if distance < 4.5 else 1 if distance < 7 or (x+y) % 5 == 0 else 0


def texture(kind, palette):
    pixels = bytearray()
    for y in range(SIZE):
        for x in range(SIZE):
            color = palette[surface_pixel(kind, x, y)]
            noise = (x*17 + y*13 + x*y*3) % 15 - 7
            pixels.extend(max(0, min(255, value + noise)) for value in color)
            pixels.append(255)
    return json.dumps({"width": SIZE, "height": SIZE,
                       "rgba": base64.b64encode(pixels).decode("ascii")},
                      separators=(",", ":")).encode("ascii")


def build(output, bulk):
    records = {name: texture(kind, colors) for name, (kind, colors) in SURFACES.items()}
    offset = HEADER
    index = {}
    for name, record in records.items():
        index[name] = {"offset": offset, "bytes": len(record)}
        offset += len(record)
    header = (json.dumps({"format": "WOMP-TEXTURE-1", "scenes": index}) + "\n").encode("ascii")
    with output.open("xb") as target:
        target.write(header.ljust(HEADER, b" "))
        for record in records.values():
            target.write(record)
        for path in bulk:
            with path.open("rb") as source:
                shutil.copyfileobj(source, target, 1024 * 1024)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--bulk", action="append", type=Path, default=[])
    args = parser.parse_args()
    build(args.out, args.bulk)
