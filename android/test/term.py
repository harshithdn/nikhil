"""Types one command into a new Termux window over USB. Checks that Termux is in front before every key, so nothing lands elsewhere."""
import io, subprocess, sys, time
from PIL import Image
A = __file__.replace("\\", "/").rsplit("/android/", 1)[0] + "/tools/platform-tools/adb.exe"
def sh(c): return subprocess.run([A, "shell", c], capture_output=True, text=True, timeout=25).stdout
def front(): return "com.termux/com.termux.app.TermuxActivity" in sh("dumpsys window | grep mCurrentFocus")
def shot():
    i = Image.open(io.BytesIO(subprocess.run([A, "exec-out", "screencap", "-p"], capture_output=True, timeout=25).stdout)).convert("L")
    need(i.height > i.width, "the phone is sideways")
    return i
def drawer(i): return sum(i.getpixel((x, y)) > 200 for x in range(40, 600, 40) for y in range(500, 2000, 100)) > 150
def need(ok, what):
    if not ok: sys.exit("stopped: " + what)
sh("input keyevent KEYCODE_WAKEUP; am start -n com.termux/.app.TermuxActivity"); time.sleep(2.5)
for _ in range(3):
    need(front(), "Termux is not in front"); i = shot()
    if drawer(i): break
    sh("input keyevent 4"); time.sleep(1.2)  # hides the keyboard first, then opens the list of windows
    need(front(), "Termux closed"); i = shot()
    if drawer(i): break
need(drawer(i), "the window list did not open")
sh("input tap 494 2228"); time.sleep(4); need(front() and not drawer(shot()), "no new window")
sh('input text "%s"; input keyevent 66' % sys.argv[1].replace(" ", "%s")); print("typed")
