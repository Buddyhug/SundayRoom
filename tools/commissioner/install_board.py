"""Transfer a validated board to an existing debuggable SundayRoom Shield app.

No APK installs, uninstalls, device discovery outside ADB, or provider access.
"""
import argparse
from pathlib import Path
import json
import shutil
import subprocess
import sys

PACKAGES = ("com.sundayroom.app.tv.preview", "com.sundayroom.app.tv.beta", "com.sundayroom.app.tv", "com.sundayroom.app")
LIMIT = 128 * 1024


def validate_board(blob):
    if not 0 < len(blob) <= LIMIT:
        raise ValueError("Board is empty or exceeds the 128 KiB limit")
    pages = json.loads(blob.decode("utf-8"))["pages"]
    if not isinstance(pages, list) or not 1 <= len(pages) <= 64:
        raise ValueError("Expected 1–64 pages")
    for page in pages:
        title, lines = page["title"], page["lines"]
        # Android String.length counts UTF-16 code units, not codepoints.
        def units(value):
            return len(value.encode("utf-16-le")) // 2
        if not isinstance(title, str) or not title.strip() or units(title) > 120:
            raise ValueError("Invalid board title")
        if not isinstance(lines, list) or not 1 <= len(lines) <= 80:
            raise ValueError("Invalid board rows")
        if any(not isinstance(line, str) or units(line) > 300 for line in lines):
            raise ValueError("Invalid board line")


def devices(run):
    result = run(["devices"])
    if result.returncode:
        raise OSError("Unable to list ADB devices")
    return [line.split()[0] for line in result.stdout.decode(errors="replace").splitlines()
            if len(line.split()) == 2 and line.split()[1] == "device"]


def transfer(run, blob, serial=None, package=None):
    validate_board(blob)
    authorized = devices(run)
    if serial is None:
        if len(authorized) != 1:
            raise OSError("Expected one authorized device; select yours with --serial")
        serial = authorized[0]
    if serial not in authorized:
        raise OSError("Selected device is not authorized")
    def device(args, data=None):
        return run(["-s", serial, *args], data)
    model = device(["shell", "getprop", "ro.product.model"])
    if model.returncode or b"SHIELD" not in model.stdout.upper():
        raise OSError("Selected device is not a NVIDIA Shield")
    if package is not None and package not in PACKAGES:
        raise ValueError("Unsupported Android package")
    candidates = (package,) if package else PACKAGES
    installed = []
    for candidate in candidates:
        result = device(["shell", "pm", "path", candidate])
        if not result.returncode and result.stdout.startswith(b"package:"):
            installed.append(candidate)
    if not installed:
        raise OSError("No SundayRoom TV or debug package is installed")
    if len(installed) > 1:
        raise OSError("Multiple SundayRoom packages are installed; choose explicitly with --package")
    selected = installed[0]
    # Stage inside private app storage. Check exact size on device before
    # renaming, so interrupted input cannot overwrite the existing board.
    script = ("umask 077; mkdir -p files && "
              "cat > files/commissioner-upload.tmp && "
              f'test "$(wc -c < files/commissioner-upload.tmp)" -eq {len(blob)} && '
              "mv files/commissioner-upload.tmp files/commissioner.json")
    result = device(["shell", "-T", f"run-as {selected} sh -c '{script}'"], blob)
    if result.returncode:
        device(["shell", f"run-as {selected} rm -f files/commissioner-upload.tmp"])
        raise OSError("Board transfer rejected; existing app was not reinstalled")
    return selected


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("board", type=Path)
    parser.add_argument("--serial")
    parser.add_argument("--package", choices=PACKAGES)
    parser.add_argument("--adb", default=shutil.which("adb"))
    args = parser.parse_args()
    if not args.adb:
        parser.error("ADB not found; supply --adb with your Android platform-tools executable")
    try:
        with args.board.open("rb") as f:
            blob = f.read(LIMIT + 1)
        def run(command, data=None):
            return subprocess.run([args.adb, *command], input=data, capture_output=True, timeout=30)
        selected = transfer(run, blob, args.serial, args.package)
    except (ValueError, KeyError, TypeError, OSError, subprocess.SubprocessError):
        print("Board not transferred. Check the JSON, authorized Shield and ADB; if multiple packages exist, specify --package com.sundayroom.app.tv.preview (or the exact target).", file=sys.stderr)
        return 1
    print(f"Saved board to {selected}. Open Game Day > Commissioner boards.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
