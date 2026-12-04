"""Check the dedicated-server installation and print the port's release inputs locally."""
import hashlib
import re
import subprocess
import sys
import tomllib
import zipfile
from pathlib import Path

PORT = Path(__file__).resolve().parents[1]
BRANCH = "4.x-neoforge-1.21.1"
MINECRAFT = "1.21.1"


def git(*args):
    return subprocess.check_output(["git", "-C", PORT, *args], text=True).strip()


def require(condition, detail):
    if not condition:
        raise ValueError(detail)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def preview():
    props = dict(line.split("=", 1) for line in (PORT / "gradle.properties").read_text().splitlines()
                 if "=" in line and not line.startswith("#"))
    version = props["mod_version"]
    release = f"{version}-beta.{props['beta_revision']}"
    tag = f"neo-{MINECRAFT}-{release}"
    head = git("rev-parse", "HEAD")
    branch = f"refs/heads/{BRANCH}"
    if not git("for-each-ref", "--format=%(refname)", branch):
        branch = f"refs/remotes/origin/{BRANCH}"
    require(git("merge-base", head, branch) == head, "Commit is outside the NeoForge port branch")
    if git("tag", "--list", tag):
        require(git("rev-list", "-n", "1", tag) == head, f"Existing tag {tag} points to a different commit")

    changelog = (PORT / "CHANGELOG.md").read_text()
    section = re.search(rf"^## {re.escape(release)}$\n(.*?)(?=^## |\Z)", changelog, re.M | re.S)
    require(section and section[1].strip(), f"Missing NeoForge changelog for {release}")
    name = f"re-etched-neoforge-{MINECRAFT}-{release}.jar"
    build = PORT / "build"
    server = build / "smoke/serverSmoke"
    installed = server / "mods" / name
    require(list(installed.parent.glob("*.jar")) == [installed], "Expected exactly one installed mod JAR")
    require((server / "result.txt").read_text().startswith(f"PASS {name} restored"), "Missing server reload result")
    checksum = digest(installed)
    require(checksum == digest(build / "libs" / name), "Built JAR differs from the server-tested copy")
    with zipfile.ZipFile(installed) as jar:
        meta = tomllib.loads(jar.read("META-INF/neoforge.mods.toml").decode())
        require([(mod["modId"], mod["version"]) for mod in meta["mods"]] == [("etched", version)],
                "Unexpected mod ID or version")
        deps = {d["modId"]: d["versionRange"] for d in meta["dependencies"]["etched"] if d["side"] == "BOTH"}
        require(deps.get("minecraft") == f"[{MINECRAFT}]" and deps.get("neoforge") == f"[{props['neo_version']},21.2)",
                "Unexpected Minecraft or NeoForge dependency")
        require(jar.read("gg/moonflower/etched/neoforge/Etched.class")[:8] == bytes.fromhex("cafebabe00000041"),
                "Mod entry point must target Java 21")
        for entry in ("gg/moonflower/etched/javazoom/jl/decoder/Decoder.class",
                      "gg/moonflower/etched/jaad/aac/Decoder.class", "META-INF/THIRD_PARTY_NOTICES.md"):
            jar.getinfo(entry)
        require(not any("/smoke/" in entry or "etched_smoke" in entry or entry == "META-INF/mods.toml"
                        for entry in jar.namelist()), "Unexpected fixture or Forge metadata in distribution")
    print(f"Commit {head}\nProposed tag {tag}\nMinecraft {MINECRAFT} / NeoForge {props['neo_version']} / Java 21")
    print(f"{checksum}  {name}\n\n{section[1].strip()}")


if __name__ == "__main__":
    try:
        preview()
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError, zipfile.BadZipFile) as failure:
        sys.exit(f"Release preview failed: {failure}")
