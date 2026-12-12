# Changelog

## 1.2 (unreleased)

### Added
- Answer quality setting (Quick, Balanced, Best). Best is the default: deeper thinking
  and web checks for the best answer (#12)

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
