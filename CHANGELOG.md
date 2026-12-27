# Changelog

## v0.17.2 — Amber 7.2+ NIP-55 sign-in fix

### Fixed

- **Sign in with Nostr failed on Amber ≥ 7.2.0 ("Invalid request").**
  `Nip55Signer.signIntent` percent-encoded the unsigned NIP-98 event JSON in
  the `nostrsigner:` intent URI (`Uri.encode(unsigned.toJson())`).  Per
  NIP-55, native Android intents carry raw JSON directly after
  `nostrsigner:` (percent-encoding is only for browser/web URLs).  Amber
  7.2.0 stopped percent-decoding native intent payloads to avoid corrupting
  events containing literal `%` sequences, causing it to reject the encoded
  payload as malformed after `get_public_key` succeeded.  The `sign_event`
  intent now passes raw event JSON, compatible with both Amber ≥ 7.2.0 and
  older NIP-55 signers.

## v0.17.1 — deployment settings at build time; no deployment references

### Changed

- **The default server URL and the pinned host come from the build, not the
  source.**  `~/.android-keystores/vezir/deployment.properties` (or
  `$VEZIR_ANDROID_DEPLOYMENT_PROPS`, or a gitignored `deployment.properties`
  in the repo) sets `defaultServerUrl` and `pinnedHost`.  Gradle turns them
  into `BuildConfig.DEFAULT_SERVER_URL` and generates
  `res/xml/network_security_config.xml` from
  `app/network_security_config.xml.template`, with the ISRG-root `<pin-set>`
  for `pinnedHost` (same pins, same 2027-10-21 expiry as 0.15.1).
  - Without the file a build has no default URL (the user types theirs)
    and pins nothing (system trust).
  - **A release build fails without both settings**, so a published APK
    cannot silently lose its pin.
- Sign-in text no longer names a particular organization's Google domain or
  signer app; Google sign-in is offered when the server has it configured.
- Docs, comments, placeholders, the CHANGELOG and tests use neutral names
  (`vezir.example.com`, `team-a`/`team-b`, made-up people), with no
  deployment hosts, real session ids or incident dates.  The checked-in
  `*.apk.sha256` files no longer carry a local build path.

## v0.17.0 — video-clipping template

### Added

- **Template picker for video uploads.**  The Record screen's
  "Iteration plan for screen recordings" switch is now a dropdown,
  *Template for video uploads*, with three choices:
  - **Iteration plan**: the narrated-demo plan, unchanged.
  - **Clip highlights**: millet's `video-clipping` template (desktop vezir
    >= 0.28.0, millet-pipeline >= 0.23.0).  You get short (15-60 s) and long
    (1-3 min) clip-worthy moments plus a `clips.json` cut list that an agent
    uses with ffmpeg.
  - **None**: the meeting summary.

  Audio uploads are unaffected.  An install that never picked a template
  keeps its old switch value (on means iteration plan, which is still the
  default).
- Dated artifact names for `.video-clipping.md`, `.clips.json` and
  `.clips.<lang>.json`, mirroring desktop vezir's `artifact_friendly_name`.
  A cut list never takes the transcript's `<stem>.json` name.
- Unit suite: **192 passed**, plus `lintDebug` and `assembleRelease`.  The
  release APK has the same signing certificate as v0.16.1.

## v0.16.1 — capture diagnostics and crash-safe recovery

### Reliability

- Audio-only capture now stops and finalizes on MediaProjection revocation,
  reports microphone routing/silence/start failures accurately, and checks each
  candidate source's actual recording state before use.
- Opus recordings use a private, versioned packet journal with one shared
  finalizer for normal stop and startup recovery. Interrupted recordings are
  recovered into their original MediaStore/file target, finalized atomically,
  and marked **recovered — review before upload** instead of being discarded or
  silently uploaded. Recovery is idempotent and preserves partial trailing data
  only up to the last complete packet.
- Unit suite: **190 passed**, plus `lintDebug` and `assembleRelease`.

Notable changes per release of the Vezir Android thin client.  Format
loosely follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

Sideload-only.  APKs are attached to each GitHub release.  Same signing
keystore since v0.1.0; upgrades install in place.

## 0.16.0 — single-use v3 QR enrollment

### Added

- **V3 enrollment-code exchange.** Camera scans and pasted enrollment JSON now
  POST the code to `/api/enroll/exchange` before anything is saved or team
  discovery runs. Only the returned bearer is stored; the code is never used as
  one. The request has no bearer or team headers and uses the same system/custom
  CA trust as the rest of the app.
- **A distinct old-server error.** A 404 from the exchange endpoint explains
  that the server needs Vezir 0.27.0 or a legacy QR.

### Security

- **No automatic exchange retry after a network failure.** Enrollment codes are
  single-use, so an ambiguous lost response must not be replayed silently. Ask
  the operator for a new code if the server consumed it.

### Compatibility

- Legacy v1/v2 bearer payloads and historical v3 bearer + `alt_urls` payloads
  still work. Payloads must contain exactly one non-blank credential; ambiguous
  credentials and non-HTTP(S) URLs are rejected.

Suite: 169 (21 new payload, exchange, and enrollment-state tests).

## 0.15.1 — pin the public host to Let's Encrypt

