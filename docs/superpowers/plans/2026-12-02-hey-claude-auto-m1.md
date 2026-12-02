# Milestone 1: Claude in the car, through the relay. Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the M0 echo with real turns: what the driver dictates goes to the relay's `POST /v1/turn` and the reply comes back as a message Android Auto reads aloud, with every failure ending in a spoken line.

**Architecture:** One new `:app` module. A shared core (relay client, encrypted settings, turn runner, notifications, failure speech) that knows nothing about how a turn is started. On top of it, exactly one of two entry surfaces from M0: **Branch T** (a Car App Library messaging screen, as in Claude T) or **Branch N** (messaging notifications only, as in Claude N). Which one is decided by the M0 result, which has not been recorded yet (see "The open gate").

**Tech Stack:** Kotlin through AGP 9.5 (built-in Kotlin), `androidx.core`, `HttpURLConnection` and `org.json` from the platform (no HTTP or JSON library), Android Keystore, JUnit 4 and Robolectric, OkHttp's `mockwebserver3` (tests only). Branch T adds `androidx.car.app` 1.7.0.

**Spec:**
- `SDNick484/hey-claude-relay` `docs/superpowers/specs/2026-11-23-hey-claude-car-design.md`, section "Phone app (`hey-claude-auto`)", and its Amendments.
- `SDNick484/hey-claude-relay` `README.md`, sections "API" and "Errors": the contract. This plan does not change it.
- `SDNick484/hey-claude-relay` `relay.example.toml`: the `phone` caller and the `personal` profile.
- `docs/m0-desktop-head-unit.md` in this repo: the M0 test and its numbered steps.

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
4. **The process dies between "Say your passphrase." and the passphrase.** Expect the next turn still to be sent as `secret`, within a 120 second window, and not after it. Test: Task 3 `expect secret survives a new conversation store`, `expect secret lapses after its window`.
5. **The driver speaks again while a turn is in flight.** Expect turns to run one after the other, in order, each with its own `turn_id`. Test: Task 3 `turns run one at a time in the order heard`.

---

## The open gate: T or N

**Nick has not recorded the M0 Desktop Head Unit result.** This plan does not choose. Tasks 1 to 6 are the same either way and may be built before the gate closes. Task T1 and T2, or Task N1 and N2, wait for it.

What decides it, using the step numbers in `docs/m0-desktop-head-unit.md`:

| Observation | Then |
|---|---|
| M0 steps 1 to 4 pass on the DHU (Claude T is in the launcher, tapping the conversation opens dictation with nothing waiting, the echo is read aloud, and a second turn starts with nothing new waiting) **and** M0 step 10 shows Claude T in the real car's launcher | **Branch T** |
| Claude T fails any of steps 1 to 4, or is missing from the real car's launcher in step 10, **and** Claude N passes step 6 and at least one of steps 7 or 8 | **Branch N** |
| Claude N fails step 6 (a reply to its message does not come back), whatever T did | **Stop.** Neither branch works; the design needs revisiting before M1. |
| T passes 1 to 4 on the DHU but step 10 has not been run | **Gate stays open.** The Android docs say Unknown sources does not cover sideloaded Car App Library apps, so the DHU result alone cannot pick T. |

Branch N also needs to know *which* of steps 7 and 8 passed. Task N1 records that.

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
| `car/ClaudeCarAppService.kt`, `car/ClaudeScreen.kt` | Branch T only | T1, T2 |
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
  - `class ConversationStore(prefs: SharedPreferences, clock: () -> Long = System::currentTimeMillis)` with `data class Message(val fromClaude: Boolean, val text: String, val timeMillis: Long, val read: Boolean)`, `fun snapshot(): List<Message>`, `fun addFromUser(text: String, secret: Boolean)`, `fun addFromClaude(text: String)`, `fun markAllRead()`, `fun conversationId(): String?`, `fun expectsSecret(): Boolean`, `fun onReply(conversationId: String, expectSecret: Boolean)`, `fun reset()`, `fun addListener(l: () -> Unit)`, `fun removeListener(l: () -> Unit)`. `const val SEED = "What do you need?"`, `const val SECRET_PLACEHOLDER = "(passphrase)"`, `const val SECRET_WINDOW_MS = 120_000L`. Messages live in memory, seeded with `SEED` as in the spike; only `conversation_id` and the secret deadline are persisted (prefs file `conversation`).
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
  - `ConversationStoreTest.expect secret lapses after its window`: same, at clock `120_001`: `expectsSecret() == false`.
  - `TurnRunnerTest.turns run one at a time in the order heard`: drive `TurnService`'s executor through Robolectric (`TurnService.start` twice, `"one"` then `"two"`, fake relay answering each); requests arrive in the order `one`, `two`, with two different `turnId`s; the second request carries the first reply's `conversation_id`.
  - `TurnRunnerTest.new conversation ends the old one on the relay`: after a reply with `"c1"`, `newConversation()` calls `endConversation("c1")`; `conversationId()` is `null`; `snapshot()` is the seed alone.
  - `NotifierTest`: carry over the spike's three tests with the reply path now going through `TurnService` and a fake relay returning `Reply("c1", "Four.", false)`: after `idleFor(Duration.ofSeconds(1))` the posted style's messages are `["Four."]` and it alerts (`FLAG_ONLY_ALERT_ONCE` clear).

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
  - `TurnRunnerTest.a failed secret turn still never shows the secret`: expect-secret state, then `Failure(CONNECT)` twice; no message text equals the dictated words; `expectsSecret()` is `false`.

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

