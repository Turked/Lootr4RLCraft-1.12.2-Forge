"""Profile a stopped stock QA world with and without the product in independent loopback-only copies."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess

from run_crash_trial import command, wait_for


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def directory_digest(root):
    result = hashlib.sha256()
    for path in sorted(root.rglob("*")):
        if path.is_file():
            result.update(path.relative_to(root).as_posix().encode("utf-8") + b"\x00" + bytes.fromhex(digest(path)))
    return result.hexdigest()


def stage(args):
    source = args.source.resolve(strict=True)
    props = dict(line.split("=", 1) for line in (source / "server.properties").read_text().splitlines()
                 if line and not line.startswith("#") and "=" in line)
    if props.get("level-name") != "LocksBreadth" or props.get("server-ip") != "127.0.0.1":
        raise ValueError("Use the stopped, loopback LocksBreadth QA world")
    if args.directory.exists():
        raise ValueError("Choose a new trial directory to preserve old evidence")
    args.directory.mkdir(parents=True)
    props.update({"level-name": "MatchedBenchmark", "server-port": "25641", "enable-rcon": "false", "enable-query": "false"})
    manifest = {"productSHA256": digest(args.product), "probeSHA256": digest(args.probe),
                "sourceWorldSHA256": directory_digest(source / "LocksBreadth")}
    for name in ("without-product", "with-product"):
        target = args.directory / name
        target.mkdir()
        for child in ("forge.jar", "minecraft_server.1.12.2.jar", "eula.txt"):
            shutil.copy2(source / child, target / child)
        for child in ("config", "libraries", "llibrary", "resourcepacks", "resources", "scripts", "structures"):
            if (source / child).is_dir():
                shutil.copytree(source / child, target / child)
        shutil.copytree(source / "LocksBreadth", target / "MatchedBenchmark")
        if directory_digest(target / "MatchedBenchmark") != manifest["sourceWorldSHA256"]:
            raise ValueError("Source world changed during staging")
        mods = target / "mods"
        shutil.copytree(source / "mods", mods, ignore=shutil.ignore_patterns("Lootr4RLCraft-*.jar", "LootrServerProbe-*.jar",
                                                                            "LootrStockBenchmark-*.jar"))
        shutil.copy2(args.probe, mods / args.probe.name)
        if name == "with-product":
            shutil.copy2(args.product, mods / args.product.name)
        (target / "server.properties").write_text("".join(f"{key}={val}\n" for key, val in props.items()), encoding="latin-1")
        manifest[name] = {"initialConfigSHA256": directory_digest(target / "config"),
                          "mods": {p.name: digest(p) for p in sorted(mods.glob("*.jar"))}}
    control = manifest["without-product"]
    candidate = manifest["with-product"]
    if (control["initialConfigSHA256"] != candidate["initialConfigSHA256"]
            or {**control["mods"], args.product.name: manifest["productSHA256"]} != candidate["mods"]):
        raise ValueError("The matched mod/config inputs differ beyond the product")
    (args.directory / "inputs.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")


def measure(java, target):
    if not (target / "MatchedBenchmark/level.dat").is_file():
        raise ValueError("Missing staged benchmark world")
    log_path = target / "benchmark.log"
    # Forge confirms missing mod registry entries only in these independently verified disposable copies.
    jvm_args = ["-Xms512M", "-Xmx3500M", "-XX:+UseG1GC", "-Dfml.queryResult=confirm", "-jar", "forge.jar", "nogui"]
    with log_path.open("xb") as out, log_path.open("rb") as log:
        proc = subprocess.Popen([str(java.resolve(strict=True)), *jvm_args], cwd=target, stdin=subprocess.PIPE,
                                stdout=out, stderr=subprocess.STDOUT,
                                creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)
        try:
            wait_for(proc, log, 0, 'For help, type "help"', timeout=600)
            proc.stdin.write(b"lootrqabench\n")
            proc.stdin.flush()
            wait_for(proc, log, 0, "LOAD_RESULT", timeout=720)
            command(proc, log, "save-all flush", "Saved the world")
        finally:
            if proc.poll() is None:
                proc.stdin.write(b"stop\n")
                proc.stdin.flush()
                proc.wait(timeout=180)
        if proc.returncode:
            raise RuntimeError(f"Server exited {proc.returncode}; inspect {log_path}")
    lines = [line for line in log_path.read_text(errors="replace").splitlines() if "[lootr-load]" in line]
    expected = "true" if target.name == "with-product" else "false"
    if not any(f"MATCHED_LOAD productInstalled={expected}" in line for line in lines):
        raise ValueError("Unexpected product availability")
    measures = [line for line in lines if "LOAD_PHASE_END " in line]
    if len(measures) != 4 or any("ticks=1200" not in line for line in measures):
        raise ValueError("Incomplete phase timing data")
    print(target.name, *lines, sep="\n", flush=True)
    start = next(line for line in lines if "LOAD_BEGIN" in line)
    return re.search(r"freshStart=(\S+)", start).group(1), [
        [re.search(rf"\b{key}=(\S+)", line).group(1) for key in ("phase", "visits", "watches", "newlyGeneratedTargets")]
        for line in measures]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("java", "source", "product", "probe", "directory"):
        parser.add_argument(key, type=Path)
    args = parser.parse_args()
    args.directory = args.directory.resolve()
    stage(args)
    runs = [measure(args.java, args.directory / branch) for branch in ("without-product", "with-product")]
    if runs[0] != runs[1]:
        raise ValueError(f"Workloads differed: {runs}")
    print("MATCHED phase ticks, visits, watches and initially ungenerated target counts", flush=True)


if __name__ == "__main__":
    main()
