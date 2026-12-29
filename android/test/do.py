"""Types commands into Nikhil over USB, one after another, and shows what it did and answered. They are really carried out, so nothing that sends, calls, pays or deletes.
Run it from the main folder in test mode, with the media volume at 0:  python -P android/test/do.py "what time is it" "open youtube"
WAIT: seconds for each one. A question of Nikhil takes the next command as its answer."""
import subprocess, sys, time, re, os
A = os.path.abspath("tools/platform-tools/adb.exe"); F = "/sdcard/Android/data/com.jarvis.phone/files"
def sh(c, t=15): return subprocess.run([A, "shell", c], capture_output=True, timeout=t).stdout.decode("utf-8", "replace")
tmp = os.path.join(os.environ["TEMP"], "probe.txt"); wait = float(os.environ.get("WAIT", "14")); full = os.environ.get("FULL"); keep = os.environ.get("ALL")
if sh("dumpsys audio 2>/dev/null | grep -A6 -E '^- STREAM_MUSIC:' | grep -m1 -oE 'streamVolume:[0-9]+'").strip() != "streamVolume:0": sys.exit("NOT SILENT")
n = int((sh(f"touch {F}/mute; wc -l < {F}/debug.txt").strip() or "0"))
for c in sys.argv[1:]:
    open(tmp, "w", encoding="utf-8", newline="\n").write("type|" + c + "\n"); subprocess.run([A, "push", tmp, F + "/probe.txt"], capture_output=True); t0 = time.time(); g = []; done = False
    while time.time() - t0 < wait and not done:
        time.sleep(.25); out = sh(f"tail -n +{n + 1} {F}/debug.txt").splitlines(); i = next((k for k, l in enumerate(out) if "using: " in l and c.lower()[:12] in l.lower()), None)
        if i is None: i = next((k for k, l in enumerate(out) if "answer from" in l), None)
        if i is None: continue
        g = out[i:]; done = any(re.search(r"reply: |dry\||cancelled|nothing asked|a loose word|answer from|Yes or no|says: .*\?$", l) for l in g)
    print("> " + c + ("" if done else "   (no answer)")); a = [l for l in g if full or re.search(r"reply:|says: .*\?|slipped|error|failed|tile |rings|planned|would say|bell|brain|steer|dry\||Exception|panel|answer:", l)]; [print("   " + l[:330]) for l in a]; n += len(sh(f"tail -n +{n + 1} {F}/debug.txt").splitlines()) if not a else i + len(g); sys.stdout.flush()
if not keep: sh(f"rm -f {F}/mute")
