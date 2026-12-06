"""Run the two-client-JVM custody regression in a disposable copy of the Families server."""

import argparse
import hashlib
import subprocess
import time
from pathlib import Path

from check_disconnect_trial import compare
from run_enrollment_regression import require, server


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for field in ("java", "server", "original_world", "profile", "install", "client_probe"):
        parser.add_argument(field, type=Path)
    parser.add_argument("--powershell", default="powershell.exe")
    options = parser.parse_args()
    project = Path(__file__).resolve().parents[1]
    java, directory = options.java.resolve(), options.server.resolve()
    world = directory / "CandidateWorld2"
    props = dict(line.split("=", 1) for line in (directory / "server.properties").read_text().splitlines()
                 if "=" in line and not line.startswith("#"))
    if (directory.parent != project / "build" / "qualification" or not world.is_dir()
            or world.resolve() == options.original_world.resolve()
            or props.get("level-name") != world.name or props.get("server-ip") != "127.0.0.1"
            or props.get("server-port") != "25583"):
        parser.error("Stage a separate copy of CandidateWorld2 under build/qualification on loopback port 25583")
    candidate, = (directory / "mods").glob("Lootr4RLCraft-*.jar")
    probe, = (directory / "mods").glob("LootrServerProbe-*.jar")
    meeting = directory / "receipts"
    meeting.mkdir()
    hashes = {jar: hashlib.sha256(jar.read_bytes()).hexdigest()
              for jar in (candidate, probe, options.client_probe)}
    (meeting / "artifacts.txt").write_text("".join(f"{digest}  {jar.name}\n" for jar, digest in hashes.items()))
    log = directory / "socket.log"
    with server(java, directory, log.name) as command:
        command("lootrqa socket-arm", "SOCKET_ARMED")
        args = [options.powershell, "-NoProfile", "-File", str(project / "qa" / "Run-RenderProbe.ps1"),
                "-ProfilePath", str(options.profile.resolve()), "-Install", str(options.install.resolve()),
                "-JavaPath", str(java), "-CandidateJar", str(candidate), "-ExpectedCandidate", hashes[candidate],
                "-ProbeJar", str(options.client_probe.resolve()), "-ExpectedProbe", hashes[options.client_probe],
                "-Player", "RenderTwo", "-Rendezvous", str(meeting), "-VerifyOpenDisconnect"]
        with (meeting / "client-launch.log").open("wb") as client_log:
            subprocess.run(args, cwd=project, stdout=client_log, stderr=subprocess.STDOUT, check=True, timeout=1000)
        require("29 player books and empty cursor", (meeting / "RenderTwo-verified.txt").read_text())
        deadline = time.monotonic() + 45
        while "SOCKET_LOGOUT departure=2" not in log.read_text(errors="replace"):
            if time.monotonic() >= deadline:
                raise RuntimeError("The server did not record both client departures")
            time.sleep(0.25)
        receipt = command("lootrqa socket-report", "SOCKET_RESULT ")
        require("SOCKET_RESULT pass=true", receipt)
        command("save-all flush", "Flushing completed")
    compare(options.original_world.resolve(), world)
    print("PASS real socket withdrawal, two logout events, reconnect, item-spawn observation and saved custody")


if __name__ == "__main__":
    main()