## Branch T: templated (Claude T)

Only if the gate picks T.

### Task T1: The car app service

**Files:** Create `car/ClaudeCarAppService.kt`, `app/src/main/res/xml/automotive_app_desc.xml` (`notification` and `template`). Modify the manifest (service exported, `androidx.car.app.CarAppService` action, `androidx.car.app.category.MESSAGING`, `androidx.car.app.minCarApiLevel` = `7`), `app/build.gradle.kts` (`androidx.car.app` 1.7.0 and `app-testing`).

- `createHostValidator()` returns `HostValidator.Builder(applicationContext).addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build()`, never `ALLOW_ALL_HOSTS_VALIDATOR` (the spike's shortcut).
- Test `ClaudeCarAppServiceTest.the host validator is not allow all`: the validator is not `ALLOW_ALL_HOSTS_VALIDATOR` and `allowedHosts` is not empty.
- Commit: `"Add the car app service with a real host allow-list"`

### Task T2: The conversation screen

**Files:** Create `car/ClaudeScreen.kt`; test `car/ClaudeScreenTest.kt`.

- As `spike/src/templated/.../ClaudeScreen.kt`: a `ListTemplate` with one `ConversationItem` of the last five messages from `ConversationStore`, and a header end action titled `New conversation` that calls `Turns.runner(carContext).newConversation()` off the main thread.
- `onTextReply(text)` calls `TurnService.start(carContext, text)`; `onMarkAsRead` calls `Turns.conversation(carContext).markAllRead()`.
- Tests: carry over the spike's three `ClaudeScreenTest` cases against a fake relay; add `a secret reply on the car screen shows the placeholder` (expect-secret state, `sendTextReply("open sesame")`, the item's messages contain `(passphrase)` and not `open sesame`) and `new conversation leaves the seed alone`.
- Commit: `"Show the Claude conversation on the car screen"`

## Branch N: notifications only (Claude N)

Only if the gate picks N. Record, in this plan, which of M0 steps 7 and 8 passed before starting.

### Task N1: A message that is always there to reply to

**Files:** Create `notify/StandingMessage.kt`; modify `SettingsActivity.kt` (post on Save); test `notify/StandingMessageTest.kt`; `app/src/main/res/xml/automotive_app_desc.xml` with `notification` only.

- `object StandingMessage { const val REPOST_AFTER_READ: Boolean = <from M0>; fun post(context: Context) }`. `REPOST_AFTER_READ` is `false` if M0 step 7 passed (a heard conversation can be replied to again), `true` if only step 8 passed.
- `post` resets nothing: it posts `SEED` on the quiet channel when the conversation has no unread message from Claude.
- When `REPOST_AFTER_READ`, the mark-as-read action re-posts `SEED` on the quiet channel after the reply is heard.
- Tests: `saving settings posts the standing message`; `the standing message is quiet` (channel importance `IMPORTANCE_LOW`); `after a reply is heard the standing message comes back` (only when `REPOST_AFTER_READ`).
- Commit: `"Keep a message from Claude waiting to be replied to"`

### Task N2: Back after a reboot

**Files:** Create `notify/BootReceiver.kt` (`BOOT_COMPLETED`, `RECEIVE_BOOT_COMPLETED`); test `notify/BootReceiverTest.kt`.

- On `BOOT_COMPLETED`, if `AppSettings.store(context).load()` is not `null`, call `StandingMessage.post`.
- Tests: `boot with settings posts the standing message`; `boot without settings posts nothing`.
- Commit: `"Post the standing message again after a reboot"`

---

## Hardware checklist for Nick

