# Android build environments

Android's backend is selected by generated `BuildConfig.APP_ENVIRONMENT`, declared in `androidApp/build.gradle.kts`:

| Build type | Environment | Default API URL |
|---|---|---|
| debug | DEV | https://j6w0b5nf-8000.inc1.devtunnels.ms |
| release | PROD | https://api.juko.app |

`JukoApplication` calls `configureAppForBuild()` before starting Koin or requesting network services. It applies the generated environment and debug flag, resets any previous custom URL override, and rejects a non-PROD environment in a non-debug build. API keys and credentials are not selected by this setting.

The shared configuration still declares DEV as its initial default. Android overrides it during startup. iOS startup selection is outside this change and needs separate platform validation. STAGING remains available in the shared enum but has no dedicated Android build type in this change.

## Regression checks

Run both variants; running only debug tests does not validate release configuration:

`gradle.properties` sets `android.onlyEnableUnitTestForTheTestedBuildType=false` so AGP 9 creates the release unit-test task as well as debug. See the [AGP 9 behavior changes](https://developer.android.com/build/releases/agp-9-0-0-release-notes).

```powershell
.\gradlew.bat :androidApp:testDebugUnitTest :androidApp:testReleaseUnitTest :shared:testAndroidHostTest :androidApp:assembleDebug
```

The app unit tests execute the same startup configuration function used by the Application and check the effective API URL, debug flag and removal of an existing development-server override. The release variant must resolve to `https://api.juko.app`.

These checks validate configuration, not server availability. Verify production backend deployment and device behavior before distributing a release. Do not change release back to DEV to work around an unavailable production server. `AppConfig.setServerUrl()` remains an explicit runtime API; this change resets overrides at startup rather than removing that shared capability.

## Validation recorded on 8 November 2026

- Debug and release each executed both new startup regression tests successfully (4 checks total).
- Generated debug BuildConfig selected DEV; generated release BuildConfig selected PROD.
- Android debug APK rebuilt successfully.
- Shared host-test task passed using up-to-date results; the unchanged shared source had 155 tests freshly passing earlier in the baseline inspection.
- No signed release package, production API availability check, device test or iOS test was performed.
