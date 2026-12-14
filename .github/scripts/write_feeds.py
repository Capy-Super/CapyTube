"""Writes the files Capy Manager reads to learn of a release: run by the release job.

    python3 write_feeds.py v1.2.3 owner/repo dist/

patches/capytube/patches-bundle.json  the patches and the key they are signed with
patches/capytube/CHANGELOG.md         what changed, newest first
capy-manager/capytube/app-release.json  Capy Manager itself
capy-manager/capytube/CHANGELOG.md
"""
import datetime
import json
import pathlib
import sys

tag, repo, dist = sys.argv[1], sys.argv[2], pathlib.Path(sys.argv[3])
version = tag.removeprefix("v")
root = pathlib.Path(__file__).resolve().parents[2]
now = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S")
release = f"https://github.com/{repo}/releases/download/{tag}"
notes_file = root / f"docs/releases/{tag}.md"
notes = notes_file.read_text(encoding="utf-8").strip() if notes_file.exists() else f"CapyTube {version}"


def asset(prefix: str, suffix: str) -> str:
    return next(p.name for p in dist.iterdir() if p.name.startswith(prefix) and p.name.endswith(suffix))


def changelog(path: pathlib.Path, title_version: str):
    old = path.read_text(encoding="utf-8") if path.exists() else "# Changelog\n"
    head, _, rest = old.partition("\n")
    entry = f"\n## [{title_version}](https://github.com/{repo}/releases/tag/{tag}) ({now[:10]})\n\n{notes}\n"
    if f"## [{title_version}]" not in old:
        path.write_text(head + "\n" + entry + rest, encoding="utf-8")


patches = root / "patches/capytube"
(patches / "patches-bundle.json").write_text(json.dumps({
    "created_at": now,
    "description": notes,
    "download_url": f"{release}/{asset('CapyTube-Patches-', '.mpp')}",
    "signature_download_url": "",
    "version": version,
    "public_key": (root / "patches/morphe-signing.pub").read_text().strip(),
}, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
changelog(patches / "CHANGELOG.md", version)

manager_apk = asset("CapyManager-", ".apk")
manager_version = manager_apk.removeprefix("CapyManager-").removesuffix(".apk")
manager = root / "capy-manager/capytube"
(manager / "app-release.json").write_text(json.dumps({
    "created_at": now,
    "description": notes,
    "download_url": f"{release}/{manager_apk}",
    "signature_download_url": "",
    "version": manager_version,
}, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
changelog(manager / "CHANGELOG.md", manager_version)
print("feeds written for", tag)
