# RPG live resource patches

Use this packer for data-only resources. A patch contains one mesh payload
of at least 20 GB and one other resource payload. The two inputs must total
exactly 70 GB (decimal). The packer writes chunks of up to 1 GB and records
their SHA-256 hashes.

```sh
python3 resources/live-patch/pack.py --mesh /path/to/mesh.pack \
  --resources /path/to/resources.pack --out /path/to/patch-output \
  --tag rpg-data-001 --sequence 1
```

On a host with the source data and enough free disk space, publish the
output with the GitHub CLI. Use an increasing sequence and a new tag for
each immutable resource build. Create the release as a draft, upload every
chunk, then publish it as latest.

```sh
repo=ANNIX-AMMU/SparksFullyRPG-M
tag=rpg-data-001
output=/path/to/patch-output
gh release create "$tag" --repo "$repo" --draft --title "RPG resource patch 001"
gh release upload "$tag" --repo "$repo" "$output"/{mesh-*,resources-*}.bin "$output/rpg-patch-manifest.json"
gh release edit "$tag" --repo "$repo" --draft=false --latest
```

The Android **Resource updates** button reads the manifest from the latest
public release and fetches assets by tag. The receiver checks free space,
streams and verifies each chunk, and reuses verified chunks after interruption.
The active manifest changes only after all expected chunks verify. Release
authenticity relies on HTTPS and the RPG repository's release publishing access.
The previous patch remains on disk, so a second patch can require about 140 GB
in total. Android's Clear storage action removes installed and staged patches.

The payload files are opaque resources. The current RPG renderer still loads
its built-in scenes. A mesh-pack format and streaming asset loader are needed
before these downloaded resources can appear in a scene.
