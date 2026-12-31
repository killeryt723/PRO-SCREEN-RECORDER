"""Runs on an Android 16 emulator: the floating button's actions while another app is in front.

Android 15 and later restrict opening screens from the background, which the older emulator used by
the main test does not. With --old-apk the same checks also run on a published build, for comparison.
"""
import html
import os
import re
import subprocess
import sys
import time

PKG = "com.proscreenrecorder"
NEW = "app/build/outputs/apk/debug/app-debug.apk"
PICTURES = "/sdcard/Pictures/ProScreenRecorder"


def adb(*args, check=True):
    return subprocess.run(["adb", *args], check=check, capture_output=True).stdout


def shell(command):
    return adb("shell", command).decode(errors="replace")


def shot(name):
    with open(f"shots/{name}.png", "wb") as out:
        out.write(adb("exec-out", "screencap", "-p"))


def tap(pattern, tries=8):
    for _ in range(tries):
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml; true")
        xml = shell("cat /sdcard/ui.xml 2>/dev/null; true")
        for node in re.findall(r"<node [^>]*>", xml):
            labels = re.findall(r' (?:text|content-desc)="([^"]+)"', node)
            if any(re.fullmatch(pattern, html.unescape(label), re.I) for label in labels):
                x1, y1, x2, y2 = map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups())
                shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
                return True
        time.sleep(1)
    return False


def resumed():
    return shell("dumpsys activity activities | grep -i ResumedActivity; true")


def run(apk, label):
    """Returns {check name: passed}."""
    adb("uninstall", PKG, check=False)
    adb("install", apk)
    shell(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow")
    for permission in ["RECORD_AUDIO", "POST_NOTIFICATIONS"]:
        shell(f"pm grant {PKG} android.permission.{permission}")
    shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2")
    time.sleep(8)
    if not tap("Show"):
        sys.exit("could not switch on the floating button")

    w, h = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])
    d = int(re.findall(r"density: (\d+)", shell("wm density"))[-1]) / 160
    cy = int(h * 2 / 5 + 26 * d)
    cx, r = w - int(34 * d), int(68 * d)
    spots = {"Record": (cx, cy - r), "Tools": (cx - int(.87 * r), cy - r // 2),
             "Home": (cx - int(.87 * r), cy + r // 2), "Settings": (cx, cy + r)}

    def at(x, y, wait=1.5):
        shell(f"input tap {int(x)} {int(y)}")
        time.sleep(wait)

    def leave():
        # Well past the few seconds in which a just-closed app may still open screens.
        shell("input keyevent HOME")
        time.sleep(20)

    def menu(item, wait=4):
        at(w - int(12 * d), cy)
        at(*spots[item], wait=wait)

    results = {}
    for item in ["Home", "Settings"]:
        leave()
        menu(item)
        shot(f"L_{label}_{item}")
        results[f"{item} opens the app"] = PKG in resumed()
    leave()
    menu("Record")
    shot(f"L_{label}_record")
    results["Record asks to start"] = tap("Start now|Start|Share screen", tries=4)
    time.sleep(4)
    if results["Record asks to start"]:
        shell(f"am startservice -n {PKG}/.record.RecorderService -a stop; true")
        shell(f"am force-stop {PKG}")
        shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2")
        time.sleep(8)
        tap("Show")

    leave()
    shell(f"rm -rf {PICTURES}")
    menu("Tools", wait=2)
    frames = re.split(r"\n(?=  Window #)", shell("dumpsys window windows"))
    bottoms = [int(m.group(1)) for block in frames if "APPLICATION_OVERLAY" in block and f"package={PKG} " in block
               for m in [re.search(r" frame=\[-?\d+,-?\d+\]\[\d+,(\d+)\]", block)] if m]
    width = min(460 * d, w - 12 * d)
    # The first of four buttons above the settings list of the tools sheet.
    at((w - width) / 2 + 16 * d + (width - 32 * d) / 8, max(bottoms, default=h) - 312 * d, wait=3)
    shot(f"L_{label}_shot_prompt")
    asked = tap("Start now|Start|Share screen", tries=4)
    time.sleep(6)
    shot(f"L_{label}_shot_after")
    files = [f for f in shell(f"ls {PICTURES} 2>/dev/null; true").splitlines() if f.endswith(".png")]
    results["Screenshot without recording saves a picture"] = asked and len(files) == 1
    if files:
        with open(f"shots/L_{label}_saved_screenshot.png", "wb") as out:
            out.write(adb("exec-out", f"cat '{PICTURES}/{files[0]}'"))
    # An update started inside the app opens it again. Installing the same file replaces the package.
    if label == "new":
        shell(f"am force-stop {PKG}")
        shell(f"am start -W -n {PKG}/.MainActivity --ei tab 0")
        time.sleep(8)
        shell("input keyevent HOME")
        time.sleep(20)
        now = int(shell("date +%s")) * 1000
        xml = f"<?xml version='1.0' encoding='utf-8'?><map><long name='reopen' value='{now}' /></map>"
        shell(f"run-as {PKG} mkdir -p shared_prefs")
        subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'cat > shared_prefs/updates.xml'"],
                       input=xml.encode(), check=True)
        adb("install", "-r", apk)
        time.sleep(10)
        results["The app opens again after an in-app update"] = PKG in resumed()
        shot("L_after_update")
        with open("shots/L_update_logcat.txt", "w") as out:
            out.write(shell("logcat -d | grep -iE 'proscreen|MY_PACKAGE_REPLACED|Background activity' | tail -80; true"))
    return results


os.makedirs("shots", exist_ok=True)
shell("settings put global animator_duration_scale 0")
lines = []
if len(sys.argv) > 2 and sys.argv[1] == "--old-apk" and os.path.exists(sys.argv[2]):
    for name, ok in run(sys.argv[2], "old").items():
        lines.append(f"previous build: {name}: {'yes' if ok else 'NO'}")
failed = []
for name, ok in run(NEW, "new").items():
    lines.append(f"{'PASS' if ok else 'FAIL'}: Android 16: {name}")
    if not ok:
        failed.append(name)


def big_file():
    """A video over 4 GB (90 minutes of one-second frames) is written, read back and moved to the Gallery."""
    adb("uninstall", PKG, check=False)
    adb("install", NEW)
    shell(f"run-as {PKG} mkdir -p shared_prefs")
    xml = "<?xml version='1.0' encoding='utf-8'?><map><int name='bigFile' value='5400' /></map>"
    subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'cat > shared_prefs/debug.xml'"], input=xml.encode(), check=True)
    shell("logcat -c")
    shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2")
    for _ in range(120):
        time.sleep(10)
        found = re.search(r"PSR_BIG *: (.*)", shell("logcat -d -s PSR_BIG"))
        if found:
            return found.group(1).strip()
    return "FAIL no result after 20 minutes; " + shell("logcat -d -b crash")[-600:]


big = big_file()
ok = big.startswith("PASS")
lines.append(f"{'PASS' if ok else 'FAIL'}: Android 16: recording file over 4 GB: {big[5:]}")
if not ok:
    failed.append("file over 4 GB")
print("\n".join(lines))
with open("shots/launch.txt", "w") as out:
    out.write("\n".join(lines) + "\n")
if failed:
    sys.exit(f"Android 16 checks failed: {failed}")
