# Juko engineering audit — 8 November 2026

> Publication scope (8 November 2026): this document records the inspected local `D:\Projects\Juko` workspace, not a clean or fully verified GitHub `main` revision. The local branch is `feature/front-seat-availability-and-ui-fixes`; Git status/full diff were unavailable. GitHub main was `930e161521656a0949fd008ff05c95abaebdb919` when this documentation branch was prepared and sampled source differs. Reconcile the baseline using `docs/IMPROVEMENT_PLAN.md` before applying findings or line references to main. No application source or local uncommitted changes are included in this PR.


## Verdict and scoring

**Overall: 2.3/5 — substantial implementation, with material production risks.** This is the unweighted mean of the ten category scores below, not a security certification or measured defect rate. Release blockers matter more than the average. I would hold a public production launch until the P1 issues are resolved and the affected flows are validated.

Scale: **1** fundamental gaps; **2** implemented with major gaps; **3** reasonable foundation needing hardening; **4** strong with minor gaps; **5** mature implementation supported by current automated and operational evidence.

| Area | Score / 5 | Basis |
|---|---:|---|
| Security | 2 | Encrypted storage and HTTPS exist, but secure-storage failure silently selects plaintext storage. |
| Architecture and maintainability | 3 | KMP, Koin, repository contracts and reusable UI; domain/presentation coupling and oversized files remain. |
| Functional correctness and API reliability | 2 | Real APIs and failure propagation exist; seat retries change the requested booking and chat can guess its recipient. |
| UI/UX implementation | 3 | Shared Material components, validation, loading and failed-message UI; draft action is inert and chat scrolling interrupts reading. Appearance score is provisional. |
| Accessibility | 2 | Native components and sp typography provide a base; price controls lack labels and placeholder contrast is about 2:1. |
| Performance and resource handling | 2 | LazyColumn, Coil and lifecycle-aware polling are positives; full-resolution image decoding and broad shrinker rules need work. No profiling performed. |
| Testing and automation | 3 | Meaningful MockEngine tests and 155 historically passing tests; no fresh execution, device/UI coverage or CI workflow found. |
| Release and environment management | 2 | Release shrinking and security config exist; Android startup forces DEV for every build. |
| Privacy and user safety | 2 | Account-deletion code and session cleanup exist; no report/block flow found, and debug chat logs include message text. |
| Observability and operations | 2 | Central logger has release suppression, redaction and safe response summaries; release crash/error telemetry and FCM server registration were not found. |

## Scope and validation limits

Inspected `D:\Projects\Juko`: Gradle configuration, Android manifest/startup/security configuration, token implementations, auth/session handling, networking, ride/booking repositories, chat UI/domain/data, profile repository, image picker, shared theme/components, representative publishing screens, test sources, historical XML test results and `.github` contents. Read the project context and architecture instructions. Applied the Impeccable native audit guidance to the UI portion.

This is a source-based review of selected critical paths, not exhaustive line-by-line verification. No application code was changed. No build or fresh tests were run; no emulator, physical-device review, screenshot comparison, profiler, live backend test, dependency vulnerability scan, penetration test or store-policy/legal audit was performed. Aesthetic quality, large-font behavior, true touch hit areas, server authorization, seat concurrency, retention and production delivery remain unverified. Scores reflect visible implementation and available evidence.

Existing `shared/build/test-results/testAndroidHostTest/TEST-*.xml` files contain **155 tests across 13 suites, zero failures/errors**, timestamped **3 November 2026**. These are historical reports, not results from this review and not proof of current source/artifact correspondence. Only architecture instructions were found under `.github`; no workflow was found there.

## Findings

Severity: P1 = major, resolve before public launch; P2 = next engineering pass. No confirmed P0 emergency was established. **12 findings: 5 P1 and 7 P2.** Items requiring server or runtime confirmation are labeled accordingly.

### F01 — P1: Android release startup selects the development tunnel

