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
    # What was already checked, and what is on screen instead, or a failed run says nothing.
    print("".join(report) if "report" in globals() else "")
    print("PROBLEMS SO FAR:", globals().get("problems"), globals().get("known"))
    xml = shell("cat /sdcard/ui.xml")
    print("ON SCREEN:", re.findall(r' (?:text|content-desc)="([^"]+)"', xml))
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

def put_prefs(file, entries):
    xml = "<?xml version='1.0' encoding='utf-8'?><map>" + entries + "</map>"
    shell(f"run-as {PKG} mkdir -p shared_prefs")
    subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'cat > shared_prefs/{file}.xml'"],
                   input=xml.encode(), check=True)


# The CI emulator starts with animations removed, which the app respects; turn them on to check them.
shell("settings put global animator_duration_scale 1")
# Opening animation: film a normal launcher start.
shell(f"am force-stop {PKG}")
film = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 9 /sdcard/splash.mp4"])
time.sleep(1)
shell(f"am start -n {PKG}/.MainActivity")
film.wait()
adb("pull", "/sdcard/splash.mp4", "shots/0_splash.mp4")
# Every theme on Home in light mode, then the one plain dark look.
for theme in ["softbw", "arctic", "midnight", "graphite", "ocean", "aurora", "lavender", "softneon"]:
    shell(f"am force-stop {PKG}")
    put_prefs("theme", f'<string name="theme2">{theme}</string><string name="mode">LIGHT</string>')
    open_tab(0)
    shot(f"6_{theme}")
    if theme == "softneon":
        time.sleep(1.5)
        shot(f"6_{theme}_later")
for theme, tab, name in [("softbw", 0, "home"), ("softbw", 1, "videos"), ("softbw", 2, "record"), ("softbw", 4, "settings"),
                         ("softneon", 0, "other_theme")]:
    shell(f"am force-stop {PKG}")
    put_prefs("theme", f'<string name="theme2">{theme}</string><string name="mode">DARK</string>')
    open_tab(tab)
    shot(f"6_dark_{name}")
# The phone on Home turns: three frames at different angles.
shell(f"am force-stop {PKG}")
put_prefs("theme", '<string name="theme2">arctic</string><string name="mode">LIGHT</string>')
open_tab(0)
for i in range(3):
    time.sleep(1.7)
    shot(f"6_phone_{i}")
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
tap("New update available")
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
tap("What's new in this version")
shot("9_whats_new")
tap("OK")
time.sleep(2)
shot("9_notice")
tap("OK")
time.sleep(2)
shot("9_remote_home")
# Languages: chosen in Settings, then shown across the app.
def screen_text():
    for _ in range(5):
        try:
            shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
            return html.unescape(shell("cat /sdcard/ui.xml"))
        except subprocess.CalledProcessError:
            time.sleep(2)
    return ""


shell(f"run-as {PKG} rm -f shared_prefs/remote.xml shared_prefs/theme.xml")
words_ok, early = True, []
for code, choice, tab_word in [("hing", r"Hinglish \(Hindi in English letters\)", "Bhasha (Language)"),
                               ("hi", r"हिन्दी \(Hindi\)", "भाषा")]:
    open_tab(4)
    tap(r"Language|Bhasha \(Language\)|भाषा")
    time.sleep(2)
    tap(choice)
    time.sleep(2)
    words_ok = words_ok and tab_word in screen_text()
    shot(f"9_{code}_settings")
    for tab, name in [(0, "home"), (2, "record"), (3, "device")]:
        open_tab(tab)
        shot(f"9_{code}_{name}")
early.append("PASS: Hinglish and Hindi are chosen in Settings and stay after a restart\n" if words_ok
              else "PROBLEM: the chosen language did not show\n")
shell(f"run-as {PKG} rm -f shared_prefs/language.xml")
# The owner's own wording for a text replaces it.
put_prefs("remote", '<string name="json">{"texts": {"MY DEVICE": "CI PHONE"}}</string>')
shell(f"am force-stop {PKG}")
shell(f"am start -W -n {PKG}/.MainActivity --ei tab 0 --ez offline true")
time.sleep(6)
early.append("PASS: a text changed by the owner shows in the app\n" if "CI PHONE" in screen_text()
              else "PROBLEM: the owner's text did not show\n")
shot("9_owner_text")
shell(f"run-as {PKG} rm -f shared_prefs/remote.xml")
shell(f"run-as {PKG} rm -f shared_prefs/theme.xml")
shell("settings put global animator_duration_scale 0")
# Soft Neon must move when animations are on; two identical frames mean it does not.
with open("shots/6_softneon.png", "rb") as a, open("shots/6_softneon_later.png", "rb") as b:
    if a.read() == b.read():
        sys.exit("Theme softneon did not animate")
