# Milestone 1: Claude in the car, through the relay. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the M0 echo with real turns: what the driver dictates goes to the relay's `POST /v1/turn` and the reply comes back as a message that Android Auto announces with the message sound and reads aloud when tapped, with every failure ending in a spoken line.

**Architecture:** One new `:app` module. A shared core (relay client, encrypted settings, turn runner, notifications, failure speech) that knows nothing about how a turn is started. On top of it, **Branch N**: messaging notifications only, as in M0's Claude N. The M0 gate chose it on 2026-12-05 (see "The gate: closed, Branch N"). Branch T, a Car App Library screen as in Claude T, was not chosen; its tasks and steps stay below, struck through, so the names and numbers that point at them still resolve.

**Tech Stack:** Kotlin through AGP 9.5 (built-in Kotlin), `androidx.core`, `HttpURLConnection` and `org.json` from the platform (no HTTP or JSON library), Android Keystore, JUnit 4 and Robolectric, OkHttp's `mockwebserver3` (tests only). No Car App Library.

**Spec:**
- `SDNick484/hey-claude-relay` `docs/superpowers/specs/2026-11-23-hey-claude-car-design.md`, section "Phone app (`hey-claude-auto`)", and its Amendments.
- `SDNick484/hey-claude-relay` `README.md`, sections "API" and "Errors": the contract. This plan does not change it.
- `SDNick484/hey-claude-relay` `relay.example.toml`: the `phone` caller and the `personal` profile.
- `docs/m0-desktop-head-unit.md` in this repo: the M0 test, its numbered steps, and its results (2026-12-05).

## Global Constraints

- The relay API contract is not changed by this work. If a task finds it needs a change, stop and ask Nick.
- The repo is public. No hostnames, IPs, tokens, keystores or relay URLs in tracked files; examples use `https://relay.example.com`. The relay URL, Client ID and Client Secret are entered on the phone by Nick and nowhere else.
- `minSdk = 34`, `targetSdk = 36`, `compileSdk = 37`, Java 17 bytecode, as in `spike/build.gradle.kts`.
- `applicationId` and namespace: `io.github.sdnick484.heyclaude`. App label: `Claude`.
- Every request sends `CF-Access-Client-Id` and `CF-Access-Client-Secret`, and `"client": "android-auto"`.
- The app never sends `profile`. The phone caller's first profile is its default (README, "API"), and choosing a profile is the relay's business.
- Read `code`, never the HTTP status, to decide what a relay error means. Read `spoken` aloud when present.
- Allow 60 seconds for a turn: read timeout `65_000` ms, connect timeout `10_000` ms.
- Redirects are never followed (`instanceFollowRedirects = false`): Access answers bad credentials with a `302` to a login page.
- A turn sent with `"secret": true` is never shown, stored, logged or put in an Intent that leaves the process. Its place in the conversation is the text `(passphrase)`.
- Nothing dictated and nothing replied is written to logcat at any level. Logcat lines carry outcome, code and duration only.
- No new library beyond those named in Tech Stack. Each version is pinned in `gradle/libs.versions.toml` and left to Dependabot.
- Kotlin, no Compose, no coroutines library: one single-thread `Executor` per service, as small as the spike.

## Review Focus

1. **Wrong or rotated Access secret.** Access answers `302` (or an HTML `403`) before the relay sees anything. Expect: "The relay didn't accept this phone's credentials. Check the settings on the phone." Test: Task 1 `a redirect means Access rejected the credentials`, `an html 403 means Access rejected the credentials`.
2. **Relay or tunnel down.** Cloudflare answers an HTML `502` or `530`, not the relay's JSON. Expect the network line, not "couldn't read". Test: Task 1 `a non json 5xx is treated as the relay being unreachable`.
3. **No signal** (a dead zone, airplane mode). Expect the network line after one retry, never two runs of the same turn. Test: Task 4 `a connect failure is retried once with the same turn id`, `a read timeout is not retried`.
4. **The process dies between "Say your passphrase." and the passphrase.** Expect the next turn still to be sent as `secret`, however late, until the relay answers a turn. (Changed in the final review: the plan first had a 120 second window, but the relay treats the next message as the attempt whatever its age, so the window could only expose the passphrase.) Test: Task 3 `expect secret survives a new conversation store`, `expect secret holds until the relay answers`.
5. **The driver speaks again while a turn is in flight.** Expect turns to run one after the other, in order, each with its own `turn_id`. Test: Task 3 `turns run one at a time in the order heard`.

Added after M0 (2026-12-05):

6. **A suggested reply instead of speech.** Android Auto offers reply chips; a tapped one arrives through the same reply action as a stock phrase or a lone emoji (M0 saw "😞" and "😟"). Expect it sent as is and answered. Test: Task 3 `a suggested reply emoji is sent as is`.
7. **Claude's message is swiped away on the phone.** In Branch N that message is the only way into the conversation from the car. Expect it to come back quietly. Test: Task N1 `swiping the message away posts it again quietly`.

---

## The gate: closed, Branch N

**Closed on 2026-12-05: Branch N.** Nick ran M0 on the DHU and in the real car; the step-by-step results are under "Results, 2026-12-05" in `docs/m0-desktop-head-unit.md`. In short:

- Claude T's car screen worked on the DHU (steps 1, 2 and 4; step 3 only after a tap) but never ran in the real car. Over USB the car did not list it; wirelessly it was listed, yet tapping it opened Android Auto's own messaging screen and its turns arrived as notification replies, exactly like Claude N. What T adds over N did not run in the car.
- Claude N passed steps 6, 7 and 8 in the real car, wirelessly. Its messages did not appear in the first DHU session and did in a second one, after the car session.
- A second DHU session showed why the car listed Claude T wirelessly: Android Auto adds its own launcher entry for any messaging-notification app, and that entry opens Android Auto's messaging screen, not the app's car screen. The DHU listed both Claude T entries side by side.
- In the car, a new message from either app is read aloud only when tapped. Claude N's play the message sound.

Step 7 passed, so Branch N needs no "What do you need?" after every reply: once a conversation exists, tapping Claude in the car's launcher reaches it.

The rule the gate was decided by, as written before the run (step numbers from `docs/m0-desktop-head-unit.md`):

| Observation | Then |
|---|---|
| M0 steps 1 to 4 pass on the DHU (Claude T is in the launcher, tapping the conversation opens dictation with nothing waiting, the echo is read aloud, and a second turn starts with nothing new waiting) **and** M0 step 10 shows Claude T in the real car's launcher | **Branch T** |
| Claude T fails any of steps 1 to 4, or is missing from the real car's launcher in step 10, **and** Claude N passes step 6 and at least one of steps 7 or 8 | **Branch N** |
| Claude N fails step 6 (a reply to its message does not come back), whatever T did | **Stop.** Neither branch works; the design needs revisiting before M1. |
| T passes 1 to 4 on the DHU but step 10 has not been run | **Gate stays open.** The Android docs say Unknown sources does not cover sideloaded Car App Library apps, so the DHU result alone cannot pick T. |

Both steps 7 and 8 passed.

---

## File structure

