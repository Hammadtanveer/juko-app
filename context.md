# Juko — Detailed Project Context

Last reviewed: 2026-11-09 (Asia/Calcutta). Repository: `D:\Projects\Juko`.

FCM login update (2026-11-09): the owner confirmed Swagger login's nullable `device_id` means the Firebase FCM registration token. Android supplies the existing cached token or waits up to five seconds for initial acquisition. Email/password login sends the available token as `device_id`, or null when unavailable. No hardware identifier or new permission is used. Token changes are read on subsequent logins; registration refresh while already signed in needs a separate confirmed backend API. OTP/signup contracts and iOS token setup were not changed. Validation: debug APK built, 166 shared tests and 12 tests in each Android variant passed (190 executions total); actual backend token registration and device delivery were not tested.

Safety update (2026-11-09): Android secure-storage failures now use memory-only sessions rather than plaintext preferences; migration verifies encrypted writes. Client seat-type fallback and guessed chat targets have been removed. Pending booking IDs are reused only within the running repository instance, with overlapping/changed unresolved requests guarded. Server idempotency and restart-safe reconciliation are not yet verified. Report/block remains awaiting the backend team's API contract; no fake moderation endpoints or success states were added. See `docs/BACKEND_SAFETY_HANDOFF.md`. The original inspection limits below are historical; fresh validation is recorded with the implementation handoff.

Environment update (2026-11-08): Android now reads its environment from build-generated configuration: debug selects DEV, release selects PROD. Startup resets custom URL overrides and rejects a non-PROD environment in non-debug builds. See `docs/BUILD_ENVIRONMENTS.md` and the Android variant regression tests. Other sections retain their stated inspection scope.

## 1. Purpose and evidence

This document is the working context for future development and handover. It combines the owner's supplied handover with inspection of the current frontend source, Gradle configuration, manifest, repositories, and project documentation. Source observations describe implementation, not proof that a feature works against a deployed backend.

No existing `context.md` was found in the project or this chat workspace during inspection. This document establishes it. No application code was changed. No build, automated tests, device tests, live API checks, or store-policy/legal audit was performed for this documentation update. Git status could not be read because repository access was denied by the sandbox; branch, HEAD, and working-tree cleanliness are unverified.

Evidence priority: current executable source/configuration for implementation; owner decisions for product intent; dated handovers for historical rationale; older checklists for background only. Where these disagree, preserve the disagreement explicitly rather than silently treating a historical rule as the current contract.

## 2. Product identity and scope

- Name: Juko. Android application ID and namespace: `in.co.juko`; shared Android namespace: `in.co.juko.shared`.
- Peer-to-peer intracity/intercity carpooling and ride sharing for India; INR fares and Indian phone-number flows.
- Owner-stated audience: adults 18+, with a valid driving licence required for drivers. Enforcement must be validated separately.
- Android is the immediate publication focus; Kotlin Multiplatform shares application code and UI with an existing iOS host. Production readiness is not established by this document.
- Owner decision: publish through a personal Google Play Developer account.
- Owner identifies the backend as Python/Django REST Framework. This inspected repository contains the mobile client; server implementation, retention, authorization, and moderation behavior were not verified.
- Payments are described as direct between co-travelers/cash. Booking DTOs default `payment_mode` to `1`; no payment-gateway dependency was identified in the inspected build files.

## 3. Current build configuration

Source: `gradle/libs.versions.toml`, module Gradle files, wrapper properties.

| Item | Configured value |
|---|---|
| Kotlin | 2.4.10 |
| Compose Multiplatform | 1.11.1 |
| Material 3 | 1.11.0-alpha07 |
| Android Gradle Plugin | 9.0.1 |
| Gradle wrapper | 9.1.0 |
| Android min / target / compile SDK | 26 / 36 / 36 |
| Android app version | versionCode 1; versionName 1.0 |
| Kotlin JVM target / Java source and target | 11 |
| Ktor | 3.0.1 |
| Kotlinx serialization / coroutines / datetime | 1.7.3 / 1.9.0 / 0.6.1 |
| Voyager | 1.0.0 |
| Koin core / Koin Compose | 3.4.0 / 1.0.4 |
| Coil | 3.0.4 |
| Firebase BoM / Google Services plugin | 33.7.0 / 4.4.2 |
| Android security crypto | 1.1.0-alpha06 |
| iOS targets | iosArm64, iosSimulatorArm64 |
| Shared iOS framework | `Shared`, static |