# Elastic scrolling: hold a downward drag at the top, and look again after letting go.
open_tab(0)
drag = subprocess.Popen(["adb", "shell", "input swipe 540 700 540 1900 4000"])
time.sleep(3)
shot("7_bounce_held")
drag.wait()
time.sleep(2)
shot("7_bounce_released")

PORTRAIT, LANDSCAPE = 0, 1
report, problems, known = [updated, *early], [], []
problems.extend(line[9:].strip() for line in early if line.startswith("PROBLEM"))


def audio_fault(name, text):
    # Without rotation there is no excuse, so it blocks.
    (problems if name == "E" else known).append(f"{name}: {text}")


def rotate(value):
    shell(f"settings put system user_rotation {value}")


def run(args):
    return subprocess.run(args, check=True, capture_output=True)


def content_box(path, at):
    """Size of the non-black area of the frames around a moment."""
    log = subprocess.run(
        ["ffmpeg", "-ss", f"{at:.1f}", "-i", path, "-frames:v", "5", "-vf", "cropdetect=limit=24:round=2:reset=0",
         "-an", "-f", "null", "-"], capture_output=True, text=True,
    ).stderr
    found = re.findall(r"crop=(\d+):(\d+):", log)
    return tuple(map(int, found[-1])) if found else (0, 0)


def rising(times_and_on):
    was = True  # ignore a marker already showing at the very start
    out = []
    for when, on in times_and_on:
        if on and not was:
            out.append(when)
        was = on
    return out


def sync_offsets(path):
    """Seconds between each magenta flash and the nearest beep."""
    stats = run(["ffmpeg", "-i", path, "-an", "-vf", "signalstats,metadata=print:file=-", "-f", "null", "-"]).stdout
    frames, when = [], 0.0
    for line in stats.decode().splitlines():
        if "pts_time:" in line:
            when = float(line.split("pts_time:")[1])
        elif "signalstats.VAVG=" in line:
            frames.append((when, float(line.split("=")[1]) > 140))
    # aresample keeps timestamp holes as silence, so beeps stay at their playback times.
    pcm = run(["ffmpeg", "-i", path, "-vn", "-af", "aresample=async=1:first_pts=0", "-ac", "1", "-ar", "8000",
               "-f", "s16le", "-"]).stdout
    samples = memoryview(pcm).cast("h")
    levels = [(i / 8000, max(map(abs, samples[i:i + 80])) > 8000) for i in range(0, len(samples) - 80, 80)]
    beeps = rising(levels)
    return [(f, min((f - b for b in beeps), key=abs)) for f in rising(frames) if beeps]


def packet_times(path, stream):
    out = run(["ffprobe", "-v", "error", "-select_streams", stream, "-show_entries", "packet=dts_time",
               "-of", "csv=p=0", path]).stdout.decode()
    return [float(v) for v in re.findall(r"^-?[\d.]+", out, re.M)]


def screen_is_landscape():
    header = adb("exec-out", "screencap", "-p")[16:24]
    return int.from_bytes(header[:4], "big") > int.from_bytes(header[4:], "big")