On 2026-10-20 the private keys of eight eMudhra intermediate CAs were found
to be recoverable from their certificates
(<https://emudhra.we-have-a-problem.com/>).  They chain to roots in
Android's system store.  Browsers block them via their own revocation feeds;
apps don't consume those, and Android 10–13 only update the root store with
an OS update — so anyone holding a key could have impersonated the server
to the app.

### Security

- **The public host is pinned to the four ISRG (Let's Encrypt) root
  keys** — X1, X2, YE, YR — in `network_security_config.xml`.  A chain that
  doesn't run through one of them is refused, whatever the device's root
  store says.  All four are pinned so Let's Encrypt can move issuance
  between hierarchies without an app update.  The pins expire on
  2027-10-21 and then fail *open* (system trust, as before) rather than
  lock out an app nobody updated.  Self-hosted servers on other domains are
  unaffected.

### Fixed

- **Custom-CA trust kept the system check hostname-aware.**  For servers
  enrolled with a custom CA, the composite trust manager wrapped the
  system one as a plain `X509TrustManager`, i.e. the hostname-less check.
  Android refuses that call once the network config has a per-domain
  section, which would have failed every public host for those users and
  skipped the pins.  It now forwards the socket/engine (hostname-aware)
  checks.  4 new tests.

Needs any server.  Suite: 148.

## 0.15.0 — the team belongs to the recording; move a session to another team

Mirrors vezir 0.25/0.26 (desktop).  A meeting recorded
under the wrong team had no clean way out, and the same could happen here —
the upload went to whichever team was **active when the upload ran**, and
the header's team switcher stayed live while recording, so switching teams
mid-recording (or before a WorkManager retry) silently sent the meeting to
the other team.  "Move to team" needs **server ≥ 0.26.0**; everything else
works with any server.

### Changed

- **The destination team is pinned when recording starts.**  The Record
  screen shows *This recording uploads to <team> ▾* under the title; change
  it deliberately while recording, paused or finished.  Switching the app's
  team in the header no longer moves a recording — a toast says where it
  still goes.  While idle the row shows the active team and choosing one
  switches it, as before.
- **"Upload to <team>"** on a finished recording names the destination, and
  the upload uses that team's credentials end to end (the worker, the
  resumable-upload resume key, status polling, the label / session / artifact
  screens reached from the upload).  If that team is no longer enrolled the
  upload fails loudly instead of falling back to the active team.  Imports are
  pinned to the team they were started in.
- **"Dismiss" is now "Keep on phone"** and says where the file stays and how
  to upload it later (Settings → Import recording).  It always kept the
  file; the old label read like it threw it away.
- A token refresh now rotates the login that actually expired (the pinned
  team's), not always the active team's.

### Added

- **Session detail → Actions → Move to team…** (server ≥ 0.26.0): pick one of
  your other teams, then **Move** or **Move & sync**.  Uploader or admin only
  (the server enforces it); refused while the server is still processing the
  session.  A copy already synced to the old team's git repo **stays there** —
  the dialog says so; remove it from that repo by hand.  Voiceprints learned
  from the session stay with the old team.  Against an older server the app
  explains that the server needs upgrading.

## 0.14.0 — summary attestation; preset picker retired

Needs **server ≥ 0.20.0** for the attestation display (older servers send
no provenance; the app simply shows nothing rather than guessing).

### Added

- **Attestation.**  Session detail states where a summary came from —
  `summary tinfoil/glm-5-3-flash (hardware-attested TEE)`.  The session
  list flags **only the exception**: a red `unattested` on a summary that
  demonstrably did not come from a TEE (anything produced before the
  cloud backends were removed).  A positive badge would sit on every new
  row and stop being read.  Sessions with unknown provenance are not
  flagged — absence of evidence isn't evidence of absence.

### Changed

- **The preset picker is retired.**  millet 0.19.0 removed every
  non-private summary backend, so there is nothing left to trade off and
  only the default is offered.  The retired ids stay accepted by the
  server until 0.22.0, so a stored `high-quality` session still renders
  (with a "(retired)" label) and is coerced to the offered preset rather
  than leaving the picker with no selection.
- **Dropped the "switching providers" warning** in the retry-summary
  dialog.  It warned that changing preset "will send the transcript to a
  different provider" — no longer possible, since every backend is
  private.  Replaced with a plain statement that the summary is produced
  in a hardware-attested TEE.

### Fixed

- **Confidential preset label was two model migrations out of date.**  The
  picker read "Confidential — DeepSeek V4 Pro (TEE)", a model Tinfoil
  retired in 2026-07.  It is now "Confidential — GLM-5.3 Flash (TEE)",
  matching millet-pipeline 0.18.1+.  Display-only: the preset id sent to
  the server (`confidential`) is unchanged.

  Worth noting for context: `confidential` is this client's **default**
  preset, so when Tinfoil silently retired `glm-5-2` on ~2026-09-11 every
  Android recording would have lost its summary until millet-pipeline
  0.18.1 — no recording happened to be attempted in that window.

### Tests

9 new unit tests: preset retirement (offered set, legacy labels, coercion)
and attestation semantics (TEE vs non-TEE vs unknown, and that a
pre-0.20.0 response without the field still deserializes).

## 0.13.0 — generic Nostr signer sign-in + truthful refresh errors

### Changed

- **"Sign in with Amber" is now "Sign in with Nostr."**  The flow was
  always generic NIP-55 (intent-based; the signer "modal" is the Android
  system chooser over every installed `nostrsigner:` app) — only the
  wording was Amber-specific.  All user-visible strings, the
  `AmberSigner` object (now `Nip55Signer`), tests, and docs now speak of
  "a Nostr signer (Amber, …)".  Any app that implements the
  NIP-55 intent contract shows up in the chooser with no vezir update.

### Fixed

- **A dead server no longer masquerades as an expired session.**  When
  the pre-upload token refresh fails, the app now distinguishes a
  definitive auth rejection (refresh token revoked — "Session expired,
  sign in again") from a network/TLS failure ("Server unreachable —
  check your connection").  Before, an expired server certificate
  was reported as "Session expired — please sign
  in again", sending the user through a pointless re-login that then
  also failed with a confusing "Chain validation failed".


## 0.12.3 — fix: app crashed when stopping a screen recording

### Fixed

- **The app crashed when pressing Stop on a screen recording** (always on
  long recordings; occasionally on short ones).  The video drain thread
  called `signalEndOfInputStream()` speculatively on every no-output tick
  after Stop — the second call throws `IllegalStateException` (encoder
  already in EOS state), and uncaught in a raw thread it killed the whole
  process.  EOS signaling now goes through an exactly-once `EosGuard`
  (both the drain thread and the pipeline's final signal), and the drain
  thread is wrapped so an unexpected encoder failure degrades to a
  graceful stop (finalizing what was muxed so far) instead of crashing.
  Consequence of the old crash: the in-progress MP4 was never finalized
  (no moov atom) — recordings lost that way need external repair.

## 0.12.2 — fix: rebased video timestamps (server frame extraction)

### Fixed

- **Screen-recorded MP4s had a boot-clock video timeline**
  (`start_time` ≈ system uptime, e.g. 75 h): the muxer wrote raw surface
  timestamps without rebasing the first frame to 0.  Players tolerate it,
  but the vezir server's cue-frame extraction seeks with absolute
  `ffmpeg -ss HH:MM:SS`, which landed before the first frame — sessions
  got transcript + iteration plan but **zero cue frames**.  The video
  drain now rebases every frame's PTS to the first recorded frame (minus
  paused time, clamped at 0), so the video track starts at ~0 like the
  audio track.  (vezir-server 0.19.1 additionally seeks offset-tolerant,
  rescuing recordings made with 0.12.0/0.12.1.)


## 0.12.1 — fix: screen recording crashed on Android 14+

### Fixed

- **"Record screen + mic" failed to start with `state error: Must register
  a callback before starting capture, to manage resources in response to
  MediaProjection states.`**  On API 34+, `createVirtualDisplay()` throws
  `IllegalStateException` unless a `MediaProjection.Callback` is registered
  first — `ScreenCaptureService` registered none.  It now registers one
  right after obtaining the projection (and unregisters on teardown).
  Bonus correctness: `onStop()` — the user revoking screen share from the
  system chip — now maps to a graceful stop so the MP4 finalizes instead
  of stalling the pipeline.  Audio recording was never affected (no
  VirtualDisplay in that path).


## 0.12.0 — screen recordings: share in, pass through, record natively

The screenrecording-driven iteration loop on device (pairs with
vezir-server >= 0.18.0 + millet-pipeline >= 0.17.0): narrated demo videos
reach the server untouched, get transcribed, get a PNG frame at every
narrated cue, and (optionally) an `iteration-plan` summary.

### Added

- **Share target for `video/mp4`** (Tier 1): Samsung screen recorder →
  Share → Vezir routes the MP4 straight into the import flow and on to
  upload.
- **MP4 import pass-through** (Tier 1): `AudioImporter` no longer
  transcodes screen recordings to Opus on-device (which silently
  discarded the video).  An MP4 (MIME or `ftyp` magic) is byte-copied
  into `Movies/Vezir/` — the server extracts the audio track for
  transcription AND pulls cue frames from the source video.  Video
  imports are single-file (the server's multi endpoint rejects video
  parts).
- **Native "Record screen + mic (MP4)" mode** (Tier 2): new
  `ScreenCaptureService` mirroring `CaptureService`'s lifecycle
  (start/stop/pause, 3 h recorded cap, persistent notification, shared
  `CaptureController` state).  Pipeline: `MediaProjection.
  createVirtualDisplay()` → MediaCodec H.264 surface encoder + mic
  `AudioRecord` → AAC-LC → `MediaMuxer` → MP4 in `Movies/Vezir/`.  No new
  third-party dependencies.  Pause discards audio (sample-counter PTS
  stays continuous) and drains-but-drops video frames (paused time is
  subtracted from the video timeline, so the MP4 has no gaps).
- **Iteration-plan template for video uploads**: new sticky toggle
  (Record screen, default ON) — MP4/MOV uploads send
  `summary_template=iteration-plan` (server >= 0.18.0), producing
  `<base>.iteration-plan.md` next to the regular summary.  Threaded
  end-to-end (UploadScreen → UploadController → UploadWorker →
  Uploader/ResumableUploader form field + per-file multipart MIME and
  tus `Upload-Content-Type`, replacing the hardcoded `audio/ogg`).
- **RecordingStorage** parameterized by MIME (audio → `Music/Vezir`,
  video → `Movies/Vezir`) and exposes a write FileDescriptor for
  MediaMuxer.
- **Artifact naming**: pulled `*.iteration-plan.md` artifacts get the
  dated friendly name with the `.iteration-plan.md` suffix preserved.

### Fixed

- `ArtifactNames.sessionDate` used `LocalDate.ofInstant` (API 34+) on an
  app with minSdk 29 — pre-existing lint failure on newer AGP; now uses
  the equivalent `atZone().toLocalDate()` (API 26+).

### Tests

- 4 new JVM test files: `ftyp` magic detection, per-filename upload MIME
  mapping, iteration-plan template resolution, screen-video size scaling.


## 0.11.2 — imported session support

### Added

- **Imported sessions** (vezir-server >= 0.16.0): meetings backfilled via
  `vezir import` (status `imported`) render correctly, are treated as
  terminal (no endless polling), and offer Label / Auto-label / Sync
  actions like any finished session.


## 0.11.1 — more segments on the label screen

### Added

- **"More" on each speaker card** in the label screen: shows every
  transcript segment that speaker said (timestamped, scrollable dialog).
  The single sample line is often not enough to identify a speaker.
  Requires vezir-server >= 0.15.0 (`GET /label/{id}/segments/{speaker}`);
  older servers show an error message in the dialog.


## 0.11.0 — dated artifact filenames + auto-label

Pairs with vezir-server 0.14.2.  Works against older servers too (the
auto-label action requires server >= 0.14.2 and returns an error message
against older ones).

### Changed

- **Downloaded artifacts are named `YYYYMMDD_<title_slug>.<ext>`** instead
  of generic names (`summary.md`, `transcript.pdf`, ...).  Example:
  `20260824_brainstorm_phoenix.pdf`.  Date = session `created_at` in the
  device timezone; untitled sessions fall back to `<date>_recording`.
  Applies to the pull flow (`Documents/Vezir/<team>/...`).
- **Artifact viewer / share / save-to-Downloads use the server's
  `Content-Disposition` filename** (vezir-server 0.14.1+ sends the dated
  name).  Older servers keep the previous stored-name behavior.
- Previously pulled sessions are re-pulled under the new names on the
  next pull (the manifest tracks whole sessions, not filenames).

### Added

- **"Auto-label speakers…" action** on the session detail screen: re-runs
  voiceprint matching against the team's DB for a session stuck in
  `needs_labeling` (or re-labelable terminal states), with an optional
  "sync to team repo if fully resolved" choice.  Requires vezir-server
  >= 0.14.2.


> **Note (2026-05-24):** the upstream meeting-transcription pipeline
> was renamed `meetscribe` → `millet` (named after the Ottoman millet
> system) in vezir 0.4.0.  Existing Android sessions and the HTTP API
> are unaffected — the Android client talks to vezir's API only, never
> to the renamed Python packages directly.  Historical CHANGELOG
> entries below still mention `meetscribe` where that was the
> ecosystem name at the time of release; references are accurate as
> historical record.

## 0.9.0 — desktop feature parity: retitle, delete, multi-file, update nudge

Parity release bringing the Android client level with the vezir desktop
client (0.12.0).  Pairs with vezir server ≥ 0.11.0; the retitle and
summary-language features require server ≥ 0.12.0, and multi-file upload
requires ≥ 0.9.0.  Older servers cleanly reject the new endpoints and the
app surfaces a "server too old" message.

### Added

- **Edit a session's title after recording** (`POST /api/sessions/{id}/title`,
  vezir ≥ 0.12.0).  New "Edit title…" action on the session detail screen
  with a pre-filled dialog; blank clears it.  When the session was already
  synced, the server's "folder not renamed — re-run sync" advisory is shown.
- **Delete a session** (`DELETE /api/sessions/{id}`).  New "Delete session…"
  action with a confirmation dialog; navigates back on success.  Honors the
  server auth model (admin or original uploader; 403 otherwise).  If the
  session was already synced, the pushed git copy is left in place (advisory
  shown).
- **Summary language picker on Retry summary** (vezir ≥ 0.12.0).  Choose a
  language (auto / en / de / fr / es / tr / fa); non-auto adds a separate
  `*.summary.<lang>.md` artifact instead of rewriting the primary summary.
- **Sync-now folder override.**  "Sync now" now opens a dialog with an
  optional `meeting_type` folder override, matching the desktop TUI.
- **Multi-file upload — combine several files into one meeting**
  (`POST /upload/multi`, vezir ≥ 0.9.0).  The import picker is now
  multi-select; each file is transcoded to OGG on-device and the batch is
  uploaded as a single meeting (worker preserves order), running as the same
  foreground WorkManager work as a single upload.
- **Update nudge.**  A throttled (~6h) check against GitHub Releases shows a
  banner on the Sessions screen when a newer signed APK is available, with
  "View" (opens the release page) and "Dismiss" (per-version).  No in-app
  self-update — the app is sideloaded.  The Android analog of the desktop
  TUI's PyPI update check.

### Changed

- **`empty` sessions are handled as terminal** (vezir ≥ 0.11.1): a recording
  with no audio now shows a badge and stops polling instead of spinning.
- **Client sends `User-Agent: vezir-android/<version>`** on every request, so
  the server records it as the session's `client_agent` (vezir ≥ 0.11.1) and
  the desktop/Android clients are distinguishable server-side.
- **Refresh survives a lost response.**  `POST /api/auth/refresh` now retries
  once on a network error, which the server's grace window (≥ 0.11.0) makes
  safe; a 401 is never retried (that would trip reuse detection).

## 0.8.0 — uploads that survive anything, permission fix, confidential by default

Hardening release from the 2026-07 ecosystem review.  Pairs with vezir
server ≥ 0.10.0 (grace-window benefits with ≥ 0.11.0: a refresh response
lost on a flaky link no longer kills the session server-side).

### Changed

- **Uploads survive backgrounding and process death.**  The upload now
  runs as foreground WorkManager work (dataSync type, with its own
  notification), network-constrained with exponential backoff.  The tus
  `upload_id` is persisted the moment the server session exists, so any
  retry — including a WorkManager reschedule after the OS killed the
  app — resumes from the server's byte offset instead of restarting
  from zero.  Previously the upload lived in a process-wide coroutine:
  Doze/app-standby/LMK could silently kill a multi-minute transfer with
  no retry and no error.
- **Confidential (TEE) is the default summarization preset**, as the
  README always documented.  The code shipped `high-quality` (Claude)
  as the default — privacy-relevant drift, now resolved in favor of the
  documented behavior.  Your explicit preset choice is unaffected.
- **3 h recording cap now counts recorded audio, not wall time.**  A
  meeting paused for an hour previously stopped after only 2 h of
  actual audio.

### Fixed

- **Denying the notification permission no longer blocks recording.**
  On Android 13+ the permission prompt asks for mic + notifications
  together; denying only notifications refused to record with a message
  that wrongly blamed RECORD_AUDIO.  Recording now requires only the
  mic; a notifications denial shows an accurate heads-up.
- **Token rotation mid-upload no longer costs a 401 per chunk.**  The
  uploaders read the current access token per request (token provider)
  instead of freezing it at construction.
- **Dead connections no longer hang the upload screen for hours.**
  Resumable chunks now have 2 min read / 5 min write budgets per 4 MiB
  chunk (was 30 min socket timeouts); the retry loop resumes from the
  server offset.
- **Flaky networks no longer silently downgrade to restart-from-zero.**
  The resumable-support probe treats an IOException as "assume
  supported" (a real 404/405 still falls back) and caches its answer
  per server instead of sending a junk zero-length create per upload.
- **Label-check worker is network-constrained** (no more offline
  wakeups burning probe timeouts every 15 min), and its notified-ids
  cap now evicts oldest-first — the previous unordered set could evict
  recent ids and re-notify sessions.
- **One `EncryptedSharedPreferences` instance process-wide.**  Three
  call sites each built their own instance over the same file (a
  documented corruption footgun) with repeated Keystore init, once on
  the main thread.
- **Release keystore moved out of the repo working tree** to
  `~/.android-keystores/vezir/` (never committed, but previously one
  `.gitignore` edit away from it).
- Shared OkHttp connection pool across all API classes
  (`HttpClients.build` now honors its documented contract).

## 0.7.0 — stay signed in (rotating refresh tokens)

Ends the daily forced logout.  As long as the app is used, the session
renews itself silently — no more re-approving in Amber / re-doing the
Google device flow every day.

Pairs with vezir server **≥ 0.10.0**, which now issues a short-lived
(60-minute) access token plus a rotating **refresh token** at login.

### Added

- **Silent token refresh.** On any `401`, an OkHttp `Authenticator`
  exchanges the stored refresh token at `POST /api/auth/refresh` for a
  fresh access token and retries the request once — transparently, across
  every screen (sessions, labeling, uploads, polling). Uploads also
  refresh proactively before starting, so a large upload never dies at
  100% on an expired token.
- **Single-flight refresh.** Concurrent 401s coalesce onto one refresh
  behind a mutex. Refresh tokens are single-use with server-side reuse
  detection, so a racing double-refresh would revoke the whole session —
  the mutex prevents that.
- **Multi-team aware.** A refresh updates every team entry that shares the
  session (one login = one session family across your teams).
- **Auto sign-in prompt.** When a refresh fails for real (no refresh
  token, or the server revoked/expired the session — 7-day idle / 30-day
  absolute cap), the app now routes you back to the login screen instead
  of showing a raw `401`.
- **`Sign out` now revokes server-side.** Signing out calls
  `POST /api/auth/logout` so the session can't be refreshed again, then
  clears local credentials.

### Notes

- **Backward compatible.** Against a server older than 0.10.0 (no refresh
  token issued), the app behaves exactly as 0.6.3 did — detect expiry,
  prompt to sign in again. Legacy `vzr_` tokens are unaffected.
- Refresh tokens are stored in the same EncryptedSharedPreferences as the
  access token and wiped on sign-out.

## 0.6.3 — handle expired session (no more silent 401 after upload)

Fixes the `HTTP 401` some users hit at 100% upload, plus a related silent
hang. The session JWT lasts 24h; nothing in the app noticed when it lapsed.

### Fixed

- **Expired session is detected before the upload starts.** If the JWT is
  expired (or within 5 min of it), the upload screen now says *"Session
  expired — please sign in again"* instead of streaming the whole file and
  failing with a raw `HTTP 401` at 100%. The `exp` claim is read on-device
  (no signature verification — that stays server-side).
- **Status polling no longer hangs forever on 401.** `SessionPoller`
  previously swallowed a 401 from `GET /api/sessions/{id}` and retried
  silently, leaving the screen stuck at 100% / `polling`. It now surfaces
  the expiry so you know to re-sign-in. *(This was the second failure mode
  behind the same root cause.)*
- **A 401 mid-upload** (resumable or legacy path) now shows the same
  friendly "sign in again" message rather than `HTTP 401: Unauthorized`.

### Notes

- No server change required — works against any vezir server **≥ 0.8.0**.
  Re-sign-in is a single Amber / Google prompt from the login screen; an
  upload that already reached the server keeps processing and its artifacts
  are reachable after re-login (Sessions tab / `vezir pull`).
- There is still no automatic token refresh; a future release may add a
  proactive re-auth prompt.

## 0.6.2 — Google sign-in: code ready to paste + clearer prompt

More polish on Google sign-in from on-device testing.

### Changed

- **The device code is now auto-copied to the clipboard** when Google
  sign-in starts, so if Google's page doesn't pre-fill it (or you land on
  the manual-entry page) it's already there to paste — no bouncing back to
  Vezir.  (The code card still shows it with a Copy button too.)
- **Clearer prompt.**  Google normally pre-fills the code and just asks you
  to tap **Continue** (it's a confirm step, not re-entry); the card now says
  so instead of implying you must type it.

### Notes

- Best with vezir server **0.8.3+** (device-flow DNS resilience: the
  occasional "could not reach Google to start sign-in" on the first tap is
  retried server-side).

## 0.6.1 — sign-in UX: signer chooser + pre-filled Google code

Polish on the 0.6.0 sign-in flows from on-device testing.

### Fixed

- **Amber sign-in now shows the system signer chooser.**  0.6.0 force-
  targeted the *first* installed NIP-55 signer, so a secondary signer
  (e.g. "nowser") could hijack the flow.  The `get_public_key` intent now
  launches with **no forced package**, so Android shows the picker; the
  signer the user selects (from the login result's `package`) is reused
  for the `sign_event` leg.
- **Google sign-in no longer requires typing the code.**  Using the
  server's new `verification_url_complete` (vezir 0.8.1), the app opens a
  **pre-filled** Google verification page.  The code is also shown in a
  card with **Copy code** / **Open page** buttons as a fallback (0.6.0
  buried it in non-copyable status text).

### Requires

- vezir server **0.8.1+** for the pre-filled Google URL
  (`verification_url_complete`).  Against 0.8.0 the app falls back to the
  bare verification URL + the (now copyable) code.

## 0.6.0 — nostr (Amber) + Google sign-in

Brings the app to parity with vezir 0.8.0's identity sign-in: instead of
pasting a `vzr_` token, members sign in with **Amber** (their Nostr
signer) or their **`@example.com` Google account**.  Both yield a
short-lived session JWT that's used exactly like the old token
(`Authorization: Bearer`), so the entire networking layer is unchanged.

### Added

- **Sign in with Amber (NIP-55).**  A new `LoginScreen` launches the
  local Nostr signer via `nostrsigner:` Android intents — `get_public_key`
  then `sign_event`.  The app builds an unsigned **NIP-98** event (kind
  27235, `u`/`method` tags) and computes its id locally
  (`auth/Nip98Event.kt`, byte-identical to the server's canonical form);
  Amber Schnorr-signs it; the signed event is base64'd and POSTed to
  `/api/auth/nostr/login` (`auth/NostrLoginApi.kt`) for a session JWT.
  No private key ever touches the app.  Handles signers returning either
  the full signed event or just the 128-hex signature, and decodes an
  `npub` result to hex if needed (`auth/Bech32.kt`).
- **Sign in with Google (`@example.com`).**  OAuth 2.0 Device
  Authorization Grant via vezir (`auth/GoogleLoginApi.kt`): the app shows
  the user a code, opens the verification URL in a browser, and polls
  `/api/auth/google/device/poll` until the server returns a JWT.  The
  OAuth client secret stays on the server; the app only polls vezir.
- **Unified post-login discovery** (`auth/SessionDiscovery.kt`): every
  sign-in path (Amber, Google, and the legacy token/QR enrollment) now
  funnels through one helper that calls `/api/me` and creates a
  `TeamCredential` per membership.

### Changed

- First-run and **Sign out** now land on the new `LoginScreen`; the old
  token/QR enrollment is kept as **Advanced: enter a token / scan QR**.
  `vzr_` tokens still work and are intended for machine/CI or advanced use.
- `AndroidManifest.xml`: added a `<queries>` block (`nostrsigner` + `https`
  schemes) for Android 11+/targetSdk-35 package visibility, so the app can
  detect/launch Amber and open the Google verification page.

### Requires

- vezir server **0.8.0+** (the `/api/auth/nostr/login` and
  `/api/auth/google/*` endpoints).  Token/QR enrollment still works
  against any server the previous client supported.

### Notes

- Sessions are short-lived (~24 h).  When a session expires, sign in
  again from **Settings → Sign out** (or add the team again); re-login
  with the same identity refreshes the stored token in place.  Automatic
  401→re-login routing is deferred to a later release.

## 0.5.3 — team UUID keys (slug-rename safe)

### Changed

- `/api/me` memberships now carry the team's stable **uuid** in
  `team_id` (sent back as `X-Team-Id`) plus an optional `slug` display
  field.  The app already keys `TeamCredential.id` on `team_id`, so a
  server-side team **slug rename** no longer orphans an enrolled team —
  the credential keeps working via the uuid and the display name
  refreshes on the next `/api/me`.

### Requires

- vezir server **0.7.4+** (UUID team keys + `vezir team rename`).
  Older servers send a slug in `team_id`; the app still works (it just
  keys on whatever `team_id` value the server returns).

## 0.5.2 — resumable uploads

### Added

- **Resumable upload** (`ResumableUploader.kt`) implementing vezir's
  tus.io 1.0 subset (`POST`/`HEAD`/`PATCH /upload/resumable`).  A
  dropped upload now resumes from the server's current offset (via a
  `HEAD` re-sync) instead of restarting at byte 0.  `SlicedUriBody`
  streams a byte-range of the content URI so a resumed `PATCH` skips to
  the resume offset without re-sending earlier bytes.
- `UploadController` prefers the resumable path and **falls back to the
  legacy one-shot `Uploader`** when the server doesn't expose the
  endpoints (`Outcome.Unsupported`), so older servers still work.

### Requires

- vezir server **0.7.3+** for the resumable endpoints.  Against older
  servers the client transparently uses the legacy `/upload` path.

## 0.5.1 — auto-discover new team memberships

### Fixed

* **Team picker now updates when memberships change server-side.**
  v0.5.0 created ``TeamCredential`` entries only at enrollment and
  on the legacy-migration path.  If the operator ran ``vezir team
  add-member`` to grant the user access to a new team, the picker
  did NOT show it -- the user had to kill+relaunch (and even then
  only the legacy migration path could discover memberships, which
  doesn't run once multi-team is configured).

  Now the existing background ``/api/me`` refresh in the sessions
  list (already wired for ``alternate_urls`` sync) also reconciles
  memberships against the local ``TeamCredentialStore``:

    * inserts new entries for memberships not yet stored (reusing
      the active credential's token + URL + caPem -- v0.7.0 tokens
      cover every team the user is in);
    * updates ``label`` (server-side team rename) and ``altUrls``
      on existing entries;
    * drops entries the server no longer reports (operator ran
      ``vezir team remove-member``).

  Triggers on every sessions-tab refresh; no kill+relaunch needed.
  The picker dropdown re-renders via a new ``onTeamsChanged``
  callback hoisted up to ``MainActivity``.

## 0.5.0 — vezir 0.7.0 compatibility (X-Team-Id + memberships)

This release tracks the breaking server change in vezir 0.7.0.  The
Android client now sends an ``X-Team-Id`` header on every team-scoped
request and consumes the new ``/api/me`` memberships array.  The HTML
dashboard handoff (browser open + exchange code) is removed.

**Required server version: vezir 0.7.0+.**  Older servers will
return 400 because they don't recognise the ``X-Team-Id`` header.
Pin to v0.4.4 if you're still on a 0.6.x server.

### Breaking changes

* **Drops the "Open in browser" action** on session detail and on the
  upload success screen.  The vezir 0.7.0 server no longer serves an
  HTML dashboard, so there's nothing to open.  The in-app session
  detail screen is now the canonical view.
* **/api/me response shape**: was ``{github, team_id, team_name,
  is_admin, alternate_urls}``; now ``{github, is_admin, memberships:
  [{team_id, team_name, role}, ...], alternate_urls}``.  Stored
  ``TeamCredential`` rows look the same to the rest of the app, but
  enrollment now creates one row per membership instead of one row
  total.
* **Upload response**: ``dashboard_url`` and ``dashboard_login_url``
  fields are no longer parsed (vezir 0.7.0 doesn't emit them).
  ``UploadController.Snapshot`` lost both fields too.
* **SessionApi.mintExchangeCode** removed; the ``/api/exchange-code``
  server endpoint is gone.

### Added

* **``HttpClients.authHeaders`` helper** that injects both
  ``Authorization`` and ``X-Team-Id`` headers on every request.
  Single source of truth for header construction across the 7 API
  classes (``SessionApi``, ``LabelApi``, ``MeApi``, ``Uploader``,
  ``SessionPoller``, ``AudioClipPlayer``, ``VezirApi``).
* **Multi-membership enrollment**: when ``/api/me`` returns >1
  membership the app creates one ``TeamCredential`` per team, all
  sharing the same token + URL.  The first is activated; the user
  can switch via the existing bottom-bar team picker.

### Changed

* ``VezirApi.checkToken`` now hits ``/api/me`` instead of
  ``/api/sessions``.  ``/api/sessions`` is team-scoped on vezir 0.7.0
  and would require an ``X-Team-Id`` header that we don't have at
  token-check time.
* ``Prefs.ActiveCredential`` gained a nullable ``id`` (team slug)
  field so screens can pass it through to ``HttpClients.authHeaders``.
* The legacy single-token path (``serverUrl`` + ``token`` in
  ``Prefs`` without a multi-team row) will hit 400s on any team-
  scoped request until ``/api/me`` discovery populates the
  ``TeamCredentialStore``.  This is the expected transitional state;
  the migration runs automatically on first launch after upgrading.

### Fixed

* ``EnrollmentPayloadTest.rejectsUnsupportedVersion`` was checking
  v=2 which is supported.  Switched to v=99.

## 0.4.1 — spectrometer polish + timezone fix

### Fixed

* **Spectrometer bars freeze** — replaced `FloatArray` with Compose
  `mutableStateListOf` so bar animations continue even when consecutive
  dBFS readings are identical (steady noise).
* **Pull directory timestamps use local timezone** — was UTC, causing
  mismatched folder names between local recordings and pulled sessions.
* **"Playback capture silent" warning** — shortened text, added dismiss
  button; resets on new recording.


## 0.4.0 — audio spectrometer + pull team meetings + exchange code fix

### Added

* **Audio level spectrometer** — graphical 12-bar waveform per channel
  (mic + system audio) on the Record screen, replacing the numeric
  dBFS readout.  Bars are drawn with a green gradient on Compose Canvas
  at ~10 Hz.  Cross-platform data contract matches desktop vezir 0.6.6.
* **Pull team meetings** — download meeting artifacts (summaries,
  transcripts, PDFs) for team sessions into `Documents/Vezir/<team>/`.
  Pull button (cloud download icon) added to the Sessions list header.
  Idempotent via a local manifest; shows progress during download.
* **Auto-download artifacts on upload completion** — when server
  processing reaches `done`, artifacts are automatically saved to
  `Documents/Vezir/<team>/meeting-YYYYMMDD-HHMMSS_TITLE/`.
* **`since` query parameter** on `getSessions()` API call — enables
  efficient incremental pulls.

### Fixed

* **"Open in browser" expired login** — now mints a fresh exchange
  code via `POST /api/exchange-code` instead of using the stale
  server URL that may prompt for a token.

### Changed

* Audio levels published at ~10 Hz (was 1 Hz) from CaptureService
  via a dedicated `AudioLevels` StateFlow on CaptureController.
* `SessionApi.getSessions()` accepts an optional `since` parameter.


## 0.2.5 — fix bottom nav occlusion, Actions menu on Record ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.2.5))

### Fixed

* **Bottom nav bar occluded screen content.**  The Scaffold's `innerPadding`
  (which reserves space for the bottom navigation bar) was assigned to a
  local variable but never applied to the screen content.  The bottom
  ~80 dp of tab-root screens (Record, Sessions) was hidden behind the nav
  bar; the "Sign out" and "Import recording" buttons on the Record screen
  were effectively invisible.  Wrap all screen content in
  `Box(Modifier.padding(innerPadding))`.

### Changed

* **Actions overflow menu on Record screen.**  Replaced the bottom-row
  "Import recording" / "Sign out" TextButtons with an **Actions** overflow
  menu button (consistent with the SessionDetailScreen pattern from v0.2.4).
  Menu items: Import recording (disabled while recording), Sign out.

## 0.2.4 — actions overflow menu, retry-summary with preset picker ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.2.4))

Server companion: vezir 0.1.17 + meetscribe 0.8.3.  Requires server
≥ 0.1.17 for preset override; degrades gracefully on older servers.

### Added

* **Actions overflow menu** on the session detail screen.  Single button
  exposes Retry summary (when `summary_error` set + status `done`), Label
  speakers / Re-label speakers (when `needs_labeling` / `done` / `error`),
  Sync now (when sync failed or sync disabled), Share with team (when
  personal), Open in browser (always).  "Label speakers" remains a
  prominent primary button when status is `needs_labeling`.

* **Retry summary with preset picker.**  Dialog presents three radio
  buttons (High Quality / Confidential / Alternative); default selection
  is the session's original preset.  Switching away from Confidential
  shows a warning: "Switching from Confidential to [preset] will send
  the transcript to a different provider."  Sends `{"preset": "..."}`
  JSON body to `POST /api/sessions/{id}/retry-summary`.

### Changed

* **Shared preset options.**  `PRESET_OPTIONS` and `presetLabelFor()`
  moved from `RecordScreen` to `Prefs` companion for reuse.

## 0.2.3 — green summarizing badge ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.2.3))

Server companion: vezir 0.1.15.  Requires server ≥ 0.1.15 for
`summarizing` status; older servers never emit it.

### Added

* **Green `summarizing` badge.**  When the server is retrying summary
  generation (`POST /api/sessions/{id}/retry-summary`), the session
  status transitions through `summarizing` instead of `transcribing`.
  Rendered with a green badge (`#2E7D32`).  Older clients fall back to
  the default `surfaceVariant` color for unrecognized statuses.

## 0.2.2 — sync error UX, sync_error field ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.2.2))

Server companion: vezir 0.1.14.  Requires server ≥ 0.1.14 for
`sync_error`; degrades gracefully on older servers.

### Added

* **Sync error UX.**
  - Session detail screen: shows "sync failed: artifacts are on the
    server but not pushed to git.  Use 'Sync now' to retry." when
    `sync_error` is set.
  - Upload screen: shows "sync failed (artifacts OK).  View session
    to retry."
  - "Sync now" button now also appears when `sync_error` is set, not
    just when `sync_enabled=0`.  Existing `POST /session/{id}/sync`
    endpoint handles the retry.

* **Data model**: `Session`, `SessionStatus`, and
  `UploadController.Snapshot` carry `sync_error` (ignored via
  `ignoreUnknownKeys` on servers < 0.1.14).

## 0.2.1 — graceful summary failures, retry button, default preset ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.2.1))

Server companion: vezir 0.1.13.  Requires server ≥ 0.1.13 for
retry-summary; degrades gracefully on older servers.

### Changed

* **Default preset on fresh install: `high-quality`** (Claude Max /
  Sonnet 4.6) instead of `confidential` (Tinfoil TEE).  The Tinfoil
  backend depends on `atc.tinfoil.sh` being reachable at transcription
  time, which can fail after server restarts.  Users who previously
  selected a preset explicitly are unaffected.

### Added

* **Summary error UX.**
  - Upload screen: shows "summary unavailable (transcript OK).  View
    session to retry." instead of a raw server error when only the
    summary failed.
  - Session detail screen: shows a clear message when summary is
    unavailable, with transcript artifacts still listed and accessible.
  - **Retry summary button**: appears on session detail when a session
    has `summary_error`.  Taps `POST /api/sessions/{id}/retry-summary`
    and polls for completion.

* **Data model**: `Session`, `SessionStatus`, and
  `UploadController.Snapshot` carry `summary_error` (ignored via
  `ignoreUnknownKeys` on servers < 0.1.13).
  `SessionApi.retrySummary()` calls the new server endpoint.

## 0.2.0 — full native thin client ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.2.0))

Major release.  The Android app is now a complete thin client — no
browser needed for any post-upload workflow.

### Added

#### New screens

* **Session list** (bottom nav "Sessions" tab): team sessions + your
  personal sessions.  Pull-to-refresh, status badges (colored by state),
  lock icon for personal recordings.
* **Session detail**: full metadata, artifact list (tap to view), action
  buttons (label / re-label / sync now / share with team / open in
  browser).  Auto-polls status while non-terminal.
* **Artifact viewer**: inline text viewer for `.txt` / `.srt` / `.json` /
  `.summary.md` (selectable / copyable).  PDFs open in the device's PDF
  app.  Share and download buttons on every artifact.

#### New features

* **Pause/resume recording.**  Pause button alongside stop during
  recording.  Audio is cleanly skipped (no silence gaps).  Timer shows
  recording time vs wall time.  Notification has pause/resume action.
* **Personal recording toggle.**  Per-session, sticky.  Personal
  sessions are hidden from other team members' lists and sync is forced
  off.  "Share with team" button on session detail to make it visible
  later.
* **Auto-delete after upload.**  Toggle in record screen settings;
  deletes the local OGG after the server confirms `done`.
* **Background labeling notification.**  Checks every 15 minutes for
  sessions needing labeling; fires a notification, tapping opens the app.
* **"View session" button** on upload screen — navigates to the native
  session detail instead of opening a browser.

#### Navigation

* Bottom nav bar: Record | Sessions.
* Proper back-stack: system back pops detail screens, then switches tabs,
  then exits.

#### Infrastructure

* FileProvider for sharing artifacts via Android share sheet.
* SessionApi: complete client for list / detail / sync / share / artifact /
  team endpoints.
* WorkManager periodic task for background labeling checks.

### Requirements

* Vezir server with personal-session support (shipped in the server
  commit accompanying this release).
* Re-enrol via QR if you haven't already (the v2 QR with embedded CA
  cert).

## 0.1.8 — fix labeling screen crash ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.8))

### Fixed

* **Crash on opening labeling screen.**  The `channel` field in the
  speaker list JSON is a string (`"mic"`, `"system"`) from meetscribe,
  not an integer.  The deserializer was declared as `Int?` and crashed
  on the first character.  Fixed to `String?`.

* **Preventive: nested scrollable containers.**  `LabelScreen` used
  `ScreenScaffold` (which adds `verticalScroll`), but the speaker list
  is a `LazyColumn`.  Compose does not allow `LazyColumn` inside a
  vertically-scrollable `Column`.  Replaced with a custom fixed-height
  layout where `LazyColumn` gets the remaining space via `weight(1f)`.

## 0.1.7 — native speaker labeling screen ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.7))

### Added

* **Native speaker labeling.**  When the server reports `needs_labeling`
  after upload, a "Label speakers" button appears on the upload screen.
  Tapping opens a native labeling screen where you can listen to audio
  clips for each speaker, assign names with team-handle autocomplete
  (dropdown populated from the server's `team.json`), and submit labels —
  the server regenerates all artifacts with the new names and syncs to
  git.  No browser needed for the labeling workflow anymore.

* Handles edge cases: audio deleted (clips unavailable), network errors
  during clip fetch, rate limiting (429), re-labeling already-done
  sessions.  "Open in dashboard" button demoted to secondary (still
  available as fallback).

### Requirements

* Vezir server with the JSON labeling endpoints (`GET/POST /api/label/{sessionId}`).
  Shipped in the server commit accompanying this release.  On older
  vezir, the "Label speakers" button won't appear; label via browser.

## 0.1.6 — v2 QR enrollment with embedded CA trust ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.6))

### Added

* **QR payload v2 support.**  When the server (vezir 0.1.12+) is
  configured with `VEZIR_CADDY_ROOT_CERT_PATH`, the enrollment QR
  contains a `ca_pem` field with the Caddy internal CA certificate.
  The app parses, stores, and trusts this cert at the OkHttp layer — no
  manual cert install needed on the device.

* **All HTTP clients trust the embedded CA.**  VezirApi (health / token
  check), Uploader, and SessionPoller all use the custom trust manager
  when a CA cert is present.

### Changed

* **Cleartext HTTP removed.**  The hardcoded cleartext allow-list for
  the dev box's IPs is gone.  HTTPS is now the only transport.  Re-enrol
  with a new QR to get the `https://` URL.

### Backward compatible

* v1 QR payloads (no `ca_pem`) work unchanged — OkHttp uses system trust
  only, same as 0.1.5.

## 0.1.5 — nostr-vpn cleartext allow-list ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.5))

### Fixed

* **nostr-vpn cleartext allow-list entry.**  `network_security_config.xml`
  previously only listed Tailscale-style hosts (`<host>.<tailnet>.ts.net`
  and `100.107.34.79`).  An upload over nvpn was rejected with
  `CLEARTEXT_NOT_PERMITTED` before the request reached the server.  Adds
  the dev box's nvpn tunnel IP to the allow-list so teammates
  can use the Android client over either VPN transport.

  Note: nostr-vpn does not ship a MagicDNS-equivalent, so the IP is the
  only addressable endpoint.  If the tunnel IP changes, both this file
  and the team onboarding docs need updating.

## 0.1.4 — auto-label + sync opt-out Switches ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.4))

Mirrors the two per-upload privacy toggles shipped in vezir 0.1.11 on
the desktop.

### Added

Two new Switches on the record screen, both default ON:

* **Auto-label speakers.**  When off, the server skips voiceprint
  matching against the central DB and the session always routes to
  manual labeling.
* **Sync to git.**  When off, the session reaches `done (local-only)`
  on the dashboard.  Retroactively syncable by visiting the session
  detail page and tapping "Sync now".

Both are persisted in EncryptedSharedPreferences.  State is snapshotted
at upload-start so a mid-upload Switch flip doesn't affect the session
in flight.  Upload status panel now shows `auto-label=X  sync=Y`.

### Server compatibility

* Requires vezir server **≥ 0.1.11** to honor the opt-outs.  Against
  older servers, the form fields are sent but ignored.

## 0.1.3 — status-bar safe area ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.3))

### Fixed

* **Status-bar safe area on every screen.**  `MainActivity` enables
  edge-to-edge rendering, but `ScreenScaffold` applied no `WindowInsets`.
  The vezir brand mark in the record screen header sat ~20 dp from the
  top and was overlapped by the system clock / battery indicators on
  phones with a tall status bar.  The fix consumes
  `WindowInsets.safeDrawing` inside `ScreenScaffold`, so every screen
  (Setup, QrScan, Record, Import, Upload) inherits the correct top and
  bottom safe area.

## 0.1.2 — summarization preset selector ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.2))

First feature release on top of v0.1.1.  Adds the summarization preset
selector that ships in the desktop GTK/Tkinter clients (vezir 0.1.9) so
Android uploads can choose the same three backends.

### Added

* **Summarization preset dropdown** in the record screen, below the
  meeting-title field.  Three options: High Quality (Anthropic Sonnet
  4.6), Confidential (DeepSeek V4 Pro in the Tinfoil TEE — default on
  Android), Alternative (Kimi K2.6 via OpenRouter).
* **Sticky choice** in EncryptedSharedPreferences across launches.
* **Confidential default on first install**: a fresh enrollment opts
  into the hardware-attested TEE backend by default; you can override
  and the change sticks.
* **Live confirmation** on the upload screen — shows the selected
  preset id in the status block.

Sent to the vezir server as the multipart form field `summary_preset`.
Requires vezir server ≥ 0.1.9; older servers silently ignore the field.

### Changed

* AGP 8.5.2 → 8.7.3
* Kotlin 2.0.20 → 2.0.21
* Compose BOM 2024.10.01 → 2024.11.00
* `compileSdk` / `targetSdk` / `minSdk` unchanged at 35/35/29.

## 0.1.1 — branding polish ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.1))

### Fixed

* **Launcher icon mark scaled down 30%** inside the adaptive icon
  viewport so circular and squircle launcher masks no longer clip the
  coral audio dot or the bottom of the plinth.

* **Cold-start splash now shows the stacked vezir lockup** (mark +
  wordmark) centered on a white background for 1.5 s before transitioning
  to the regular app content.  Replaces the brief mark-only OS splash
  with a proper brand moment.

## 0.1.0 — first public release ([release](https://github.com/pretyflaco/vezir-android/releases/tag/v0.1.0))

First public release of the Vezir Android thin client.

Sideload-only.  End-to-end validated against a real team dev-sync
sandbox session: phone records Google Meet via MediaProjection +
microphone, encodes OGG/Opus at 16 kHz mono / 24 kbps on-device, uploads
to a self-hosted Vezir server over Tailscale, and the server's worker
produces a usable transcript + summary.

### Capture matrix

| App | Status |
|---|---|
| Keet | works |
| Google Meet | works (validated 2026-04-29) |
| Signal call | blocked at the OS layer; falls back to mic-only |
| Zoom | likely works (untested) |
| Mic-only room recording | always works |

### Requirements

* Android 10 (API 29) or newer.
* Vezir server ≥ 0.1.2 with the `/admin/enroll` endpoint (Vezir token
  enroll convenience CLI requires the server-side commit `824fc37` or
  later).
* Tailscale or HTTPS reachability to the server.  Cleartext HTTP is
  allow-listed at build time per `network_security_config.xml`.

### Brand

* v0.1.0 ships brand integration: vizier-mark adaptive launcher icon
  (with Android 13 themed-icon variant), splash screen, Material3 theme
  keyed to the upstream brand tokens (`#111111` ink, `#FFFFFF` surface,
  `#FF6B35` coral), and a centered max-480 dp layout per screen.
