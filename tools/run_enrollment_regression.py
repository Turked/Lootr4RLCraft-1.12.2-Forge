"""Run Ruins, native Locks, Mimic and restart regressions in a fresh disposable RLCraft world."""

import argparse
import contextlib
import os
import subprocess
import time
from pathlib import Path

from run_crash_trial import wait_for


@contextlib.contextmanager
def server(java, directory, log_name, world_name=None):
    pathname = directory / log_name
    with pathname.open("xb") as output, pathname.open("rb") as log:
        args = [str(java), "-Xms256M", "-Xmx3500M", "-jar", "forge.jar"]
        if world_name is not None:
            args.extend(["--world", world_name])
        process = subprocess.Popen([*args, "nogui"],
                                   cwd=directory, stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT,
                                   creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)

        def run(command, expected):
            offset = log.seek(0, 2)
            process.stdin.write((command + "\n").encode("ascii"))
            process.stdin.flush()
            wait_for(process, log, offset, expected, 600)
            log.seek(offset)
            return log.read().decode("utf-8", "replace")

        try:
            wait_for(process, log, 0, 'For help, type "help"', 600)
            yield run
        finally:
            if process.poll() is None:
                process.stdin.write(b"stop\n")
                process.stdin.flush()
                process.wait(timeout=180)
        if process.returncode:
            raise RuntimeError(f"Server exited with {process.returncode}; see {pathname}")


def require(text, actual):
    if text not in actual:
        raise RuntimeError(f"Missing {text!r}; inspect the preserved server log")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("java", type=Path)
    parser.add_argument("server", type=Path)
    parser.add_argument("--unseeded", action="store_true", help="Check guaranteed unseeded gear rolls after restart")
    args = parser.parse_args()
    java, directory = args.java.resolve(), args.server.resolve()
    props = dict(line.split("=", 1) for line in (directory / "server.properties").read_text().splitlines()
                 if line and not line.startswith("#") and "=" in line)
    if props.get("server-ip") != "127.0.0.1" or props.get("level-name") != "EnrollmentRegression":
        parser.error("Set server-ip=127.0.0.1 and level-name=EnrollmentRegression in a separate staged stock server")
    if (directory / "EnrollmentRegression").exists():
        parser.error("The trial needs a new world; preserve this directory and stage another copy")
    with server(java, directory, "enrollment-before.log") as run:
        run("lootrqa generate", "GENERATED towers=25 chests=175")
        deadline = time.monotonic() + 120
        while "total=175 loaded=175 managed=175 sampled=false" not in run("lootrqa status", "STATUS quiet snapshot"):
            if time.monotonic() >= deadline:
                raise TimeoutError("Not all 175 chests registered before interaction; see enrollment-before.log")
            time.sleep(1)
        sample = run("lootrqa sample", "Lootr server probe sample completed")
        require("SAMPLE total=175 registered=175", sample)
        require("failed=0", sample)
        compatibility = run("lootrqa compat", "Lootr server probe compat completed")
        if compatibility.count("COMPAT PASS") != 9:
            raise RuntimeError("Expected a passing Mimic check and eight native Locks checks")
        physical = run("lootrqa physical", "Lootr server probe physical completed")
        if physical.count("PHYSICAL PASS") != 4:
            raise RuntimeError("Expected four passing physical interaction checks")
        run("save-all flush", "Flushing completed")
    with server(java, directory, "enrollment-restart.log") as run:
        restart = run("lootrqa verify", "Lootr server probe verify completed")
        require("RESTART total=175 registered=175", restart)
        require("failed=0", restart)
        if args.unseeded:
            require("UNSEEDED PASS containers=10 actors=3", run("lootrqa unseeded", "Lootr server probe unseeded completed"))


if __name__ == "__main__":
    main()