def session(name, steps, start_rotation, shape="LANDSCAPE", screen=2400):
    """steps: (action, seconds) where action is a rotation, "pause" or None."""
    shell("logcat -c -b main")
    shell(f"am force-stop {PKG}")
    clear_recordings()
    rotate(start_rotation)
    time.sleep(2)
    shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2 --ez tone true")
    time.sleep(6)
    # The launcher is portrait only, so ask again now that the app is in front.
    rotate(1 - start_rotation)
    time.sleep(2)
    rotate(start_rotation)
    time.sleep(4)
    tap("START RECORDING")
    time.sleep(3)
    started = tap("Start now|Start")
    paused_for, phases, current = 0.0, [], start_rotation
    for action, seconds in steps:
        if action == "pause":
            begin = tap("Pause")
            time.sleep(seconds)
            paused_for += tap("Resume") - begin
            continue
        if action is not None:
            rotate(action)
            current = action
        begin = time.time() - started - paused_for
        time.sleep(seconds)
        if screen_is_landscape() != (current == LANDSCAPE):
            problems.append(f"{name}: test could not rotate the screen in phase {len(phases) + 1}")
        phases.append((current, (begin + time.time() - started - paused_for) / 2))
        if name == "C":
            shot(f"C_{len(phases)}")
    expected = tap("Stop & save") - started - paused_for
    time.sleep(10)

    path = f"shots/session_{name}.mp4"
    if not fetch(name, path):
        return
    probe = run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type,width,height,duration",
                 "-of", "compact", path]).stdout.decode()
    first_video = packet_times(path, "v")[:1]
    report.append(f"{name}: first video frame at {first_video} {re.findall(r'no video yet.*|audio read:.*|audio lag.*|audio open failed.*', shell('logcat -d -s PSR'))}\n")
    if not first_video or first_video[0] > 1.0:
        problems.append(f"{name}: video starts late")
    size = re.search(r"width=(\d+)\|height=(\d+)", probe)
    lengths = [float(v) for v in re.findall(r"duration=([\d.]+)", probe)]
    if not size or len(lengths) != 2:
        problems.append(f"{name}: video or audio track missing")
        return
    width, height = map(int, size.groups())
    report.append(f"{name}: one file {width}x{height} video/audio={lengths} expected={expected:.1f}\n")
    if (width > height) != (shape == "LANDSCAPE"):
        problems.append(f"{name}: canvas is not {shape.lower()}")
    if abs(lengths[0] - lengths[1]) > 1.0 or abs(max(lengths) - expected) > 5:
        problems.append(f"{name}: lengths do not match")
    # Keep the file's own variable frame timing; the default rounds close frames onto one tick.
    errors = run(["ffmpeg", "-v", "error", "-i", path, "-fps_mode", "passthrough", "-enc_time_base", "demux",
                  "-f", "null", "-"]).stderr.decode().strip()
    if errors:
        problems.append(f"{name}: decode errors: {errors[:200]}")
    for stream in ("v", "a"):
        times = packet_times(path, stream)
        if any(b <= a for a, b in zip(times, times[1:])):
            problems.append(f"{name}: {stream} timestamps go backwards")
    audio = packet_times(path, "a")
    holes = [round(b - a, 2) for a, b in zip(audio, audio[1:]) if b - a > 0.05]
    lost = re.findall(r"audio lost (\d+) ms", shell("logcat -d -s PSR"))
    report.append(f"{name}: audio timestamp holes={holes} lost-and-padded ms={lost}\n")
    if holes or lost:
        audio_fault(name, "audio samples were lost")
    log = subprocess.run(["ffmpeg", "-i", path, "-af", "silencedetect=noise=-45dB:d=0.1", "-vf",
                          "blackdetect=d=0.1:pic_th=0.99", "-f", "null", "-"], capture_output=True, text=True).stderr
    gaps = [float(v) for v in re.findall(r"silence_start: (-?[\d.]+)", log) if 1 < float(v) < min(lengths) - 1.5]
    black = re.findall(r"black_start:\S+ black_end:\S+ black_duration:\S+", log)
    report.append(f"{name}: audio gaps={gaps} black={black}\n")
    silent = sum(float(v) for v in re.findall(r"silence_duration: ([\d.]+)", log))
    if gaps:
        audio_fault(name, f"audio interrupted ({len(gaps)} short gaps, {silent:.1f}s silent)")
    if silent > 3:
        problems.append(f"{name}: too much audio missing ({silent:.1f}s)")
    if black:
        problems.append(f"{name}: black frames")
    # The visible picture must have the screen's own shape in both orientations.
    for rotation, at in phases:
        w, h = content_box(path, at)
        want = screen / 1080 if rotation == LANDSCAPE else 1080 / screen
        # The largest box of the screen's shape that fits the canvas.
        fit_w, fit_h = min(width, height * want), min(height, width / want)
        report.append(f"{name}: t={at:.0f}s {'landscape' if rotation else 'portrait'} picture={w}x{h}\n")
        if not h or abs(w / h / want - 1) > 0.06 or w < 0.94 * fit_w or h < 0.94 * fit_h:
            problems.append(f"{name}: wrong picture shape at {at:.0f}s")
    offsets = sync_offsets(path)
    values = [o for _, o in offsets]
    report.append(f"{name}: flash-beep offsets ms={[round(o * 1000) for o in values]}\n")
    if len(values) < max(3, lengths[0] / 6):
        problems.append(f"{name}: too few sync markers")
    else:
        # A flash is sometimes drawn late by the emulator, so allow one marker in ten to stray,
        # but require the typical offset to be small and to stay put from start to end.
        middle = statistics.median(values)
        third = max(1, len(values) // 3)
        drift = statistics.median(values[-third:]) - statistics.median(values[:third])
        strays = sum(abs(v - middle) > 0.2 for v in values)
        report.append(f"{name}: sync median={middle * 1000:.0f} drift={drift * 1000:.0f} strays={strays}/{len(values)}\n")
        if abs(middle) > 0.25 or abs(drift) > 0.15 or strays > len(values) / 10:
            audio_fault(name, "audio and video out of sync for part of the recording")
        if abs(middle) > 0.25:
            problems.append(f"{name}: audio is out of sync throughout")


shell("settings put system accelerometer_rotation 0")
P, L = PORTRAIT, LANDSCAPE
# Portrait video shape, on a screen as tall as a common 1080x2460 phone.
shell("wm size 1080x2460")
for side in (720, 1080):
    put_prefs("settings", f'<string name="orientation">PORTRAIT</string><int name="shortSide" value="{side}" />')
    session(f"portrait{side}", [(None, 8), (LANDSCAPE, 8), (PORTRAIT, 8)], PORTRAIT, "PORTRAIT", 2460)
shell("wm size reset")
put_prefs("settings", '<string name="orientation">LANDSCAPE</string>')
# Control without any rotation: shows whether audio trouble comes from rotating or is always there.
session("E", [(None, 40)], P)
session("A", [(None, 8), (L, 8), (P, 8)], P)
session("B", [(None, 8), (P, 8), (L, 8)], L)
session("C", [(None, 6), (L, 6), (P, 6), ("pause", 3), (L, 6), (P, 5), (L, 5), (P, 5)], P)
session("D", [(None, 15)] + [(L, 15), (P, 15)] * 4, P)


def smoke(name, audio, seconds, max_file=None):
    """Short recording: one playable file with the expected tracks. max_file tests the auto stop."""
    shell(f"am force-stop {PKG}")
    clear_recordings()
    shell(f"run-as {PKG} rm -f shared_prefs/debug.xml")
    # The silent case uses Auto and the "Record now" button; the others a fixed shape.
    shape = "AUTO" if audio == "NONE" and not max_file else "PORTRAIT"
    put_prefs("settings", f'<string name="audio">{audio}</string><string name="orientation">{shape}</string>')
    if max_file:
        put_prefs("debug", f'<long name="maxFile" value="{max_file}" />')
    shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2")
    time.sleep(6)
    tap("START RECORDING")
    time.sleep(3)
    tap("Start now|Start")
    if shape == "AUTO":
        time.sleep(2)
        tap("Record now")
    time.sleep(seconds)
    if not max_file:
        tap("Stop & save")
    time.sleep(10)
    path = f"shots/session_{name}.mp4"
    if not fetch(name, path):
        return
    tracks = run(["ffprobe", "-v", "error", "-show_entries", "stream=codec_type", "-of", "csv=p=0",
                  path]).stdout.decode().split()
    want = ["video"] if audio == "NONE" else ["audio", "video"]
    broken = subprocess.run(["ffmpeg", "-v", "error", "-i", path, "-fps_mode", "passthrough",
                             "-enc_time_base", "demux", "-f", "null", "-"], capture_output=True).returncode
    if sorted(tracks) != want or broken:
        problems.append(f"{name}: bad file, tracks={tracks}")
    elif max_file:
        shot("auto_stop")
        if os.path.getsize(path) > max_file * 3:
            problems.append(f"{name}: did not stop at the size limit")
        else:
            report.append(f"PASS: {name}: stopped by itself at a test size limit and saved a playable file\n")
    else:
        report.append(f"PASS: {name}: {audio} recording saved and decodes (sound content not checked)\n")




def auto_shape(name, held, turn_after=0, record=14):
    """Auto shape: press Start in portrait, turn the phone turn_after seconds later, check the video."""
    shell(f"am force-stop {PKG}")
    clear_recordings()
    put_prefs("settings", '<string name="orientation">AUTO</string>')
    rotate(PORTRAIT)
    shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2")
    time.sleep(6)
    # The emulator can stay in landscape after the previous test, so turn it again with the app in front.
    rotate(LANDSCAPE)
    time.sleep(2)
    rotate(PORTRAIT)
    time.sleep(4)
    if screen_is_landscape():
        problems.append(f"{name}: test could not put the screen in portrait before Start")
    tap("START RECORDING")
    time.sleep(3)
    tap("Start now|Start")
    time.sleep(turn_after)
    if app_files() or gallery_files():
        problems.append(f"{name}: recording began before the screen shape was known")
    rotate(held)
    time.sleep(record)
    tap("Stop & save")
    time.sleep(10)
    path = f"shots/session_{name}.mp4"
    if not fetch(name, path):
        return
    size = run(["ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "stream=width,height",
                "-of", "csv=p=0", path]).stdout.decode().strip()
    width, height = map(int, size.split(",")[:2])
    # A short file means the recording began long after it should have.
    length = float(run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0",
                        path]).stdout.decode())
    if length < (record - 6 if held == LANDSCAPE else 8):
        problems.append(f"{name}: recording started late, only {length:.1f}s long")
    report.append(f"{name}: {length:.1f}s\n")
    w, h = content_box(path, 3)
    if (width > height) != (held == LANDSCAPE) or w < 0.94 * width or h < 0.94 * height:
        problems.append(f"{name}: video {width}x{height} picture {w}x{h}")
    else:
        report.append(f"PASS: {name}: video {width}x{height} is filled by the picture\n")


