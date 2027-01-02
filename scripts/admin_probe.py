# Temporary: film the opening animation of the released code.
import subprocess
import time
import os
import re

os.makedirs("shots", exist_ok=True)


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True).stdout


def start():
    adb("shell", "am start -n com.proscreenrecorder/.MainActivity")


adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
adb("shell", "settings put global animator_duration_scale 1")
start()
time.sleep(20)
adb("shell", "uiautomator dump /sdcard/ui.xml")
xml = adb("shell", "cat /sdcard/ui.xml").decode()
a, b, c, d = map(int, re.search(r'text="Skip"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml).groups())
adb("shell", "input tap %d %d" % ((a + c) // 2, (b + d) // 2))
time.sleep(10)
for i in range(2):
    adb("shell", "am force-stop com.proscreenrecorder")
    time.sleep(3)
    film = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 20 /sdcard/splash.mp4"])
    time.sleep(1)
    start()
    film.wait()
    adb("pull", "/sdcard/splash.mp4", "shots/splash%d.mp4" % i)
