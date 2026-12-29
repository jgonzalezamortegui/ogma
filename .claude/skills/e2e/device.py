"""Drives Ogma on an Android emulator for the e2e tests. Needs only Python and the Android SDK.

    python device.py STEP [ARG...] [+ STEP [ARG...]]...

Steps run in order and stop at the first one that fails. Labels are matched against the visible text
or the description of whatever is on screen; add #2 for the second match, #last for the last one.

  install              Install the debug build over what is there, keeping its data
  uninstall            Remove Ogma and all of its data from the emulator
  fresh [ask]          Erase Ogma's data and allow the microphone. With "ask" nothing is allowed yet
  restart              Open Ogma anew, on its first screen
  open / kill          Open it where it was left / stop it completely
  tap LABEL            Tap it, waiting up to 10 s for it to appear
  point X Y            Tap a position, for what "texts" can't list. Take it from a full-size "shot"
  hold LABEL           Press and hold it
  type TEXT            Type into the focused field
  back / home          The system buttons
  swipe up|down        Scroll the screen
  wait SECONDS         Only for things without a visible sign
  see TEXT [SECONDS]   Fail unless it is or becomes visible (10 s)
  gone TEXT [SECONDS]  Fail unless it isn't or stops being visible (10 s)
  texts                Print everything on screen, top to bottom
  shot NAME            Save a screenshot and print its path. Look at it with Read
  sample NAME          Put sample-NAME.zip, a backup with ideas and real speech, in Downloads
  tune NAME            Put tune-NAME.zip in Downloads: an idea with one recording of someone singing nine notes
  pick FILE            Choose a file from Downloads in Android's file picker
  keyboard             Print whether the keyboard is open
  motion on|off        Android's animations
  text SIZE            Android's text size: 1.0 is normal, 2.0 the largest
  notification TEXT    Fail unless Ogma has a notification with it. The shade itself is slow to read
  shell COMMAND        Any adb shell command
  crashes              Fail if Ogma crashed since the last "crashes" or "fresh"
"""
import array, json, math, os, pathlib, re, shutil, subprocess, sys, tempfile, time, wave, zipfile

APP = "app.ogma"
ROOT = pathlib.Path(__file__).resolve().parents[3]
OUT = pathlib.Path(tempfile.gettempdir()) / "ogma-e2e"
sys.stdout.reconfigure(encoding="utf-8", errors="replace")


class Failed(Exception):
    pass


def find_adb():
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or (
        os.path.join(os.environ["LOCALAPPDATA"], "Android", "Sdk") if "LOCALAPPDATA" in os.environ
        else os.path.expanduser("~/Library/Android/sdk" if sys.platform == "darwin" else "~/Android/Sdk"))
    found = shutil.which("adb", path=os.path.join(sdk, "platform-tools")) or shutil.which("adb")
    return found or sys.exit("adb not found. Set ANDROID_HOME.")


ADB = find_adb()


def find_emulator():
    """Only ever an emulator. The person's own phone holds their real notes."""
    lines = subprocess.run([ADB, "devices"], capture_output=True, text=True).stdout.splitlines()
    ready = [line.split()[0] for line in lines if line.startswith("emulator-") and line.split()[-1] == "device"]
    wanted = os.environ.get("OGMA_EMULATOR")
    if wanted:
        return wanted if wanted in ready else sys.exit(f"{wanted} is not a running emulator. Running: {ready}")
    if len(ready) != 1:
        sys.exit(f"Exactly one running emulator is needed, or OGMA_EMULATOR to choose one. Running: {ready}")
    return ready[0]


SERIAL = find_emulator()


def adb(*args, check=True):
    done = subprocess.run([ADB, "-s", SERIAL, *args], capture_output=True)
    out = (done.stdout + done.stderr).decode("utf-8", "replace").strip()
    if check and done.returncode:
        raise Failed(f"adb {' '.join(args)}: {out[-400:]}")
    return out


def shell(command, check=False):
    return adb("shell", command, check=check)


def fast(command):
    """Gives up after 6 s, since a screen that never rests can keep Android waiting."""
    return shell(f"timeout 6 {command}")


def nodes():
    for _ in range(5):
        xml = fast("uiautomator dump /data/local/tmp/ui.xml >/dev/null 2>&1; cat /data/local/tmp/ui.xml; rm -f /data/local/tmp/ui.xml")
        found = []
        for tag in re.findall(r"<node[^>]*>", xml):
            get = lambda name: re.sub(r"&#(\d+);", lambda m: chr(int(m[1])), (re.search(rf' {name}="([^"]*)"', tag) or ["", ""])[1]) \
                .replace("&quot;", '"').replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            box = [int(n) for n in re.findall(r"\d+", get("bounds"))]
            for text in dict.fromkeys(filter(None, (get("text"), get("content-desc")))):
                found.append((text, box))
        if found:
            return found
        time.sleep(0.4)
    return []


