# Temporary: look at the admin app and the opening animation only.
import subprocess
import time
import os

os.makedirs("shots", exist_ok=True)


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True).stdout


adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
adb("shell", "settings put global animator_duration_scale 1")
import re


def ui():
    adb("shell", "uiautomator dump /sdcard/ui.xml")
    return adb("shell", "cat /sdcard/ui.xml").decode()


def bounds(text):
    m = re.search(r'(?:text|content-desc)="%s"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"' % re.escape(text), ui())
    a, b, c, d = map(int, m.groups())
    return (a + c) // 2, (b + d) // 2


def shot(name):
    open("shots/" + name, "wb").write(adb("exec-out", "screencap -p"))


def start():
    adb("shell", "am start -n com.proscreenrecorder/.MainActivity")


start()
time.sleep(20)
shot("welcome.png")
adb("shell", "input tap %d %d" % bounds("Skip"))
time.sleep(10)
for i in range(2):
    adb("shell", "am force-stop com.proscreenrecorder")
    time.sleep(3)
    film = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 20 /sdcard/splash.mp4"])
    time.sleep(1)
    start()
    film.wait()
    adb("pull", "/sdcard/splash.mp4", "shots/splash%d.mp4" % i)
shot("app.png")
print(adb("install", "-r", "admin/build/outputs/apk/debug/admin-debug.apk"))
adb("logcat", "-c")
print(adb("shell", "am start -W -n com.proscreenrecorder.admin/.AdminActivity").decode())
time.sleep(15)
open("shots/admin.png", "wb").write(adb("exec-out", "screencap -p"))
adb("shell", "uiautomator dump /sdcard/ui.xml")
import re
xml = adb("shell", "cat /sdcard/ui.xml").decode()
print(re.findall(r'(?:text|content-desc)="([^"]+)"', xml))
x, y = bounds("\u270e")
print("button", x, y)
adb("shell", "input swipe %d %d 200 900 800" % (x, y))
time.sleep(5)
shot("dragged.png")
print("button after", bounds("\u270e"))
x, y = bounds("\u270e")
adb("shell", "input tap %d %d" % (x, y))
time.sleep(5)
shot("panel.png")
print(adb("logcat", "-d", "-b", "crash").decode()[-5000:])
print(adb("shell", "dumpsys activity activities | grep -i ResumedActivity").decode())
