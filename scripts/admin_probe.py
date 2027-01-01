# Temporary: look at the admin app and the opening animation only.
import subprocess
import time
import os

os.makedirs("shots", exist_ok=True)


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True).stdout


adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
adb("shell", "settings put global animator_duration_scale 1")
film = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 7 /sdcard/splash.mp4"])
time.sleep(1)
adb("shell", "am start -n com.proscreenrecorder/.MainActivity")
film.wait()
adb("pull", "/sdcard/splash.mp4", "shots/splash.mp4")
open("shots/app.png", "wb").write(adb("exec-out", "screencap -p"))
print(adb("install", "-r", "admin/build/outputs/apk/debug/admin-debug.apk"))
adb("logcat", "-c")
print(adb("shell", "am start -W -n com.proscreenrecorder.admin/.AdminActivity").decode())
time.sleep(15)
open("shots/admin.png", "wb").write(adb("exec-out", "screencap -p"))
adb("shell", "uiautomator dump /sdcard/ui.xml")
import re
xml = adb("shell", "cat /sdcard/ui.xml").decode()
print(re.findall(r'(?:text|content-desc)="([^"]+)"', xml))
print(adb("logcat", "-d", "-b", "crash").decode()[-5000:])
print(adb("shell", "dumpsys activity activities | grep -i ResumedActivity").decode())
