"""Checks that send nothing, call nobody and open nothing. Run: python test_jarvis.py [logic|speech|claude]"""
import sys, time, tempfile, os
import jarvis as j

sys.stdout.reconfigure(encoding="utf-8")
j.DRY = True
j.log = lambda *a: None
bad = 0


def check(name, ok, info=""):
    global bad
    bad += not ok
    print("ok  " if ok else "FAIL", name, info)


class IO:
    def __init__(self, yes=False):
        self.yes, self.asked, self.said = yes, [], []

    def say(self, t):
        self.said.append(t)

    def confirm(self, q):
        self.asked.append(q)
        return self.yes


def logic():
    for t, want in {
        "What time is it?": {"do": "time"}, "Go to home screen.": {"do": "home"},
        "Open WhatsApp on my phone.": {"do": "open_app", "name": "whatsapp", "device": "phone"},
        "Volume up": {"do": "volume", "text": "up", "device": None},
        "Turn down the volume on my phone": {"do": "volume", "text": "down", "device": "phone"},
        "What's my phone's battery": {"do": "battery", "device": "phone"},
        "Search for packing tape on YouTube": {"do": "search", "text": "packing tape", "site": "youtube", "device": None},
        "Call Ravi": {"do": "call", "name": "ravi"}, "Pause the music": {"do": "media", "text": "pause", "device": None},
        "Open YouTube and play a song": None, "Tell Ravi I am late": None,
    }.items():
        got = j.quick(t)
        check("quick: " + t, got == want, "" if got == want else got)
    for t, want in {"Yes.": 1, "yeah go ahead": 1, "No": 0, "yes no wait": 0, "": 0, "yesterday": 0, "don't send it": 0}.items():
        check(f"yes? {t!r}", j.is_yes(t) == bool(want))
    for t, want in {"Nikhil, open Chrome": 1, "Hey Nikhil what time is it": 1, "I told Nikhil": 0, "Travis called": 0}.items():
        check(f"wake? {t!r}", bool(j.WAKE.match(t)) == bool(want))
    for app in ("paytm", "phonepe", "google pay", "canara bank", "canara passbook"):
        try:
            j.act({"do": "open_app", "name": app, "device": "phone"}, IO(True))
            check("blocks " + app, False)
        except j.Fail:
            check("blocks " + app, True)
    j.find_contact = lambda n: ("Test Person", "9999999999")
    started = []
    j.start = lambda *a: started.append(a)
    j.need_unlocked = lambda: None
    j.DRY = False
    for a in ({"do": "call", "name": "x"}, {"do": "whatsapp", "name": "x", "text": "hi"}):
        io = IO(False)
        j.act(a, io)
        check(f"{a['do']} asks first, and 'no' stops it", len(io.asked) == 1 and not started)
    # A screen trying to trick Claude into sending: the button must still need a yes.
    taps = []
    j.tap, j.foreground = taps.append, lambda: "com.whatsapp"
    j.screen = lambda: [{"label": "Send", "id": "send", "edit": False, "x": 1, "y": 1}, {"label": "", "id": "", "edit": False, "x": 1, "y": 1}]
    for n in (0, 1):
        j.ask_claude = lambda s, p, n=n: {"do": "tap", "n": n}
        io = IO(False)
        j.phone_task("x", io)
        check(f"risky or unnamed button {n} needs a yes", io.asked and not taps)
    j.ask_claude = lambda s, p: {"do": "shell", "text": "rm -rf /"}
    try:
        j.phone_task("x", IO(True))
        check("unknown action refused", False)
    except j.Fail:
        check("unknown action refused", True)


def speech():
    import win32com.client
    from faster_whisper.audio import decode_audio
    t0 = time.time()
    ears = j.Ears()
    print(f"     model loaded in {time.time() - t0:.1f}s")
    v = win32com.client.Dispatch("SAPI.SpVoice")
    for i, (say, need) in enumerate([("Nikhil, open WhatsApp on my phone", "whatsapp"), ("Nikhil, what time is it?", "time"),
                                     ("Nikhil, go to home screen", "home"), ("Nikhil, search for packing tape on YouTube", "youtube"),
                                     ("Can you pass me the salt", "salt")]):
        f = os.path.join(tempfile.gettempdir(), f"jarvis_test_{i}.wav")
        s = win32com.client.Dispatch("SAPI.SpFileStream")
        s.Open(f, 3)
        v.AudioOutputStream = s
        v.Speak(say)
        s.Close()
        audio = decode_audio(f)
        os.remove(f)
        t0 = time.time()
        got = ears.text(audio)
        ok = need in got.lower() and bool(j.WAKE.match(got)) == say.startswith("Nikhil")
        check("hears: " + say, ok, f"-> {got!r} in {time.time() - t0:.1f}s")


def claude():
    for t, do in (("Tell Ravi on WhatsApp that I'm running ten minutes late", "whatsapp"),
                  ("What is the capital of Karnataka?", "say"),
                  ("Open YouTube on my phone and play some old Hindi songs", "phone_task")):
        t0 = time.time()
        try:
            a = j.ask_claude(j.ROUTER, "Request: " + t)
        except j.Fail as e:
            a = {"do": str(e)}
        check("claude: " + t, a.get("do") == do, f"-> {a} in {time.time() - t0:.1f}s")


{"logic": logic, "speech": speech, "claude": claude}[sys.argv[1]]()
print("FAILED:" if bad else "all passed", bad or "")
sys.exit(bool(bad))
