"""Read saved block IDs and tile markers at every missing chest position in a generator probe log."""

import argparse
from collections import Counter, defaultdict
import gzip
from pathlib import Path
import re
import struct
import zlib

from audit_saved_chests import read_nbt


def read_chunk(region, chunk_x, chunk_z):
    filename = region / f"r.{chunk_x >> 5}.{chunk_z >> 5}.mca"
    with filename.open("rb") as stream:
        stream.seek(4 * ((chunk_x & 31) + 32 * (chunk_z & 31)))
        offset = int.from_bytes(stream.read(3), "big") * 4096
        if not offset:
            raise ValueError(f"Missing saved chunk {chunk_x},{chunk_z}")
        stream.seek(offset)
        length, codec = struct.unpack(">IB", stream.read(5))
        payload = {1: gzip.decompress, 2: zlib.decompress}[codec](stream.read(length - 1))
        return read_nbt(payload, keep_arrays=True)["Level"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("world", type=Path)
    parser.add_argument("log", type=Path)
    args = parser.parse_args()
    matches = re.findall(r"PACK MISSING (\S+) original chest at BlockPos\{x=(-?\d+), y=(\d+), z=(-?\d+)\}",
                         args.log.read_text(encoding="utf-8"))
    if not matches:
        parser.error("No missing positions in input log")
    requested = defaultdict(set)
    for label, x, y, z in matches:
        x, y, z = int(x), int(y), int(z)
        requested[x >> 4, z >> 4].add((label, x, y, z))
    level = read_nbt(gzip.decompress((args.world / "level.dat").read_bytes()))
    blocks = {item["V"]: item["K"] for item in level["FML"]["Registries"]["minecraft:blocks"]["ids"]}
    counts = Counter()
    for (cx, cz), positions in sorted(requested.items()):
        chunk = read_chunk(args.world / "region", cx, cz)
        sections = {s["Y"]: s for s in chunk["Sections"]}
        tiles = {(t["x"], t["y"], t["z"]): t for t in chunk["TileEntities"]}
        for label, x, y, z in sorted(positions):
            section = sections.get(y >> 4)
            index = ((y & 15) << 8) | ((z & 15) << 4) | (x & 15)
            block_id = section["Blocks"][index] if section else 0
            if section and "Add" in section:
                block_id |= ((section["Add"][index // 2] >> (4 * (index % 2))) & 15) << 8
            tile = tiles.get((x, y, z), {})
            state = ("managed" if "lootr4rlcraft:container" in tile.get("ForgeData", {}) else
                     "native-loot" if tile.get("LootTable") or tile.get("Items") else
                     "other-tile" if tile else "no-tile")
            name = blocks[block_id]
            counts[label, name, state] += 1
            print(f"{label} ({x}, {y}, {z}) block={name} tile={tile.get('id', '-')} state={state}")
    print("Saved totals:", dict(sorted(counts.items())))


if __name__ == "__main__":
    main()