def matches(label):
    label, _, which = label.partition("#")
    now = nodes()
    hits = [box for text, box in now if text == label] or [box for text, box in now if label.lower() in text.lower()]
    index = -1 if which == "last" else int(which or 1) - 1
    return hits[index] if hits and index < len(hits) else None


def until(ready, seconds):
    end = time.time() + float(seconds)
    while True:
        value = ready()
        if value:
            return value
        if time.time() > end:
            return None
        time.sleep(0.3)


def place(label):
    box = until(lambda: matches(label), 10)
    if not box:
        raise Failed(f'"{label}" is not on screen. There is: {" | ".join(t for t, _ in nodes())[:600]}')
    return (box[0] + box[2]) // 2, (box[1] + box[3]) // 2


def tap(label):
    shell("input tap %d %d" % place(label))
    time.sleep(0.9)


def hold(label):
    x, y = place(label)
    shell(f"input swipe {x} {y} {x} {y} 800")
    time.sleep(0.9)


def see(text, seconds=10):
    if not until(lambda: matches(text), seconds):
        raise Failed(f'expected "{text}". There is: {" | ".join(t for t, _ in nodes())[:600]}')


def gone(text, seconds=10):
    if not until(lambda: not matches(text), seconds):
        raise Failed(f'"{text}" is still on screen')


def install():
    apk = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
    if not apk.exists():
        raise Failed("No debug build. Run: ./gradlew :app:assembleDebug")
    out = adb("install", "-r", "-t", str(apk), check=False)
    if "INCOMPATIBLE" in out:
        raise Failed("The emulator has a build signed with another key. If nothing on it is needed: uninstall + install")
    if "Success" not in out:
        raise Failed(out[-400:])


def fresh(mode=""):
    shell("cmd statusbar collapse")
    if "Success" not in shell(f"pm clear {APP}"):
        raise Failed("Ogma is not installed")
    if mode != "ask":
        for name in ("RECORD_AUDIO", "POST_NOTIFICATIONS"):
            shell(f"pm grant {APP} android.permission.{name}", check=True)
    shell("logcat -b crash -c")


def open_app():
    shell("cmd statusbar collapse")
    in_front = lambda: re.search(rf"ResumedActivity.* {APP}/", shell("dumpsys activity activities"))
    # Right after installing or clearing, Android may still close the app it was just asked to open.
    for _ in range(2):
        shell(f"am start -W -n {APP}/.MainActivity", check=True)
        time.sleep(1.5)
        if in_front():
            return
    raise Failed('Ogma did not open. Run "crashes" to see why')


def sample(name):
    """NAME only tells samples apart: every call makes new notes, so restoring one always adds them."""
    voices = ROOT / "core/transcription/src/androidTest/assets"
    now = int(time.time() * 1000)
    ideas = [dict(id=1, title="Night garden", color=3, pinned=True, createdAt=now + 1),
             dict(id=2, title="Historias del barrio", color=1, pinned=False, createdAt=now + 2),
             dict(id=3, title="Slow lamp", color=2, pinned=False, createdAt=now + 3)]
    typed = [(1, "Path stones that hold the warmth of the day."), (1, "Jasmine by the door"), (3, "Buy oak")]
    notes = [dict(idea=i, text=t, audio=None, durationMs=0, levels="", status="Ready", createdAt=now + 10 + n) for n, (i, t) in enumerate(typed)]
    path = OUT / f"sample-{name}.zip"
    with zipfile.ZipFile(path, "w") as out:
        for n, (idea, voice) in enumerate([(2, "es"), (None, "en")]):
            file = voices / f"{voice}.wav"
            with wave.open(str(file)) as sound:
                length = sound.getnframes() * 1000 // sound.getframerate()
            audio = f"note-{now + 20 + n}.wav"
            out.write(file, "recordings/" + audio)
            levels = "".join("%x" % ((k * 7 + k * k * 3) % 11 + 3) for k in range(60))
            notes.append(dict(idea=idea, text="", audio=audio, durationMs=length, levels=levels, status="Pending", createdAt=now + 20 + n))
        out.writestr("ogma.json", json.dumps(dict(format=1, ideas=ideas, notes=notes)))
    adb("push", str(path), f"/sdcard/Download/{path.name}")
    print(path.name)


