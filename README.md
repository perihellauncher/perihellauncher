# Perihel Launcher

An open-source Android launcher with a tabbed app drawer and a dock on the side of the screen.

> Status: early development (0.1). Not ready for daily use yet.

## Features in 0.1

- A calm middle screen: clock, date, a search bar at the bottom and nothing else.
- A vertical dock against the right edge with up to 9 apps and a button that opens the app drawer.
- An app drawer to the right of the middle screen: an A-Z list with letter headers and an alphabet bar.
- Offline search through your apps. Accents and case are ignored, and initials work ("gm" finds Google Maps).
- Work profile apps, marked with the briefcase badge.
- Swipe down on the middle screen to open the notifications.
- English and Dutch.

See the design document for what comes next: tabs in the drawer, desktops, a page with your most used apps and contacts, themes and more.

## Building

Requirements: JDK 17 or newer and the Android SDK (Android Studio installs both).

```
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. Every push to GitHub also builds a debug APK; download it from the run's artifacts on the Actions tab.

Tests:

```
./gradlew :core:test                      # logic: sorting, search, dock
./gradlew connectedDebugAndroidTest       # on an emulator or phone
```

## Project layout

- `core/`: plain Kotlin logic without Android, unit-tested on any JVM.
- `app/`: the Android app (Kotlin, Jetpack Compose, Material 3).

## Translations

Texts live in `app/src/main/res/values/strings.xml` (English) and `values-nl/` (Dutch). A new language is a new `values-xx/strings.xml` folder plus its code in `localeFilters` in `app/build.gradle.kts`.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