All paths under `app/src/main/java/io/github/sdnick484/heyclaude/` unless stated.

| File | Responsibility | Task |
|---|---|---|
| `app/build.gradle.kts` | The module, no flavors | 1 |
| `relay/RelayModels.kt` | `TurnRequest`, `TurnOutcome`, `FailureKind` | 1 |
| `relay/RelayApi.kt` | The interface the turn runner calls | 1 |
| `relay/RelayClient.kt` | HTTP to the relay; nothing else | 1 |
| `settings/Settings.kt` | The three values and their validation | 2 |
| `settings/SecretBox.kt` | `SecretBox` interface and `KeystoreSecretBox` | 2 |
| `settings/SettingsStore.kt` | Encrypted SharedPreferences round trip | 2 |
| `settings/SettingsActivity.kt` | The phone's launcher screen | 2 |
| `app/src/main/res/xml/data_extraction_rules.xml` | Keeps settings out of cloud backup and device transfer | 2 |
| `conversation/ConversationStore.kt` | Messages, `conversation_id`, the secret window | 3 |
| `turn/TurnRunner.kt` | One turn: request, outcome, what to say | 3 |
| `turn/TurnService.kt` | Runs turns off the main thread, one at a time | 3 |
| `turn/Turns.kt` | The one `ConversationStore` and `TurnRunner` per process | 3 |
| `notify/Notifier.kt`, `notify/ReplyReceiver.kt` | MessagingStyle notifications and their actions | 3 |
| `speech/Spoken.kt` | Every line the app itself speaks | 4 |
| `.github/workflows/build.yml` | CI | 1, 6 |
| ~~`car/ClaudeCarAppService.kt`, `car/ClaudeScreen.kt`~~ | ~~Branch T only~~ | not built |
| `notify/StandingMessage.kt`, `notify/BootReceiver.kt` | Branch N only | N1, N2 |

Tests mirror these under `app/src/test/java/io/github/sdnick484/heyclaude/`.

---

## Shared tasks (both architectures)

### Task 1: The module and the relay client

**Files:**
- Create: `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `relay/RelayModels.kt`, `relay/RelayApi.kt`, `relay/RelayClient.kt`
- Modify: `settings.gradle.kts` (add `include(":app")`), `gradle/libs.versions.toml` (add `mockwebserver3`), `.github/workflows/build.yml` (add `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` to the existing command)
- Test: `relay/RelayClientTest.kt`

**Interfaces:**
- Produces:
  - `data class TurnRequest(val turnId: String, val text: String, val conversationId: String?, val secret: Boolean)`
  - `sealed interface TurnOutcome` with `data class Reply(val conversationId: String, val reply: String, val expectSecret: Boolean)` and `data class Failure(val kind: FailureKind, val code: String? = null, val spoken: String? = null)`
  - `enum class FailureKind { NOT_CONFIGURED, CONNECT, TIMEOUT, ACCESS_REJECTED, RELAY_ERROR, UNREADABLE }`
  - `interface RelayApi { fun turn(request: TurnRequest): TurnOutcome; fun endConversation(id: String): Boolean }` (blocking; never call on the main thread)
  - `class RelayClient(settings: Settings, connectTimeoutMs: Int = 10_000, readTimeoutMs: Int = 65_000) : RelayApi`
- Consumes: `Settings` from Task 2. Define `data class Settings(val relayUrl: String, val clientId: String, val clientSecret: String)` here in `settings/Settings.kt` so Task 1 compiles; Task 2 adds validation to the same file.

- [ ] **Step 1: Write the failing tests** in `RelayClientTest` (Robolectric, `@Config(sdk = [34])`, so `org.json` is real; one `MockWebServer` per test):
  - `a turn posts the contract body with both access headers`: enqueue `200 {"conversation_id":"c1","reply":"Four.","expect_secret":false,"tools_used":[]}`; call `turn(TurnRequest("t1", "two plus two", null, false))`. Assert path `/v1/turn`, method `POST`, header `CF-Access-Client-Id` equals the settings value, header `CF-Access-Client-Secret` equals the settings value, `content-type` starts with `application/json`, and the body parsed as JSON has `turn_id == "t1"`, `text == "two plus two"`, `client == "android-auto"`, `secret == false`, and has neither `conversation_id` nor `profile`. Outcome equals `Reply("c1", "Four.", false)`.
  - `a known conversation id is sent`: request with `conversationId = "c1"`; body has `conversation_id == "c1"`.
  - `expect secret is read from the reply`: `200` with `"expect_secret":true` gives `Reply(..., expectSecret = true)`.
  - `a relay error is read by code with its spoken line`: `504 {"error":{"code":"upstream_timeout","spoken":"Claude took too long to answer. Try again in a moment."}}` gives `Failure(RELAY_ERROR, "upstream_timeout", "Claude took too long to answer. Try again in a moment.")`.
  - `the code decides, not the status`: `404 {"error":{"code":"bad_request","spoken":"I didn't catch that."}}` gives `Failure(RELAY_ERROR, "bad_request", "I didn't catch that.")`.
  - `a redirect means Access rejected the credentials`: `302` with `Location: https://example.cloudflareaccess.com/cdn-cgi/access/login` gives `Failure(ACCESS_REJECTED)`, and the server saw exactly one request.
  - `an html 403 means Access rejected the credentials`: `403`, `content-type: text/html`, body `<html>Forbidden</html>` gives `Failure(ACCESS_REJECTED)`.
  - `a non json 5xx is treated as the relay being unreachable`: `502` and `530` with HTML bodies each give `Failure(CONNECT)`.
  - `a 200 that is not the contract is unreadable`: `200 {"hello":1}` and `200 not json` each give `Failure(UNREADABLE)`.
  - `a slow relay is a timeout`: client built with `readTimeoutMs = 500`; response with `setHeadersDelay(2, SECONDS)` gives `Failure(TIMEOUT)`.
  - `nothing listening is a connect failure`: shut the server down, then `turn(...)` gives `Failure(CONNECT)`.
  - `end conversation posts to the end path`: enqueue `204`; `endConversation("c1")` returns `true`; path `/v1/conversations/c1/end`, method `POST`, both headers present.
  - `a trailing slash on the relay url is not doubled`: settings URL is `server.url("/").toString()` (ends in `/`); path is `/v1/turn`.

- [ ] **Step 2: Run them and see them fail**

Run: `./gradlew :app:testDebugUnitTest --tests '*RelayClientTest*'`
Expected: compilation failure, `RelayClient` unresolved.

- [ ] **Step 3: Implement `RelayClient`** with `HttpURLConnection` and `org.json`. Join the base URL and path with exactly one `/`. Map: `IOException` subclasses `SocketTimeoutException` to `TIMEOUT`; `ConnectException`, `UnknownHostException`, `NoRouteToHostException` and any other `IOException` before a status was read to `CONNECT`; status `3xx` to `ACCESS_REJECTED`; a non-2xx with a JSON body holding `error.code` to `RELAY_ERROR` (with `spoken` when it is a non-blank string); `401` or `403` without that JSON to `ACCESS_REJECTED`; any other non-2xx without it to `CONNECT`; a `2xx` missing `conversation_id` or `reply` as strings to `UNREADABLE`. `expect_secret` missing means `false`. `tools_used` is ignored. The manifest declares `android.permission.INTERNET` and `android:allowBackup="false"`.

