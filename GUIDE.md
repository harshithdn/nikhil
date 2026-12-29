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

# Nikhil on the phone (version 8.0, no PC needed)
Claude runs on the phone itself, inside the Termux app, signed in with your own Claude subscription. There is no API key.

**Start:** open the Nikhil app once. After that you can leave it, and the screen can be off.
**Use:** say "Nikhil", wait for the beep, then talk normally. You can also say it in one go: "Nikhil, open YouTube". It keeps listening until you say "stop".
**Languages:** English, Telugu, Kannada and Hindi, also mixed. Choose yours in Settings, My languages. Fewer languages are a little faster.
**Interrupt:** say "stop" or "Nikhil" while it speaks, or tap the floating button.

## Things to say
The Explore page in the app shows many more, and you can tap them.
- **Apps and screen:** "open WhatsApp", "go back", "scroll down", "press Search", "show numbers" and then "press 5", "read the screen", "split the screen", "take a screenshot"
- **Music and YouTube:** "play music", "play Arijit Singh songs", "next song", "search for Telugu songs on YouTube", "play the second video", "skip the ad", "full screen"
- **Day:** "wake me up at 6", "remind me to call Amma tomorrow at 10", "timer for 20 minutes", "add milk to my shopping list", "note down that ..."
- **Questions:** "weather tomorrow", "will it rain today", "cricket score", "news", "25 times 4", "100 dollars in rupees", "translate good morning to Kannada", "how far is Hyderabad", or anything else (Claude answers)
- **People:** "call Amma", "message Ravi I'm coming", "call Papa on WhatsApp". It asks you before it calls or sends.
- **Your own commands:** "when I say good night, turn on do not disturb and set the volume to 10"

## If it hears something else
- Say "no, I said ..." and the right words. It learns that. You can also fix it in the app: Activity, then "Wrong words".
- In a loud room, say the name a little louder, or tap the floating button.
- Teach it your voice: Settings, Hearing and microphone, "Teach Nikhil your voice". Do it once more with your earbuds in, if you use them.
- "Listen only to me" ignores a TV and other people. Switch it off there if others should use Nikhil too.
- If it wakes too seldom or too often: Settings, Hearing and microphone, "How easily its name wakes Nikhil".
- Slow answers mostly come from weak internet or a hot phone.

## Unlocking the phone
"Nikhil, unlock" lights up the screen and opens the phone's own unlock page, so your face opens it. Set up face unlock in the phone's settings for that.
There is also a switch under Settings, Voice unlock, that types your PIN for you. It is off at first. Think before you switch it on: someone near the phone who sounds like you, or plays a recording of you, could then open it. Type the PIN only there, never in a chat.
Then teach it your "unlock", one time: Settings, Voice unlock, **Teach it your "unlock"**. Put your earbuds in first if you use them. The phone asks for your finger or PIN, then you say "Nikhil, unlock" four times, each time after the beep, and four times more through the earbuds. Other sounds in the room do no harm.
After that: lock the phone and say "Nikhil, unlock". You can say it in one breath, or say "Nikhil", wait for the beep and say "unlock".
When it isn't sure that it was you, the screen stays dark and it only beeps, or does nothing. Say it again, closer to the phone. If it still isn't sure, it shows the unlock page for your finger or face.
Without that lesson it learns by itself: the first two times it says "Please unlock it yourself this time", so open the phone yourself. After that it opens when it hears you.

## Good to know
- The phone must be unlocked for opening apps and pressing buttons. Questions work while it is locked.
- Calls, messages, and risky buttons (Send, Delete, Pay) need a spoken "yes". Payment and banking apps are never opened or read.
- **Settings, the Play Store and Termux:** your phone switches screen control off in these, and back on about 9 seconds after you leave. The floating button disappears meanwhile. This is normal.
- The earbuds' microphone can't listen while music plays through them. The phone's own microphone listens for the name then.
- It doesn't know the alarms of the phone's clock app, only the ones you set with Nikhil.

## If something is wrong
- **After a phone restart:** open Nikhil once. Termux shows for a few seconds, then you're back.
- **"Claude isn't running":** open Termux once. Don't swipe Termux away from your recent apps.
- **"Claude needs you to sign in again":** in Termux, type `bash signin.sh` and approve in Chrome.
- **You can't hear it:** raise the phone's media volume.
- **It says it isn't allowed:** Settings, Permissions shows what is missing.

## Privacy and limits
- It listens for its name on the phone itself. What you say after the name goes to Google's speech service, because that understands best. With English only you can switch it off under Settings, My languages ("Google's recogniser helps"). Then nothing you say leaves the phone for recognising, but Nikhil misunderstands more, above all with earbuds.
- What you ask, and the words on the screen when a task needs them, go to Claude. Weather, facts and prices come from free public services, which only get the topic or the city.
- Your voice example stays on the phone, and you can delete it there.
- Use counts towards your Claude subscription limits.
- Claude Code does not officially support Android, so an update could break it.

## Working from another laptop
Everything is in the GitHub repo, which is public, except the app's key and the token. They are in `nikhil-keys.zip`: keep that file private and backed up, because without it the app on the phone can't be updated.
1. Open Claude on that laptop, sign in to GitHub, and ask Claude to clone the repo.
2. Unzip `nikhil-keys.zip` into the folder.
3. Plug in the phone, unlock it, and tell Claude "read CLAUDE.md and continue".

Rebuild by hand: `bash setup.sh` once, then `bash android/build.sh`.