These are repository declarations, not independently validated compatibility claims. The old handover's target/compile SDK 34 is stale. Its JDK 17 statement must not be confused with the current JVM bytecode target of 11; the installed build JDK was not checked. Firebase 33.7.0 is the BoM version, not an independently pinned messaging-library version.

Release enables minification and resource shrinking and references `androidApp/proguard-rules.pro`. Signing, generated release artifacts, and shrinker behavior still require validation.

## 4. Code map and entry points

```text
androidApp/
  build.gradle.kts
  src/main/AndroidManifest.xml
  src/main/kotlin/in/co/juko/
    JukoApplication.kt
    MainActivity.kt
    notifications/JukoFirebaseMessagingService.kt
  src/main/res/xml/  network security and backup rules
shared/
  src/commonMain/kotlin/in/co/juko/App.kt
  src/commonMain/kotlin/com/juko/app/
    di/AppModule.kt
    core/
      config/          runtime environment and Places settings
      data/            auth, token, ride and recent-search state
      data/repository/ search, ride, booking implementations
      domain/repository/ repository contracts
      network/         HTTP factory, auth, result handling, DTOs
      location/        Google Places services and data source
      model/           ride and route models
      storage/         platform persistence contracts
      presentation/    theme and reusable Juko components
      util/            logging and image picking
    feature/
      auth/ home/ postride/ search/ rides/ profile/
      inbox/ notifications/ sidebar/ main/
  src/androidMain/    OkHttp, encrypted tokens, storage, image picker
  src/iosMain/        Darwin, Keychain tokens, storage, image picker, UI host
  src/commonTest/     shared test sources
iosApp/              SwiftUI host, Xcode project, Info.plist, assets
docs/                architecture, API, UX, validation and historical handovers
.github/instructions/juko-architecture-rules.instructions.md
```

Important corrections to the pasted map: publishing is `feature/postride`, messaging is `feature/inbox`, driver/profile functionality is primarily under `feature/profile`, UI foundations are `core/presentation`, and the HTTP entry is `HttpClientFactory.kt`.

Android startup initializes platform context, debug configuration, restored ride state, Koin, auth state, and the notification channel; it fetches and caches an FCM token. `MainActivity` supplies the Places key from BuildConfig. Shared `App()` initializes auth from stored tokens, retrieves profile when a token exists, applies `JukoTheme`, and opens a Voyager Navigator at `MainContainerScreen`.

## 5. Architecture and development conventions

The prescribed architecture is MVVM + Clean Architecture with unidirectional State/Event/SideEffect contracts. Voyager is actually integrated, rather than merely a possible navigation style. Koin modules include `coreModule`, `repositoryModule`, `authModule`, and `postRideModule`.

- Presentation calls domain use cases; data implements domain contracts. Keep Ktor and Compose outside pure domain models and contracts in new work.
- Keep network operations in repository/data implementations, not ViewModels or Composables.
- Use Voyager ScreenModel conventions, observable state, and one-off effects as specified in `docs/coding_conventions.md`.
- Reuse Juko components, `LocalSpacing.current`, and `MaterialTheme.colorScheme`; consult `docs/stitch_screen_specs.md` and `docs/component_library.md` for UI work.
- Register dependencies in the existing Koin graph.
- Shared code must remain platform-neutral; use expect/actual boundaries for native services.

These are intended conventions, not a claim of complete compliance. For example, current ChatRepositoryImpl uses presentation message/conversation models, and several screens manage their own coroutine work. Treat this as existing architectural debt rather than copying it into new domain contracts.

Repository bindings verified in AppModule: SearchRepositoryImpl, RideRepositoryImpl, BookingRepositoryImpl, ProfileRepositoryImpl, ChatRepositoryImpl. Profile use cases include profile fetch/update, driver-details create/update, vehicle CRUD, and account deletion. Chat has inbox, history, send, and mark-read use cases.

## 6. Networking and runtime environments

Source: `core/config/AppConfig.kt`, HTTP factories, `JukoApplication.kt`.

