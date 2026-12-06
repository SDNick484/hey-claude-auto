# hey-claude-auto

A small Android app that puts "Claude" in Android Auto as a messaging
conversation: tap it, dictate, and the answer is read aloud.

The app is deliberately thin. It turns what the driver says into one HTTP
request to a separate relay service, and turns the reply into a message that
Android Auto reads out. It is sideloaded on one phone and is not published
to the Play Store.

## Status

Milestone 0, a throwaway spike in `spike/`, has answered its question: in a
real car, a messaging-notification app (no Car App Library) can start a turn
with nothing new waiting. The results are in
[docs/m0-desktop-head-unit.md](docs/m0-desktop-head-unit.md). Milestone 1 is
planned in
[docs/superpowers/plans/2026-12-02-hey-claude-auto-m1.md](docs/superpowers/plans/2026-12-02-hey-claude-auto-m1.md).
The real app has not been started.

## Building

CI tests, lints and builds debug APKs on every pull request and attaches them
to the workflow run as an artifact. To build locally you need a JDK (17 or
newer) and the Android SDK, with `ANDROID_HOME` pointing at it:

```sh
./gradlew :spike:assembleDebug
```

## This repo is public

No hostnames, tokens, or keystores are committed here. The relay URL and its
access credentials are entered on the phone.