- [ ] **Step 4: Run them and see them pass**

Run: `./gradlew :app:testDebugUnitTest --tests '*RelayClientTest*'`
Expected: `BUILD SUCCESSFUL`, 13 tests.

- [ ] **Step 5: Commit**: `git add app settings.gradle.kts gradle/libs.versions.toml .github/workflows/build.yml && git commit -m "Add the app module and its relay client"`

### Task 2: Settings entered on the phone, stored with the Keystore

**Files:**
- Modify: `settings/Settings.kt`
- Create: `settings/SecretBox.kt`, `settings/SettingsStore.kt`, `settings/SettingsActivity.kt`, `app/src/main/res/xml/data_extraction_rules.xml`
- Modify: `app/src/main/AndroidManifest.xml` (launcher activity, `android:dataExtractionRules="@xml/data_extraction_rules"`)
- Test: `settings/SettingsTest.kt`, `settings/SettingsStoreTest.kt`

**Interfaces:**
- Produces:
  - `enum class SettingsProblem { URL_NOT_HTTPS, URL_HAS_QUERY_OR_FRAGMENT, CLIENT_ID_FORMAT, SECRET_EMPTY }`
  - `fun Settings.Companion.from(relayUrl: String, clientId: String, clientSecret: String): Pair<Settings?, List<SettingsProblem>>` (trims all three; `Settings` is non-null only when the list is empty)
  - `interface SecretBox { fun seal(plain: ByteArray): ByteArray; fun open(sealed: ByteArray): ByteArray }`
  - `class KeystoreSecretBox(alias: String = "hey-claude-settings") : SecretBox` (AES-256 `AES/GCM/NoPadding` key in `AndroidKeyStore`, 12-byte IV prepended to the ciphertext)
  - `class SettingsStore(prefs: SharedPreferences, box: SecretBox)` with `fun load(): Settings?`, `fun save(settings: Settings)`, `fun clear()`, `fun hasSecret(): Boolean`
  - `object AppSettings { fun store(context: Context): SettingsStore }` (prefs file `settings`, `MODE_PRIVATE`, real `KeystoreSecretBox`)

- [ ] **Step 1: Write the failing tests**
  - `SettingsTest.valid settings are trimmed`: `from(" https://relay.example.com/ ", " abc.access ", " s3cret\n")` gives `Settings("https://relay.example.com/", "abc.access", "s3cret")` and no problems.
  - `SettingsTest.http is refused`: `from("http://relay.example.com", ...)` has `URL_NOT_HTTPS`.
  - `SettingsTest.a url with a query or fragment is refused`: `https://relay.example.com/?x=1` and `https://relay.example.com/#a` each have `URL_HAS_QUERY_OR_FRAGMENT`.
  - `SettingsTest.a client id must end in dot access`: `abc` has `CLIENT_ID_FORMAT`; `abc.access` does not.
  - `SettingsTest.an empty secret is refused`: `"  "` has `SECRET_EMPTY`.
  - `SettingsStoreTest.settings round trip`: with a fake `SecretBox` that XORs every byte with `0x5A`, `save` then `load` returns the same `Settings`.
  - `SettingsStoreTest.nothing is stored in clear`: after `save(Settings("https://relay.example.com", "abc.access", "s3cret"))`, no value in `prefs.all` contains `relay.example.com`, `abc.access` or `s3cret`.
  - `SettingsStoreTest.an unreadable store loads as not configured and is cleared`: a `SecretBox` whose `open` throws `GeneralSecurityException`; `load()` returns `null` and `prefs.all` is empty afterwards.
  - `SettingsStoreTest.clear forgets everything`: `save`, `clear`, `load()` is `null`, `hasSecret()` is `false`.

- [ ] **Step 2: Run them and see them fail**: `./gradlew :app:testDebugUnitTest --tests '*Settings*'`. Expected: compilation failure.

- [ ] **Step 3: Implement** `Settings.from`, `SettingsStore` (each value sealed separately and stored Base64 under keys `url`, `id`, `secret`) and `KeystoreSecretBox`. `KeystoreSecretBox` has no unit test: Robolectric has no `AndroidKeyStore`. Hardware checklist steps 3 and 4 cover it.

