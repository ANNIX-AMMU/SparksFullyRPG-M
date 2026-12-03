# RPG live resource patches

Use this packer for data-only resources. A patch contains one mesh payload
of at least 20 GB and one nonempty resource payload. Together they can use
up to 70 GB (decimal). The manifest records their actual combined size. The packer writes chunks of up to 1 GB and records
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
public release and fetches assets by tag. When the release manifest returns
HTTP 404, Android 0.2.6 and later use the GitHub-hosted starter pack in
`starter/v1`. The starter channel is limited to 1 MiB and cannot replace
an installed production patch. The production size rules still apply to
GitHub Releases. The receiver checks free space,
streams and verifies each chunk, and reuses verified chunks after interruption.
The active manifest changes only after all expected chunks verify. Release
authenticity relies on HTTPS and the RPG repository's release publishing access.
The previous patch remains on disk, so a second patch can require about 140 GB
in total at the maximum patch size. Android's Clear storage action removes installed and staged patches.

## Render meshes in installed patches

Build a mesh pack before running the release packer:

```sh
python3 resources/live-patch/mesh_pack.py \
  --scene 'Ruined kiln=/path/to/kiln.json' \
  --bulk /path/to/large-mesh-assets.bin --out /path/to/mesh.pack
```

The pack begins with a 4 KiB catalog followed by raw indexed Womp mesh JSON
records and optional bulk data. Each renderable scene record is capped at
512 KiB and can cross a release-chunk boundary. Vertices contain XYZ position,
XYZ normal and UV. The game reads only the named scene record, draws it over
the built-in environment, and releases its GPU buffers when changing scenes.
Missing or invalid records leave the built-in scene visible. Trailing bulk bytes have no renderer.

### Ember Road starter meshes

The `meshes/` directory contains seven original low-poly scene props. Build a
small pack from the complete set by running this from the repository root:

```sh
assets=resources/live-patch/meshes
python3 resources/live-patch/mesh_pack.py \
  --scene "Lantern Post=$assets/lantern-post.json" \
  --scene "Fork in the road=$assets/fork-marker.json" \
  --scene "Cinder hound=$assets/hound-bridge-totem.json" \
  --scene "Ruined kiln=$assets/kiln-brazier.json" \
  --scene "Kiln warden=$assets/warden-pillars.json" \
  --scene "The ember fades=$assets/fallen-ember.json" \
  --scene "Beacon restored=$assets/restored-beacon.json" \
  --out ember-road.mesh.pack
```

Add your production bulk assets with `--bulk` and pass the resulting mesh pack
alongside your resource payload to `pack.py` when preparing a release up to 70 GB.

### Textures and the separate resource payload

`ember-road.resources.pack` contains seven custom textures. Android ships this
small pack as a fallback and uses the installed release pack when a matching
scene texture is available. The RPG reads one record by byte range and uploads
it as RGBA pixels. It applies the texture to a scene surface and to the optional
patch mesh.

Regenerate the starter pack, or append real bulk resources for a production
build:

```sh
python3 resources/live-patch/resource_pack.py --out /path/to/resources.pack
# Supply --bulk /path/to/extra-assets.bin to append a production resource file.
```

Pass `resources.pack` to the release packer's `--resources` argument. The
production size rules for the paired mesh and resource payload still apply.
