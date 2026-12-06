"""Run one first-sight or withdrawal test on its own restored copy of the observed starter world."""

import argparse
import time
from pathlib import Path
from run_enrollment_regression import server


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("java", type=Path)
    parser.add_argument("server", type=Path)
    parser.add_argument("--withdraw", action="store_true")
    args = parser.parse_args()
    directory = args.server.resolve()
    props = dict(line.split("=", 1) for line in (directory / "server.properties").read_text().splitlines()
                 if line and not line.startswith("#") and "=" in line)
    if props.get("server-ip") != "127.0.0.1" or props.get("level-name") != "StarterSight":
        parser.error("Use the isolated loopback StarterSight test server")
    world = "StarterWithdraw" if args.withdraw else "StarterSight"
    if not (directory / world / "level.dat").is_file():
        parser.error(f"Restore the original pending starter save to {world} first")
    with server(args.java.resolve(), directory, f"{world}-{time.time_ns()}.log", world) as run:
        if args.withdraw:
            run("lootrqa starter-withdraw", "STARTER_WITHDRAW_PASS")
            deadline = time.monotonic() + 120
            while "STARTER_PHASE ready=true" not in run("lootrqa starter-status", "STARTER_PHASE"):
                if time.monotonic() >= deadline:
                    raise TimeoutError("Native Locks did not complete; the source and log are preserved")
                time.sleep(0.5)
            run("lootrqa starter-withdraw-verify", "STARTER_WITHDRAW_READY_PASS")
        else:
            output = run("lootrqa starter-arm", "at BlockPos{x=607, y=4, z=-970} in dimension 0 with adapter")
            if "STARTER_PENDING_PASS" not in output:
                raise RuntimeError("Enrollment occurred before the pending source was checked")
            run("lootrqa starter-verify", "STARTER_READY_PASS")
        run("save-all flush", "Flushing completed")


if __name__ == "__main__":
    main()
