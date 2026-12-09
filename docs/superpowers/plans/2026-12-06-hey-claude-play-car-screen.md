# Hey Claude in the car through Play internal testing. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A **New conversation** button in the car. Give the app a Car App Library conversation screen, which the car refuses for a sideloaded app (M0), and install it from Google Play's internal testing track instead of sideloading. It is renamed **Hey Claude**.

**Architecture:** The M1 app stays as it is (relay client, settings, turn service, notifications). On top of it comes M0's Claude T screen: a `CarAppService` with a real host check, and a `ListTemplate` holding one Claude conversation with a **New conversation** action. A turn started from that screen goes through `TurnService` like any reply. A release bundle signed with Nick's upload key is built on his laptop only and uploaded through the browser; CI keeps building debug APKs. A gate after Task 2 checks the one big unknown in the real car before anything else changes.

**Tech Stack:** As M1, plus `androidx.car.app` 1.7.0 and its `app-testing` (both already in `gradle/libs.versions.toml`), and Android Gradle Plugin release signing.

**Spec:** this conversation's decisions (2026-12-06), recorded here:
- route 1: Play internal testing, the Play build **replacing** the sideloaded app;
- the app name **Hey Claude**;
- M0's Claude T code (`spike/src/templated/`, or `git show 72b98cb:spike/src/templated/...` if issue #8 has already removed it);
- the M1 plan, `docs/superpowers/plans/2026-12-02-hey-claude-auto-m1.md`: its Global Constraints still hold, and its assumption names are reused.

## Global Constraints

- Everything in the M1 plan's Global Constraints still holds, except the app label.
- App label (`app_name`): `Hey Claude`. The conversation title and the sender of every message stay `Claude`.
- `applicationId` stays `io.github.sdnick484.heyclaude`.
- The upload key never enters the repo, CI, a log or a chat. Its keystore lives at `~/.android/keys/hey-claude-upload.jks` (overridable with `HEY_CLAUDE_UPLOAD_KEYSTORE`), alias `upload`; its password comes only from `HEY_CLAUDE_UPLOAD_PASSWORD`, typed unseen into the shell that builds. A PKCS12 keystore from `keytool` uses one password for store and key.
- Release bundles are built on Nick's laptop with `./gradlew :app:bundleRelease`. CI builds and tests debug only, as today.
- `versionCode` is the commit count of `HEAD` (`git rev-list --count HEAD`): it rises with every commit on `main`, and Play refuses a repeated one. `versionName` is `m2`.
- The host check accepts only the hosts in `androidx.car.app.R.array.hosts_allowlist_sample`, never `ALLOW_ALL_HOSTS_VALIDATOR`.

## Review Focus

1. **Building a release with nothing set.** `bundleRelease` without the password must fail with a sentence that says what to set, not produce an unsigned bundle Play would reject later. Test: Task 1 step 2.
2. **Uploading the same commit twice.** Play refuses a `versionCode` it has seen; the commit count makes a new commit the only way to a new upload. The checklist says so (step 1).
3. **Installing from Play over the sideloaded app.** The signatures differ, so Play's install fails until the sideloaded one is removed, and the settings go with it. Checklist step 2.
4. **The passphrase on the car screen.** The car screen shows the conversation's messages, so a secret turn must show `(passphrase)` there too. Test: Task 2 `a secret reply on the car screen shows the placeholder`.
5. **New conversation during a turn.** Ending the conversation while a turn is in flight must not post an answer into the fresh conversation under the old id. Test: Task 2 `new conversation runs after the turn in flight`.

---

## The gate: does the car run it?

M0 showed that the real car never opened a sideloaded Car App Library screen. The Android docs say an app installed from Play is trusted, but nobody has checked whether internal testing needs Google's Android Auto review first, or what this car does. So after Task 2, Nick uploads the bundle and runs checklist steps 1 to 5.

| Observation | Then |
|---|---|
| Steps 3 to 5 pass: the car opens Hey Claude's screen, a turn starts from it with nothing waiting, and **New conversation** works | Tasks 3 and 4 |
| Play refuses the bundle, or asks for an Android Auto review that internal testing can't skip | Stop. Report what Play asked for; Nick decides whether to go through review |
| Play installs it, but the car does not open the screen (as with the sideloaded Claude T) | Stop. Keep Branch N and issue #9 |

