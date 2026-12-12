# Changelog

## 1.3 (unreleased)

### Added
- Windows desktop app (`AI-Buddy-Setup.msi`, plus a portable zip): the same character,
  Claude brain and moods in a window on the PC. Talk by clicking Buddy or pressing Space
  (Windows speech recognition and voices), or type in the box (#16)
- PC actions: open programs and websites, timers, email drafts, maps, music, plus Google
  Calendar, to-do list and Gmail with Connect Google built into the app (#16)
- CI builds the Windows installer and screenshots of the desktop app, and publishes it in the
  same release as the APKs (#16)

### Changed
- The character's floating "z" and "?" letters are drawn with Compose text so the character
  code is shared with the desktop app (no visible change on phone or watch) (#16)

## 1.2 (unreleased)

### Added
- Answer quality setting (Quick, Balanced, Best). Best is the default: deeper thinking
  and web checks for the best answer (#12)
- Google Calendar: add, list, move and delete events with reminders (#13)
- To-do list in Google Tasks: add, list, complete and remove items (#13)
- One-time Google sign-in from the PC (`tools/google_signin.ps1`), sent over ADB, so
  Calendar, Tasks and Gmail work on the watch too (#13)

### Changed
- The ADB setup screen moved to `com.aibuddy.assistant.KeySetupActivity` and works on the
  phone as well; the old watch name still works (#13)
- "Connect Gmail" on the phone is now "Connect Google" (Gmail, Calendar, Tasks) (#13)

## 1.1

### Added
- Standalone Wear OS watch app (`AI-Buddy-Watch.apk`) for Galaxy Watch4 and newer:
  round-screen Buddy, tap to talk, long-press for settings, spoken replies (#10)
- API key setup on the watch from a computer over ADB (#10)
- CI builds, signs and releases the watch APK next to the phone APK (#10)

### Changed
- Shared code moved into a `core` module; listen, think and speak logic now lives in
  `BuddySession`, used by both apps (#10)

## 1.0

### Added
- Black full-screen app with a cute, 3D-looking animated character (#2)
- Listening, thinking and speaking animations; eight moods chosen by the AI per reply (#2)
- Voice input (Android speech recognition) and spoken replies (text-to-speech) (#2)
- Claude brain with web search and phone actions: apps, alarms, timers, calls, text
  messages, Gmail (read-only), calendar, navigation, music, flashlight, websites (#2)
- Settings: encrypted API key, model choice, language, hands-free mode, Connect Gmail,
  permissions, use as home screen or default assistant (#2)
- GitHub Actions workflow that tests, builds, signs and releases the APK (#3)
