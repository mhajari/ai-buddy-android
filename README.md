# AI Buddy

An Android app that turns your phone into a voice assistant: a black screen with a cute
3D-looking character in the middle. Tap it, talk, and it answers out loud with a matching
mood, and does things on your phone for you.

## What you can say

- "Check my emails" / "Any emails from Amazon this week?"
- "What's on my calendar tomorrow?"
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

Every change to this repository builds a new APK automatically on GitHub.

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

## 3. Use your phone less (optional)

In settings:

- **Choose home screen app → AI Buddy**: pressing Home shows Buddy instead of your app
  icons. Ask Buddy to open any app. Switch back from the same setting any time.
- **Choose default assistant → AI Buddy**: holding the power or home button opens Buddy
  already listening.

## 4. Connect Gmail (optional, one-time, ~10 minutes)

Google requires every app that reads Gmail to be registered. You do this once in your own
free Google Cloud account; nothing is shared with anyone else.

1. Go to [console.cloud.google.com](https://console.cloud.google.com) and create a project
   (any name, e.g. "AI Buddy").
2. **APIs & Services → Library**: search **Gmail API** and click **Enable**.
3. **APIs & Services → OAuth consent screen** (also called Google Auth Platform):
   choose **External**, fill in the app name and your email, and under **Audience → Test
   users** add your own Gmail address. Leave it in Testing mode.
4. **APIs & Services → Credentials → Create credentials → OAuth client ID**:
   - Application type: **Android**
   - Package name: `com.aibuddy.assistant`
   - SHA-1 certificate fingerprint:
     `E9:28:5F:4D:A8:CD:ED:84:21:52:D6:6B:E6:40:23:77:77:C6:61:74`
5. Back in the app: gear → **Connect Gmail**, pick your account, and allow read access.
   Google may say the app isn't verified; tap **Continue** (it's your own app).

Buddy only gets read-only access: it can't send, delete or change emails.

---

## For developers

- Kotlin + Jetpack Compose, minSdk 26, targetSdk 35.
- `brain/AssistantBrain.kt`: Claude (official `anthropic-java` SDK) with a manual tool
  loop, server-side web search, low effort for quick spoken replies, and mood tags.
  Pure JVM, unit-tested in `app/src/test`.
- `tools/PhoneTools.kt`: phone actions exposed to Claude as tools. Add a new one by adding a
  `ToolSpec` and a branch in `execute`.
- `ui/BuddyCharacter.kt`: the procedural character and its animations.
- `voice/Voice.kt`: Android `SpeechRecognizer` and `TextToSpeech`.
- Build locally: open in Android Studio, or `./gradlew assembleRelease`.
- CI (`.github/workflows/build.yml`) signs with the key in the `KEYSTORE_BASE64` and
  `KEYSTORE_PASSWORD` secrets, so updates install over the old version and the Gmail SHA-1
  above stays valid.
