# App safety integration handoff

Date: 9 November 2026. App/frontend changes only; backend implementation belongs to the backend team.

## What the app now handles

- Android token persistence never falls back to plaintext preferences. Secure-store failure uses the current session's memory only, requiring login after the process ends if no usable encrypted credentials remain. Migration checks encrypted writes before clearing legacy credentials and does not overwrite newer encrypted tokens.
- Booking errors no longer cause the client to switch seat types. A known unavailable front seat is rejected before sending. Existing numeric seat mappings are preserved pending backend confirmation.
- Ambiguous booking failures retain the same idempotency key for an identical request within the repository's lifetime. Overlapping booking actions are rejected. Changing the selection for a ride with an unresolved attempt is rejected rather than creating a different operation silently. Explicit validation/auth rejection and confirmed success clear the pending attempt.
- Chat uses only the ride and recipient IDs supplied by its caller, with validation at screen and repository boundaries. Missing IDs cannot trigger a guessed ride/passenger. Message content was removed from send/retry logs.

## Booking API contract needed

The client already sends `X-Idempotency-Key` on POST `/v1/rides/bookings/create/`. Please confirm:

1. The server stores and honors this key, scoped to the authenticated user and operation, atomically with the seat reservation.
2. Repeating the same key and payload returns the original booking/result rather than reserving seats again; changed payload with that key is rejected.
3. The retention period, concurrent-request behavior, response schema and conflict/error status codes.
4. A lookup/reconciliation operation for a key whose create response was lost, distinguishing committed, pending, rejected and unknown outcomes.
5. The authoritative normal/front seat enum values and semantics for a multi-seat booking containing one front seat. Current client mapping remains normal=1/front=2; older handover prose contradicts that mapping.

The current pending-key map is in memory and cannot reconcile after process death, logout/account changes or repository recreation. It is not a claim of duplicate-proof booking. Persisting pending operations and adding a recovery flow should follow the agreed reconciliation contract. Do not enable automatic blind retries or reset selections to bypass an unknown outcome. A successful local MockEngine retry test does not establish server idempotency.

## Report and block contracts needed

No moderation endpoints, payloads or status schemas exist in the supplied mobile contracts. The app has not invented endpoint paths or added controls that pretend a report was submitted or a user blocked.

Please supply contracts for:

| Operation | Inputs / response needed |
|---|---|
| Submit report | Authenticated reporter inferred server-side; reported user ID; reason/category; optional detail, ride/message context; acknowledgement with a report ID. |
| Block user | Target user ID; idempotent confirmation of persisted blocked status. |
| Read block status/list | Current server state so controls remain accurate after refresh and on another device; pagination if applicable. |
| Unblock user | Target user ID and confirmed updated state. |

Also specify authorization, supported reasons, error/rate-limit responses, whether blocking is directional, and its effect on existing conversations and active rides. The server must enforce messaging restrictions; hiding messages on one device is not equivalent to blocking a user. Reports need a moderation destination and handling process.

Once those contracts are supplied, the remaining frontend work is a shared report-reason dialog and block/unblock confirmation in chat/public profiles, bindings through the existing domain/use-case/repository pattern, loading/error handling, and mock API tests. Confirmation UI must update only after backend acknowledgement.

## Scope status

| Priority | Status |
|---|---|
| 1. Secure token storage | Android implementation and regression tests added; real-device Keystore validation remains. |
| 2. Preserve selected seat type | Client fallback removed and regression updated; backend enum confirmation remains. |
| 3. Booking retry safety | Client in-session key reuse/concurrency guard added; server deduplication and restart-safe reconciliation remain incomplete. |
| 4. Chat identity | Guessed targets removed; invalid IDs rejected; regression tests added. |
| 5. Report/block | Awaiting backend API contract before UI actions can truthfully submit/enforce anything. |

## App validation — 9 November 2026

`testDebugUnitTest`, `testReleaseUnitTest`, `testAndroidHostTest` and `assembleDebug` passed. Results: 162 shared tests and 7 tests in each Android variant (176 executions total), with zero failures/errors/skips. Storage tests use injected preference stores to cover Keystore failure, migration failure, stale credentials, restart/logout and successful encrypted-store writes. They do not replace real-device Keystore validation. Retry tests validate client request IDs and payloads with MockEngine; they do not prove server deduplication. No backend, device or iOS validation was performed.
