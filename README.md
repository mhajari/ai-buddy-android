# AI Buddy

An Android app that turns your phone into a voice assistant: a black screen with a cute
3D-looking character in the middle. Tap it, talk, and it answers out loud with a matching
mood, and does things on your phone for you. Also on your Galaxy Watch and your
Windows PC (see [section 6](#6-ai-buddy-on-your-windows-pc-optional)).

## What you can say

- "Check my emails" / "Any emails from Amazon this week?"
- "What's on my calendar tomorrow?" / "Add dentist Tuesday at 3pm, remind me an hour before"
- "Add buy milk to my to-do list" / "What's on my list?" / "Mark buy milk done"
- "Wake me up at 7:30" / "Set a timer for 10 minutes"
- "Call Mom" / "Text Ali that I'm running 10 minutes late"
- "Open WhatsApp" / "Play some jazz" / "Take me to the nearest pharmacy"
- "Turn on the flashlight"
- "What's the weather?" / "Who won the match last night?" (searches the web)
- Anything else you'd ask a smart friend.

Calls go straight through once you allow the call permission. Text messages open ready to
send, and you tap Send yourself, so a misheard word never goes out by accident.

Project plan: [docs/ROADMAP.md](docs/ROADMAP.md) · Changes: [CHANGELOG.md](CHANGELOG.md)

## The character

Buddy is drawn live (no model files), with shading, a glossy highlight and head-turn
parallax so it reads as 3D. Its antenna light shows what it's doing: blue idle, green
listening (rings pulse with your voice), purple thinking (orbiting dots), yellow speaking
(mouth moves). Claude picks a mood for every answer: happy, excited, sad (with a tear),
surprised, love (heart eyes), confused, sleepy. Moods change its colour, eyes, mouth and
how bouncy it is.

---

## 1. Install the app on your phone

Every change to this repository builds new APKs automatically on GitHub (phone and watch).

1. On your phone, open this repository on github.com (signed in), go to **Releases**, open
   the newest **AI Buddy build**, and tap **AI-Buddy.apk** to download it.
2. Open the downloaded file. Android will ask to allow installing apps from your browser:
   tap **Settings → Allow from this source**, go back, and tap **Install**.
3. If Play Protect warns about an unknown app, tap **More details → Install anyway**
   (it's unknown only because it isn't from the Play Store).

To update later, install the newest release the same way. Your settings stay.

## 2. Add your Claude API key (required)

Buddy's brain is Claude, which needs an API key (pay as you go; a typical question costs
a cent or two with the default model, less with Sonnet or Haiku).

1. Go to [console.anthropic.com](https://console.anthropic.com), sign up, add a little credit
   under **Billing**, then open **API keys → Create key** and copy it.
2. Open AI Buddy, tap the small gear in the top-right corner, and paste the key.
3. Tap **Allow microphone, contacts, calls, calendar** and allow them.

You can switch the brain to Sonnet 5.5 (faster, cheaper) or Haiku 5.5 (fastest, cheapest)
on the same screen.

**Answer quality** (settings, on phone and watch): **Best** is the default. Claude thinks the
question through and checks the web for current facts before answering. It is slower and
uses a bit more credit. **Quick** is best for simple things like timers. A Claude.ai
subscription can't be used by apps, so Buddy always uses your API key.

## 3. Use your phone less (optional)

In settings:

- **Choose home screen app → AI Buddy**: pressing Home shows Buddy instead of your app
  icons. Ask Buddy to open any app. Switch back from the same setting any time.
- **Choose default assistant → AI Buddy**: holding the power or home button opens Buddy
  already listening.

## 4. Connect Google: Calendar, to-do list and Gmail (optional, one-time, ~15 minutes)

With Google connected, Buddy can:
- add, move, read and (after asking) delete events in Google Calendar, with reminders
  ("remind me Friday at 3 to call Ali")
- keep a to-do list in Google Tasks, which shows up in Google Calendar ("add buy milk to my
  list", "what's on my to-do list?", "mark buy milk done")
- read your Gmail ("any emails from Amazon this week?"). It can never send or delete email.

Google requires every app that uses these to be registered once in your own free Google
Cloud account. Nothing is shared with anyone else.

**A. Google Cloud (in the browser on your PC)**
1. Go to [console.cloud.google.com](https://console.cloud.google.com) and create a project
   (any name, e.g. "AI Buddy").
2. **APIs & Services → Library**: search for and **Enable** each of **Google Calendar API**,
   **Google Tasks API** and **Gmail API**.
3. **Google Auth Platform → Branding** (or **OAuth consent screen**): app name "AI Buddy", your
   email as support and developer contact. Audience: **External**.
4. **Audience**: click **Publish app** so the status is **In production**. If you skip this,
   Google signs Buddy out every 7 days. It stays unverified, which is fine for personal use.
5. **Clients → Create client**: type **Desktop app**, name "AI Buddy PC". Click
   **Download JSON** and save it as `client_secret.json` in your `platform-tools` folder.

**B. Sign in and send it to the watch (PowerShell, in the `platform-tools` folder)**
1. Download `google_signin.ps1` from the newest release into the same folder.
2. Make sure the watch is connected (`.\adb devices`; reconnect with `.\adb connect` if needed).
3. Run:
   `powershell -ExecutionPolicy Bypass -File .\google_signin.ps1 -ClientSecretFile .\client_secret.json`
   If several devices are connected, add `-Serial <id from adb devices>`.
4. Your browser opens. Choose your Google account. On "Google hasn't verified this app", click
   **Advanced → Go to AI Buddy**, tick all the boxes and click **Continue**.
5. The watch shows "Google connected!".

On the phone app you can instead tap **Connect Google** in settings. That needs an extra
Android OAuth client with package `com.aibuddy.assistant` and SHA-1
`E9:28:5F:4D:A8:CD:ED:84:21:52:D6:6B:E6:40:23:77:77:C6:61:74`. The PC sign-in above works
for the phone too: connect the phone with adb and run the same script.

## 5. AI Buddy on your Galaxy Watch (optional)

There is also a standalone watch app (`AI-Buddy-Watch.apk`) for Wear OS watches such as the
Galaxy Watch6 4G. With its own LTE it works without your phone nearby. Tap Buddy to talk,
long-press Buddy for settings.

Watches can't install apps from a browser, so you install it once from a computer over
Wi-Fi. It takes about 15 minutes the first time.

**On the watch**
1. **Settings → About watch → Software information**, tap **Software version** 5 times
   until it says developer mode is on.
2. **Settings → Developer options**: turn on **ADB debugging** and **Wireless debugging**
   (allow when asked). Keep the watch on the same Wi-Fi as the computer.
3. Tap **Wireless debugging → Pair new device**. Leave this screen open: it shows a
   pairing code and an address like `192.168.1.23:41234`.

**On the computer** (Windows, Mac or Linux)
1. Download Google's **SDK Platform-Tools** from
   [developer.android.com/tools/releases/platform-tools](https://developer.android.com/tools/releases/platform-tools)
   and unzip it. Open a terminal (Windows: PowerShell) in the unzipped `platform-tools`
   folder. On Windows, type `.\adb` wherever these steps say `adb`.
2. Download `AI-Buddy-Watch.apk` from the newest release into that same folder.
3. Pair, using the address and code from the pairing screen:
   `adb pair 192.168.1.23:41234 123456`
4. Connect, using the address shown on the main **Wireless debugging** screen (its port
   is different from the pairing one):
   `adb connect 192.168.1.23:37000`
5. Install: `adb install AI-Buddy-Watch.apk`
6. Give it your Claude API key (no typing on the tiny keyboard):
   `adb shell am start -n com.aibuddy.assistant/com.aibuddy.assistant.KeySetupActivity --es api_key "sk-ant-YOUR-KEY"`
   The watch shows "Buddy is ready!".
7. Open **AI Buddy** from the watch's app list, tap Buddy and allow the microphone.

To update later, repeat steps 4 and 5 with the new APK. Afterwards you can turn
**Wireless debugging** off to save battery.

Tip: to open Buddy with a button, go to **Settings → Advanced features → Customize
keys** on the watch and set **Double press** of the Home key to open AI Buddy.

On the watch Buddy can answer questions, search the web, set alarms and timers, open apps
and make calls. With Google connected (section 4) it also manages your calendar, to-do list and Gmail.

---

## 6. AI Buddy on your Windows PC (optional)

The same Buddy, in a window on your Windows 10 or 11 PC: click it (or press **Space**) and
talk, or type in the box at the bottom. It answers out loud and can open programs and
websites, set timers, open email drafts, show maps, play music, search the web, and use
your Google Calendar, to-do list and Gmail.

**Install**
1. On your PC, open the newest release on GitHub and download **AI-Buddy-Setup.msi**.
2. Double-click it. It installs for your user only (no admin password) and adds **AI Buddy**
   to the Start menu and the desktop. If Windows SmartScreen says "Windows protected your
   PC", click **More info → Run anyway** (the app isn't signed with a paid certificate).
   No installing allowed? Download **AI-Buddy-Windows-portable.zip** instead, unzip it and
   run `AI Buddy.exe`.
3. Start AI Buddy. Settings open the first time: paste your Claude API key and click **Save**.
   Updates: install the newer .msi over the old one; your settings stay.

**Talking to Buddy**
- Click Buddy or press **Space** to talk; click again to stop. **Esc** stops anything.
- Speech uses Windows' built-in speech recognition and voices. If Buddy can't hear you,
  check **Settings → Privacy & security → Microphone** and that a speech language is
  installed (**Settings → Time & language → Speech**).
- Typing always works. On Windows 11 you can also press **Win+H** in the type box to use
  Windows voice typing, which is often more accurate.
- Settings (the gear): answer quality, model, speech language, speak replies, hands-free,
  keep on top.

**Google on the PC (optional)**
Use the same Google Cloud "Desktop app" client from section 4 A (no ADB needed): in Buddy's
settings click **Choose client_secret.json…**, optionally type the Google account to use, and
click **Connect Google**. Your browser opens; sign in and allow access as in section 4 B, step 4.

Your API key and Google sign-in are saved only on your PC, in
`%APPDATA%\AI Buddy\settings.properties`.

## For developers

- Kotlin + Jetpack Compose. Modules: `core` (shared library), `app` (phone, minSdk 26),
  `wear` (Wear OS watch, minSdk 30). The Windows app is in `desktop/`, a separate Gradle
  build (Compose Multiplatform for desktop) that compiles core's `brain/` and
  `ui/BuddyCharacter.kt` straight from `core/src`, so keep those two free of Android APIs.
- `BuddySession.kt` (core): the listen, think and speak loop and the character state,
  shared by the phone and watch screens.
- `brain/AssistantBrain.kt`: Claude (official `anthropic-java` SDK) with a manual tool
  loop, server-side web search, low effort for quick spoken replies, and mood tags.
  Pure JVM, unit-tested in `app/src/test`.
- `tools/PhoneTools.kt`: phone actions exposed to Claude as tools. Add a new one by adding a
  `ToolSpec` and a branch in `execute`.
- `ui/BuddyCharacter.kt`: the procedural character and its animations.
- `voice/Voice.kt`: Android `SpeechRecognizer` and `TextToSpeech`.
- Build locally: open in Android Studio, or `./gradlew assembleRelease`.
- Desktop: `./gradlew -p desktop run` to try it, `./gradlew -p desktop test`, and
  `./gradlew -p desktop packageMsi` (on Windows) for the installer. Voice is a pair of small
  PowerShell scripts (`desktop/src/main/resources/listen.ps1`, `speak.ps1`) using
  System.Speech; PC actions are in `desktop/.../PcTools.kt`.
- CI (`.github/workflows/build.yml`) builds the phone and watch APKs on Linux and the
  Windows installer on Windows, takes screenshots of the desktop app, and publishes one
  release per push to `main`. It signs the APKs with the key in the `KEYSTORE_BASE64` and
  `KEYSTORE_PASSWORD` secrets, so updates install over the old version and the Gmail SHA-1
  above stays valid.