- [ ] **Step 4: Implement `SettingsActivity`** with plain Views, as `MainActivity` in the spike does. Fields: "Relay URL" (`textUri`), "Client ID" (plain), "Client Secret" (`textPassword`, never filled from storage; its hint reads `Saved. Leave blank to keep it.` when `hasSecret()`). Buttons, with this exact text: `Save`, `Send test message`, `Forget settings`. Save with a blank secret field keeps the stored secret. Problems are shown under the fields as: `The relay URL must start with https://`, `The relay URL can't have ? or # in it`, `The Client ID ends in .access`, `Enter the Client Secret`. `Send test message` runs, off the main thread, `RelayClient(settings).turn(TurnRequest(uuid, "This is a test from the phone. Reply with the single word: ready.", null, false))`, shows the reply or the line `Spoken.forFailure` gives (Task 4; until then the failure's `kind`), then calls `endConversation` on the returned id. `data_extraction_rules.xml` excludes `sharedpref` `.` from both `<cloud-backup>` and `<device-transfer>`.

- [ ] **Step 5: Run the tests and build**: `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 6: Commit**: `git commit -m "Store the relay settings on the phone with the Keystore"`

### Task 3: Dictation to request to spoken reply

**Files:**
- Create: `conversation/ConversationStore.kt`, `turn/TurnRunner.kt`, `turn/TurnService.kt`, `turn/Turns.kt`, `notify/Notifier.kt`, `notify/ReplyReceiver.kt`
- Modify: `app/src/main/AndroidManifest.xml` (receiver, service with `android:foregroundServiceType="shortService"`, `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE`)
- Test: `conversation/ConversationStoreTest.kt`, `turn/TurnRunnerTest.kt`, `notify/NotifierTest.kt`

**Interfaces:**
- Consumes: `RelayApi`, `TurnRequest`, `TurnOutcome` (Task 1); `SettingsStore` (Task 2).
- Produces:
  - `class ConversationStore(prefs: SharedPreferences, clock: () -> Long = System::currentTimeMillis)` with `data class Message(val fromClaude: Boolean, val text: String, val timeMillis: Long, val read: Boolean)`, `fun snapshot(): List<Message>`, `fun addFromUser(text: String, secret: Boolean)`, `fun addFromClaude(text: String)`, `fun markAllRead()`, `fun conversationId(): String?`, `fun expectsSecret(): Boolean`, `fun onReply(conversationId: String, expectSecret: Boolean)`, `fun reset()`, `fun addListener(l: () -> Unit)`, `fun removeListener(l: () -> Unit)`. `const val SEED = "What do you need?"`, `const val SECRET_PLACEHOLDER = "(passphrase)"`, Messages live in memory, seeded with `SEED` as in the spike; only `conversation_id` and whether the next turn is secret are persisted (prefs file `conversation`). The secret flag is set and cleared only by the relay's `expect_secret` on a reply, never by a clock or a failure (final review).
  - `class TurnRunner(settings: () -> Settings?, conversation: ConversationStore, relay: (Settings) -> RelayApi, newTurnId: () -> String = { UUID.randomUUID().toString() })` with `fun run(text: String): String` (blocking; returns the line that was added from Claude) and `fun newConversation()` (calls `endConversation` on the current id if any, ignoring the result, then `conversation.reset()`).
  - `object Turns { fun conversation(context: Context): ConversationStore; fun runner(context: Context): TurnRunner; @VisibleForTesting var relayFactory: (Settings) -> RelayApi = ::RelayClient }`: one of each per process, built from `AppSettings.store(context)` and prefs file `conversation`.
  - `class TurnService : Service()` with `companion object { fun start(context: Context, text: String) }`. It calls `startForeground` with a minimal low-importance notification on channel `turn_running` ("Working on it"), runs `Turns.runner(this).run` on one single-thread `Executor`, then `Notifier.post(app, alert = true)` and `stopSelf(startId)` when its queue is empty.
  - `object Notifier` as in `spike/.../Notifier.kt` (same channels, actions, `MessagingStyle` shape and newest-run logic), reading `ConversationStore` instead of the spike's `Conversation`. `ReplyReceiver` hands the text to `TurnService.start` and returns at once (no `goAsync`).

- [ ] **Step 1: Write the failing tests**, with a `FakeRelay : RelayApi` that records requests and returns queued outcomes (set through `Turns.relayFactory` where a test goes through `TurnService`):
  - `TurnRunnerTest.a dictated turn is sent and the reply is added`: settings present, relay returns `Reply("c1", "Four.", false)`; `run("two plus two")` returns `"Four."`; the one request has `text == "two plus two"`, `conversationId == null`, `secret == false`; `snapshot().map { it.text }` is `["What do you need?", "two plus two", "Four."]`; `conversationId() == "c1"`.
  - `TurnRunnerTest.the next turn carries the conversation id`: after the turn above, a second `run` sends `conversationId == "c1"`.
  - `TurnRunnerTest.a new id from the relay replaces the old one`: second reply has `"c2"`; `conversationId() == "c2"`.
  - `TurnRunnerTest.after expect secret the next turn is secret and never shown`: first reply `Reply("c1", "Say your passphrase.", true)`; `run("open sesame")` sends `secret == true`; no message in `snapshot()` has text `"open sesame"`; the user's message is `"(passphrase)"`; `expectsSecret()` is `false` afterwards.
  - `ConversationStoreTest.expect secret survives a new conversation store`: `onReply("c1", true)` at clock `0`; a new `ConversationStore` on the same prefs at clock `60_000` has `expectsSecret() == true` and `conversationId() == "c1"`.
  - `ConversationStoreTest.expect secret holds until the relay answers`: ten hours later it is still `true`; after `onReply("c1", false)` it is `false`.
  - `TurnRunnerTest.turns run one at a time in the order heard`: drive `TurnService`'s executor through Robolectric (`TurnService.start` twice, `"one"` then `"two"`, fake relay answering each); requests arrive in the order `one`, `two`, with two different `turnId`s; the second request carries the first reply's `conversation_id`.
  - `TurnRunnerTest.new conversation ends the old one on the relay`: after a reply with `"c1"`, `newConversation()` calls `endConversation("c1")`; `conversationId()` is `null`; `snapshot()` is the seed alone.
  - `TurnRunnerTest.a suggested reply emoji is sent as is`: `run("😟")` sends one request with `text == "😟"` and returns the relay's reply.
  - `NotifierTest`: carry over the spike's three tests with the reply path now going through `TurnService` and a fake relay returning `Reply("c1", "Four.", false)`: after `idleFor(Duration.ofSeconds(1))` the posted style's messages are `["Four."]`, it alerts (`FLAG_ONLY_ALERT_ONCE` clear), and it is on channel `claude_loud`. In the car a reply is read only when tapped, so the message sound is the only sign that an answer has arrived.

- [ ] **Step 2: Run them and see them fail**: `./gradlew :app:testDebugUnitTest --tests '*TurnRunner*' --tests '*ConversationStore*' --tests '*NotifierTest*'`. Expected: compilation failure.

- [ ] **Step 3: Implement** `ConversationStore`, `TurnRunner`, `TurnService`, `Notifier`, `ReplyReceiver`. In this task a `Failure` adds `failure.spoken ?: "Something went wrong."` as Claude's message; Task 4 replaces that line. `TurnRunner` writes one logcat line per turn under tag `HeyClaude`: `turn ok` or `turn failed <kind> <code or ->`, and the duration in ms. Nothing else.

- [ ] **Step 4: Run them and see them pass**, then `./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`. Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**: `git commit -m "Send what the driver says to the relay and post the reply"`

### Task 4: Error and fallback speech

**Files:**
- Create: `speech/Spoken.kt`
- Modify: `turn/TurnRunner.kt`, `settings/SettingsActivity.kt`
- Test: `speech/SpokenTest.kt`, `turn/TurnRunnerTest.kt`

**Interfaces:**
- Consumes: `TurnOutcome.Failure`, `FailureKind` (Task 1); `TurnRunner` (Task 3).
- Produces: `object Spoken { fun forFailure(f: TurnOutcome.Failure): String }` and the constants below.

The exact lines (copy fixed here; the relay's `spoken` always wins when present):

| Case | Constant | Line |
|---|---|---|
| No settings | `NOT_CONFIGURED` | `Hey Claude isn't set up yet. Open the app on your phone and add the relay.` |
| `CONNECT` | `CANT_REACH` | `I couldn't reach the relay. Check the phone's connection and try again.` |
| `TIMEOUT` | `TOO_SLOW` | `The relay took too long to answer. Try again in a moment.` |
| `ACCESS_REJECTED` | `REJECTED` | `The relay didn't accept this phone's credentials. Check the settings on the phone.` |
| `RELAY_ERROR` with no `spoken` | `RELAY_FAULT` | `Something went wrong at the relay. Try again in a moment.` |
| `UNREADABLE` | `UNREADABLE` | `The relay sent an answer I couldn't read.` |
| Blank dictation (no request sent) | `DIDNT_CATCH` | `I didn't catch that.` |

- [ ] **Step 1: Write the failing tests**
  - `SpokenTest.the relay's spoken line wins`: `Failure(RELAY_ERROR, "rate_limited", "I'm getting too many requests. Give me a minute.")` gives that line.
  - `SpokenTest.each kind has its line`: one assertion per row of the table above.
  - `TurnRunnerTest.not configured speaks and sends nothing`: `settings = { null }`; `run("hello")` returns `NOT_CONFIGURED`; the fake relay saw no request.
  - `TurnRunnerTest.blank dictation sends nothing`: `run("  ")` returns `DIDNT_CATCH`; no request.
  - `TurnRunnerTest.a connect failure is retried once with the same turn id`: fake returns `Failure(CONNECT)` then `Reply("c1", "Four.", false)`; `run` returns `"Four."`; two requests with equal `turnId`.
  - `TurnRunnerTest.a second connect failure is spoken`: two `Failure(CONNECT)`; returns `CANT_REACH`; exactly two requests.
  - `TurnRunnerTest.a read timeout is not retried`: `Failure(TIMEOUT)`; returns `TOO_SLOW`; exactly one request.
  - `TurnRunnerTest.a failure keeps the conversation id`: after a `Reply("c1", ...)`, a `Failure(RELAY_ERROR, "upstream_error", "I couldn't reach Claude just now.")`; `conversationId()` is still `"c1"`.
  - `TurnRunnerTest.a failed secret turn still never shows the secret`: expect-secret state, then `Failure(CONNECT)` twice; no message text equals the dictated words; `expectsSecret()` is still `true`, so a second try is secret too (final review).

- [ ] **Step 2: Run them and see them fail**: `./gradlew :app:testDebugUnitTest --tests '*Spoken*' --tests '*TurnRunner*'`.

- [ ] **Step 3: Implement** `Spoken`, the blank check, and the retry: only `CONNECT` is retried, once, after 2 seconds, with the same `TurnRequest`. A `TIMEOUT` is never retried, because the relay may still be running the turn. Replace the Task 3 placeholder line and the activity's kind display with `Spoken.forFailure`.

- [ ] **Step 4: Run them and see them pass**, then the full `./gradlew :app:testDebugUnitTest :app:lintDebug`.

- [ ] **Step 5: Commit**: `git commit -m "Speak a line for every way a turn can fail"`

### Task 5: Tests that guard the secret and the log

**Files:**
- Test: `turn/SecretHandlingTest.kt`

**Interfaces:** consumes `TurnRunner`, `TurnService`, `Notifier`, `ConversationStore`.

- [ ] **Step 1: Write the tests**
  - `nothing dictated reaches logcat`: run a normal turn and a secret turn through `TurnService` with Robolectric's `ShadowLog`; no log line under any tag contains the dictated words or the reply text.
  - `the secret never reaches a notification`: after a secret turn, no `MessagingStyle` message in any active notification (including the `turn_running` one) contains the dictated words.
  - `the secret never leaves the process in an intent`: `TurnService.start` for a secret turn puts the text in an extra of an explicit Intent to `TurnService` only (component equals `TurnService`), and the pending intents in posted notifications carry no extras holding it.
- [ ] **Step 2: Run them**: `./gradlew :app:testDebugUnitTest --tests '*SecretHandling*'`. Expected: PASS. If one fails, the fix belongs to the task that owns that code; fix it there and re-run.
- [ ] **Step 3: Commit**: `git commit -m "Test that the passphrase is never shown or logged"`

### Task 6: CI for the app

**Files:**
- Modify: `.github/workflows/build.yml`, `README.md` (Building, Status)

- [ ] **Step 1:** In `build.yml`, upload `app/build/outputs/apk/debug/app-debug.apk` as artifact `hey-claude-debug-apk`, and add `app/build/reports/` and `app/build/test-results/` to the failure upload. Keep the pinned action SHAs as they are.
- [ ] **Step 2:** In `README.md`, change "Status" to say M1 is in progress and link this plan; change the build command to `./gradlew :app:assembleDebug`.
- [ ] **Step 3: Verify**: push the branch and check the run with `gh run watch`. Expected: every job green, artifact `hey-claude-debug-apk` present.
- [ ] **Step 4: Commit**: `git commit -m "Build and publish the app's debug APK in CI"`

The spike stays in the build until the M1 hardware checklist has passed; removing `:spike` is its own small PR afterwards.

---

## ~~Branch T: templated (Claude T)~~

**Not built.** The gate chose Branch N. Kept for the record and so the names below still resolve.

### ~~Task T1: The car app service~~

**Files:** Create `car/ClaudeCarAppService.kt`, `app/src/main/res/xml/automotive_app_desc.xml` (`notification` and `template`). Modify the manifest (service exported, `androidx.car.app.CarAppService` action, `androidx.car.app.category.MESSAGING`, `androidx.car.app.minCarApiLevel` = `7`), `app/build.gradle.kts` (`androidx.car.app` 1.7.0 and `app-testing`).

- `createHostValidator()` returns `HostValidator.Builder(applicationContext).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()`, never `ALLOW_ALL_HOSTS_VALIDATOR` (the spike's shortcut).
- Test `ClaudeCarAppServiceTest.the host validator is not allow all`: the validator is not `ALLOW_ALL_HOSTS_VALIDATOR` and `allowedHosts` is not empty.
- Commit: `"Add the car app service with a real host allow-list"`

### ~~Task T2: The conversation screen~~

**Files:** Create `car/ClaudeScreen.kt`; test `car/ClaudeScreenTest.kt`.

- As `spike/src/templated/.../ClaudeScreen.kt`: a `ListTemplate` with one `ConversationItem` of the last five messages from `ConversationStore`, and a header end action titled `New conversation` that calls `Turns.runner(carContext).newConversation()` off the main thread.
- `onTextReply(text)` calls `TurnService.start(carContext, text)`; `onMarkAsRead` calls `Turns.conversation(carContext).markAllRead()`.
- Tests: carry over the spike's three `ClaudeScreenTest` cases against a fake relay; add `a secret reply on the car screen shows the placeholder` (expect-secret state, `sendTextReply("open sesame")`, the item's messages contain `(passphrase)` and not `open sesame`) and `new conversation leaves the seed alone`.
- Commit: `"Show the Claude conversation on the car screen"`

## Branch N: notifications only (Claude N)

Chosen at the gate on 2026-12-05. M0 steps 7 and 8 both passed in the real car, so a conversation that has been heard can be replied to again, and a quiet message can be found and replied to.

### Task N1: A message that is always there to reply to

**Files:** Create `notify/StandingMessage.kt`; modify `Notifier.kt` (delete intent), `ReplyReceiver.kt` (`ACTION_DISMISSED`), `SettingsActivity.kt` (post on Save); create `app/src/main/res/xml/automotive_app_desc.xml` with `<uses name="notification" />` only, and the manifest's `com.google.android.gms.car.application` meta-data pointing at it, as in the spike; test `notify/StandingMessageTest.kt`.

**Interfaces:**
- Consumes: `Notifier`, `ConversationStore`, `Turns` (Task 3); `AppSettings` (Task 2).
- Produces: `object StandingMessage { fun post(context: Context) }`, and `Notifier.ACTION_DISMISSED`.

- `StandingMessage.post` resets nothing. If Claude's notification is not showing, it calls `Notifier.post(context, alert = false, quiet = true)`, which shows the conversation's newest run (`SEED` alone on a fresh conversation). If it is showing, it does nothing.
- It is called on **Save** in the settings screen and when the notification is swiped away: `Notifier` sets a delete intent to `ReplyReceiver` with action `ACTION_DISMISSED`.
- No re-post after a reply is heard (M0 step 7 passed).
- Tests:
  - `saving settings posts the standing message`: one active notification whose style's messages are `["What do you need?"]`.
  - `the standing message is quiet`: on channel `claude_quiet` (`IMPORTANCE_LOW`) with `FLAG_ONLY_ALERT_ONCE` set.
  - `posting while a message is showing changes nothing`: after a reply on `claude_loud`, `post` leaves that notification as it is (same channel, same messages).
  - `swiping the message away posts it again quietly`: send the notification's `deleteIntent`; after idling, one active notification on `claude_quiet` with the conversation's newest run.
- Commit: `"Keep a message from Claude waiting to be replied to"`

### Task N2: Back after a reboot

**Files:** Create `notify/BootReceiver.kt` (`BOOT_COMPLETED`, `RECEIVE_BOOT_COMPLETED`); test `notify/BootReceiverTest.kt`.

- On `BOOT_COMPLETED`, if `AppSettings.store(context).load()` is not `null`, call `StandingMessage.post`.
- Tests: `boot with settings posts the standing message`; `boot without settings posts nothing`.
- Commit: `"Post the standing message again after a reboot"`

---

## Hardware checklist for Nick

Run on the phone (a Pixel 9 Pro XL, Android 17). **Steps are never renumbered or removed.** A step that stops applying is struck through and kept; new steps go at the end. Each step names the assumptions it confirms (see the next section). Report, for each step, what you observed. Run `adb logcat -G 16M` before starting, and send `adb logcat -d -s HeyClaude` at the end; away from the laptop, a screenshot of what you saw will do.

Every step that needs the car (8 to 11, 16, 17, 20 and 21) counts only when run **in the real car, parked**, connected wirelessly as usual unless the step says otherwise. The DHU may be used to rehearse them: in M0 it showed Claude N's messages in its second session but not its first (AA-DHU-SHOWS-N). Steps 1 to 7 need only the phone and the laptop.

Steps 13 to 15 were for Branch T and are struck through. Steps 12 and 19 are struck through because the preamble now covers them.

`adb logcat -G 16M` does not survive a reboot (run 1 lost the app's log lines for the car turns that way): set it again after any reboot.

**Run 1** (the only run so far): 2026-12-05 evening, steps 1 to 7, 18 and the phone half of 20; 2026-12-06 morning, the car steps, wireless except step 21. Driven by Nick on the Pixel 9 Pro XL (Android 17, Android Auto 18.1.664444) with the app `m1` from `main` at `ac2ff6e` (CI run 47613180761), in the same car as M0, parked. Evidence: what Nick saw and heard; `adb` reads of the package, the notification records, the event log and the settings file; and the relay's log on its host, read through the Proxmox MCP. Results under each step, marked "Run 1".

| Step | Run 1 |
|---|---|
| 1, 2, 3, 4, 5, 6, 7 | Pass (6 by an accidental typo; see the step) |
| 8 | Partial: tool use and read-when-tapped pass; the message sound does not play (AA-REPLY-ANNOUNCED-LATE) |
| 9 | Pass |
| 10 | Phone pass; the car path cannot happen offline (AA-DICTATION-NEEDS-NETWORK); step corrected |
| 11 | Not run: the relay never asked for the passphrase |
| 16, 17, 18, 21 | Pass |
| 20 | Pass, after correcting the claim (AA-N-DISMISS-REMOVES) |

### 1. Install
Uninstall the M0 apps (`adb uninstall io.github.sdnick484.heyclaude.spike.t`, then `.spike.n`), then `adb install` the APK from the `hey-claude-debug-apk` CI artifact. **Observe:** an app called **Claude** in the phone's launcher. Each CI run signs with a new debug key, so a later build needs `adb uninstall io.github.sdnick484.heyclaude` first, and the settings must be entered again. Confirms: CI-DEBUG-KEY.

**Run 1:** pass. Nick saw Claude in the launcher; `pm list packages` showed only `io.github.sdnick484.heyclaude` (`m1`), the spike apps gone. CI-DEBUG-KEY not exercised (one install).

### 2. Enter the settings
Open Claude on the phone. Enter the relay URL, the phone token's Client ID and Client Secret (from your password manager, on the phone). Tap **Save**. **Observe:** no problem lines; the secret field empties and its hint reads `Saved. Leave blank to keep it.`

**Run 1:** pass, observed by Nick. Save posted the standing message on `claude_quiet` (notification records).

### 3. Settings survive a restart
`adb shell am force-stop io.github.sdnick484.heyclaude`, then reopen. **Observe:** URL and Client ID shown, the secret hint still says saved. Then reboot the phone and check again. Confirms: ANDROID-KEYSTORE-SURVIVES.

**Run 1:** pass. Force-stop sent over `adb` with Nick's go-ahead; Nick saw URL, Client ID and the saved hint after reopening, and again after a reboot. Reopening also re-posted the standing message, which the force-stop had removed.

### 4. Nothing stored in clear
`adb shell run-as io.github.sdnick484.heyclaude cat shared_prefs/settings.xml`. **Observe:** three Base64 values; none contains your relay's hostname, the Client ID or the secret. Do not paste the output anywhere.

**Run 1:** pass, read over `adb` without printing the values: keys `id`, `secret`, `url`, three Base64 values, none containing `https`, `://` or `.access`. The secret was checked by form only.

### 5. Send test message
Tap **Send test message**. **Observe:** the word "ready" (or close to it) on screen within 60 seconds. On the relay host, the log's line for that turn shows client `android-auto`, caller `phone` and profile `personal`. Confirms: RELAY-PHONE-TOKEN-ADMITTED, RELAY-PHONE-DEFAULT-PROFILE.

**Run 1:** pass. The first try answered `The relay didn't accept this phone's credentials...` (a typo in the secret; see step 6). After re-entering it, Nick saw "ready" in about 5 seconds; the relay log shows `client=android-auto caller=phone profile=personal outcome=ok` at 22:05:52 and 22:08:31 (1.2 and 1.6 seconds at the relay), each followed by the conversation's end. The relay's smoke test with the phone token passed too.

### 6. A wrong secret
Save a deliberately wrong secret and tap **Send test message**. **Observe:** `The relay didn't accept this phone's credentials. Check the settings on the phone.` and no new turn line in the relay log. Then save the right secret again and repeat step 5. Confirms: ACCESS-REJECT-SHAPE.

**Run 1:** pass, by accident rather than deliberately: a typo in the secret gave the expected line and no turn in the relay log; the right secret then passed step 5.

### 7. A turn from the phone's notification shade
Reply to Claude's notification by typing `what is two plus two`. **Observe:** a new message from Claude within 60 seconds that answers it.

**Run 1:** pass. Nick typed the question and got "4". The phone's log has one line for the turn, `turn ok 1754ms`, and nothing said or answered. Claude was on screen at the time, so this did not test a background start.

### 8. A turn from the car that uses a tool
In the car, start a turn as in step 16 and ask something that needs one of your MCP servers. **Observe:** the reply appears in the car, however long it took; note roughly how long, and whether the message sound plays (run 1: it normally does not). Tapping **Play aloud** reads it. Nothing is announced while the turn is running. The relay log shows a tool in `tools`. Confirms: AA-REPLY-ANNOUNCED-LATE, ANDROID-FGS-FROM-REPLY, ANDROID-FGS-NOTIFICATION-QUIET.

**Run 1:** partial.
- Pass: "do I have any coffee recipes" used `cookbooks.search_recipes` (relay 09:56:02, 4.0 seconds), and the answer appeared within a few seconds.
- Pass: **Play aloud** read each answer.
- Pass: nothing appeared or announced itself while a turn ran.
- Pass: the foreground service started from each car reply with Claude in the background, three times from 10:22 to 10:24 (`am_foreground_service_start`), so the no-service fallback was never used.
- **No message sound**, whether or not Claude's screen was open, on every answer but one. One answer, at 10:06:25, did play it, through the same code path; it was seen once, not explained, and could not be repeated.
- The phone asked for a sound correctly: `claude_loud` is high importance and the records carry no only-alert-once flag. The phone itself stays silent while Android Auto is connected (each answer has a mute reason in `notification_alert`), so the chime is Android Auto's decision. Android Auto wrote no log lines in the car, so its reason is unknown.

### 9. A follow-up keeps the conversation
Reply by voice to step 8's answer with a follow-up that only makes sense in context. **Observe:** the answer uses the context, and the relay log shows the same conversation prefix for both turns.

**Run 1:** pass. "Tell me more about the second one" was answered about the second recipe of the list (Nick), with `cookbooks.get_recipe` (relay 10:02:39). Every car turn that morning shared one conversation prefix.

### 10. No connection
Two parts. **Phone:** with no data and no Wi-Fi internet, reply from the phone's notification shade. **Observe:** `I couldn't reach the relay. Check the phone's connection and try again.` **Car:** with data on, save the relay URL as `https://relay.invalid` in Claude's settings (leave the secret blank to keep it), reply to Claude by voice, and tap the answer. **Observe:** the same line, a couple of seconds later than usual (one retry). Put the real URL back. (Corrected after run 1: with no data, Android Auto's own dictation fails first, so the app never gets a turn; see AA-DICTATION-NEEDS-NETWORK.)

**Run 1:** phone part pass (Nick saw the line). The car was tried with mobile data off, as the step then said: Android Auto answered "Oops, something went wrong" before any text reached the app. The corrected car part has not run.

### 11. The passphrase stays hidden
Only if your deployed relay has a gate (it does: Nick checked the relay's config in run 1), and only near home. Ask for the gated action. **Observe:** `Say your passphrase.` is read aloud. Say a **wrong** phrase on purpose. **Observe:** `That didn't match, so I left it alone.`; on the phone, the conversation shows `(passphrase)` where you spoke; `adb logcat -d | grep -i '<one word you said>'` prints nothing. Also note whether Android Auto itself showed your words on the car screen before sending. Confirms: AA-SHOWS-DICTATION, RELAY-GATE-DEPLOYED.

**Run 1:** not run. Parked outside the house, "open the garage" never reached the gate: the relay log (10:22 to 10:24) shows Claude only running `home-assistant.ha_search` and saying it could not tell where Nick was. It never called `ha_call_service` with `cover.open_cover`, so no near-home check and no passphrase prompt happened. That is for the relay and Home Assistant to sort out first. The app's part (the `(passphrase)` placeholder, nothing logged) is covered by its tests and has not been seen on the phone.

### 12. ~~In the real car~~
Not needed: steps 8 to 11 now run in the real car (see the preamble).

### 13. ~~(T) Start a turn with nothing waiting~~
Not run: Branch T was not built.

Open **Claude** in the car's launcher and tap the conversation. **Observe:** dictation opens; the reply is read aloud. `adb logcat -d | grep -i 'host'` shows no host-validation refusal. Confirms: AA-T-EMPTY-START, CAL-HOST-ALLOWLIST, CAL-API-LEVEL-7.

### 14. ~~(T) New conversation~~
Not run: Branch T was not built.

Tap **New conversation**, then ask a follow-up to the last answer. **Observe:** the car screen shows only `What do you need?` before you speak; Claude has no memory of the last turn; the relay log shows a new conversation prefix.

### 15. ~~(T) The real car's launcher~~
Not run: Branch T was not built. M0 step 10 answered it.

Parked, plugged in. **Observe:** is **Claude** in the real car's launcher? Confirms: AA-T-REAL-CAR-SIDELOAD.

### 16. (N) The standing message
After step 2, in the car, **observe** **Claude** in the launcher and `What do you need?` in the car's notifications. Tap it, reply by voice, then tap **Play aloud** on the answer and hear it. Confirms: AA-N-QUIET-REACHABLE.

**Run 1:** pass. Claude was in the launcher and its message was waiting as soon as the car connected; **Play aloud** read it, Nick replied "coffee", and the answer appeared (relay 09:54:18, 2.5 seconds).

### 17. (N) A second turn with nothing new arriving
After hearing an answer, tap **Claude** in the car's launcher and reply, with no new message having arrived (the route M0 step 7 showed works). **Observe:** the turn goes through. Confirms: AA-N-REENTRY.

**Run 1:** pass. After dismissing the message in the car (the X), tapping Claude in the launcher still opened the conversation and took replies.

### 18. (N) After a reboot
Reboot the phone, unlock it, do not open Claude. **Observe:** `What do you need?` is back in the notifications. Confirms: ANDROID-BOOT-NOTIFICATION.

**Run 1:** pass on the second try. Nick saw the message about 4 minutes after boot without opening Claude; the phone's log shows the process started for `BootReceiver` at 21:56:02 and the message posted at 21:56:04 on `claude_quiet` (boot at 21:52:18). The first try did not count: Claude was opened before the boot broadcast arrived, and the message seen then was the app's own re-post.

### 19. ~~(N) In the real car~~
Not needed: step 16 now runs in the real car (see the preamble).

### 20. (N) Swiped away
On the phone, swipe Claude's message away. **Observe:** it is back on the phone at once, with no sound, and the car still shows Claude's conversation. Then dismiss it in the car with its X. **Observe:** it is gone from the car, stays on the phone, and tapping Claude in the car's launcher still reaches the conversation. Confirms: AA-N-DISMISS-REMOVES.

**Run 1:** pass, after correcting the claim. A swipe on the phone brought the message straight back, silently, and the car kept the conversation. The X in the car hid it there only; Android Auto does not tell the app, so nothing is re-posted, and the launcher still reached the conversation (step 17).

### 21. (N) Over USB
In the same car, connect by USB instead of wirelessly and repeat step 16. **Observe:** Claude is in the launcher and the turn goes through. Confirms: AA-USB-VS-WIRELESS.

**Run 1:** pass. Over USB in the same car, Claude was in the launcher and worked as it does wirelessly.

---

## Assumptions

Each has a name the checklist cites. Status is **unchecked** unless the entry says otherwise. "M0 run" means the run on 2026-12-05 recorded in `docs/m0-desktop-head-unit.md` (Pixel 9 Pro XL, Android 17, Android Auto 18.1.664444, DHU 2.0, and the real car, parked).

**Android Auto**
- **AA-T-EMPTY-START**: tapping a templated `ConversationItem` with no unread message opens dictation and delivers `onTextReply`. **Verified on the DHU only** (M0 run, steps 2 and 4); it never ran in the real car. Not relied on: Branch T was not built.
- **AA-T-REAL-CAR-SIDELOAD**: a sideloaded Car App Library messaging app appears in a real car's launcher and opens its car screen. **Contradicted** (M0 run, step 10): over USB the car did not list Claude T; wirelessly it was listed, but tapping it opened Android Auto's own messaging screen and its car screen never started. The second DHU session showed Android Auto adding a messaging entry of its own for Claude T beside the car app, so the entry the car listed was most likely that one. Not relied on.
- **AA-N-REENTRY**: a notification conversation that has been heard can be replied to again with no new message. **Verified** (M0 run, step 7, real car, wireless; M1 run 1, step 17, on the real app, also after the message was dismissed in the car).
- **AA-N-QUIET-REACHABLE**: a message on a low-importance channel can still be found and replied to in the car. **Verified** (M0 run, step 8, real car, wireless; M1 run 1, step 16).
- **AA-REPLY-ANNOUNCED-LATE**: corrected after the M0 run, which found that a new message is read aloud only when tapped. The claim was: a `MessagingStyle` reply on a high-importance channel plays the message sound in the car and is read aloud when tapped. **Contradicted** for the M1 app (run 1, step 8): answers arriving 2.5 to 4.6 seconds after dictation appear in the car and are read by **Play aloud**, but play no sound, with one unexplained exception at 10:06:25. The phone asks for the sound correctly; Android Auto does not chime, and logged nothing to say why. M0's Claude N did chime in the same car. No code changes here, because the cause is unknown; it is a follow-up of its own, best started on the DHU, which does log Android Auto's decisions. Until then a driver sees an answer arrive but does not hear it.
- **AA-SHOWS-DICTATION**: whether Android Auto shows or keeps the dictated text (the passphrase) outside the app. The app cannot control this either way; the checklist only records it. Not reached in run 1 (step 11).
- **AA-DICTATION-NEEDS-NETWORK**: Android Auto's dictation needs the phone's internet connection. **Verified** (M1 run 1, step 10): with mobile data off and no Wi-Fi internet, a voice reply ended in Android Auto's own "Oops, something went wrong" and no text reached the app. So offline, a car turn never ends in the app's line.
- **AA-SUGGESTED-REPLIES**: Android Auto offers suggested replies, and a tapped one arrives through the same reply action as speech, as text. **Verified** (M0 run: emoji chips arrived as `HEARD via notification reply action`).
- **AA-DHU-SHOWS-N**: the DHU shows a sideloaded notification-only app's messages. **Mixed** on DHU 2.0 with Android Auto 18.1: the first DHU session (steps 6 and 8, Unknown sources on) neither listed Claude N nor showed its messages; a second session, after the car session, listed it and showed its heads-up message (20:41:29). What changed is not explained. That is why the car steps count only in the real car.
- **AA-USB-VS-WIRELESS**: an app that works in the car wirelessly also works over USB. **Verified for Branch N** (M1 run 1, step 21: over USB, Claude was listed and worked as wirelessly). The M0 USB difference, Claude T and its messages missing over USB, stays seen once, not explained; Branch N does not rely on it.
- **AA-N-DISMISS-REMOVES**: corrected after M1 run 1, which found the opposite of the original claim (that a swipe on the phone removes the conversation from the car). The claim is now: a swipe on the phone fires the delete intent and the app re-posts at once, silently, so the car keeps the conversation; the X in the car hides the message in the car only, without telling the app, and the launcher still reaches the conversation. **Verified** (M1 run 1, steps 17 and 20).

**Android platform**
- **ANDROID-FGS-FROM-REPLY**: a `shortService` foreground service may be started from a notification reply broadcast while the app is in the background, under Android 14+ background-start rules. **Verified** (M1 run 1, step 8: started for each of three car replies, 10:22 to 10:24, on Android 17).
- ~~**ANDROID-FGS-FROM-CAR** (T)~~: the same from a Car App Library `ConversationCallback`. Not relied on: Branch T was not built.
- **ANDROID-FGS-NOTIFICATION-QUIET**: the foreground service's own low-importance notification is not announced in the car. **Verified** (M1 run 1, step 8: nothing appeared or announced itself while a turn ran).
- **ANDROID-KEYSTORE-SURVIVES**: the Keystore key and the sealed prefs survive a force stop and a reboot on the Pixel 9 Pro XL. **Verified** (M1 run 1, step 3).
- **ANDROID-BOOT-NOTIFICATION**: a notification posted from `BOOT_COMPLETED` before the app is opened comes back after a reboot. **Verified on the phone** (M1 run 1, step 18): about 4 minutes after boot on Android 17, which delivers the boot broadcast to apps one at a time. Seeing it in the car after a reboot was not checked separately; it is the same notification step 16 saw.
- **CI-DEBUG-KEY**: each CI run signs with a fresh debug key, so installing over an earlier CI build fails and an uninstall loses the settings and the Keystore key. Inferred from how AGP creates a debug keystore on a fresh runner; not observed.

**Car App Library** (T): not relied on, Branch T was not built.
- **CAL-HOST-ALLOWLIST**: `androidx.car.app`'s `hosts_allowlist_sample` admits the Android Auto host on Nick's phone and the DHU.
- **CAL-API-LEVEL-7**: the Android Auto host on the phone supports Car API level 7 (`ConversationItem`). Implied for the DHU if M0 step 1 passed.

**Relay** (the deployed `relay.toml` was not read; its log was, in M1 run 1)
- **RELAY-PHONE-TOKEN-ADMITTED**: a phone service token exists, is in the relay's Access policy, and is the `token` of a `[[caller]]` (or listed in `[access] service_tokens`). **Verified** (M1 run 1, step 5: the relay's smoke test and the app's test message both passed with the phone token).
- **RELAY-PHONE-DEFAULT-PROFILE**: the deployed phone caller's first profile is `personal`, as in `relay.example.toml`. The app relies on the default because it never sends `profile`. **Verified** (M1 run 1, step 5: the relay logged `caller=phone profile=personal` for the app's turns).
- **RELAY-GATE-DEPLOYED**: whether the deployed config has a passphrase gate at all. **Yes** (Nick checked the config in M1 run 1). Asking to open the garage did not reach it, though (step 11).
- **ACCESS-REJECT-SHAPE**: Access answers a wrong service-token secret with a `302` or a non-JSON `401`/`403`, never with the relay's JSON. The README states the `302` for missing credentials only. **Verified in effect** (M1 run 1, step 6: a wrong secret was read as ACCESS_REJECTED and nothing reached the relay). The exact status was not captured.
- **CF-OUTAGE-SHAPE**: when the relay or the tunnel is down, Cloudflare answers with a non-JSON `5xx` (502 or 530), which the app reads as "couldn't reach".
- **RELAY-REPLAY-INFLIGHT**: what a repeated `turn_id` does while the first is still running is not in the README. The final review read the relay's source: the repeat waits for the first and gets its answer. The app retries once on `CONNECT`, which includes a connection that broke before the answer, and relies on this. Unchecked on the deployed relay.