Run on the Pixel 9 with the DHU (as in `docs/m0-desktop-head-unit.md`), then in the real car, parked. **Steps are never renumbered or removed.** A step that stops applying is struck through and kept; new steps go at the end. Each step names the assumptions it confirms (see the next section). Report, for each step, what you observed and the `adb logcat -d -s HeyClaude` output.

Steps 1 to 12 apply to both branches. Steps 13 to 15 are Branch T only, 16 to 19 Branch N only. Skip the other branch's steps and say so.

### 1. Install
Uninstall the M0 apps (`adb uninstall io.github.sdnick484.heyclaude.spike.t`, then `.spike.n`), then `adb install` the APK from the `hey-claude-debug-apk` CI artifact. **Observe:** an app called **Claude** in the phone's launcher. Each CI run signs with a new debug key, so a later build needs `adb uninstall io.github.sdnick484.heyclaude` first, and the settings must be entered again. Confirms: CI-DEBUG-KEY.

### 2. Enter the settings
Open Claude on the phone. Enter the relay URL, the phone token's Client ID and Client Secret (from your password manager, on the phone). Tap **Save**. **Observe:** no problem lines; the secret field empties and its hint reads `Saved. Leave blank to keep it.`

### 3. Settings survive a restart
`adb shell am force-stop io.github.sdnick484.heyclaude`, then reopen. **Observe:** URL and Client ID shown, the secret hint still says saved. Then reboot the phone and check again. Confirms: ANDROID-KEYSTORE-SURVIVES.

### 4. Nothing stored in clear
`adb shell run-as io.github.sdnick484.heyclaude cat shared_prefs/settings.xml`. **Observe:** three Base64 values; none contains your relay's hostname, the Client ID or the secret. Do not paste the output anywhere.

### 5. Send test message
Tap **Send test message**. **Observe:** the word "ready" (or close to it) on screen within 60 seconds. On the relay host, the log's line for that turn shows client `android-auto`, caller `phone` and profile `personal`. Confirms: RELAY-PHONE-TOKEN-ADMITTED, RELAY-PHONE-DEFAULT-PROFILE.

### 6. A wrong secret
Save a deliberately wrong secret and tap **Send test message**. **Observe:** `The relay didn't accept this phone's credentials. Check the settings on the phone.` and no new turn line in the relay log. Then save the right secret again and repeat step 5. Confirms: ACCESS-REJECT-SHAPE.

### 7. A turn from the phone's notification shade
Reply to Claude's notification by typing `what is two plus two`. **Observe:** a new message from Claude within 60 seconds that answers it.

### 8. A turn from the car that uses a tool
On the DHU, start a turn the way your branch's first step says (T: step 13, N: step 16) and ask something that needs one of your MCP servers. **Observe:** the reply is announced and read aloud without a tap, however long it took; note roughly how long. The relay log shows a tool in `tools`. Confirms: AA-REPLY-ANNOUNCED-LATE, ANDROID-FGS-FROM-REPLY (N) or ANDROID-FGS-FROM-CAR (T), ANDROID-FGS-NOTIFICATION-QUIET.

### 9. A follow-up keeps the conversation
Reply by voice to step 8's answer with a follow-up that only makes sense in context. **Observe:** the answer uses the context, and the relay log shows the same conversation prefix for both turns.

### 10. No connection
Leave the phone connected by USB, turn on airplane mode, and start a turn from the car. **Observe:** `I couldn't reach the relay. Check the phone's connection and try again.` is read aloud. Turn airplane mode off.

### 11. The passphrase stays hidden
Only if your deployed relay has a gate (its `relay.toml` is not visible to this plan), and only near home. Ask for the gated action. **Observe:** `Say your passphrase.` is read aloud. Say a **wrong** phrase on purpose. **Observe:** `That didn't match, so I left it alone.`; on the phone, the conversation shows `(passphrase)` where you spoke; `adb logcat -d | grep -i '<one word you said>'` prints nothing. Also note whether Android Auto itself showed your words on the car screen before sending. Confirms: AA-SHOWS-DICTATION, RELAY-GATE-DEPLOYED.

### 12. In the real car
Parked, with the M1 APK installed and Android Auto's Unknown sources on, plug in and repeat step 8 and step 9. **Observe:** the same as on the DHU.

### 13. (T) Start a turn with nothing waiting
Open **Claude** in the car's launcher and tap the conversation. **Observe:** dictation opens; the reply is read aloud. `adb logcat -d | grep -i 'host'` shows no host-validation refusal. Confirms: AA-T-EMPTY-START, CAL-HOST-ALLOWLIST, CAL-API-LEVEL-7.

### 14. (T) New conversation
Tap **New conversation**, then ask a follow-up to the last answer. **Observe:** the car screen shows only `What do you need?` before you speak; Claude has no memory of the last turn; the relay log shows a new conversation prefix.

