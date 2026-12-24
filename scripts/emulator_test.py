"""Runs on a CI emulator: screenshots each screen, then records a short clip."""
import html
import re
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


def tap(pattern, tries=10):
    for _ in range(tries):
        shell("uiautomator dump /sdcard/ui.xml")
        xml = shell("cat /sdcard/ui.xml")
        for node in re.findall(r"<node [^>]*>", xml):
            text = re.search(r' text="([^"]*)"', node)
            if text and re.fullmatch(pattern, html.unescape(text.group(1)), re.I):
                x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                return time.time()
        time.sleep(2)
    shot("failure")
    sys.exit(f"Not found on screen: {pattern}")


# The CI emulator's own launcher can stall and cover the app with a system dialog.
shell("settings put global hide_error_dialogs 1")
shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
time.sleep(30)
adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
shell(f"pm grant {PKG} android.permission.RECORD_AUDIO")
shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
for tab, name in enumerate(["1_home", "2_videos", "3_record", "4_tools", "5_settings"]):
    open_tab(tab)
    shot(name)

open_tab(2)
tap("START RECORDING")
time.sleep(4)
shot("consent")
started = tap("Start now|Start")
time.sleep(4)
shot("6_recording")
paused = tap("Pause")
time.sleep(3)
resumed = tap("Resume")
time.sleep(4)
shot("before_stop")
stopped = tap("Stop & save")
expected = (paused - started) + (stopped - resumed)
time.sleep(8)
shot("7_saved")

names = shell(f"run-as {PKG} ls files/recordings").split()
if not names:
    sys.exit("No recording file was created")
with open("shots/test.mp4", "wb") as out:
    out.write(adb("exec-out", "run-as", PKG, "cat", f"files/recordings/{names[0]}"))
probe = subprocess.run(
    ["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,codec_name,width,height,duration", "-of", "compact", "shots/test.mp4"],
    check=True, capture_output=True, text=True,
).stdout
probe += f"expected_seconds={expected:.1f}\n"
open("shots/probe.txt", "w").write(probe)
print(probe)
if "codec_type=video" not in probe or "codec_type=audio" not in probe:
    sys.exit("Recording lacks a video or audio track")
lengths = [float(v) for v in re.findall(r"duration=([\d.]+)", probe)]
if max(lengths) - min(lengths) > 1.5 or abs(max(lengths) - expected) > 4:
    sys.exit("Audio, video and elapsed time do not match")
if PKG in shell("logcat -d -b crash") or f"ANR in {PKG}" in shell("logcat -d"):
    sys.exit("The app crashed or stopped responding")
