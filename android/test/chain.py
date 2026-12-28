"""Silent voice tests for Nikhil over USB: plays recordings into its microphone and shows what it understood, did and answered.
Run it from the main folder:  python -P -u android/test/chain.py CLIPS_FOLDER n-en2=woke "te-time=." wait=5 "playmusic=Playing" shot=NAME -v
  name=pattern  one recording and what the reply has to contain ("woke" for the name alone)    wait=5  five seconds later, what is the music doing?    shot=NAME  a picture, next to the clips folder
Before: adb shell setprop log.tag.Jarvis DEBUG. Afterwards: INFO, and delete debug.txt and the .pcm files on the phone.
The recordings are made by the phone's own voices, without a sound: copy clips.txt as probe.txt into Nikhil's files folder, set DEBUG and open Nikhil. Pull the clip-NAME.pcm files and take "clip-" off their names.
Never taps the screen. Stops when an app that is not part of the test is in front, because then someone may be using the phone."""
import subprocess, sys, time, re, os
A = os.path.abspath("tools/platform-tools/adb.exe"); F = "/sdcard/Android/data/com.jarvis.phone/files"
SAFE = {"com.jarvis.phone", "app.vitune.android", "com.google.android.youtube", "com.android.chrome", "com.google.android.apps.maps", "com.bbk.launcher2", "com.android.launcher3", "com.android.deskclock"}
def sh(c, t=25): return subprocess.run([A, "shell", c], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=t).stdout.replace("\r", "")
def front():
    m = re.search(r"topResumedActivity=.*? u\d+ ([^/ ]+)/", sh("dumpsys activity activities | grep topResumedActivity=")); return m.group(1) if m else "nothing (locked?)"
def media():
    t = sh("dumpsys media_session"); i = t.find("package=app.vitune.android")
    if i < 0: return "no player", 0, ""
    b = t[i:i + 3000]; s = re.search(r"state=PlaybackState \{state=([A-Z_]*)\(?(\d+)\)?, position=(-?\d+)", b); d = re.search(r"description=([^\n]*)", b)
    return ({"3": "PLAYING", "2": "PAUSED", "6": "LOADING"}.get(s.group(2), s.group(1) or s.group(2)) if s else "?"), int(s.group(3)) if s else 0, d.group(1).split(", null")[0] if d else ""
def guard():
    f = front()
    if f not in SAFE: sys.exit(f"STOPPED: {f} is in front, so someone may be using the phone")
    return f
def size(): return int((sh(f"stat -c %s {F}/debug.txt") or "0").strip() or 0)
def test(clips, name, want, wait=28):
    guard(); sh("input keyevent KEYCODE_WAKEUP"); at = size(); t0 = time.time()
    subprocess.run([A, "push", os.path.join(clips, name + ".pcm"), f"{F}/next.pcm"], capture_output=True, timeout=25); sh(f"touch {F}/next.pcm && mv {F}/next.pcm {F}/test.pcm")
    out = ""
    while time.time() - t0 < wait:
        time.sleep(.7); out = sh(f"tail -c +{at + 1} {F}/debug.txt"); k = out.find("clip starts"); out = out[out.rfind("\n", 0, k) + 1:] if k >= 0 else ""
        if " reply: " in out or (want == "woke" and " woke" in out and "clip ends" in out): break
    for _ in range(14):  # let it finish speaking, or the next recording would be talked over
        k = out.rfind(" reply: "); after = out[k:]
        if k < 0 or " spoke," in after or ("voice starts" not in after and _ > 2): break
        time.sleep(.6); out = sh(f"tail -c +{at + 1} {F}/debug.txt")
    r = re.findall(r"reply: (.*)", out); got = r[-1] if r else "(no reply)"; good = (" woke" in out) if want == "woke" else bool(r and re.search(want or ".", got, re.I))
    def ms(tag):
        m = re.findall(r"(\d\d):(\d\d):(\d\d\.\d{3}) " + tag, out); return int(m[-1][0]) * 3600 + int(m[-1][1]) * 60 + float(m[-1][2]) if m else None
    e, y = ms("clip ends"), ms("reply:"); time.sleep(1.2); s = media()
    print(f"{'PASS' if good else 'FAIL'}  {name:10} -> {got[:110]}" + (f"   [{y - e:.1f} s after the voice ended]" if e and y else "") + f"\n      in front: {front()}   ViTune: {s[0]} {s[2][:70]}")
    if not good or "-v" in sys.argv: print("\n".join("        " + l[:170] for l in out.splitlines()[:22]))
    return good
if __name__ == "__main__":
    a = [x for x in sys.argv[2:] if x != "-v"]; ok = 0; last = True
    for x in a:
        n, _, w = x.partition("=")
        if n == "wait":  # leave the phone alone for some seconds, then see what the music is doing
            at = size(); time.sleep(float(w)); s, p1, d = media(); time.sleep(1.5); p2 = media()[1]; notes = [l[13:90] for l in sh(f"tail -c +{at + 1} {F}/debug.txt").splitlines() if re.search(r" (music|using|reply|woke|false wake|background)", l)]
            print(f"      after {w} s: ViTune {s} {d[:60]}, position {p1} -> {p2}; notes: {notes[:8]}"); ok += 1; continue
        if n == "shot":  # picture of the screen, only when a test app is in front
            if not last: print("      picture skipped, the step before it failed"); continue
            guard(); q = os.path.join(os.path.dirname(os.path.abspath(sys.argv[1])), "shots", w + ".png"); os.makedirs(os.path.dirname(q), exist_ok=True); open(q, "wb").write(subprocess.run([A, "exec-out", "screencap", "-p"], capture_output=True, timeout=25).stdout); print("      picture:", w); ok += 1; continue
        last = test(sys.argv[1], n, w); ok += last
    print(f"{ok} of {len(a)} steps fine")
