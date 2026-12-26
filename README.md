# Mentor

A small Android app (10+) that shows today's reel-app and screen time, lists calendar events,
warns during study blocks, and updates itself from this repository.

Usage data stays on the phone unless you tap the share button.

## Release
Raise `versionCode` in `AndroidManifest.xml`, run `build.ps1 -Jdk <jdk17> -Sdk <android-sdk>`,
write the same number in `version.txt`, then commit `Mentor.apk` and push.
The same signing key (not in this repository) must be used every time.