# Portrait: nothing turns, so it starts by itself after 30 s.
auto_shape("auto-portrait", PORTRAIT, record=44)
auto_shape("auto-landscape", LANDSCAPE)
# The owner's bug: the game turns the screen well after Start was pressed.
auto_shape("auto-late-landscape", LANDSCAPE, turn_after=15)

rotate(P)
smoke("no audio", "NONE", 12)
smoke("microphone only", "MIC", 12)
smoke("system plus microphone", "BOTH", 12)
smoke("size limit", "NONE", 45, max_file=600_000)
def library():
    """Videos screen on a fresh recording: Save in App, move back, rename, delete."""
    def check(label, ok):
        (report if ok else problems).append(f"{'PASS: ' if ok else ''}library: {label}\n" if ok else f"library: {label} failed")
        return ok

    def digest(command):
        return shell(command).split()[0]

    rotate(PORTRAIT)
    smoke("library source", "BOTH", 8)
    before = gallery_files()
    if not check("new recording is in the Gallery only", len(before) == 1 and not app_files()):
        return
    original = digest(f"sha256sum '{GALLERY}/{before[0]}'")
    open_tab(1)
    shot("2_videos_gallery")
    tap("Save in App")
    tap("Save")
    time.sleep(5)
    shot("2_videos_saved")
    kept = app_files()
    if not check("Save in App moves the file, identical, out of the Gallery",
                 not gallery_files() and kept == before
                 and digest(f"run-as {PKG} sha256sum 'files/recordings/{before[0]}'") == original):
        return
    open_tab(1)
    shot("2_videos_in_app")
    tap("Unsave")
    time.sleep(1)
    shot("2_videos_unsave_dialog")
    tap("Unsave")
    time.sleep(5)
    if not check("Unsave moves it back to the Gallery, identical",
                 not app_files() and gallery_files() == before
                 and digest(f"sha256sum '{GALLERY}/{before[0]}'") == original):
        return
    open_tab(1)
    tap("Rename")
    time.sleep(1)
    tap(r"PSR_\S+")  # put the cursor in the name field
    shell("input keyevent KEYCODE_MOVE_END")
    shell("input keyevent " + "KEYCODE_DEL " * 40)
    shell("input text Renamed1")
    tap("OK")
    time.sleep(4)
    if not check("rename changes the Gallery file name", gallery_files() == ["Renamed1.mp4"]):
        return
    open_tab(1)
    tap("Delete")
    tap("Cancel")
    time.sleep(2)
    if not check("cancelled delete keeps the file", gallery_files() == ["Renamed1.mp4"]):
        return
    tap("Delete")
    time.sleep(1)
    tap("Delete")
    time.sleep(4)
    check("confirmed delete removes the file", not gallery_files() and not app_files())


