"""Choose an installed SundayRoom build and read only fresh UI data."""
import os
import xml.etree.ElementTree as ET

BASE = "com.sundayroom.app"
TV = BASE + ".tv"
BETA = TV + ".beta"
PREVIEW = TV + ".preview"


def target(run):
    choice = os.environ.get("SUNDAY_ROOM_TARGET", "auto")
    for package in {"auto": (TV, BASE, BETA, PREVIEW), "tv": (TV,), "debug": (BASE,), "beta": (BETA,), "preview": (PREVIEW,)}.get(choice, ()):
        result = run(["shell", "pm", "path", package])
        if result.returncode == 0 and result.stdout.strip().startswith("package:"):
            return package
    raise OSError("target_not_installed")


def activity(package):
    return f"{package}/{BASE}.MainActivity"


def screen(run, package):
    # Stream the hierarchy through ADB. Never leave a UI dump on shared storage.
    result = run(["exec-out", "uiautomator", "dump", "/dev/tty"])
    raw = result.stdout
    start = raw.find("<hierarchy")
    end = raw.find("</hierarchy>", start)
    if result.returncode or start < 0 or end < 0:
        return []
    try:
        root = ET.fromstring(raw[start:end + len("</hierarchy>")])
    except ET.ParseError:
        return []
    return [node.attrib for node in root.iter("node") if node.get("package") == package]
