#!/usr/bin/env python3
"""Create a seekable mesh payload from scene JSON and optional bulk assets."""
import argparse
import json
from pathlib import Path
import shutil

HEADER = 4096
LIMIT = 512 * 1024
SCENES = ("Lantern Post", "Fork in the road", "Cinder hound", "Ruined kiln",
          "Kiln warden", "The ember fades", "Beacon restored")


def build(scenes, bulk, output):
    entries, models = {}, []
    offset = HEADER
    for name, path in scenes:
        if name not in SCENES or name in entries:
            raise ValueError(f"Unknown or duplicate scene: {name}")
        with path.open("rb") as stream:
            model = stream.read(LIMIT + 1)
        if not 0 < len(model) <= LIMIT:
            raise ValueError("Each renderable scene mesh must fit in 512 KiB.")
        mesh = json.loads(model)
        vertices, indices = mesh["vertices"], mesh["indices"]
        if not vertices or len(vertices) % 8 or not indices or len(indices) % 3:
            raise ValueError("Mesh requires interleaved XYZ, normal XYZ, UV and triangle indices.")
        if any(type(i) is not int or i < 0 or i >= min(65536, len(vertices) // 8) for i in indices):
            raise ValueError("Mesh indices exceed the vertex range.")
        entries[name] = {"offset": offset, "bytes": len(model)}
        models.append(model)
        offset += len(model)
    if not models:
        raise ValueError("Supply at least one scene mesh.")
    header = (json.dumps({"format": "WOMP-MESH-1", "scenes": entries}) + "\n").encode("utf-8")
    if len(header) > HEADER:
        raise ValueError("Mesh catalog exceeds the fixed header.")
    with output.open("xb") as target:
        target.write(header.ljust(HEADER, b" "))
        for model in models:
            target.write(model)
        for path in bulk:
            with path.open("rb") as source:
                shutil.copyfileobj(source, target, 1024 * 1024)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--scene", action="append", metavar="NAME=FILE", required=True)
    parser.add_argument("--bulk", action="append", type=Path, default=[])
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    build([(name, Path(path)) for name, _, path in
           (entry.partition("=") for entry in args.scene)], args.bulk, args.out)