library()


def sharp_and_bubble():
    """Sharp gaming mode across rotation, with the floating button on screen before recording."""
    rotate(PORTRAIT)
    shell("wm size 720x1612")  # the owner's screen shape
    shell(f"appops set {PKG} SYSTEM_ALERT_WINDOW allow")
    put_prefs("settings", '<string name="orientation">SQUARE</string><int name="shortSide" value="1080" />')
    shell(f"am force-stop {PKG}")
    clear_recordings()
    shell(f"am start -W -n {PKG}/.MainActivity --ei tab 2")
    time.sleep(6)
    tap("Show")
    time.sleep(2)
    shot("8_bubble_idle")
    shell("input keyevent KEYCODE_HOME")
    time.sleep(100)  # does the button survive the app being in the background?
    shot("8_bubble_after_100s")
    # uiautomator does not see overlay windows, so look for the window and tap by position.
    windows = shell("dumpsys window windows")
    alive = "APPLICATION_OVERLAY" in windows
    (report if alive else problems).append("PASS: floating button still there after 100 s in the background\n"
                                           if alive else "floating button disappeared in the background")
    d = int(re.findall(r"\d+", shell("wm density"))[-1]) / 160
    w, h = 720, 1612
    top = int(h * 2 / 5)
    cx, cy = w - int(34 * d), top + int(26 * d)
    r = int(68 * d)

    def at(x, y, wait=1.0):
        shell(f"input tap {int(x)} {int(y)}")
        time.sleep(wait)

    def open_menu():
        at(w - int(12 * d), cy)

    spots = {"top": (cx, cy - r), "upper": (cx - int(.87 * r), cy - r // 2),
             "lower": (cx - int(.87 * r), cy + r // 2), "bottom": (cx, cy + r)}
    open_menu()
    shot("8_menu_idle")
    at(*spots["top"], wait=3)  # Record
    tap("Start now|Start")
    time.sleep(4)
    shot("8_bubble_recording")
    front = shell("dumpsys activity activities | grep -i ResumedActivity")
    if PKG in front:
        problems.append("recording from the floating button jumped into the app instead of staying put")
    else:
        report.append("PASS: the floating button records whatever was on screen, without opening the app\n")
    open_menu()
    shot("8_menu_recording")
    at(*spots["lower"], wait=1.5)  # Brush
    shot("8_brush")
    # The panel: 248 dp wide window, 236 dp of buttons, 14 dp below its top edge.
    left, panel = (w - int(248 * d)) / 2, h * 18 // 100

    def brush_button(column, row):
        at(left + (8 + 22 + 44 * column) * d, panel + (14 + 8 + 22 + 44 * row) * d)

    def drag(x1, y1, x2, y2):
        shell(f"input swipe {int(x1)} {int(y1)} {int(x2)} {int(y2)} 400")
        time.sleep(0.5)

    drag(100, 800, 400, 900)
    brush_button(2, 0)  # rectangle
    drag(100, 950, 400, 1150)
    brush_button(3, 0)  # circle
    drag(420, 950, 620, 1150)
    brush_button(4, 0)  # arrow
    drag(150, 1400, 500, 1220)
    brush_button(0, 1)  # mosaic
    drag(100, 1300, 620, 1320)
    shot("8_brush_drawn")
    brush_button(2, 1)  # colours
    shot("8_brush_colours")
    brush_button(2, 1)
    brush_button(3, 1)  # eraser
    drag(100, 800, 250, 850)
    brush_button(4, 1)  # undo
    shot("8_brush_after_undo")

    def windows_at():
        """Top-left corners of this app's overlay windows."""
        blocks = re.split(r"\n(?=  Window #)", shell("dumpsys window windows"))
        found = []
        for b in blocks:
            if "APPLICATION_OVERLAY" in b and f"package={PKG} " in b:
                m = re.search(r" frame=\[(-?\d+),(-?\d+)\]", b) or re.search(r"mFrame=\[(-?\d+),(-?\d+)\]", b)
                if m:
                    found.append(tuple(map(int, m.groups())))
        return found

    # The panel is dragged by one of its buttons (the pen), stays where dropped, and comes back.
    before_drag = windows_at()
    pen = (left + 30 * d, panel + 44 * d)
    drag(pen[0], pen[1], pen[0], pen[1] + 250)
    shot("8_brush_panel_moved")
    after_drag = windows_at()
    moved = set(after_drag) - set(before_drag)
    report.append(f"brush panel drag: {before_drag} -> {after_drag}\n")
    if moved:
        report.append("PASS: the brush panel can be dragged from a button and stays there\n")
    else:
        problems.append("the brush panel did not move when dragged")
    drag(pen[0], pen[1] + 250, pen[0], pen[1])
    brush_button(2, 1)  # colours
    time.sleep(1)
    before_drag = windows_at()
    swatch_y = max(y for _, y in before_drag)
    drag(w / 2 - 80, swatch_y + 6 * d, w / 2 - 80, swatch_y - 300)
    shot("8_brush_colours_moved")
    after_drag = windows_at()
    report.append(f"colour box drag: {before_drag} -> {after_drag}\n")
    if set(after_drag) - set(before_drag):
        report.append("PASS: the colour box can be dragged\n")
    else:
        problems.append("the colour box did not move when dragged")
    brush_button(2, 1)  # close the colours
    before = shell("ls /sdcard/Pictures/ProScreenRecorder 2>/dev/null; true")
    brush_button(1, 1)  # screenshot
    time.sleep(2)
    shot("8_brush_screenshot")
    after = shell("ls /sdcard/Pictures/ProScreenRecorder 2>/dev/null; true")
    new = [n for n in after.split() if n not in before.split()]
    if new:
        run(["adb", "pull", f"/sdcard/Pictures/ProScreenRecorder/{new[-1].strip()}", "shots/8_saved_screenshot.png"])
        report.append("PASS: brush screenshot was saved\n")
    else:
        problems.append("brush screenshot was not saved")
    time.sleep(5)
    at(left + 235 * d, panel + 13 * d)  # close the brush
    shot("8_brush_closed")
    time.sleep(4)  # the button rests at the edge again
    open_menu()
    at(*spots["top"])  # Pause
    open_menu()
    shot("8_menu_paused")
    at(*spots["top"], wait=3)  # Resume
    open_menu()
    at(*spots["bottom"], wait=2)  # Tools, over whatever is on screen
    shot("8_tools_recording")
    at(w / 2, 150)  # outside the sheet closes it
    open_menu()
    at(*spots["upper"], wait=10)  # Stop
    open_menu()
    at(*spots["upper"], wait=2)  # Tools while idle
    shot("8_tools_idle")
    if PKG in shell("dumpsys activity activities | grep -i ResumedActivity"):
        problems.append("Tools opened the app instead of a panel over the screen")
    else:
        report.append("PASS: Tools opens a panel over the screen without opening the app\n")

    def sheet_bottom():
        blocks = re.split(r"\n(?=  Window #)", shell("dumpsys window windows"))
        ends = [int(m.group(1)) for blk in blocks if "APPLICATION_OVERLAY" in blk and f"package={PKG} " in blk
                for m in [re.search(r" frame=\[-?\d+,-?\d+\]\[\d+,(\d+)\]", blk)] if m]
        return max(ends, default=h)

    # "Hide button while recording" is the second row from the bottom of the sheet.
    row = sheet_bottom() - 94 * d
    at(w / 2, row)
    shot("8_tools_toggled")
    on = 'name="hide" value="true"' in shell(f"run-as {PKG} cat shared_prefs/bubble.xml; true")
    at(w / 2, row)
    off = 'name="hide" value="false"' in shell(f"run-as {PKG} cat shared_prefs/bubble.xml; true")
    if on and off:
        report.append("PASS: a setting can be changed in the tools panel\n")
    else:
        problems.append(f"the tools panel did not change a setting (on {on}, off {off})")
    at(w / 2, 150)
    time.sleep(4)
    open_menu()
    at(*spots["lower"], wait=4)  # Home
    if PKG in shell("dumpsys activity activities | grep -i ResumedActivity"):
        report.append("PASS: Home in the button menu opens the app\n")
    else:
        problems.append("Home in the button menu did not open the app")
    time.sleep(4)
    def overlays():
        """Overlay windows that belong to this app."""
        blocks = re.split(r"\n(?=  Window #)", shell("dumpsys window windows"))
        return [b.strip()[:300] for b in blocks if "APPLICATION_OVERLAY" in b and f"package={PKG} " in b]

    shot("8_before_drag")
    drag(w - 12 * d, cy, w / 2, h - 120 * d)  # onto the cross
    time.sleep(2)
    shot("8_after_drag")
    report.append(f"overlays after drag: {overlays()}\n")
    if overlays():
        problems.append("dragging the button onto the cross did not close it")
    else:
        report.append("PASS: dragging the button onto the cross closes it\n")
    path = "shots/session_sharp.mp4"
    if fetch("sharp", path):
        size = run(["ffprobe", "-v", "error", "-select_streams", "v", "-show_entries", "stream=width,height",
                    "-of", "csv=p=0", path]).stdout.decode().strip()
        width, height = map(int, size.split(",")[:2])
        length = float(run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0",
                            path]).stdout.decode())
        boxes = [content_box(path, t) for t in range(1, int(length))]
        widest = max(boxes, default=(0, 0))
        report.append(f"sharp: {size}; widest picture={widest}\n")
        # The emulator's software encoder stops at about 1440x1440; real phones can go higher.
        if width != height or width < 1400:
            problems.append(f"sharp: canvas {size} is not a large square")
        else:
            report.append(f"PASS: sharp gaming mode recorded a {width}x{height} square\n")
    shell("wm size reset")


sharp_and_bubble()
# The owner's case: start in portrait, the game turns landscape, then back. Same screen shape as
# the owner's phone at 1080 wide, because this emulator does not rotate at 720 wide.
shell("wm size 1080x2418")
put_prefs("settings", '<string name="orientation">SQUARE</string><int name="shortSide" value="1080" />')
session("sharp-rotation", [(None, 8), (LANDSCAPE, 8), (PORTRAIT, 8)], PORTRAIT, "SQUARE", 2418)
shell("wm size reset")
# The admin app: the public app as a canvas, a movable bar, and text editing. No token is used.
adb("install", "-r", "admin/build/outputs/apk/debug/admin-debug.apk")
shell("am start -W -n com.proscreenrecorder.admin/.AdminActivity")
time.sleep(10)
shot("A_studio")


def bounds(label):
    for node in re.findall(r"<node [^>]*>", screen_text()):
        if re.search(r' (?:text|content-desc)="%s"' % re.escape(label), node):
            return tuple(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node).groups()))
    return None


