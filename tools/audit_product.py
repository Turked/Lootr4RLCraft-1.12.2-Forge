"""Check a built development or release JAR against this checkout's product inputs."""

import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile


def audit(path, root, expected_sha256=None):
    digest = hashlib.sha256(path.read_bytes()).hexdigest()
    if expected_sha256 is not None and digest != expected_sha256.lower():
        raise ValueError(f"Expected SHA-256 {expected_sha256}, found {digest}")
    version, = re.findall(r"^version = '([^']+)'$", (root / "build.gradle").read_text(encoding="utf-8"), re.M)
    if path.name != f"Lootr4RLCraft-{version}.jar":
        raise ValueError(f"Expected the {version} product filename")
    with zipfile.ZipFile(path) as jar:
        entries = [e.filename for e in jar.infolist() if not e.is_dir()]
        if len(entries) != len(set(entries)) or jar.testzip() is not None:
            raise ValueError("Duplicate or damaged archive entries")
        classes = [name for name in entries if name.endswith(".class")]
        source_root = root / "src/main/java"
        product_classes = {source.relative_to(source_root).with_suffix("").as_posix()
                           for source in source_root.rglob("*.java")}
        present = set()
        for name in classes:
            owner = name[:-6].split("$", 1)[0]
            if owner not in product_classes:
                raise ValueError(f"Non-product class: {name}")
            if jar.read(name)[:8] != bytes.fromhex("cafebabe00000034"):
                raise ValueError(f"Unexpected class-file version: {name}")
            present.add(owner)
        if present != product_classes:
            raise ValueError(f"Missing source classes: {sorted(product_classes - present)}")

        resources = root / "src/main/resources"
        expected = {p.relative_to(resources).as_posix(): p for p in resources.rglob("*") if p.is_file()}
        if set(expected) != {"mcmod.info", "pack.mcmeta", "assets/lootr4rlcraft/lang/en_us.lang"}:
            raise ValueError("Resource inventory changed. Review asset provenance before packaging.")
        for name in ("LICENSE", "THIRD_PARTY_NOTICES.md", "ASSET_PROVENANCE.md"):
            expected["META-INF/" + name] = root / name
        payload = set(entries) - set(classes)
        if payload != set(expected) | {"META-INF/MANIFEST.MF"}:
            raise ValueError(f"Unaccounted resource difference: {payload ^ (set(expected) | {'META-INF/MANIFEST.MF'})}")
        metadata, = json.loads(jar.read("mcmod.info"))
        entrypoint = jar.read("com/mechgaming/lootr4rlcraft/Lootr4RLCraft.class")
        version_bytes = version.encode("ascii")
        annotation_value = b"\x01" + len(version_bytes).to_bytes(2, "big") + version_bytes
        if metadata["version"] != version or annotation_value not in entrypoint:
            raise ValueError("Gradle, packaged metadata and compiled mod version differ")
        if (metadata["modid"], metadata["mcversion"], metadata["authorList"]) != ("lootr4rlcraft", "1.12.2", ["MechGaming"]):
            raise ValueError("Unexpected product identity")
        for name, original in expected.items():
            content = original.read_bytes()
            if name == "mcmod.info":
                configured = json.loads(content.decode().replace("${version}", metadata["version"]))
                if configured != [metadata]:
                    raise ValueError("Packaged metadata differs from its source")
            elif jar.read(name) != content:
                raise ValueError(f"Packaged bytes differ from source: {name}")
        manifest = jar.read("META-INF/MANIFEST.MF").decode().splitlines()
        if [line for line in manifest if line] != ["Manifest-Version: 1.0"]:
            raise ValueError("Review nonstandard manifest entries before distribution")
    print(f"{path.name}  SHA-256 {digest}")
    print(f"Product {metadata['modid']} {metadata['version']} for {metadata['mcversion']}")
    print(f"{len(classes)} Java 8 classes from {len(present)} product source files; {len(payload)} resource/manifest entries.")
    print("Verified JAR integrity, source membership, metadata, original resource bytes and notices.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--sha256", help="Require the exact qualified product checksum")
    args = parser.parse_args()
    audit(args.jar, Path(__file__).resolve().parents[1], args.sha256)
