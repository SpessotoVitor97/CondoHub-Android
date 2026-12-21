# CondoHub-Android

Android port of [CondoHub](https://github.com/SpessotoVitor97/CondoHub), built with Kotlin and Jetpack Compose.

## Build and run

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` to your SDK directory or open the project in Android Studio.

Start the local backend from the [CondoHub-API main branch](https://github.com/SpessotoVitor97/CondoHub-API/tree/main) with `docker compose up --build -d --wait`. The debug app defaults to `http://10.0.2.2:8080` (emulator-to-host loopback). To use another server, pass `-PcondohubApiBaseUrl=https://your-api-host` at build time. Non-debug builds require an HTTPS URL; local HTTP is for debug only.

```sh
./gradlew testDebugUnitTest assembleDebug lint
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On first launch, sign in with the resident demo account from the backend README. The app restores an unexpired session after a relaunch and clears it on sign-out or an authenticated HTTP 401. The API issues one-hour tokens and offers no refresh endpoint.

The app reads its home, visitors, deliveries, reservations, maintenance, payments, documents, notifications, community, profile and apartment data from the API. Resident writes are supported for visitors, reservations, maintenance, community posts, and reading announcements and notifications. Profile apartment data includes household members, pets and vehicles. Staff and administrator apartment pickers search units server-side via `/api/v1/apartments/search` (matching unit number, building or resident name). Reservation availability displays anonymized building-wide booked times when the server supports the availability endpoint; older servers fall back to the signed-in account's visible reservations. Residents and administrators load the facility time zone from `/api/v1/condo/settings`, falling back to the device time zone when unavailable (such as for staff accounts until the backend opens `/condo/settings` to staff).

Accounts are provisioned by condominium administrators; the Android app has no public sign-up. Only concierge staff can mark a parcel as picked up in the app; residents can view its status. Payments are read-only in the live app until the backend supports starting a payment provider checkout. Concierge actions, push delivery, and document download remain placeholders; emergency calling stays device-local. The API's administrative screens and messages have no equivalent in the Android baseline.

## Foundation entry points

- `navigation/AppRoot.kt`: authentication gate, tab bar and screen routes.
- `design/`: shared Compose components and light/dark theme tokens.
- `domain/`, `data/` and `services/DependencyContainer.kt`: models, repository contracts, API adapters, demo test doubles and dependency wiring.
- `res/values/strings.xml`: Brazilian Portuguese is the default language.