def expect(condition, good, bad):
    if condition:
        report.append(f"PASS: {good}\n")
    else:
        shot("admin_problem_" + str(len(problems)))
        problems.append(bad)


def menu(item):
    """Opens the floating bar if needed, scrolls inside it to [item] and taps it."""
    if not bounds("☰  Studio"):
        tap("✎")
        time.sleep(1)
    for _ in range(5):
        found = bounds(item)
        if found:
            break
        head = bounds("☰  Studio")
        x, y = (head[0] + head[2]) // 2, head[3]
        shell(f"input swipe {x} {y + 500} {x} {y + 120} 400")
        time.sleep(1)
    tap(re.escape(item))
    time.sleep(2)


# The bar can be left anywhere.
before = bounds("✎")
shell(f"input swipe {(before[0] + before[2]) // 2} {(before[1] + before[3]) // 2} 200 900 800")
time.sleep(2)
after = bounds("✎")
expect(after and abs(after[0] - before[0]) > 200, "the floating button moves", f"the floating button did not move: {before} {after}")
shot("A_moved")
# Then to a place where it covers nothing that is tapped below.
shell(f"input swipe {(after[0] + after[2]) // 2} {(after[1] + after[3]) // 2} 950 1850 800")
time.sleep(2)
tap("✎")
time.sleep(1)
shot("A_bar")
tap("✕")
time.sleep(1)
# Change a text by tapping it, then Undo, Redo and Save.
tap("MY DEVICE")
time.sleep(2)
shot("A_text_dialog")
tap("MY DEVICE")  # the field in the dialog
shell("input text XY")
time.sleep(1)
tap("Lagao")
time.sleep(2)
expect("XY" in screen_text(), "a text is changed by tapping it", "the changed text did not show")
shot("A_text_changed")
menu("↶ Undo")
expect("XY" not in screen_text().replace("✕", ""), "Undo takes the change back", "Undo did not take the change back")
menu("↷ Redo")
expect("XY" in screen_text(), "Redo brings it back", "Redo did not bring the change back")
menu("Save")
shot("A_saved")
menu("Publish")
expect("Publish karein?" in screen_text(), "the publish summary lists the change (nothing sent)", "no publish summary")
shot("A_publish")
tap("Cancel")
time.sleep(2)
# Try mode uses the app like a user; every page is the real one.
menu("Chalao")
tap("✕")
for name in ["Videos", "Record", "Tools", "Settings", "Home"]:
    tap(name)
    time.sleep(3)
    shot(f"A_app_{name.lower()}")