---

## File structure

All code paths under `app/src/main/java/io/github/sdnick484/heyclaude/` unless stated.

| File | Responsibility | Task |
|---|---|---|
| `app/build.gradle.kts` | Release signing, `versionCode`, the car library | 1, 2 |
| `app/src/main/res/values/strings.xml` | `app_name` becomes `Hey Claude` | 1 |
| `car/ClaudeCarAppService.kt` | The entry Android Auto binds to; the host check | 2 |
| `car/ClaudeScreen.kt` | One conversation and **New conversation** | 2 |
| `app/src/main/res/xml/automotive_app_desc.xml` | Adds `template` beside `notification` | 2 |
| `app/src/main/AndroidManifest.xml` | The service, its category, `minCarApiLevel` | 2 |
| `notify/StandingMessage.kt`, `notify/BootReceiver.kt` and their callers | Retired if the gate passes | 3 |
| `README.md` | Installing from Play; building a release | 4 |

Tests under `app/src/test/java/io/github/sdnick484/heyclaude/`.

---

### Task 1: The name and a signed release bundle

**Files:**
- Modify: `app/build.gradle.kts`, `app/src/main/res/values/strings.xml`
- Test: `NameTest.kt` (Robolectric)

**Interfaces:**
- Produces: the Gradle task `:app:bundleRelease`, writing `app/build/outputs/bundle/release/app-release.aab` signed with the upload key.

