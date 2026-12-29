"""Plays recordings into the live microphone path of Nikhil (silent, nothing is carried out) and shows what it understood and how fast.
Run it from the main folder:  CLIPS=folder python -P -u android/test/live.py wake|talk [names...]
wake: every recording meets a sleeping Nikhil. talk: Nikhil is woken once with the recording FIRST, then the sentences follow each other.
CLIPS: a folder with NAME.pcm files (16 kHz, 16 bit, mono), never inside the project. TAIL: seconds of silence at the end of each one.
Before: adb shell setprop log.tag.Jarvis DEBUG. Afterwards: INFO, and delete debug.txt, dry and test.pcm on the phone."""
import subprocess, sys, os, time, re, datetime
A = os.path.abspath("tools/platform-tools/adb.exe"); F = "/sdcard/Android/data/com.jarvis.phone/files"; env = dict(os.environ, MSYS_NO_PATHCONV="1"); D = os.environ["CLIPS"]; GAP = float(os.environ.get("GAP", "3.2")); TAIL = float(os.environ.get("TAIL", ".66")); FIRST = os.environ.get("FIRST", "n-2")
def sh(c): return subprocess.run([A, "shell", c], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=25, env=env).stdout
def push(f): subprocess.run([A, "push", f, F + "/new.pcm"], capture_output=True, env=env); sh(f"mv {F}/new.pcm {F}/test.pcm; touch {F}/test.pcm")
def lines(): return [l.rstrip() for l in sh(f"tail -n +{seen + 1} {F}/debug.txt | grep -v scene").splitlines()]
def at(l): h, m, s = l[:12].split(":"); return int(h) * 3600 + int(m) * 60 + float(s)
def play(n, wait):
    """Returns the log lines of this recording and the moment your voice ends."""
    global seen
    seen = int(sh(f"wc -l < {F}/debug.txt").strip() or 0); push(f"{D}/{n}.pcm"); long_ = os.path.getsize(f"{D}/{n}.pcm") / 32000; t0 = time.time(); got = []
    while time.time() - t0 < long_ + 9:
        time.sleep(.35); got = lines(); b = [l for l in got if "clip starts" in l]
        if b and any("clip ends" in l for l in got):
            e = [l for l in got if "clip ends" in l][0]; done = [l for l in got if wait in l and l > b[0]]
            if done and time.time() - t0 > long_ + .5 or not done and time.time() - t0 > long_ + GAP: return got, at(b[0]) + long_ - TAIL
    return got, 0
mode = sys.argv[1]; names = sys.argv[2:]; sh(f"touch {F}/dry"); ok = 0
if mode == "wake":
    names = names or sorted(f[:-4] for f in os.listdir(D) if f.startswith("n-"))
    for n in names:
        sh(f"touch {F}/sleep"); time.sleep(1.6); got, end = play(n, os.environ.get("WAIT", "woke")); w = [l for l in got if re.search(r" woke by| its name after all", l)]; ok += bool(w) and at(w[0]) < end + 3; print(f"{n:5}", f"WOKE {1000 * (at(w[0]) - end):5.0f} ms after the voice: {w[0][13:]}" if w else "missed: " + " / ".join(l[13:90] for l in got if re.search("almost|not its name|heard|phrase", l)), "|", " / ".join(l[13:] for l in got if "dry|" in l), flush=True)
    print(ok, "of", len(names), "woke")
else:
    names = names or sorted(f[:-4] for f in os.listdir(D) if f.endswith(".pcm") and not f.startswith("n-"))
    sh(f"touch {F}/sleep"); time.sleep(1.6); got, end = play(FIRST, "woke"); print("awake" if any("woke" in l for l in got) else "NOT AWAKE", flush=True); time.sleep(1.5)
    for n in names:
        if "awake" not in "".join(l for l in lines() if "loudness" in l)[-60:] and any("asleep" in l or "sleep" in l for l in lines()): sh(f"input keyevent 0"); play(FIRST, "woke"); time.sleep(1.2)
        got, end = play(n, "dry|"); d = [l for l in got if "dry|" in l]; ok += bool(d); print(f"{n:5}", " + ".join(f"{1000 * (at(l) - end):5.0f} ms {l[l.index('dry|') + 4:]}" for l in d) if d else "NOTHING: " + " / ".join(l[13:150] for l in got if re.search("first pass|heard|nobody|background|nothing|sleep|using|steer|answer", l)), flush=True)
    print(ok, "of", len(names), "understood something")
