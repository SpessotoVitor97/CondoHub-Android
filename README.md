# CondoHub-Android

Android port of [CondoHub](https://github.com/SpessotoVitor97/CondoHub), built with Kotlin and Jetpack Compose.

## Build and run

Use JDK 17, Android SDK Platform 35 and Build Tools 35.0.0. Set `ANDROID_HOME` to your SDK directory or open the project in Android Studio.

```sh
./gradlew testDebugUnitTest assembleDebug lint
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The app starts in the signed-in demo on **Início**. All five tabs lead to placeholders; feature screens and onboarding come next. The demo uses an in-memory, date-relative baseline for predictable scenarios. The original iOS JSON fixtures are bundled separately under `app/src/main/assets/mockdata` and decoded by `MockDataAssets`.

## Foundation entry points

- `navigation/AppRoot.kt`: authentication gate, tab bar and screen routes.
- `design/`: shared Compose components and light/dark theme tokens.
- `domain/`, `data/` and `services/DependencyContainer.kt`: models, repository contracts, mock implementations, use cases and dependency wiring.
- `res/values/strings.xml`: Brazilian Portuguese is the default language.
