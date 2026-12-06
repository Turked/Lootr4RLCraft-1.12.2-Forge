"""Reconcile the saved Families spruce withdrawal against its untouched input world."""

import argparse
import gzip
import hashlib
import struct
import uuid
import zlib
from pathlib import Path

from audit_saved_chests import read_nbt


def chunk_at(world, x, z):
    region = world / "region" / f"r.{x // 32}.{z // 32}.mca"
    with region.open("rb") as source:
        source.seek(4 * ((x % 32) + 32 * (z % 32)))
        offset = int.from_bytes(source.read(3), "big")
        if not offset:
            raise ValueError(f"Missing required fixture chunk {x},{z}")
        source.seek(4096 * offset)
        length, codec = struct.unpack(">IB", source.read(5))
        payload = {1: gzip.decompress, 2: zlib.decompress}[codec](source.read(length - 1))
        return read_nbt(payload, keep_arrays=True)["Level"]


def nbt_id(tag):
    return str(uuid.UUID(bytes=struct.pack(">qq", tag["IdMost"], tag["IdLeast"])))


def books(items):
    return sum(i["Count"] for i in items if i["id"] == "minecraft:book")


def need(value, message):
    if not value:
        raise ValueError(message)


def snapshot(world):
    center = chunk_at(world, 6, 4)
    tile, = (t for t in center["TileEntities"] if (t["x"], t["y"], t["z"]) == (100, 160, 72))
    need(tile["id"] == "quark:quark_chest" and tile["type"] == "spruce", "Unexpected fixture")
    key = nbt_id(tile["ForgeData"]["lootr4rlcraft:container"])
    record = center["ForgeCaps"]["lootr4rlcraft:inventories"]["Containers"][key]
    part, = record["Parts"]
    storage = part["lootr4rlcraft"]
    actors = {}
    for name in ("RenderOne", "RenderTwo", "RenderThree"):
        offline = hashlib.md5(("OfflinePlayer:" + name).encode()).digest()
        actor = str(uuid.UUID(bytes=offline, version=3))
        raw = read_nbt(gzip.decompress((world / "playerdata" / (actor + ".dat")).read_bytes()), keep_arrays=True)
        state = raw["ForgeData"]["PlayerPersisted"]["lootr4rlcraft:checkpoints"]
        private = state["Containers"][nbt_id(storage)].get("Items", [])
        need(private == storage["Players"][actor].get("Items", []), f"{name} checkpoint and mirror disagree")
        need(not state.get("PrivateMenuCursor") and not state.get("RecoveredCursors"), f"{name} has a saved cursor")
        actors[name] = (actor, raw["Inventory"], state["Containers"], books(private))
    drops = []
    for x in range(5, 8):
        for z in range(3, 6):
            for entity in chunk_at(world, x, z)["Entities"]:
                if entity["id"] == "minecraft:item" and entity["Item"]["id"] == "minecraft:book":
                    drops.append((entity["Pos"], entity["Item"]["Count"]))
    return key, nbt_id(storage), actors, storage["Players"], tile.get("Items", []), drops


def compare(before, after):
    key, part, actors, allocations, public, drops = snapshot(before)
    new_key, new_part, result, new_allocations, new_public, new_drops = snapshot(after)
    need((key, part) == (new_key, new_part), "Fixture identity changed")
    need(not drops and not new_drops, f"Book drops in nine surrounding chunks: before {drops}, after {new_drops}")
    need(public == new_public == [], "Unexpected stock in physical chest")
    need(allocations.keys() == new_allocations.keys(), "Viewer allocation set changed")
    owner = actors["RenderTwo"][0]
    for uid in allocations:
        if uid != owner:
            need(allocations[uid] == new_allocations[uid], f"Another viewer's allocation changed: {uid}")
    for name, (uid, inventory, checkpoints, private) in actors.items():
        _, new_inventory, new_checkpoints, new_private = result[name]
        need(checkpoints.keys() == new_checkpoints.keys(), f"{name} gained or lost a checkpoint")
        for container in checkpoints:
            if uid != owner or container != part:
                need(checkpoints[container] == new_checkpoints[container], f"{name} changed another private allocation")
        if uid == owner:
            need((books(inventory), private, books(new_inventory), new_private) == (28, 1, 29, 0),
                 "Unexpected owner balances")
        else:
            need(inventory == new_inventory, f"{name}'s native inventory changed")
        print(f"{name}: held {books(inventory)} -> {books(new_inventory)}, private {private} -> {new_private}")
    print(f"Spruce identity {key}, private part {part}, {len(allocations)} viewers")
    print("PASS peer allocations, player checkpoints, physical inventory, saved cursors and nine-chunk book drop scan")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("before", type=Path)
    parser.add_argument("after", type=Path)
    args = parser.parse_args()
    compare(args.before, args.after)
