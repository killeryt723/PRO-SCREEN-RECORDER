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
    open("shots/logcat.txt", "w").write(shell("logcat -d"))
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

def swipe_up():
    for _ in range(4):
        shell("input swipe 540 1800 540 500 200")
        time.sleep(1)


for tab, name in [(0, "1_home_bottom"), (2, "3_record_bottom"), (3, "4_tools_bottom")]:
    open_tab(tab)
    swipe_up()
    shot(name)
open_tab(4)
tap("Appearance")
time.sleep(2)
shot("5_settings_themes")

shell(f"am force-stop {PKG}")
shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2 --ez tone true")
time.sleep(6)
shell("settings put system accelerometer_rotation 0")
shell("logcat -G 8M")
shell("logcat -c")
tap("START RECORDING")
time.sleep(4)
tap("Start now|Start")
time.sleep(5)
shot("6_recording")
open("shots/audio_state.txt", "w").write(
    shell("dumpsys media.audio_policy") + shell("dumpsys audio") + shell("dumpsys media.audio_flinger"),
)
shell("settings put system user_rotation 1")
time.sleep(7)
shot("6b_landscape")
shell("settings put system user_rotation 0")
time.sleep(7)
tap("Pause")
time.sleep(3)
tap("Resume")
time.sleep(4)
tap("Stop & save")
time.sleep(10)
shot("7_saved")

open("shots/logcat.txt", "w").write(shell("logcat -d"))
names = sorted(shell(f"run-as {PKG} ls files/recordings").split(), key=lambda n: (len(n), n))
report, problems, shapes = [], [], []
for number, name in enumerate(names, 1):
    path = f"shots/part{number}.mp4"
    with open(path, "wb") as out:
        out.write(adb("exec-out", "run-as", PKG, "cat", f"files/recordings/{name}"))
    probe = subprocess.run(
        ["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,width,height,duration", "-of", "compact", path],
        check=True, capture_output=True, text=True,
    ).stdout
    volume = subprocess.run(
        ["ffmpeg", "-i", path, "-vn", "-af", "volumedetect", "-f", "null", "-"], capture_output=True, text=True,
    ).stderr
    loud = re.search(r"max_volume: (-?[\d.]+) dB", volume)
    loud = float(loud.group(1)) if loud else -999.0
    report.append(f"part{number} max_volume={loud}\n{probe}")
    size = re.search(r"width=(\d+)\|height=(\d+)", probe)
    lengths = [float(v) for v in re.findall(r"duration=([\d.]+)", probe)]
    if not size or len(lengths) != 2:
        problems.append(f"part{number} lacks video or audio")
        continue
    shapes.append("L" if int(size.group(1)) > int(size.group(2)) else "P")
    if abs(lengths[0] - lengths[1]) > 1.5:
        problems.append(f"part{number} audio/video length mismatch")
    if loud < -40:
        problems.append(f"part{number} is silent")
report.append(f"shapes={''.join(shapes)}\n")
if "".join(shapes) != "PLP":
    problems.append("Rotation did not give portrait, landscape, portrait files")
if PKG in shell("logcat -d -b crash") or f"ANR in {PKG}" in shell("logcat -d"):
    problems.append("The app crashed or stopped responding")
report.extend(f"PROBLEM: {p}\n" for p in problems)
open("shots/probe.txt", "w").write("".join(report))
print("".join(report))
if problems:
    sys.exit("Recording checks failed")