### 15. (T) The real car's launcher
Parked, plugged in. **Observe:** is **Claude** in the real car's launcher? Confirms: AA-T-REAL-CAR-SIDELOAD.

### 16. (N) The standing message
After step 2, **observe** `What do you need?` from Claude in the car's notifications (DHU). Tap it, reply by voice, and hear the answer. Confirms: AA-N-QUIET-REACHABLE.

### 17. (N) A second turn with nothing new arriving
After hearing an answer, start another turn without any new message arriving, by whichever route M0 showed works. **Observe:** the turn goes through. Confirms: AA-N-REENTRY.

### 18. (N) After a reboot
Reboot the phone, unlock it, do not open Claude. **Observe:** `What do you need?` is back in the notifications. Confirms: ANDROID-BOOT-NOTIFICATION.

### 19. (N) In the real car
Parked, repeat step 16. **Observe:** the same as on the DHU.

---

## Assumptions nobody has verified

Each has a name the checklist cites. Status for all: **unchecked**.

**Android Auto**
- **AA-T-EMPTY-START**: tapping a templated `ConversationItem` with no unread message opens dictation and delivers `onTextReply`. M0 steps 1 to 4 test this; not recorded.
- **AA-T-REAL-CAR-SIDELOAD**: a sideloaded Car App Library messaging app appears in a real car's launcher with Unknown sources on. The Android docs say it does not. M0 step 10 and M1 step 15.
- **AA-N-REENTRY**: a notification conversation that has been heard can be replied to again with no new message. M0 step 7.
- **AA-N-QUIET-REACHABLE**: a message on a low-importance channel can still be found and replied to in the car. M0 step 8.
- **AA-REPLY-ANNOUNCED-LATE**: a `MessagingStyle` message posted 10 to 60 seconds after dictation is announced and read aloud without a tap. M0 tested a 3 second delay only.
- **AA-SHOWS-DICTATION**: whether Android Auto shows or keeps the dictated text (the passphrase) outside the app. The app cannot control this either way; the checklist only records it.

**Android platform**
- **ANDROID-FGS-FROM-REPLY**: a `shortService` foreground service may be started from a notification reply broadcast while the app is in the background, under Android 14+ background-start rules.
- **ANDROID-FGS-FROM-CAR** (T): the same from a Car App Library `ConversationCallback` while the app is bound by the car host.
- **ANDROID-FGS-NOTIFICATION-QUIET**: the foreground service's own low-importance notification is not announced in the car.
- **ANDROID-KEYSTORE-SURVIVES**: the Keystore key and the sealed prefs survive a force stop and a reboot on the Pixel 9.
- **ANDROID-BOOT-NOTIFICATION** (N): a notification posted from `BOOT_COMPLETED` before the app is opened reaches the car.
- **CI-DEBUG-KEY**: each CI run signs with a fresh debug key, so installing over an earlier CI build fails and an uninstall loses the settings and the Keystore key. Inferred from how AGP creates a debug keystore on a fresh runner; not observed.

**Car App Library** (T)
- **CAL-HOST-ALLOWLIST**: `androidx.car.app`'s `hosts_allowlist_sample` admits the Android Auto host on Nick's phone and the DHU.
- **CAL-API-LEVEL-7**: the Android Auto host on the phone supports Car API level 7 (`ConversationItem`). Implied for the DHU if M0 step 1 passed.

**Relay** (its deployed `relay.toml` is not visible to this plan; only `relay.example.toml` was read)
- **RELAY-PHONE-TOKEN-ADMITTED**: a phone service token exists, is in the relay's Access policy, and is the `token` of a `[[caller]]` (or listed in `[access] service_tokens`). The Workbench log records the Home Assistant token being smoke-tested, not the phone's.
- **RELAY-PHONE-DEFAULT-PROFILE**: the deployed phone caller's first profile is `personal`, as in `relay.example.toml`. The app relies on the default because it never sends `profile`.
- **RELAY-GATE-DEPLOYED**: whether the deployed config has a passphrase gate at all. Step 11 only runs if it does.
- **ACCESS-REJECT-SHAPE**: Access answers a wrong service-token secret with a `302` or a non-JSON `401`/`403`, never with the relay's JSON. The README states the `302` for missing credentials only.
- **CF-OUTAGE-SHAPE**: when the relay or the tunnel is down, Cloudflare answers with a non-JSON `5xx` (502 or 530), which the app reads as "couldn't reach".
- **RELAY-REPLAY-INFLIGHT** (not relied on): what a repeated `turn_id` does while the first is still running is not documented. The app avoids it by retrying only when the connection was never made.
