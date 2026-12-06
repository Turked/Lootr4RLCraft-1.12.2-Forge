"""Exercise real startup policies across three dedicated server boots in the prepared PackMigration copy."""

import argparse
import os
from pathlib import Path
import re
import subprocess
import time

from run_crash_trial import wait_for


PHASES = ("restricted", "suspended", "restored")


def configure(original, mode):
    if mode == "suspended":
        return original.replace("B:enablePrivateLoot=true", "B:enablePrivateLoot=false")
    if mode != "restricted":
        return original
    text = original.replace("B:allowInspect=true", "B:allowInspect=false")
    for key, ids in (("includedRegistryNames", ("minecraft:chest", "minecraft:trapped_chest")),
                     ("excludedRegistryNames", ("minecraft:chest",))):
        text, count = re.subn(rf"S:{key} <\s*>", f"S:{key} <\n" + "".join(f"        {i}\n" for i in ids)
                              + "     >", text)
        if count != 1:
            raise ValueError(f"Expected empty stock {key}")
    return text


def check_output(process, log, cmd, expect):
    offset = log.seek(0, 2)
    barrier = "LOOTR_QA_COMMAND_FINISHED_" + str(time.time_ns())
    process.stdin.write((cmd + "\nsay " + barrier + "\n").encode("ascii"))
    process.stdin.flush()
    wait_for(process, log, offset, barrier)
    log.seek(offset)
    response = log.read().decode("utf-8", "replace")
    if expect not in response:
        raise RuntimeError(f"{cmd} did not return {expect!r}:\n{response[-1400:]}")
    print(next(line for line in response.splitlines() if expect in line), flush=True)


def run(java, directory, phase, private_only):
    path = directory / f"stock-policy-{phase}-{time.time_ns()}.log"
    with path.open("xb") as out, path.open("rb") as log:
        process = subprocess.Popen([str(java), "-Xms256M", "-Xmx2400M", "-XX:+UseG1GC", "-jar", "forge.jar", "nogui"],
                                   cwd=directory, stdin=subprocess.PIPE, stdout=out, stderr=subprocess.STDOUT,
                                   creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)
        try:
            wait_for(process, log, 0, 'For help, type "help"', timeout=420)
            if phase == "restricted" and not private_only:
                check_output(process, log, "lootr4rlcraft inspect -222 241 252", "disabled by the server configuration")
                check_output(process, log, "lootr4rlcraft convert-fixed -222 241 252", "no enabled adapter")
                check_output(process, log, 'setblock -220 241 248 minecraft:trapped_chest 2 keep '
                             '{Items:[{Slot:0b,id:"minecraft:emerald",Count:1b,Damage:0s}]}', "Block placed")
                check_output(process, log, "lootr4rlcraft convert-fixed -220 241 248", "Converted 1 container part")
            elif phase == "suspended":
                check_output(process, log, "lootr4rlcraft convert-fixed -222 241 252", "disabled by the server configuration")
            check_output(process, log, f"lootrqapolicy {phase}", f"POLICY PASS mode={phase}")
            check_output(process, log, "save-all flush", "Saved the world")
        finally:
            if process.poll() is None:
                process.stdin.write(b"stop\n")
                process.stdin.flush()
                process.wait(timeout=180)
        if process.returncode != 0:
            raise RuntimeError(f"Server exited {process.returncode}; inspect {path}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("java", type=Path)
    parser.add_argument("trial", type=Path)
    parser.add_argument("--from-phase", choices=PHASES, default="restricted")
    parser.add_argument("--resume-private-check", action="store_true",
                        help="Retain the already converted trapped control and repeat only the private-save sequence")
    args = parser.parse_args()
    trial = args.trial.resolve(strict=True)
    props = dict(line.split("=", 1) for line in (trial / "server.properties").read_text().splitlines()
                 if line and not line.startswith("#") and "=" in line)
    if props.get("server-ip") != "127.0.0.1" or props.get("level-name") != "PackMigration":
        parser.error("Requires the isolated loopback PackMigration trial")
    if not (trial / "AfterRestart/region/r.-1.0.mca").is_file():
        parser.error("Save the completed migration evidence before running this policy regression")
    original = (trial / "stock-product-defaults.cfg").read_text()
    config = trial / "config/lootr4rlcraft.cfg"
    try:
        for phase in PHASES[PHASES.index(args.from_phase):]:
            config.write_text(configure(original, phase))
            run(args.java.resolve(strict=True), trial, phase, args.resume_private_check)
    finally:
        config.write_text(original)


if __name__ == "__main__":
    main()
