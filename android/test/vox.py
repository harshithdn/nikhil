"""Plays many sentences, spoken by the phone's own voices, into Nikhil's ears (nothing is carried out) and compares the command.
Run it from the main folder:  NAME=recording-of-the-name.pcm python -P android/test/vox.py want.txt out.txt [from to]
want.txt: one sentence a line, with tabs between name, language, words and command, as in day.txt. Make the recordings first with probe jobs "clip|name|language|voice|words"."""
import subprocess, sys, os, time, re
A = os.path.abspath("tools/platform-tools/adb.exe"); F = "/sdcard/Android/data/com.jarvis.phone/files"; env = dict(os.environ, MSYS_NO_PATHCONV="1"); NAME = os.environ["NAME"]
def sh(c): return subprocess.run([A, "shell", c], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=25, env=env).stdout
want = [l.split("\t") for l in open(sys.argv[1], encoding="utf-8").read().splitlines()]; a, b = (int(sys.argv[3]), int(sys.argv[4])) if len(sys.argv) > 4 else (0, len(want)); out = open(sys.argv[2], "a", encoding="utf-8")
def size(): return int(sh(f"wc -l < {F}/debug.txt").strip() or 0)
def wake():
    sh(f"touch {F}/sleep"); time.sleep(1.4); subprocess.run([A, "push", NAME, F + "/new.pcm"], capture_output=True, env=env); n = size(); sh(f"mv {F}/new.pcm {F}/test.pcm; touch {F}/test.pcm")
    for i in range(12):
        time.sleep(.4)
        if " woke by" in sh(f"tail -n +{n + 1} {F}/debug.txt"): time.sleep(1.0); return
sh(f"touch {F}/dry"); wake(); good = 0; done = 0
for name, lang, text, cmd in want[a:b]:
    for go in range(2):
        n = size(); sh(f"cp {F}/clip-{name}.pcm {F}/new.pcm; mv {F}/new.pcm {F}/test.pcm"); t0 = time.time(); got = ""; end = 0
        while time.time() - t0 < 12:
            time.sleep(.3); got = sh(f"tail -n +{n + 1} {F}/debug.txt"); k = got.find("clip starts"); got = got[k:] if k >= 0 else ""
            if "clip ends" in got and not end: end = time.time()
            if "dry|" in got and end and time.time() - end > .5 or end and time.time() - end > 3.4: break
        if "asleep" in got or not re.search(r"heard|dry\||using|so far|sure", got): wake(); continue
        break
    d = re.findall(r"dry\|(\w+)\|([^|\n]*)\|(.*)", got); h = re.findall(r"heard (\{.*?\}) ", got); c = " + ".join(x[2].strip() for x in d).replace(":", "|"); w = cmd.replace(":", "|"); ok = c.strip("| ") == w.strip("| "); good += ok; done += 1
    line = f"{'ok ' if ok else 'BAD'} {name} | {text} | want {cmd} | got {c or '-'} | {' / '.join(x[0] + ' ' + x[1] for x in d) or 'nothing'} | {h[-1][:260] if h else ''}"; print(line, file=out, flush=True)
print(good, "of", done, "right")
