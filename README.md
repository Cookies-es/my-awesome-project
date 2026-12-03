# Cookie Launcher 1.0

A lightweight hybrid Android launcher built with Kotlin and Jetpack Compose, targeting Android 8.0+ and tested by CI on Android SDK 35.

## Features
- Home screen and full app drawer with search.
- Grid/list app drawer layouts.
- Long-press drag-and-drop icon reordering, saved locally.
- Folders containing selected apps.
- Icon shape selector (Circle / Squircle / Rounded) and size control.
- Rename app labels with the built-in icon editor.
- Native Android AppWidgetHost integration: add and remove real widgets from installed apps.
- Light/dark theme and optional launch transition.
- No analytics, ads, network permission, or persistent background service.

## Build
GitHub Actions runs on every push to the default branch and uploads `CookieLauncher-debug.apk` as an artifact.
Open Actions → Build Cookie Launcher APK → Artifacts.

## Device notes
Minimum Android 8.0 (API 26), target/compile SDK 35, Java 17. Intended for phones including realme C55 / Android 15. Battery use depends on the widgets the user chooses; Android widgets may update according to their own providers.