**Evidence:** `androidApp/src/main/kotlin/in/co/juko/JukoApplication.kt:16`; `core/config/AppConfig.kt` defaults to DEV too. The startup assignment is unconditional, independent of `BuildConfig.DEBUG`.

**Impact:** A release can send real user traffic and authentication to the development environment and depend on tunnel availability. Declaring production URLs does not activate them.

**Fix:** Make environment selection build-specific, require an explicit release server, and add a release configuration check that rejects DEV/tunnel URLs. Validate the effective URL from a release artifact.

### F02 — P1: Secure token storage silently downgrades to plaintext

**Evidence:** `shared/src/androidMain/kotlin/com/juko/app/core/data/PersistentTokenManager.android.kt:39` catches Throwable and returns ordinary private SharedPreferences. Later save methods write through that selected store. They then clear the legacy store, which is also the fallback store: persistence can be lost as well. Migration calls `editor.commit()` without checking success before clearing legacy tokens.

**Impact:** Device sandboxing still applies, but the encryption-at-rest guarantee disappears precisely when Keystore initialization fails. Users may also lose their session after restart. Migration failure can discard the only persisted credentials.

**Fix:** Separate test stores from production storage. On secure-store failure, return a controlled recoverable error or use memory-only credentials with explicit reauthentication behavior. Confirm a successful encrypted write before deleting old credentials. Test secure-store initialization and write failures.

### F03 — P1: Booking error recovery silently changes the seat selected

**Evidence:** `core/data/repository/BookingRepositoryImpl.kt:1300` changes seat_type after an error mentioning valid choices; line 1314 copies the input with the other seat type, and line 1326 uses a new retry key.

**Impact:** A passenger selecting front seat can receive normal seat, or normal can change to front when available, without confirming the change or reviewing its price. Error-message guessing masks API contract drift.

**Fix:** Use a verified server enum contract. Propagate invalid-choice errors and refresh availability; require explicit confirmation for a different seat or price. Add request-capture tests proving errors cannot change seat preference.

**Contract caveat:** Current source maps normal=1/front=2 and AtomicBookingTest explicitly expects a single multi-seat request. October documentation says the opposite enum and split requests. Those old instructions are not sufficient grounds to change working code. Backend enum and multi-seat/front-seat semantics still need confirmation.

### F04 — P1: Chat can substitute a guessed ride and recipient

**Evidence:** `feature/inbox/presentation/ChatScreen.kt:109` falls back to the first published ride; line 118 takes the first passenger when recipient resolution fails. The send path accepts the resulting positive IDs at lines 321–347.

**Impact:** An incomplete conversation identifier can open or send into a different valid thread. Server authorization may allow that thread if the sender participates in it; this is a routing/privacy defect, not proof of server-side unauthorized access.

**Fix:** Require an explicit validated conversation key containing ride and participant IDs. Never substitute an unrelated ride or first passenger. Show a recoverable error and return to inbox when identifiers are incomplete.

### F05 — P1: Reporting and blocking are missing from reviewed user-interaction paths

**Evidence:** ChatScreen, PublicUserProfileScreen, ChatRepository and the source search expose no report/block mechanism; inspected API operations contain no moderation binding.

**Impact:** Users have no visible way to stop unwanted contact or escalate abusive users from these flows. Actual server capabilities were not inspected.

**Fix:** Add report reasons and acknowledgement, block/unblock state, server-enforced messaging restrictions, and a moderation/support process. Test enforcement after refresh and on another device. This finding is based on user safety, not a claim of a specific current store-policy violation.

### F06 — P2: “Save as Draft” cannot invoke its handler

**Evidence:** `core/presentation/components/JukoButton.kt:74` defines JukoGhostButton with onClick but never uses it in its Row/Text hierarchy. `feature/postride/presentation/PostRideRouteScreen.kt:120` calls it for Save as Draft without supplying an interactive modifier.

**Impact:** Users cannot save the route using this displayed action. The event and repository do support local drafts; the interaction is disconnected.