| Environment | Configured base URL |
|---|---|
| DEV | https://j6w0b5nf-8000.inc1.devtunnels.ms |
| STAGING | https://staging-api.juko.app |
| PROD | https://api.juko.app |

**Android startup now selects DEV for debug and PROD for release via BuildConfig.APP_ENVIRONMENT.** The shared AppConfig initial default remains DEV; Android applies its build setting before initializing networking. Startup clears an existing custom URL override. Explicit runtime overrides remain available through `customBaseUrl` / `setServerUrl()`. These URLs are configuration values; reachability was not tested. iOS environment selection requires a separate platform review.

Ktor uses OkHttp on Android and Darwin on iOS; JSON parsing tolerates unknown keys, lenient input, default encoding, and coerced input values. Central Bearer auth loads persistent tokens and refreshes through `/v1/users/token/refresh/`. Code distinguishes definitive rejection from transient server/network failures so temporary refresh failures retain credentials. Inspect `HttpClientAuthConsistencyTest.kt` when changing this behavior.

Requests commonly include `Product: ride_sharing`, `X-Product: ride_sharing`, and `X-Tunnel-Skip-Anti-Phishing-Page: 1`. Bearer preemptive sending is scoped to the configured backend host and excludes auth endpoints. Do not leak credentials into Google Places calls.

Android network security disallows cleartext by default and permits it only for `10.0.2.2`, `localhost`, and `127.0.0.1`. The old audit's blanket cleartext claim is stale.

## 7. API map verified in current repositories

Paths below reflect client code, including trailing slashes as written. Confirm changes against the actual server contract.

| Operation | Method and path |
|---|---|
| Login / register | POST `/v1/users/login/`, `/v1/users/register/` |
| Verify / resend OTP | POST `/v1/users/otp/verify/`, `/v1/users/otp/resend/` |
| Forgot / reset / change password | POST `/v1/users/forgot-password/`, `/v1/users/reset-password/`, `/v1/users/change-password/` |
| Refresh tokens | POST `/v1/users/token/refresh/` |
| Retrieve / update / delete account | GET `/v1/users/retrieve/`; PUT `/v1/users/update/`; DELETE `/v1/users/delete/` |
| Create / update driver details | POST `/v1/drivers/driver-details/create/`; PUT `/v1/drivers/driver-details/update/{id}/` |
| Create / retrieve vehicle | POST `/v1/drivers/vehicle-details/create/`; GET `/v1/drivers/vehicle-details/retrieve/{id}/` |
| Update / delete vehicle | PUT `/v1/drivers/vehicle-details/update/{id}/`; DELETE `/v1/drivers/vehicle-details/delete/{id}/` |
| Search rides | POST `/v1/rides/search/` |
| List / retrieve rides | GET `/v1/rides/list/`; GET `/v1/rides/{id}/retrieve/` |
| Create / update ride | POST `/v1/rides/create/`; PUT `/v1/rides/{id}/update/` |
| Create / list passenger bookings | POST `/v1/rides/bookings/create/`; GET `/v1/rides/bookings/list/` |
| Retrieve booking | GET `/v1/rides/bookings/{id}/retrieve` (no trailing slash in current code) |
| Driver passenger list | GET `/v1/rides/{id}/driver/bookings/` |
| Customer / driver booking update | PUT `/v1/rides/customer/bookings/{id}/update/`, `/v1/rides/driver/bookings/{id}/update/` |
| Create / list ratings | POST `/v1/feedbacks/ratings/create/`; GET `/v1/feedbacks/ratings/list/` |
| Inbox / send message | GET `/v1/messaging/inbox/`; POST `/v1/messaging/messages/` |
| Chat history / mark read | GET `/v1/messaging/rides/{rideId}/chat/{userId}/`; POST same path + `read/` |

The owner's generic `/v1/auth/request-otp/`, `/v1/auth/verify-otp/`, `/v1/driver/details/`, and `/v1/driver/vehicles/create/` examples do not match these inspected client paths. Do not implement against those examples without backend confirmation.

## 8. User journeys and current implementation

**Authentication:** Email/password login, registration, OTP verify/resend, password recovery/reset/change have repository code and screens/use cases. Registration supports multipart submission. Owner describes WhatsApp/SMS/email OTP channels; provider delivery and full channel coverage were not tested. No social-login integration was identified in inspected build configuration.