- [ ] **Step 1: Write the failing test** `NameTest.the app is called Hey Claude and the conversation Claude`: the app's label resource is `Hey Claude`; after `Notifier.post(app, alert = true)`, the MessagingStyle conversation title and the sender of `What do you need?` are both `Claude`. Run `./gradlew :app:testDebugUnitTest --tests '*NameTest*'`. Expected: FAIL on the label.
- [ ] **Step 2: Implement** the label, `versionCode` from `git rev-list --count HEAD` (through Gradle's `providers.exec`, so the configuration cache keeps working), and `versionName = "m2"`. Also a `upload` signing config for `release`, reading `HEY_CLAUDE_UPLOAD_PASSWORD`, and `HEY_CLAUDE_UPLOAD_KEYSTORE` with the default above, through `providers.environmentVariable`. When the password is unset, any task that would sign a release fails with: `Set HEY_CLAUDE_UPLOAD_PASSWORD (and HEY_CLAUDE_UPLOAD_KEYSTORE if the keystore is elsewhere) to build a release.` Debug builds never need either. `isMinifyEnabled` stays `false`.
- [ ] **Step 3: Verify, with a throwaway key** in the scratchpad, never the real one:
  - `keytool -genkeypair -keystore <scratch>/t.jks -alias upload -keyalg RSA -keysize 2048 -validity 1 -storepass testpass -dname CN=test`
  - Then `HEY_CLAUDE_UPLOAD_KEYSTORE=<scratch>/t.jks HEY_CLAUDE_UPLOAD_PASSWORD=testpass ./gradlew :app:bundleRelease`. Expected: `BUILD SUCCESSFUL`, and `keytool -printcert -jarfile app/build/outputs/bundle/release/app-release.aab` shows `CN=test`.
  - Then with both unset: `./gradlew :app:bundleRelease`. Expected: failure with the sentence above.
  - `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 4: Commit**: `"Name the app Hey Claude and build signed release bundles"`

### Task 2: The car screen

**Files:**
- Create: `car/ClaudeCarAppService.kt`, `car/ClaudeScreen.kt`
- Modify: `app/build.gradle.kts` (`implementation(libs.androidx.car.app)`, `testImplementation(libs.androidx.car.app.testing)`), `automotive_app_desc.xml` (add `<uses name="template" />`), `AndroidManifest.xml` (exported service with action `androidx.car.app.CarAppService` and category `androidx.car.app.category.MESSAGING`, and meta-data `androidx.car.app.minCarApiLevel` = `7`)
- Test: `car/ClaudeScreenTest.kt`, `car/ClaudeCarAppServiceTest.kt`

**Interfaces:**
- Consumes: `Turns.conversation`, `Turns.runner`, `Turns.executor`, `TurnService.start` and `ConversationStore` (M1).
- Produces: nothing other code calls.

What to build: the spike's `ClaudeScreen` and `SpikeCarAppService`, changed in these places:
- the five newest messages come from `Turns.conversation(carContext).snapshot()`;
- `onTextReply(text)` calls `TurnService.start(carContext, text)`;
- `onMarkAsRead` calls `markAllRead()`;
- the header gets an end action titled `New conversation`, which runs `Turns.runner(carContext).newConversation()` on `Turns.executor`, so it queues behind any turn in flight;
- the screen invalidates on every conversation change and stops listening when destroyed;
- the host validator is the allow-list in Global Constraints.

- [ ] **Step 1: Write the failing tests:**
  - `ClaudeScreenTest`: carry over the spike's three cases (one conversation holding the seed message; a reply dictated on the car screen is answered and announced, through a `FakeRelay`; mark as read marks every message read).
  - `a secret reply on the car screen shows the placeholder`: in the expect-secret state, `sendTextReply("open sesame")`; the item's messages contain `(passphrase)` and not `open sesame`.
  - `new conversation leaves the seed alone`: after a reply on `c1`, invoke the header action; the item shows only `What do you need?`, and the fake relay ended `c1`.
  - `new conversation runs after the turn in flight`: start a turn whose fake relay answers only once released (a latch), invoke **New conversation**, then release. Expected: the relay ended `c1` after the answer, and the screen shows only the seed.
  - `ClaudeCarAppServiceTest.the host validator is not allow all`: the validator is not `ALLOW_ALL_HOSTS_VALIDATOR`, and `allowedHosts` is not empty.

  Run `./gradlew :app:testDebugUnitTest --tests '*car*'`. Expected: compilation failure.
- [ ] **Step 2: Implement** as above.
- [ ] **Step 3: Verify**: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Expected: `BUILD SUCCESSFUL`, with every M1 test still passing.
- [ ] **Step 4: Commit**: `"Give Hey Claude a car screen with a New conversation button"`. Push, open the PR as a draft, and wait for CI to pass. Then **stop for the gate**: Nick builds the bundle and runs checklist steps 1 to 5.

### Task 3: Retire the standing message (only if the gate passes)

With the car screen, Hey Claude is reachable from the car launcher without any notification. The screen always holds the seed message, from memory. So the notification that kept the way in is no longer needed.

**Files:** Modify `notify/Notifier.kt`, `notify/ReplyReceiver.kt`, `settings/SettingsActivity.kt`, `AndroidManifest.xml`. Delete `notify/StandingMessage.kt`, `notify/BootReceiver.kt` and their tests. Adjust `NotifierTest`.

- [ ] **Step 1: Change the tests first:**
  - `saving settings posts nothing`: after Save, no notification is active.
  - `a swipe is not undone`: the notification has no delete intent.
  - Delete `StandingMessageTest` and `BootReceiverTest`.
  - Keep every reply test: answers are still posted on `claude_loud`.
  - Run the suite. Expected: the new tests FAIL.
- [ ] **Step 2: Implement:**
  - Notifier posts only answers, and the failure lines.
  - Remove the delete intent, `ACTION_DISMISSED`, `RECEIVE_BOOT_COMPLETED`, the boot receiver, and the re-post on Save and on opening the app.
- [ ] **Step 3: Verify:** the full suite, lint and assemble. Expected: `BUILD SUCCESSFUL`.
- [ ] **Step 4: Commit**: `"Retire the standing message: the car screen is the way in"`. Comment on issue #9 that this supersedes it, and leave closing it to Nick.

### Task 4: Docs

**Files:** Modify `README.md`, and this plan's checklist (record what ran).

- [ ] **Step 1:** In the README:
  - Status: Hey Claude is installed from Play's internal testing track.
  - Building: the release bundle, typed as in the checklist's step 1, and the note that CI builds debug only.
- [ ] **Step 2: Commit**: `"Document the Play build"`

---

## Hardware checklist for Nick

Numbered, never renumbered or removed. Record each result under its step, dated. Run `adb logcat -G 16M` before starting, and again after any reboot. The car steps are in the real car, parked, connected wirelessly unless the step says otherwise.

**Run 1** (the only run so far): 2026-12-08, steps 1 to 5, wireless. Driven by Nick on the Pixel 9 Pro XL (Android 17, Android Auto 18.1.664444) with Hey Claude `m2`, version code 24, installed from Play's internal testing track (`installer=com.android.vending`), in the same car as M0 and M1, parked. Evidence: what Nick saw and heard, reported after the run, the phone's logcat, pulled over `adb` at 16:54; and the relay's log on its host, read through the Proxmox MCP. Phone and relay clocks agree to the second. Results under each step, marked "Run 1".

| Step | Run 1 |
|---|---|
| 1, 2 | Pass |
| 3 | Pass |
| 4 | Partial: the turns and answers work, but the replies went through Android Auto's messaging path, not the car screen's callback |
| 5 | Pass |
| 6, 7 | Not run |

### 1. Build and upload
On the laptop, in the repo at the PR's commit:

```
$ stty -echo; read -r HEY_CLAUDE_UPLOAD_PASSWORD; stty echo
$ export HEY_CLAUDE_UPLOAD_PASSWORD
$ ./gradlew --no-daemon --no-configuration-cache :app:bundleRelease
```

Type each line on its own; the `read` takes the password unseen. Close the shell afterwards. The two flags keep the password from outliving the shell: Gradle's background daemon would otherwise hold it in memory for up to three hours, and the configuration cache would store it (encrypted) under `.gradle/`. In Play Console, open the internal testing track, create a release, upload `app/build/outputs/bundle/release/app-release.aab`, accept **Play App Signing**, add yourself as a tester, and roll the release out. **Observe:** Play accepts the bundle. Note anything it asks about Android Auto, and how long until the release is available. A second upload needs a new commit, because Play refuses a repeated version code. Confirms: PLAY-ACCEPTS-CAR-APP, PLAY-INTERNAL-NO-AA-REVIEW.

**Run 1:** pass, reported by Nick. Play accepted the bundle, and the release reached the phone from the internal testing track. What Play asked about Android Auto, and how long the release took to arrive, were not reported.

### 2. Install from Play
`adb uninstall io.github.sdnick484.heyclaude`. This removes the sideloaded app and its settings. Open the internal testing opt-in link on the phone, accept, and install **Hey Claude** from Play. Enter the settings again. **Observe:** **Hey Claude** is in the phone's launcher, and **Send test message** answers.

**Run 1:** pass, reported by Nick. `pm list packages -i` shows `installer=com.android.vending`, version `m2`, version code 24.

### 3. The car opens the screen
In the car, wirelessly, open the car's launcher. **Observe:**
- How many Hey Claude or Claude entries are there? (The DHU listed two for Claude T: the car app, and Android Auto's own messaging entry.)
- Does tapping the car app's entry show a list with one conversation, **Claude**, and a **New conversation** button? `adb logcat -d | grep -i 'host'` should show no host refusal.

Confirms: PLAY-CAR-SCREEN-RUNS, CAL-HOST-ALLOWLIST, CAL-API-LEVEL-7.

**Run 1:** pass. Nick saw one **Hey Claude** entry in the car's launcher, not two. Tapping it showed the conversation and a **New conversation** button at the top right. At 16:06:19 the host logged `HostConfig` for `.car.ClaudeCarAppService` (library 1.7.0, min Car API level 7, host API 1 to 9) and received a `ListTemplate`. No host refusal appears anywhere in the log.

### 4. A turn with nothing waiting
On that screen, tap the conversation and dictate a question. **Observe:**
- Dictation opens without any message waiting.
- The answer appears on the screen and is read when tapped. Note whether the message sound plays.
- The relay log shows the turn.

Confirms: AA-T-EMPTY-START (real car), ANDROID-FGS-FROM-CAR.

**Run 1:** partial. Nick opened the message, tapped **Play aloud**, heard it, and replied by voice. The answer arrived **with the message sound**, and was read only after another tap on **Play aloud**. Three turns succeeded, at 16:00:18, 16:00:55 and 16:01:47, 2.0 to 3.6 seconds each. In the log, each started from the notification's reply action (`ReplyReceiver`, `TurnService` started under a `NotificationManager` allowlist), and the host had not yet bound the car screen; it first did at 16:06:19. Nick believes he started from the launcher entry, but is not certain. The later turn from the car screen session (step 5) went the same way. So dictation was opened by Android Auto's own messaging view, the M0 pattern for Claude T, and the car screen's `onTextReply` was not seen to run. AA-T-EMPTY-START and ANDROID-FGS-FROM-CAR stay unchecked. To finish: tap the **Claude** row on the Hey Claude screen and dictate, then check the log. A start through the car screen has no `NotificationManager` allowlist reason on its `TurnService` line. The relay logged the three turns at 16:00:17, 16:00:54 and 16:01:47, all in conversation `uEhRQW_h`, `client=android-auto`, `outcome=ok`. The message sound played this time, unlike M1 run 1 (AA-REPLY-ANNOUNCED-LATE); not explained.

### 5. New conversation
Tap **New conversation**, then ask a follow-up to the last answer. **Observe:**
- The screen shows only `What do you need?` before you speak.
- Claude has no memory of the last turn.
- The relay log shows a new conversation prefix.

**Run 1:** pass. Nick tapped **New conversation**, and the message was replaced by `What do you need?`. In the log, the screen redrew at 16:06:22 and the notification was posted again at 16:06:23. He then asked by voice. The turn succeeded at 16:06:49 (2.9 seconds), through the notification's reply action (see step 4). The answer chimed, he believes, and was read after a tap on **Play aloud**. Nick's follow-up to the last answer showed no memory of it. The relay logged `POST /v1/conversations/uEhRQW_h.../end` at 16:06:22, one second after the tap, and the next turn at 16:06:48 under a new conversation, `WpDQrFCw`. The host logged `Delaying template update for ListTemplate ... too many refreshes in a short span of time` at 16:06:49: three screen updates in about three seconds (16:06:22, 16:06:46, 16:06:49). The host delayed the last one, not dropped it.

### 6. Over USB
Repeat steps 3 and 4 connected by USB. **Observe:** the same results.

**Run 1:** not run.

### 7. Nothing left behind (after Task 3)
On a build with Task 3, save the settings, reboot the phone, and swipe away any Claude notification. **Observe:**
- Nothing from Claude stays on the phone.
- In the car, Hey Claude's screen still opens, and step 4 still works.

**Run 1:** not run; Task 3 is not built yet.

---

## Assumptions

Status **unchecked** unless stated. Names shared with the M1 plan keep their meaning there.

- **PLAY-ACCEPTS-CAR-APP**: Play accepts an internal testing bundle that declares a Car App Library messaging service. Step 1. **Verified** (run 1, step 1): Play accepted the `m2` bundle on the internal testing track.
- **PLAY-INTERNAL-NO-AA-REVIEW**: an internal testing release reaches the phone without Google's Android Auto review. Unknown; the docs are not explicit for internal testing. Step 1. **Verified** (run 1, steps 1 to 3): the internal release installed from Play and its car screen ran in the car. Nick did not report any Android Auto review step.
- **PLAY-CAR-SCREEN-RUNS**: the real car opens the car screen of a Car App Library app installed from Play, which it refused for a sideloaded one (M0 AA-T-REAL-CAR-SIDELOAD). Step 3. **Verified** (run 1, step 3): one Hey Claude entry in the car's launcher; tapping it showed the conversation list and **New conversation**.
- **CAL-HOST-ALLOWLIST**: the library's sample allow-list admits the car's Android Auto host. Step 3. **Verified** (run 1, step 3): the car's host bound the car app service and drew its list; no refusal in the log.
- **CAL-API-LEVEL-7**: the car's Android Auto host supports Car API level 7 (`ConversationItem`). Verified on the DHU (M0); step 3 for the car. **Verified** (run 1, step 3): the host reported API 1 to 9 against the app's minimum of 7 and showed the `ConversationItem`.
- **AA-T-EMPTY-START**: tapping a templated conversation with nothing unread opens dictation. Verified on the DHU (M0); step 4 for the car. Run 1, step 4: partial. Every turn reached the app through the notification's reply action, so the car screen's tap was not seen to open dictation.
- **ANDROID-FGS-FROM-CAR**: `TurnService` may start from the car screen's callback. Step 4. Run 1, step 4: partial. Not exercised: `TurnService` started only from the notification reply (allowed every time, including at 16:06:46 while the car screen was bound).
- **VERSIONCODE-MONOTONIC**: the commit count only grows on `main`. It holds as long as history is never rewritten, which Nick's rules forbid.
