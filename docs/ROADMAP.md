# Roadmap

Tracking issue: #1. Each item links to its GitHub issue.

## v1.0: first usable version
- [x] Voice assistant app with animated emotional character (#2)
- [x] Signed APK built and released automatically by GitHub Actions (#3)

## v1.1: on the wrist
- [x] Standalone Wear OS watch app for Galaxy Watch (#10)

## v1.2: smarter and more useful
- [x] Answer quality setting, Best by default (#12)
- [x] Google Calendar events and Google Tasks to-do list (#13)

## v1.3: on the PC
- [x] Windows desktop app (#16)

## Next
- [ ] Wake word ("Hey Buddy") for fully hands-free use (#4)
- [ ] Read notifications and messages aloud (#5)
- [ ] Optional real 3D (glTF) character (#6)
- [ ] Typed input when speaking isn't possible (#7)
- [ ] Reply to emails, with spoken confirmation before sending (#8)

## How we work
1. Every change starts as an issue with a clear title, description and acceptance criteria.
2. Work happens on a branch named `feature/<issue>-<short-name>` (or `fix/...`, `docs/...`).
3. Commits reference the issue (`Refs #N`).
4. A pull request describes what changed and how it was tested, closes its issues
   (`Closes #N`), and updates README, CHANGELOG and this roadmap.
5. CI must be green before merging. The branch is deleted after merge, and a new APK
   release is published from `main` automatically.
