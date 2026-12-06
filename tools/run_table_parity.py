"""Compare generated chest sources and installed stock Lost Cities tables in a private world copy."""

import argparse
import os
from pathlib import Path
import re
import shutil
import subprocess

from audit_saved_chests import chunks
from run_crash_trial import command, wait_for


def select_positions(region):
    retained, fixed = [], []
    for chunk in chunks(region):
        records = chunk.get("ForgeCaps", {}).get("lootr4rlcraft:inventories", {}).get("Containers", {})
        for key, entry in records.items():
            if len(entry["Parts"]) != 1:
                continue
            part = entry["Parts"][0]
            tile = part["Source"]
            if tile.get("id") != "minecraft:chest" or tile["y"] >= 240 or part["lootr4rlcraft"]["Players"]:
                continue
            position = (tile["x"], tile["y"], tile["z"], key)
            if tile.get("LootTableSeed"):
                retained.append(position)
            elif tile.get("Items"):
                fixed.append(position)
    if not retained or len(retained) + len(fixed) < 100:
        raise ValueError("Missing fresh pre-registered generator cases")
    # Include every seeded source plus a geographically distributed sample of fixed chests.
    fixed.sort()
    count = min(len(fixed), 100)
    return sorted(retained) + [fixed[i * len(fixed) // count] for i in range(count)]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("java", "source_world", "staged_server"):
        parser.add_argument(key, type=Path)
    args = parser.parse_args()
    root = args.staged_server.resolve(strict=True)
    settings = root / "server.properties"
    properties = settings.read_text(encoding="latin-1")
    if (args.source_world.name != "PackMigration" or "level-name=CandidateWorld2" not in properties.splitlines()
            or "server-ip=127.0.0.1" not in properties.splitlines() or (root / "CandidateWorld2").exists()):
        parser.error("Use the stopped PackMigration QA world and a new loopback stock trial")
    world = root / "TableParity"
    shutil.copytree(args.source_world.resolve(strict=True), world)
    positions = select_positions(world / "region")
    tables = re.findall(r'LootTweaker\.newTable\("(loottweaker:[a-z0-9_/]+)"\)',
                        (root / "scripts/LootTweaker_LostCities.zs").read_text(encoding="utf-8"))
    (world / "data/parity-positions.txt").write_text(
        "".join(f"{x} {y} {z} {key}\n" for x, y, z, key in positions), encoding="ascii")
    (world / "data/parity-tables.txt").write_text("\n".join(tables) + "\n", encoding="ascii")
    settings.write_text(properties.replace("level-name=CandidateWorld2", "level-name=TableParity"), encoding="latin-1")
    filename = root / "parity.log"
    with filename.open("xb") as output, filename.open("rb") as log:
        process = subprocess.Popen([str(args.java.resolve(strict=True)), "-Xms256M", "-Xmx3500M",
                                    "-XX:+UseG1GC", "-jar", "forge.jar", "nogui"], cwd=root, stdin=subprocess.PIPE,
                                   stdout=output, stderr=subprocess.STDOUT,
                                   creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)
        try:
            wait_for(process, log, 0, 'For help, type "help"', timeout=600)
            command(process, log, "lootrqaparity", "PARITY_RESULT")
            command(process, log, "save-all flush", "Saved the world")
        finally:
            if process.poll() is None:
                process.stdin.write(b"stop\n")
                process.stdin.flush()
                process.wait(timeout=180)
    lines = [line for line in filename.read_text(errors="replace").splitlines() if "[lootr-table-parity]" in line]
    print(*lines, sep="\n")
    if process.returncode or not any("PARITY_RESULT PASS" in line for line in lines):
        raise SystemExit(1)


if __name__ == "__main__":
    main()
