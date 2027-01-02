"""Prepare a stock ARM64 game on the disposable runner. Keep binaries off artifacts."""
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile

GAME = "com.ProjectMoon.LimbusCompany"
CERT = "9ea88fdc27195dfef99050f88a889cad86cdf1a80faca2e22d6464d47f973145"
# Independently checked against full bundles. Match by split, not by ZIP order.
KNOWN = {
    "511": {
        "base": "a2ff5f468acf40f341b2ef9739bce065e31b71bce9c3be3353ce27ea929c341b",
        "UnityDataAssetPack": "784125796319fb6dd73d1019352680ec6c07e1176f8e5ec9bd40a4736840a8b4",
        "config.arm64_v8a": "057d018880f830a2b1ea24f48647082d24aff88166f65be0d9c511055a2e4bc6",
    },
    "514": {
        "base": "27ebaf490ddf2a7f3b68744afbdbc957ae698d208d12a170787b1947d6a439df",
        "UnityDataAssetPack": "36bb68e0b6a80bb063e2fd5454c23339c230319492a7a711dd4d9ba62d84114c",
        "config.arm64_v8a": "a37db6006e3055071b39c6ae8f503bca43651d4d8fbc4f2f838b6662837d4c18",
    },
    "517": {
        "base": "f350afec0e9e1b81ec36ed17a09e651abd43b0bea8cd214cf57303c4ae93f8e2",
        "UnityDataAssetPack": "2f751a6696fa1d8a2b93ddb32753de54c69c3dcd036933039fc85df8f1d6f1fc",
        "config.arm64_v8a": "d26aa03ae79f76770fd130cab95dbd44f82909ad3bdccd98d1b774f7126d19b2",
    },
}


def fetch(url, path, limit):
    subprocess.run(["curl", "-fsSL", "--proto", "=https", "--retry", "1", "--connect-timeout", "20",
                    "--max-time", "360", "-A", "Mozilla/5.0", "--max-filesize", str(limit), "-o", path, url],
                   check=True, stderr=subprocess.PIPE)


def unpack(archive, directory):
    with zipfile.ZipFile(archive) as z:
        for split in KNOWN["514"]:
            names = [n for n in z.namelist() if n in {split + ".apk", (GAME if split == "base" else split) + ".apk"}]
            if len(names) != 1 or not 0 < z.getinfo(names[0]).file_size <= 1600 * 1024**2:
                raise ValueError("Invalid game archive")
            with z.open(names[0]) as src, (directory / (split + ".apk")).open("wb") as dst:
                shutil.copyfileobj(src, dst, 1024**2)


def verify(directory, code):
    for split, expected in KNOWN[code].items():
        path = directory / (split + ".apk")
        with path.open("rb") as apk:
            if hashlib.file_digest(apk, "sha256").hexdigest() != expected:
                raise ValueError("Different APK bytes: " + split)
        signer = subprocess.check_output(["apksigner", "verify", "--print-certs", path], text=True)
        if re.findall(r"Signer #\d+ certificate SHA-256 digest: (\w+)", signer) != [CERT]:
            raise ValueError("Unexpected game signer")
        output = subprocess.check_output(["aapt2", "dump", "badging", path], text=True)
        fields = dict(re.findall(r"(\w+)='([^']*)'", next(s for s in output.splitlines() if s.startswith("package:"))))
        if (fields["name"], fields["versionCode"], fields.get("split", "base")) != (GAME, code, split):
            raise ValueError("Unexpected split metadata")
        print("Verified original", code, split, path.stat().st_size, expected)


def main():
    directory = Path(os.environ["RUNNER_TEMP"]) / "old-game"
    directory.mkdir(exist_ok=True)
    archive = directory / "game.xapk"
    requested = os.environ.get("OLD_GAME", "514")
    for code in dict.fromkeys((requested, "511")):
        if code not in ("511", "514"):
            raise ValueError("Unsupported source")
        sources = {
            "APKPure": f"https://d.apkpure.net/b/XAPK/{GAME}?versionCode={code}&nc=arm64-v8a",
            "AndroidPot": f"https://androidpot.net/apps/{GAME}/download/{code}/file?arch=arm64",
        }
        if code == "511":
            sources["QooApp"] = None
        for source, url in sources.items():
            print("Preparing old game", code, source)
            try:
                if url:
                    fetch(url, archive, 1700 * 1024**2)
                    unpack(archive, directory)
                else:
                    for part in json.loads(Path("app/src/main/assets/updates/game-mirrors.json").read_text())["parts"]:
                        fetch(part["url"], directory / (part["split"] + ".apk"), part["size"])
                verify(directory, code)
            except (ValueError, OSError, subprocess.CalledProcessError, zipfile.BadZipFile, StopIteration, KeyError) as e:
                print(source, "unavailable or failed verification", type(e).__name__, getattr(e, "returncode", ""))
                continue
            finally:
                archive.unlink(missing_ok=True)
            (directory / "info.json").write_text(json.dumps(dict(source=source, code=code,
                sha256=KNOWN[code], verified_signer=CERT), indent=2))
            return
    raise RuntimeError("No verified stock source available")


if __name__ == "__main__":
    main()
