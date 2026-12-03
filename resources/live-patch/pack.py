#!/usr/bin/env python3
"""Package data-only RPG resources for GitHub Releases."""
import argparse
import hashlib
import json
from pathlib import Path
import re

MESH_MIN = 20_000_000_000
PATCH_MAX = 70_000_000_000
PART_SIZE = 1_000_000_000
MANIFEST = "rpg-patch-manifest.json"


def pack(mesh, resources, destination, tag, sequence):
    if not re.fullmatch(r"rpg-data-[A-Za-z0-9][A-Za-z0-9._-]{0,70}", tag):
        raise ValueError("Use an rpg-data- release tag.")
    if not 1 <= sequence <= (1 << 53) - 1:
        raise ValueError("Sequence must be a positive, increasing integer.")
    inputs = {"mesh": mesh, "resources": resources}
    sizes = {name: path.stat().st_size for name, path in inputs.items()}
    total = sum(sizes.values())
    if sizes["mesh"] < MESH_MIN or not sizes["resources"] or total > PATCH_MAX:
        raise ValueError("Mesh must be at least 20 GB, resources must be nonempty, and combined input must be at most 70 GB.")
    destination.mkdir(parents=True, exist_ok=False)
    manifest = {"schema": 1, "tag": tag, "sequence": sequence,
                "total_bytes": total, "files": {}}
    for name, path in inputs.items():
        parts = []
        count = 0
        with path.open("rb") as source:
            while count < sizes[name]:
                filename = f"{name}-{len(parts):03d}.bin"
                length = min(PART_SIZE, sizes[name] - count)
                digest = hashlib.sha256()
                with (destination / filename).open("xb") as target:
                    remaining = length
                    while remaining:
                        data = source.read(min(remaining, 1024 * 1024))
                        if not data:
                            raise ValueError(f"{path} shrank while being read.")
                        target.write(data)
                        digest.update(data)
                        remaining -= len(data)
                parts.append({"name": filename, "bytes": length, "sha256": digest.hexdigest()})
                count += length
            if source.read(1):
                raise ValueError(f"{path} grew while being read.")
        manifest["files"][name] = {"bytes": count, "parts": parts}
    (destination / MANIFEST).write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--mesh", type=Path, required=True)
    parser.add_argument("--resources", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--tag", required=True)
    parser.add_argument("--sequence", type=int, required=True)
    args = parser.parse_args()
    pack(args.mesh, args.resources, args.out, args.tag, args.sequence)


if __name__ == "__main__":
    main()