**Search and discovery:** Home uses location autocomplete, destination/date search and ride cards; search and detail screens connect to repositories. Places support exists in `GooglePlacesDataSource.kt` and `PlacesAutocompleteService.kt`. Android reads `GOOGLE_PLACES_API_KEY` from local.properties into BuildConfig. Missing keys use a placeholder and produce a build warning. `useBackendPlacesProxy` defaults to false; proxy capability must not be described as enabled by default. Never copy actual keys into this context.

**Publishing:** Route, details, review, published detail, and edit screens exist. PostRideViewModel and DriverProfileManager coordinate publishing/profile readiness. Product intent includes route stops, departure, vehicle, seats, prices, luggage and ride preferences. Exact backend validation and approval enforcement need server/device checks.

**Profile and vehicles:** Own profile, public profile, add/edit vehicle screens and driver-details flows exist. ProfileRepositoryImpl contains real multipart upload branches for profile, licence and vehicle data, with JSON branches when appropriate. Older documentation claiming uploads and profile repositories are entirely missing is obsolete.

**Bookings and My Rides:** Booking creation/list/retrieve/update and driver passenger operations exist. Shared ride state caches and synchronizes results. MyRidesScreen polls at approximately 12 seconds while its polling effect is active. The October handover specifies tabs Publish, Booking, History; verify screen behavior when changing navigation.

**Chat:** Inbox, chat history, sending and mark-read use REST APIs. ChatScreen polls approximately every 5 seconds while active. This is not evidence of a WebSocket transport. Failed HTTP sends return failure; a successful response without message data currently constructs a local message representation.

**Notifications:** Firebase Messaging and Analytics are dependencies. Android FCM service creates high-importance channel `juko_alerts_channel`, currently named `Juko Notifications`, stores registration tokens in `juko_fcm_prefs`, and displays notification/data-payload content. Startup also fetches the token. Email/password login now sends an available FCM token in the backend's `device_id` field. Raw FCM values are no longer logged and `device_id` is redacted by the shared logger. Backend registration, rotation sync while signed in, actual device delivery and notification deep-link routing still need verification before claiming end-to-end delivery.

**Sidebar and legal UI:** Ratings, Help, Change Password, Terms and Conditions, and Data Protection screens exist. Presence of a viewer is not proof the text is legally complete or approved.

**Deletion:** Account deletion calls DELETE `/v1/users/delete/`; a DeleteAccountUseCase and profile confirmation UI exist. Verify complete local cleanup and server deletion/retention behavior end to end. The external deletion-request webpage remains an owner-listed task.

## 9. Ride and booking invariants, including unresolved conflicts

Product intent in PROJECT_SPECIFICATIONS.md: one origin, optional ordered pickup stops, one fixed final destination; passengers board at origin or a stop and travel forward to the final destination. Vehicle UI intent: 5/7 seats, maximum three photos, no AC selector. Editing intent: permitted before bookings, locked once bookings exist. These constraints need enforcement checks in both client and server.

The newer `docs/SESSION_HANDOVER_AND_STATE.md` (2026-10-18) supersedes the original roadmap's client-calculated proportional fares: use backend-returned origin price, stop-specific `price_per_seat`, applicable front-seat surcharge and `whole_car_price`. Never invent prices from remaining distance. Preserve authoritative `front_seat_is_available`, including false even when a surcharge exists. Preserve real pickup/destination coordinates and fail explicitly if valid locations cannot be resolved. Booking failures must not become local success; current creation code returns failures and updates local ride state after API success.

**Critical seat-type conflict:** the October handover says front seat = 1 and normal = 2. Current BookingRepositoryImpl explicitly sends front seat = 2 and normal = 1. Current source also builds one request with `seatsBooked = seats`, rather than showing the handover's described front/normal split at that call site. Client seat-type fallback has now been removed; invalid choices are surfaced as errors and known unavailable front seats are rejected. Treat backend enums and multi-seat behavior as unresolved until verified with the backend/schema. Do not change enum values based on historical prose alone.

The current individual-seat path normalizes requested booking type 2 to 1; historical intent reserves type 2 for whole-car booking. A complete whole-car flow is not established by that normalization. Validate it separately. The presence of AtomicBookingTest does not prove split requests or server concurrency are atomic.

## 10. Data handling and permissions

