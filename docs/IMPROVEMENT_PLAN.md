# Juko engineering improvement plan

Status: planned; implementation has not started.

This plan accompanies the local-workspace audit dated 8 November 2026 and the project context. These documents describe the inspected D:\Projects\Juko checkout, not a verified clean GitHub main snapshot. The local checkout identifies feature/front-seat-availability-and-ui-fixes as its branch, but Git status and its full diff were unavailable during review. GitHub main was 930e161521656a0949fd008ff05c95abaebdb919 when this documentation branch was prepared. A sampled shared button differs between main and the local source. Reconcile the two before treating every audit finding or line number as a finding against main.

## Working rules

- Keep each implementation stage reviewable, with explicit acceptance criteria and validation results.
- Preserve unrelated local changes and verify branch, commit and working-tree state first.
- Reproduce findings against the chosen implementation baseline before fixing them.
- Verify server contracts before changing booking enum values, retry behavior or moderation operations.
- Never describe historical test reports as a fresh run. Existing reports show 155 tests passing on 3 November; no new tests or builds were run for these documents.
- Re-score only after fixes and their verification. A passing average cannot override a release blocker.

## 1. Establish and reconcile the baseline

- Inspect local status, commit history and diff against main without discarding work.
- Decide which source represents the intended next release; record its exact commit and any uncommitted changes.
- Recheck audit findings against that baseline and correct stale documentation.
- Run the Android debug build and shared host tests; record existing failures separately.

Acceptance: reproducible build/test commands and results, source identity, and a confirmed finding list. Suggested commands from the repository root are .\gradlew.bat :androidApp:assembleDebug and .\gradlew.bat :shared:testAndroidHostTest, subject to installed tooling and task availability.

## 2. Separate runtime environments

- Configure DEV, STAGING and PROD explicitly per build type/flavor.
- Prevent release artifacts from selecting a development tunnel inadvertently.
- Check the effective release API URL without printing secrets.

Acceptance: automated configuration guard plus a release-artifact check.

## 3. Harden credential persistence

- Remove silent plaintext fallback from production token storage.
- Define controlled secure-store failure and reauthentication behavior.
- Check encrypted migration writes before deleting legacy credentials.
- Verify logout and process-restart persistence.

Acceptance: failure-path tests cover store initialization, migration/write failure, logout and normal restart behavior.

## 4. Preserve booking intent and retry safety

- Confirm normal/front seat enums and multi-seat semantics with the server schema.
- Preserve the selected seat type; surface contract/availability errors instead of silently switching it.
- Retain one operation identity across ambiguous retries and reconcile committed-but-unacknowledged bookings.
- Confirm backend idempotency and capacity enforcement.

Acceptance: request-capture tests, timeout/retry reconciliation and staging tests for concurrency, pricing and seat availability. Server contract confirmation is a dependency.

## 5. Require exact conversation identity

- Pass validated ride and participant IDs into chat; remove first-ride/first-passenger guessing.
- Stop safely when a conversation cannot be identified.
- Remove message content and raw device tokens from diagnostic logs.

Acceptance: missing or malformed IDs cannot route a send, while a valid thread sends to its exact participant; logging fixtures contain no private content.

## 6. Add user safety controls

- Define report/block/unblock API contracts and a usable moderation process.
- Add report and block entry points to chat and public profiles.
- Enforce blocks server-side across sessions/devices.

Acceptance: reports are acknowledged and actionable; blocked messaging stays blocked after refresh and on another device. This stage depends on backend support.

## 7. Repair UI behavior and accessibility

- Connect Save as Draft to its existing handler.
- Label price controls and expose readable value changes.
- Fix placeholder contrast and verify effective touch targets.
- Preserve chat reading position when incoming messages arrive.

Acceptance: focused UI interaction tests, TalkBack review, larger fonts and narrow-screen/landscape checks; no forced scroll while reading history.

## 8. Bound resource usage and improve structure

- Sample images before full allocation and validate large-photo behavior on low-memory devices.
- Measure signed release size/startup before narrowing broad keep rules.
- Move chat models into domain and split large screens/repositories behind tests.

Acceptance: bounded image decoding, recorded release measurements, and behavior-preserving incremental refactors.

## 9. Establish release gates and operational checks

- Automate relevant build/test checks in CI.
- Add sanitized crash/nonfatal reporting and safe request correlation.
- Verify FCM device registration, rotation, logout cleanup, delivery and routing.
- Validate deletion behavior, backend authorization, driver checks and moderation.
- Complete a staging/device regression pass and signed-release verification.
- Prepare privacy/deletion disclosures using confirmed collection and retention behavior.

Acceptance: a documented release checklist with actual results and owners for unresolved external dependencies. Device/backend validation remains required; this documentation PR does not establish production readiness.
