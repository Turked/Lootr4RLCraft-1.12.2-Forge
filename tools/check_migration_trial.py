"""Verify the four known fixtures in stopped/saved stock PackMigration region snapshots."""

import argparse
import uuid
from pathlib import Path

from audit_saved_chests import chunks


X_POSITIONS = (-222, -218, -214, -210)
FIXED = [{"Slot": 3, "id": "minecraft:diamond", "Count": 5, "Damage": 0,
          "tag": {"display": {"Name": "PackMigration fixed"}}}]
TABLE = "minecraft:chests/simple_dungeon"


def check(condition, message):
    if not condition:
        raise ValueError(message)


def sample(directory):
    chunk = next((chunk for chunk in chunks(directory)
                  if (chunk["xPos"], chunk["zPos"]) == (-14, 15)), None)
    check(chunk is not None, f"Fixture chunk absent in {directory}")
    tiles = {tile["x"]: tile for tile in chunk["TileEntities"] if tile["y"] == 241
             and tile["z"] == 252 and tile["x"] in X_POSITIONS}
    check(set(tiles) == set(X_POSITIONS), "Missing fixture tile")
    records = chunk.get("ForgeCaps", {}).get("lootr4rlcraft:inventories", {}).get("Containers", {})
    return tiles, records


def native_contents(tile, x):
    expected_items = FIXED if x in X_POSITIONS[:2] else []
    expected_table = TABLE if x in X_POSITIONS[2:] else None
    check(tile["id"] == "minecraft:chest" and tile.get("Items", []) == expected_items, f"Native slots at x={x}")
    check(tile.get("LootTable") == expected_table, f"Native table at x={x}")
    check(tile.get("LootTableSeed") == (424242 if expected_table else None), f"Native seed at x={x}")


def verify(directory, converted):
    tiles, records = sample(directory)
    identities = {}
    for x, tile in tiles.items():
        marker = tile.get("ForgeData", {}).get("lootr4rlcraft:container")
        parts = [(key, part) for key, entry in records.items() for part in entry["Parts"]
                 if tuple(part["Source"][dim] for dim in ("x", "y", "z")) == (x, 241, 252)]
        if not converted or x in (-222, -214):
            check(not marker and not parts, f"Unexpected enrollment at x={x}")
            native_contents(tile, x)
            continue
        check(marker and len(parts) == 1, f"Expected one managed record at x={x}")
        check(not tile.get("Items") and "LootTable" not in tile, f"Visible physical loot at x={x}")
        key, part = parts[0]
        mask = (1 << 64) - 1
        identifier = uuid.UUID(int=((marker["IdMost"] & mask) << 64) | (marker["IdLeast"] & mask))
        check(key == str(identifier), f"Marker and record disagree at x={x}")
        native_contents(part["Source"], x)
        data = part["lootr4rlcraft"]
        check(data["Size"] == 27 and not data["Players"], f"Unexpected allocations or size at x={x}")
        if x == -218:
            check(data["Mode"] == "fixed" and data["Template"]["Items"] == FIXED, "Fixed template changed")
        else:
            check(data["Mode"] == "generated" and "Template" not in data, "Retained table became fixed loot")
        identities[x] = key
    if converted:
        check(len(set(identities.values())) == 2, "Expected two distinct private identities")
    return identities


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("trial", type=Path, help="Directory containing the PackMigration QA snapshots")
    args = parser.parse_args()
    for stage in ("BeforeLootrInstall", "PolicyOff"):
        verify(args.trial / stage / "region", False)
        print(f"PASS {stage}: all four native chests preserved, zero private groups")
    converted = verify(args.trial / "AfterManualConversion" / "region", True)
    restarted = verify(args.trial / "AfterRestart" / "region", True)
    check(converted == restarted, "Managed group identity changed after restart")
    print(f"PASS explicit conversion and restart: two unchanged native controls, two distinct stable groups {converted}")
    print("PASS fixed slot 3 retained all five named diamonds; unopened generated source retained table and seed 424242")


if __name__ == "__main__":
    main()
