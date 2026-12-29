"""Package the published GitHub release without overwriting curated TV photos."""
import argparse
import hashlib
import json
import re
import shutil
import subprocess
from pathlib import Path

site = Path(__file__).resolve().parent
out = site / "dist"
launcher = site.parent / "launcher"
parser = argparse.ArgumentParser()
parser.add_argument("assets", type=Path, help="Directory with the GitHub release assets")
parser.add_argument("--apksigner", default="apksigner")
args = parser.parse_args()
src = args.assets
apk = src / "sweep-tv.apk"
sums = {name: digest for digest, name in
        (line.split() for line in (src / "SHA256SUMS").read_text().splitlines() if line.strip())}
for name in ["release.json", "verification.json", "RELEASE_NOTES.md", "sweep-tv.apk"]:
    if hashlib.sha256((src / name).read_bytes()).hexdigest() != sums[name]:
        raise SystemExit(f"Invalid checksum for {name}")
build = json.loads((src / "release.json").read_text())
checks = json.loads((src / "verification.json").read_text())
expected = json.loads((launcher / "app/src/main/assets/sweep-release.json").read_text())
version = build["version"]
if not re.fullmatch(r"\d+\.\d+\.\d+-sweep\.\d+", version) or any(
    build[key] != checks[key] or build[key] != expected[key] for key in ("version", "version_code")
):
    raise SystemExit("Release identity mismatch")
if checks["apk_sha256"] != sums[apk.name] or any(
    checks[key] for key in ("gate_failures", "android_failures", "lint_errors")
):
    raise SystemExit("Published verification failed")
certificate = "a39f5c17f9ebc11183afad101dbdd83d139cb2577abf1c6bf942077112e5707e"
signature = subprocess.check_output([args.apksigner, "verify", "--print-certs", str(apk)], text=True)
if checks["signing_certificate_sha256"] != certificate or (
    f"Signer #1 certificate SHA-256 digest: {certificate}" not in signature.splitlines()
):
    raise SystemExit("Unexpected Sweep TV certificate")

for target, source in {"LICENSE.txt": "LICENSE", "THIRD-PARTY-NOTICES.txt": "THIRD_PARTY_NOTICES.md",
                       "OUTFIT-OFL.txt": "OUTFIT-OFL.txt"}.items():
    shutil.copy2(launcher / source, out / "notices" / target)
name = f"downloads/sweep-tv-{version}.apk"
(out / "downloads").mkdir(exist_ok=True)
shutil.copy2(apk, out / name)
shutil.copy2(src / "RELEASE_NOTES.md", out / "release-notes.md")
number = version.rsplit(".", 1)[1]
manifest = dict(version=version, code=build["version_code"], bytes=apk.stat().st_size,
                sha256=checks["apk_sha256"], file=name, tests=checks["android_tests"],
                gateTests=checks["gate_tests"], deviceVerified=checks["tv_installed"],
                installedOnTestTV=checks["tv_installed"], minimumAndroid="8.0",
                stage="Pre-release", notes=build["notes"], upstream=build["verified_upstream"],
                components=build["components"], repository="https://github.com/akhiltaneja/SweepMyTv",
                displayName=f"Sweep TV Preview · Build {number}")
(out / "release.json").write_text(json.dumps(manifest, indent=2, ensure_ascii=False) + "\n")
for page in out.rglob("*.html"):
    original = page.read_text()
    current = re.sub(r"\b\d+\.\d+\.\d+-sweep\.\d+(?=\.apk|/sweep-tv\.apk)", version, original)
    current = re.sub(r"(?<=/releases/tag/v)\d+\.\d+\.\d+-sweep\.\d+", version, current)
    current = re.sub(r"Sweep TV Preview · Build \d+", manifest["displayName"], current)
    if current != original:
        page.write_text(current)
print(f"Verified and staged {name}")
