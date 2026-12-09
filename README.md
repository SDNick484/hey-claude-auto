# hey-claude-auto

A small Android app that puts "Claude" in Android Auto as a messaging
conversation: tap it, dictate, and tap the answer when it arrives to hear it.

The app is deliberately thin. It turns what the driver says into one HTTP
request to a separate relay service, and turns the reply into a message that
Android Auto shows in the car and reads out when tapped. It is sideloaded on one phone and is not published
to the Play Store.

## Status

Milestone 0, a throwaway spike in `spike/`, has answered its question: in a
real car, a messaging-notification app (no Car App Library) can start a turn
with nothing new waiting. The results are in
[docs/m0-desktop-head-unit.md](docs/m0-desktop-head-unit.md). Milestone 1 is
planned in
[docs/superpowers/plans/2026-12-02-hey-claude-auto-m1.md](docs/superpowers/plans/2026-12-02-hey-claude-auto-m1.md).
Milestone 1, the real app, is built and has had one hardware run (results
under each step of the plan's checklist): it works in the car, from the
launcher and from replies, over Wi-Fi and USB. Answers arrive in the car
without the message sound, which is still being looked into, and the garage
passphrase step has not run yet.
The car screen with **New conversation**
([plan](docs/superpowers/plans/2026-12-06-hey-claude-play-car-screen.md)) has
had one hardware run from Play's internal testing track: the car opens it, and
New conversation starts afresh. Replies still reach the app through Android
Auto's messaging view rather than the car screen's own callback.

## Building

CI tests, lints and builds debug APKs on every pull request and attaches them
to the workflow run as artifacts: `hey-claude-debug-apk` is the app, and
`hey-claude-m0-debug-apks` the M0 spike. To build locally you need a JDK (17 or
newer) and the Android SDK, with `ANDROID_HOME` pointing at it:

```sh
./gradlew :app:assembleDebug
```

## This repo is public

No hostnames, tokens, or keystores are committed here. The relay URL and its
access credentials are entered on the phone.