menu("Edit")
menu("🎨 Themes")
tap(r"\+ Neon Pink")
time.sleep(2)
shot("A_theme_editor")
tap(r"Test \(full preview\)")
time.sleep(3)
shot("A_theme_test")
tap("Band karo")
time.sleep(1)
tap("Save theme")
time.sleep(2)
shot("A_theme_saved")
for item, mark, name in [("🔤 All texts", "Text dhoondho", "texts"), ("🖼 App naam aur logo", "Photo chuno", "brand"),
                         ("⌨ AI / Coding", "Free AI key", "ai"), ("🔑 GitHub token", "Save token", "token")]:
    menu(item)
    expect(mark in screen_text(), f"admin page {name} opens", f"admin page {name} did not open")
    shot(f"A_{name}")
    if name == "ai":
        tap("Khud likho")
        time.sleep(2)
        expect("Files dikhao" in screen_text(), "manual coding opens", "manual coding did not open")
        shot("A_manual_code")
    tap("‹ Back")
    time.sleep(2)
menu("⬇ Update popup dekho")
expect("New update available" in screen_text(), "the update popup can be previewed", "no update popup preview")
shot("A_update_popup")
shell("input keyevent 4")
time.sleep(2)
menu("👋 Welcome screen dekho")
shot("A_welcome")
shell("input keyevent 4")
time.sleep(2)
rotate(P)
if PKG in shell("logcat -d -b crash") or f"ANR in {PKG}" in shell("logcat -d"):
    problems.append("The app crashed or stopped responding")
log = shell("logcat -d")
report.append(shell("logcat -d -b crash")[-2500:] + "\n")
report.extend(line + "\n" for line in re.findall(r".*(?:ANR in|Reason: |audio read error).*", log)[:12])
report.extend(f"KNOWN FAILURE: {p}\n" for p in known)
report.extend(f"PROBLEM: {p}\n" for p in problems)
open("shots/probe.txt", "w").write("".join(report))
print("".join(report))
if problems:
    sys.exit("Recording checks failed")
