"""Runs on a CI emulator: screenshots each screen, then records a short clip."""
import html
import os
import re
import statistics
import subprocess
import sys
import time

PKG = "com.proscreenrecorder"


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True).stdout


def shell(command):
    return adb("shell", command).decode(errors="replace")


def shot(name):
    with open(f"shots/{name}.png", "wb") as out:
        out.write(adb("exec-out", "screencap", "-p"))


def open_tab(tab):
    shell(f"am force-stop {PKG}")
    shell(f"am start -W -n {PKG}/.MainActivity --ei tab {tab}")
    time.sleep(6)


GALLERY = "/sdcard/Movies/ProScreenRecorder"


def gallery_files():
    return [f for f in shell(f"ls {GALLERY} 2>/dev/null; true").splitlines() if f.endswith(".mp4")]


def app_files():
    return [f for f in shell(f"run-as {PKG} ls files/recordings").splitlines() if f]


def clear_recordings():
    shell(f"run-as {PKG} sh -c 'rm -f files/recordings/*'")
    shell(f"content delete --uri content://media/external/video/media --where \"relative_path='Movies/ProScreenRecorder/'\"")
    shell(f"rm -f {GALLERY}/*.mp4")


def fetch(name, path):
    """Copies the one finished recording out of the Gallery. False, with a problem noted, otherwise."""
    files, left = gallery_files(), app_files()
    if len(files) != 1 or left:
        problems.append(f"{name}: expected one Gallery file and no app copy, found {files} and {left}")
        return False
    with open(path, "wb") as out:
        out.write(adb("exec-out", f"cat '{GALLERY}/{files[0]}'"))
    return True


def tap(pattern, tries=10):
    for _ in range(tries):
        try:
            shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
            xml = shell("cat /sdcard/ui.xml")
        except subprocess.CalledProcessError as e:
            # The dumper is sometimes killed on the loaded CI emulator; try again.
            print(f"ui dump failed with status {e.returncode}, retrying")
            time.sleep(2)
            continue
        for node in re.findall(r"<node [^>]*>", xml):
            labels = re.findall(r' (?:text|content-desc)="([^"]+)"', node)
            if any(re.fullmatch(pattern, html.unescape(label), re.I) for label in labels):
                x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                return time.time()
        time.sleep(2)
    shot("failure")
    open("shots/logcat.txt", "w").write(shell("logcat -d"))
    sys.exit(f"Not found on screen: {pattern}")


shell("settings put global hide_error_dialogs 1")
time.sleep(30)
# An old-numbered build of the current code must find, verify and install the published release.
adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
shell(f"appops set {PKG} REQUEST_INSTALL_PACKAGES allow")
open_tab(0)
time.sleep(8)
shot("u1_offered")
tap("Download & update", tries=20)
time.sleep(25)
shot("u2_installer")
tap("Update|Install", tries=20)
time.sleep(30)
shot("u3_after")
version = re.findall(r"versionName=(\S+)", shell(f"dumpsys package {PKG}"))
open("shots/probe.txt", "w").write(f"installed now: {version}\n")
print(version)
if version[:1] == ["0.4.0-test.1"]:
    sys.exit("update did not install")
