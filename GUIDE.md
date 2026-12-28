# Nikhil guide

**Start:** double-click *Nikhil* on the desktop and wait for "Nikhil is ready".
**Stop:** say "Nikhil, stop listening", or close its window. It only listens while that window is open.
Follow-ups within 8 seconds don't need "Nikhil" first.

## Say
- "Nikhil, open Chrome" / "open WhatsApp on my phone"
- "search for packing tape on YouTube" / "volume up" / "pause the music" / "next song"
- "phone battery" / "go home" / "go back" / "scroll down" / "lock my phone"
- "call Ravi" / "tell Ravi on WhatsApp that I'm running late" (both ask you first)
- "on my phone, open Settings and find the Android version" (several steps, slower)
- Any question

## Safety
- Calls and WhatsApp messages need a spoken "yes". So do buttons that look risky, such as Send, Pay or Delete.
- It won't open or read the payment and banking apps in `blocked_phone_packages` in config.json. **Add any new banking app there.**
- It can't tell voices apart: anyone nearby can use it.

## Privacy
- Speech is turned into text on this PC. Sound is not saved.
- Commands it doesn't know go to Claude as text. For multi-step phone tasks, the words on the phone screen go too.
- `actions.log` keeps your commands, including message text. Delete it whenever you like.

## Phone
Needs the USB cable, USB debugging on, and the phone unlocked. If it stops answering, unplug it, plug it back in and accept the prompt.
Turn USB debugging off when you're not using Nikhil.

## Tuning (config.json)
- Cuts you off: raise `end_silence_seconds`. Doesn't hear you: lower `mic_min_level`.
- New phone app: add it to `phone_apps`.

## Tests
`python test_jarvis.py logic` (also `speech`, `claude`)

# Nikhil on the phone (version 7.1, no PC needed)
Claude runs on the phone itself, inside the Termux app, signed in with your own Claude subscription. There is no API key.

**Start:** open the Nikhil app once. After that you can leave it, and the screen can be off.
**Use:** say "Nikhil", wait for the beep, then talk normally. It keeps listening until you say "stop".
**Interrupt:** say "stop" or "Nikhil" while it speaks, or tap the floating button.

- Ask anything, or give a task with several steps. Reminders of what it can do are in the app.
- **Music:** "play music" opens ViTune and carries on with your last song. "Play" and a song name with "on ViTune" finds that song. While music plays, say "Nikhil" first, then "next song" or "stop the music".
- **Inside an app:** say what you see: "open chats", "reels", a person's name, "the first video", "search for ...", "scroll down", "type ...".
- The phone must be unlocked for opening apps and pressing buttons. Questions work while it is locked.
- Calls, messages, and risky buttons (Send, Delete, Pay) need a spoken "yes". Payment and banking apps are never opened or read.
- **Settings, the Play Store and Termux:** your phone switches screen control off in these, and back on about 9 seconds after you leave. The floating button disappears meanwhile. This is normal.
- It ignores voices much quieter than the person who said "Nikhil". It can't tell people apart, so say "stop" when you're done.

## If something is wrong
- **After a phone restart:** open Nikhil once. Termux shows for a few seconds, then you're back.
- **"Claude isn't running":** open Termux once. Don't swipe Termux away from your recent apps.
- **"Claude needs you to sign in again":** in Termux, type `bash signin.sh` and approve in Chrome.
- **It doesn't wake up:** in the app, tap "Teach Nikhil my voice".
- **You can't hear it:** raise the phone's media volume.

## Privacy and limits
- Your voice becomes text on the phone. What you ask, and the words on the screen when a task needs them, go to Claude.
- Use counts towards your Claude subscription limits.
- Claude Code does not officially support Android, so an update could break it.

## Working from another laptop
Everything is in the private GitHub repo, except the app's key and the token. They are in `nikhil-keys.zip`: keep that file private and backed up, because without it the app on the phone can't be updated.
1. Open Claude on that laptop, sign in to GitHub, and ask Claude to clone the repo.
2. Unzip `nikhil-keys.zip` into the folder.
3. Plug in the phone, unlock it, and tell Claude "read CLAUDE.md and continue".

Rebuild by hand: `bash setup.sh` once, then `bash android/build.sh`.