- Android token storage uses EncryptedSharedPreferences with Android Keystore MasterKey, AES256_SIV keys and AES256_GCM values; code includes legacy migration and in-memory state. Do not infer guaranteed hardware backing from a class comment.
- iOS token storage currently uses Apple Keychain Services (`kSecClassGenericPassword`), not the NSUserDefaults described in the old audit. Keychain usage alone does not establish Secure Enclave storage.
- Recent-search and ride state have platform persistence implementations; these are distinct from encrypted authentication credentials. Review storage contents when defining deletion and privacy statements.
- Android backups are disabled in the manifest, which also references explicit backup/data-extraction rule resources.
- Declared permissions: INTERNET, ACCESS_NETWORK_STATE, CAMERA, READ_MEDIA_IMAGES, READ_MEDIA_VISUAL_USER_SELECTED, READ_EXTERNAL_STORAGE through API 32, WRITE_EXTERNAL_STORAGE through API 28, ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION, POST_NOTIFICATIONS.
- No ACCESS_BACKGROUND_LOCATION is declared. Manifest declaration does not establish runtime requests or actual collection behavior.
- Data relevant to privacy review includes profile/contact data, date of birth/gender as owner-described fields, photos, driving-licence information/images, vehicle details, pickup/destination/search data, bookings, messages, ratings, FCM device tokens and analytics. Actual collection, sharing, retention and processor settings must be confirmed before publishing disclosures.

## 11. Release work and open questions

Owner-listed priorities, still pending unless confirmed elsewhere:

1. Implement Report User and Block User entry points in chat/public profiles with backend enforcement. Targeted source search found no `reportUser`, `blockUser`, `Report User`, or `Block User` matches; this is not a complete moderation audit.
2. Prepare a privacy policy, public account/data-deletion webpage and Google Play Data Safety answers based on verified behavior.
3. Confirm legal developer name/address, official support email, and any applicable grievance/contact details. `support@juko.app` was an example, not a verified address. Determine legal obligations with current authoritative guidance when undertaking compliance work; the supplied handover is not legal authority.
4. Resolve seat-type and multi-seat contract conflicts, and exercise availability, pricing, request acceptance/cancellation and concurrent bookings.
5. Android build-specific environment selection is implemented; verify production API availability and release-device behavior. Review iOS selection separately.
6. Verify FCM server registration and delivery, runtime permissions, deletion cleanup, release signing/shrinking, and device behavior.
7. Validate iOS on macOS/Xcode and devices; presence of targets and native implementations does not establish App Store readiness.

No readiness percentage or store-approval guarantee is assigned here.

## 12. Validation and useful commands

Run from the project root on Windows with the required Android SDK and compatible build JDK:

```powershell
.\gradlew.bat :androidApp:assembleDebug
.\gradlew.bat :shared:testAndroidHostTest
```

README also documents `:shared:iosSimulatorArm64Test`; iOS builds/tests require a suitable macOS/Xcode environment. Inspect available Gradle tasks if plugin updates change task names.

Existing shared test sources include NetworkFoundationTest, HttpClientAuthConsistencyTest, AuthRepositoryTest, LoginViewModelTest, AuthStateManagerTest, DtoSerializationTest, RepositoryIntegrationTest, AtomicBookingTest, RideCoordinateResolutionTest, RideStatePersistenceTest, PlacesAutocompleteConcurrencyTest, ProfileRepositoryTest and JukoLoggerTest. Their current pass/fail status is unverified. The October handover's 29/29 task result is historical and must not be reported as a fresh test run.

## 13. Documentation maintenance

Read `.github/instructions/juko-architecture-rules.instructions.md` and `docs/coding_conventions.md` before code changes. Use API DTOs/repositories plus the server schema for contract decisions. Consult `docs/SESSION_HANDOVER_AND_STATE.md` for booking rationale, and UI/design/validation references under docs for intended behavior.

README is largely scaffold guidance. PROJECT_SPECIFICATIONS.md and API_INTEGRATION_READINESS.md contain outdated completion checkboxes, endpoint examples, security descriptions and readiness claims. Do not carry these forward as verified facts.

After meaningful changes, update this file with the date, behavior changed, evidence paths, validation actually performed and remaining uncertainties. Keep secrets, user records, licence images, tokens, signing material and local machine credentials out of context documentation.