**Fix:** Use Material TextButton or an equivalent accessible button invoking onClick. Add a Compose interaction test that taps the action and verifies draft creation. Suggested UI pass: `$impeccable harden`.

### F07 — P2: Price controls lack accessible names; placeholder text is low contrast

**Evidence:** `feature/postride/presentation/PostRideDetailsScreen.kt:344–353` gives plus/minus icons null descriptions inside IconButtons with no alternative labels, alongside 28dp visual sizing. `core/presentation/components/JukoTextField.kt:61` uses outlineVariant for placeholder text. Color.kt assigns outlineVariant #4F4633 and surface #131313; calculated sRGB contrast is **1.996:1**. Chat's placeholder uses the same role.

**Impact:** TalkBack cannot identify the purpose of these price buttons from their own semantics. The placeholder is difficult to read. Actual expanded touch bounds and layout at larger fonts require device inspection; 28dp visual size alone does not prove the effective touch hit area.

**Fix:** Add action-specific names, e.g. “Increase front-seat price by 10 rupees”; expose updated price semantics; retain at least 48dp hit targets. Use a readable text role for placeholders. Verify with TalkBack, large fonts and contrast checks. Suggested passes: `$impeccable harden`, `$impeccable adapt`.

### F08 — P2: Image downscaling happens after full-size decoding

**Evidence:** `shared/src/androidMain/kotlin/com/juko/app/core/util/ImagePicker.android.kt:105` calls BitmapFactory.decodeStream without sampling; line 113 introduces the 512px limit only after the full bitmap exists.

**Impact:** Large photos can allocate substantial memory before downscaling. A 48-megapixel bitmap at four bytes/pixel is roughly 192 MB before additional buffers; actual decoder allocation depends on format/configuration. Dispatchers.IO avoids blocking main but does not cap memory usage.

**Fix:** Read bounds first, limit decoded dimensions with sampling/ImageDecoder, enforce input limits, and close resources using use. Validate with high-resolution photos on a low-memory device. Suggested pass: `$impeccable optimize`.

### F09 — P2: Booking idempotency does not survive a user retry

**Evidence:** `core/data/repository/BookingRepositoryImpl.kt:1234` generates a key from current time and random data each invocation. It is not retained as the identity of a pending booking operation.

**Impact:** If the server commits but the response times out, another UI attempt has a different key and can create a second reservation unless the server independently prevents it. The duplicate outcome is conditional on server behavior; the client does not establish retry safety.

**Fix:** Keep a stable operation ID and original payload across ambiguous retries. Reconcile the operation against the server before creating another. Verify server-side idempotency storage and conflict semantics. Test commit-then-disconnect followed by retry; a mock timeout alone cannot prove backend safety.

### F10 — P2: Chat's scroll effect overrides its reading-position guard

**Evidence:** `feature/inbox/presentation/ChatScreen.kt` checks wasAtBottom during polling, but `LaunchedEffect(messages.size)` at line 157 always animates to the last item when the list grows.

**Impact:** A user reading older messages can be pulled to the bottom by a new incoming message. The guard does not protect against the separate effect.

**Fix:** Scroll for initial load, own sends or when already near the bottom; otherwise show an unread/new-message indicator. Test receiving a message while scrolled upward. Suggested pass: `$impeccable harden`.

### F11 — P2: Domain contracts depend on presentation and files concentrate too much responsibility

**Evidence:** `feature/inbox/domain/repository/ChatRepository.kt:3` imports ChatMessage and ConversationItem from presentation. PostRideViewModel directly uses a repository despite prescribed use-case boundaries. ProfileScreen is 1,630 lines, MyRidesScreen 1,542, BookingRepositoryImpl 1,481, SearchResultsScreen 1,086.

**Impact:** Screen changes can force domain changes; state, mapping, API compatibility and rendering are difficult to test independently. Line count is a maintenance signal, not itself a correctness bug.

**Fix:** Move chat models into domain; extract feature screen models and pure content components; separate booking request construction, contract mapping and API transport. Refactor incrementally behind behavior tests.

