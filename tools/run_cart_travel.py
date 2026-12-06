"""Verify physical and private minecart behavior across movement and dimension travel."""

import argparse
import re
from pathlib import Path

from run_enrollment_regression import server, require


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("java", type=Path)
    parser.add_argument("server", type=Path)
    parser.add_argument("--world", help="Fresh CartTravelTrial or CartNaturalTrial name with an optional numeric suffix")
    parser.add_argument("--natural", action="store_true", help="Locate and qualify an automatically enrolled mineshaft cart")
    args = parser.parse_args()
    directory = args.server.resolve()
    props = dict(line.split("=", 1) for line in (directory / "server.properties").read_text().splitlines()
                 if line and not line.startswith("#") and "=" in line)
    base = "CartNaturalTrial" if args.natural else "CartTravelTrial"
    world = args.world or base
    if props.get("server-ip") != "127.0.0.1" or not re.fullmatch(base + r"(?:-[0-9]+)?", world):
        parser.error(f"Use a loopback disposable server and a {base} world name")
    if (directory / world).exists():
        parser.error("Preserve the current world and select a fresh disposable trial")
    with server(args.java.resolve(), directory, world + ".log", world) as command:
        if args.natural:
            output = command("lootrqa cart-natural", "CART_NATURAL PASS")
            require("players=3 slots=27", output)
        else:
            output = command("lootrqa cart-travel", "ordinary replacement stayed empty")
            for leg in ("native hopper isolated the physical buffer", "native Nether arrival", "native Nether round trip"):
                require("CART_TRAVEL PASS " + leg, output)
        command("save-all flush", "Flushing completed")
    print(f"{world} passed; server stopped. Evidence: {directory / (world + '.log')}")


if __name__ == "__main__":
    main()