def tune(name):
    """An imitation of a voice, with vibrato, slides and a little breath. Nobody sang it."""
    rate, at, phase, pitch, loud, k = 16_000, 0.4, 0.0, 62.0, 0.0, 0
    song = []
    for key, length, gap in [(62, .6, .05), (65, .3, 0), (67, .3, 0), (69, 1.3, .1), (69, .4, .1), (72, .3, 0), (70, .3, 0), (69, .7, .2), (62, 2, 0)]:
        song.append((key, at, at + length))
        at += length + gap
    sound = array.array("h")
    for i in range(int((at + 0.5) * rate)):
        t = i / rate
        while k + 1 < len(song) and t >= song[k + 1][1]:
            k += 1
        key, start, end = song[k]
        pitch += (key - pitch) * 0.0036
        loud += ((start <= t < end) - loud) * 0.005
        f = 440 * 2 ** ((pitch + 0.3 * min(1, max(0, (t - start - 0.2) * 3)) * math.sin(34 * t) - 69) / 12)
        phase += f / rate
        voice = sum((1 + 3 * math.exp(-((h * f - 700) / 200) ** 2)) / h * math.sin(2 * math.pi * h * phase) for h in range(1, 9))
        sound.append(int(loud * (voice * 3000 + (i * 7919 % 613 - 306))))
    peaks = [max(map(abs, sound[n * len(sound) // 60:(n + 1) * len(sound) // 60])) for n in range(60)]
    now = int(time.time() * 1000)
    audio = f"note-{now}.wav"
    file = OUT / audio
    with wave.open(str(file), "wb") as out:
        out.setparams((1, 2, rate, 0, "NONE", None))
        out.writeframes(sound.tobytes())
    path = OUT / f"tune-{name}.zip"
    with zipfile.ZipFile(path, "w") as out:
        out.write(file, "recordings/" + audio)
        out.writestr("ogma.json", json.dumps(dict(format=1, ideas=[dict(id=1, title="Evening tune", color=4, pinned=False, createdAt=now)], notes=[
            dict(idea=1, text="", audio=audio, durationMs=len(sound) * 1000 // rate, levels="".join("%x" % (15 * p // max(peaks)) for p in peaks), status="Ready", createdAt=now + 1)])))
    file.unlink()
    adb("push", str(path), f"/sdcard/Download/{path.name}")
    print(path.name)


def pick(name):
    if not until(lambda: matches(name), 4):
        tap("Show roots")
        tap("Downloads")
    tap(name)
    time.sleep(1)


def shot(name):
    path = OUT / f"{name}.png"
    path.write_bytes(subprocess.run([ADB, "-s", SERIAL, "exec-out", "screencap", "-p"], capture_output=True).stdout)
    print(path)


def notification(text):
    def shown():
        mine = re.findall(rf"NotificationRecord\([^\n]*pkg={APP}\b.*?(?=NotificationRecord\(|\Z)", shell("dumpsys notification --noredact"), re.S)
        return any(text in one for one in mine)
    if not until(shown, 5):
        raise Failed(f'no notification of Ogma says "{text}"')


def crashes():
    log = shell("logcat -d -b crash")
    shell("logcat -b crash -c")
    if re.search(rf"(Process: |>>> ){APP}\b(?!\.)", log):
        raise Failed("Ogma crashed:\n" + log[-3000:])


def motion(state):
    for name in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        shell(f"settings put global {name} {1 if state == 'on' else 0}")


def swipe(way):
    width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])
    high, low = int(height * 0.3), int(height * 0.65)
    a, b = (low, high) if way == "up" else (high, low)
    shell(f"input swipe {width // 2} {a} {width // 2} {b} 250")
    time.sleep(0.8)


STEPS = {
    "install": install, "uninstall": lambda: print(adb("uninstall", APP, check=False)), "fresh": fresh,
    "open": open_app, "restart": lambda: (shell(f"am force-stop {APP}"), open_app()), "kill": lambda: shell(f"am force-stop {APP}"),
    "tap": tap, "point": lambda x, y: (shell(f"input tap {int(x)} {int(y)}"), time.sleep(0.9)), "hold": hold, "see": see, "gone": gone, "swipe": swipe,
    "type": lambda text: (shell("input text '" + text.replace("'", "").replace(" ", "%s") + "'"), time.sleep(0.7)),
    "back": lambda: (shell("input keyevent BACK"), time.sleep(0.9)),
    "home": lambda: (shell("input keyevent HOME"), time.sleep(0.9)),
    "wait": lambda seconds: time.sleep(float(seconds)),
    "texts": lambda: print(" | ".join(text for text, _ in nodes())),
    "keyboard": lambda: print("open" if "mInputShown=true" in shell("dumpsys input_method") else "closed"),
    "text": lambda size: shell(f"settings put system font_scale {float(size)}"),
    "shell": lambda command: print(shell(command)),
    "shot": shot, "notification": notification, "sample": sample, "tune": tune, "pick": pick, "motion": motion, "crashes": crashes,
}


def main(words):
    if not words or words[0] in ("help", "-h", "--help"):
        return print(__doc__)
    OUT.mkdir(exist_ok=True)
    steps, step = [], []
    for word in [*words, "+"]:
        if word == "+":
            if step:
                steps.append(step)
            step = []
        else:
            step.append(word)
    for name, *args in steps:
        if name not in STEPS:
            sys.exit(f"No step called {name}. See: python device.py help")
        try:
            STEPS[name](*args)
        except Failed as problem:
            sys.exit(f"FAILED at {' '.join([name, *args])}: {problem}")
    print("ok")


main(sys.argv[1:])