### F12 — P2: Debug chat logging exposes message content

**Evidence:** `feature/inbox/presentation/ChatScreen.kt:331` logs `text='$textToSend'`. JukoLogger redacts JSON double-quoted text values but does not generally redact this single-quoted message representation.

**Impact:** Debug/non-PROD logs can contain private conversation content. Logging is disabled in release by the current logger, so this is not a claim of release-log exposure.

**Fix:** Remove message text and raw FCM token logging at call sites; log operation IDs, lengths and safe statuses. Add a logger regression fixture using the exact message format.

## Strengths to preserve

- Real repository implementations and Koin wiring cover auth, rides, bookings, profiles and chat.
- Android defaults to HTTPS with narrow loopback cleartext exceptions; backups are disabled.
- Android encrypted storage and iOS Keychain are implemented, subject to the Android fallback defect above.
- Central logging suppresses release output and summarizes response bodies rather than dumping them.
- Booking failures generally propagate instead of falsely reporting local confirmation; request idempotency headers and coordinate validation already provide useful foundations.
- Current chat and My Rides polling uses LifecycleResumeEffect and cancels on pause/dispose. Polling itself is not automatically a performance defect.
- Material components, shared semantic colors, spacing, loading states, LazyColumn and Coil establish a useful UI foundation.
- Tests cover authentication, DTO parsing, coordinate handling, booking requests, persistence, logging and Places concurrency.

## Additional verification backlog

These are evidence gaps or hardening opportunities, not additional confirmed vulnerabilities:

- Native visual verdict: source uses Compose/Material and explicit IME handling, so there is no basis to call it a web port. Full platform-conformance approval requires runtime review.
- UI scores are provisional: source establishes a deliberate dark amber theme. The resolved design documentation describes a different blue/light system. Confirm intended visual authority; do not redesign from old docs. Dark-only styling is not inherently a defect.
- Price controls, shared fields and form layouts need TalkBack, 200% font, narrow phone, landscape, tablet and multi-window checks. No window-size navigation adaptation was found in the inspected shell; actual tablet breakage was not demonstrated.
- Shared field labels are separate Text elements rather than OutlinedTextField labels; validate their semantic association and error announcement with TalkBack.
- Broad `-keep` rules preserve all Compose, Ktor, coroutines and several application packages. Measure release size and startup before narrowing them; broad rules reduce shrinking benefits but do not prove slow runtime.
- Concurrent refresh uses tryLock and returns existing credentials when another refresh is underway; test concurrent 401 responses. This review did not reproduce a failing race.
- Release errors are silent through JukoLogger and no crash telemetry integration was found. Add sanitized crash/nonfatal reporting and a backend correlation ID strategy appropriate to the privacy model.
- FCM startup/service cache tokens locally; no client registration/synchronization path was found. Verify server association, rotation, logout cleanup, notification routing and real-device delivery.
- Several repositories catch generic Exception; preserve coroutine cancellation explicitly where appropriate. Cached list returns on failures should expose stale/error state rather than pretending a fresh load succeeded.
- Confirm server-side driver eligibility, object-level authorization, booking concurrency, moderation, deletion/retention and rate limits. Client inspection cannot establish these controls.
- No current dependency advisory scan, signing check, release build, CI gate or device regression run was performed.

## Recommended order

1. Resolve F01–F05 and add regression checks for environment, secure-store failure, unchanged booking intent and exact conversation identity.
2. Establish retry-safe booking reconciliation (F09), then fix draft interaction and accessibility (F06–F07).
3. Bound image decoding, correct chat scrolling and remove private debug content (F08, F10, F12).
4. Improve module boundaries, CI, operational reporting and real-device coverage, then validate a signed release against the intended server.

For UI follow-up, run `$impeccable harden`, `$impeccable adapt`, `$impeccable optimize`, then `$impeccable polish`. You can ask for these individually or together; repeat the audit after fixes using fresh evidence. Engineering fixes above remain the priority.
