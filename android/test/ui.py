"""Goes through Nikhil's own app without uiautomator, which would switch its screen control off. Before every step it checks that Nikhil is in front.
Run it from the main folder:  python -P android/test/ui.py open:@voice wait:1 shot:voice home
  open:@settings, @voice, @hearing, @permissions, @privacy, @about, @unlock opens a page of the settings
  open[:tab]  opens the app (tab: plans, explore, activity)      tap:X,Y   touches, in percent of the screen      down[:n] / up[:n]  scrolls
  shot:name   a picture in android/test/shots (never uploaded)   wait:s    text:words   back   home (always the last step)"""
import subprocess, sys, time, os
from PIL import Image
S = os.path.join(os.path.dirname(os.path.abspath(__file__)), "shots"); os.makedirs(S, exist_ok=True); A = os.path.abspath("tools/platform-tools/adb.exe"); W, H = 1080, 2344
def sh(c): return subprocess.run([A, "shell", c], capture_output=True).stdout.decode("utf-8", "replace")
def mine(): return "com.jarvis.phone" in "".join(l for l in sh("dumpsys window").splitlines() if "mCurrentFocus" in l)
def shot(n):
    d = subprocess.run([A, "exec-out", "screencap", "-p"], capture_output=True).stdout; p = os.path.join(S, n + ".png"); open(p, "wb").write(d); i = Image.open(p).convert("RGB"); i.load(); i.resize((W * 4 // 9, H * 4 // 9), Image.LANCZOS).save(os.path.join(S, n + ".jpg"), quality=88); os.remove(p)
for x in sys.argv[1:]:
    k, _, v = x.partition(":")
    if k == "open": sh("am start -n com.jarvis.phone/.MainActivity" + (f" --es page {v[1:]}" if v.startswith("@") else f" --es tab {v}" if v else "")); time.sleep(1.3); continue
    if k == "home": sh("input keyevent 3"); continue
    if k == "wait": time.sleep(float(v)); continue
    if not mine(): print("Nikhil is not in front, so I stop at", x); sys.exit(1)
    if k == "tap": a, b = (float(z) for z in v.split(",")); sh(f"input tap {int(W * a / 100)} {int(H * b / 100)}"); time.sleep(.55)
    elif k == "down": [sh(f"input swipe 540 1700 540 700 260") for _ in range(int(v or 1))]; time.sleep(.5)
    elif k == "up": [sh(f"input swipe 540 700 540 1700 260") for _ in range(int(v or 1))]; time.sleep(.5)
    elif k == "text": sh("input text '" + v.replace(" ", "%s") + "'"); time.sleep(.4)
    elif k == "back": sh("input keyevent 4"); time.sleep(.5)
    elif k == "shot": shot(v)
    else: print("unknown", x)
