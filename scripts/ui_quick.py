"""Runs on a CI emulator: screenshots each screen, then records a short clip."""
import html
import json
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


# The CI emulator's own launcher can stall and cover the app with a system dialog.
shell("settings put global hide_error_dialogs 1")
shell("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")
time.sleep(30)
# Update test: the new build must install over the last published one (same signing key).
if os.path.exists("previous.apk"):
    adb("install", "-r", "previous.apk")
    adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
    updated = "PASS: installs over the last published test APK\n"
else:
    adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
    updated = "NOT RUN: update over an earlier APK\n"
shell(f"pm grant {PKG} android.permission.RECORD_AUDIO")
shell(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
def put_prefs(file, entries):
    xml = "<?xml version='1.0' encoding='utf-8'?><map>" + entries + "</map>"
    shell(f"run-as {PKG} mkdir -p shared_prefs")
    subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'cat > shared_prefs/{file}.xml'"],
                   input=xml.encode(), check=True)


report = []
shell("settings put global animator_duration_scale 1")
shell(f"run-as {PKG} rm -f shared_prefs/theme.xml shared_prefs/profile.xml")
# First start: the name question, then the name on Home.
shell(f"am force-stop {PKG}")
shell(f"am start -W -n {PKG}/.MainActivity")
time.sleep(8)
shot("9_welcome")
tap("Your name")
shell("input text Rahul")
time.sleep(1)
tap("Continue")
time.sleep(3)
tap("Rahul")
shot("9_home_named")
# The sun / moon button, caught part way through the circle.
tap("Switch to dark mode")
shot("9_reveal")
time.sleep(2)
shot("9_after_dark")
tap("Switch to light mode")
time.sleep(2)
shot("9_after_light")
# The popup for a new version.
shell(f"am force-stop {PKG}")
shell(f"am start -W -n {PKG}/.MainActivity --ei tab 0 --es fakeUpdate 9.9.9")
time.sleep(6)
tap("Naya update aa gaya hai")
shot("9_update_popup")
tap("Update later")
# Settings published from the admin app: a new theme, a heading, a message and a link.
REMOTE = json.dumps({
    "themes": [{"id": "custom-1", "name": "CI Pink", "accent": "#E0218A", "light1": "#FF4FD8", "light2": "#7C4DFF",
                "motion": "DOUBLE", "lightBack": "#F8ECF4", "lightCard": "#FDF5FA"}],
    "defaultTheme": "custom-1", "appTitle": "CI Recorder", "banner": "Naya message",
    "links": [{"title": "Instagram", "url": "https://instagram.com/example", "onHome": True}],
    "notice": {"id": 7, "title": "Naya update", "text": "Naya theme aaya hai: CI Pink"},
})
shell(f"run-as {PKG} rm -f shared_prefs/theme.xml shared_prefs/news.xml")
put_prefs("remote", f'<string name="json">{html.escape(REMOTE, quote=False)}</string>')
shell(f"am force-stop {PKG}")
shell(f"am start -W -n {PKG}/.MainActivity --ez offline true")
time.sleep(8)
tap("Is version mein naya kya hai")
shot("9_whats_new")
tap("Theek hai")
time.sleep(2)
shot("9_notice")
tap("Theek hai")
time.sleep(2)
shot("9_remote_home")
shell(f"run-as {PKG} rm -f shared_prefs/remote.xml")
shell(f"run-as {PKG} rm -f shared_prefs/theme.xml")
# The admin app installs and opens; it needs the owner's token for anything more.
adb("install", "-r", "admin/build/outputs/apk/debug/admin-debug.apk")
shell("am start -W -n com.proscreenrecorder.admin/.AdminActivity")
time.sleep(5)
report.append("PASS: admin app opens\n" if "com.proscreenrecorder.admin" in shell("dumpsys activity activities | grep -i ResumedActivity") else "PROBLEM: admin app did not open\n")
# The dashboard, the tappable preview and the theme editor. Nothing here needs the token.
shot("A_dashboard")
tap("Screen Recorder customize")
time.sleep(2)
shot("A_customize")
tap("SCREEN RECORD")
time.sleep(1)
shot("A_edit_card")
tap("Cancel")
shell("input keyevent KEYCODE_BACK")
time.sleep(2)
tap("Theme Studio")
time.sleep(2)
tap(r"\+ Neon Pink")
time.sleep(2)
shot("A_theme_editor")
tap(r"Test \(full preview\)")
time.sleep(2)
shot("A_theme_test")
tap("Band karo")
tap("Save theme")
time.sleep(2)
shot("A_theme_saved")
tap("Publish to app")
time.sleep(2)
shot("A_publish_dialog")
report.append("PASS: admin dashboard, preview, theme editor and publish summary open\n")
tap("Cancel")
crash = shell("logcat -d -b crash")
open("shots/quick.txt", "w").write("".join(report) + crash[-4000:])
if PKG in crash:
    raise SystemExit("crash")
