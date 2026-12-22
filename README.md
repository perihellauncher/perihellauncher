# Perihel Launcher

An open-source Android launcher with a tabbed app drawer and a dock on the side of the screen.

> Status: beta (0.5). Usable, but expect changes between versions.

## Features

- A calm middle screen: clock, date, a search bar at the bottom and nothing else.
- A vertical dock against the right edge with up to 9 apps. Drag apps onto it from the drawer, a folder or the search results; long-press a dock icon for its menu. The app drawer button can be hidden.
- An app drawer to the right of the middle screen: an A-Z list with letter headers and an alphabet bar.
- **Tabs in the drawer:** make your own tabs, plus the built-in "Unsorted" (apps in none of your tabs) and "All apps" tabs. An app can be in several tabs. Swipe or tap the tab bar to switch; the drawer opens on the first tab or the one you used last.
- **Folders in the drawer:** drop an app on another app to make a folder; drag apps in and out.
- **Rename and hide apps:** the pencil in an app's menu renames it and picks its tabs; hidden apps are left out of the drawer and search.
- **Desktops:** swipe up on the middle screen for your desktop pages, down to go back. Put apps anywhere on an adjustable grid (4 × 6 by default), make folders by dropping one app on another (swipe up on a folder opens its first app), and add pages by holding an icon at the right edge. While dragging from the drawer or search, hold the app on the "Desktop" button to get there.
- **Left page:** swipe right from the middle screen. In the lower half, within thumb reach: your starred contacts (tap for the contact, or call and text in one tap) and your 12 most used apps, counted by Perihel itself.
- **Search contacts and text messages:** besides apps, the search can find contacts and words in your text messages. Each source is a separate switch; contacts and messages are off until you turn them on and allow access. Everything stays on the phone.
- **Notification badges:** optional, off by default. A dot or the number of notifications, in the corner you choose. Perihel only counts notifications per app and never reads them.
- **Look:** follow the system or choose light or dark, with a Quick Settings tile and a switch in the middle screen's menu. Colours from the wallpaper (Material You) or your own colour, pure black for AMOLED screens, adjustable transparency for the dock, the drawer and folders/search, and an optional blur of the wallpaper behind the drawer, folders and search.
- **Work profile:** work apps get their own "Work" tab with the work badge, unless you sort them into one of your tabs. Paused work apps turn grey; tapping one turns work apps back on.
- Long-press menu with app info, uninstall and the app's own shortcuts.
- Offline search through your apps. Accents and case are ignored, and initials work ("gm" finds Google Maps).
- Work profile apps, marked with the briefcase badge.
- Swipe down on the middle screen to open the notifications.
- Settings behind the Perihel icon in the drawer.
- English and Dutch.

## Roadmap

| Version | Content |
|---|---|
| 0.1 ✓ | Middle screen with clock, dock on the right, A-Z drawer, app search, notifications swipe |
| 0.2 ✓ | Drawer tabs (own, Unsorted, All apps), folders in the drawer, hide and rename apps |
| 0.3 ✓ | Desktops below the middle screen: several pages, adjustable grid, drag and drop, folders |
| 0.4 ✓ | Left page with most used apps and favourite contacts, search in contacts and SMS, notification dots, work profile tab |
| 0.5 ✓ | All theme options: Material You or your own colour, light/dark (follow the system, or a quick switch in Quick Settings and on the middle screen), AMOLED pure black, transparency, blur. In search, a long press on an app shows the same menu as in the drawer (app info, uninstall, edit) |
| 0.5.1 | Grid editor as in the [reference](docs/reference/nova-desktop-grid.png): a live preview of the grid with + and − for columns and rows, separately for desktops, drawer and dock, plus subgrid positioning (place icons on half cells). Endless scrolling of the dock (after the last dock page comes the first again), switchable on and off |
| 0.5.2 | Icon gestures: tap opens the app, swiping up (or down) on the same icon runs an action you choose per icon, such as an app shortcut (for example a new WhatsApp chat), another app, or a folder that stays hidden behind the icon (cover folder). Works in the dock, on the desktops and in the drawer |
| 0.5.3 | Screen gestures on the empty background, each with an action you choose: for example double tap to lock the screen (through an accessibility service, so fingerprint unlock keeps working), pinch for the settings, two-finger swipe down. Gestures on the dock: swipe up or down over the dock for brightness or volume, or to jump to the last desktop (an option, because the same swipe also scrolls between dock pages) |
| 0.5.4 | Fast scroll in the A-Z drawer: slide your thumb over the letter bar, a big letter pops up and every new letter gives a subtle vibration (can be switched off) |
| 0.5.5 | Extra dock pages, dock on the left |
| 0.5.6 | Automatic tabs, optional AI sorting, backup and restore |
| 0.6 | Widgets (also the clock), icon packs, Samsung Secure Folder, the app drawer button also as a widget, drop the odd "put back" menu |
| 0.6.1 | Icons: size in % separately for every place (middle screen, dock, desktops, drawer, folders, left page, search). Icon shapes as in the [reference](docs/reference/nova-icon-shape.png): round, squircle, rounded square, flower, more shapes and a custom one; reshape legacy icons, icon shadow on or off, wiggle while dragging |
| 0.6.2 | Fonts: choose the font for clock, labels and search. Two or three open fonts ship with Perihel; more come from an optional online catalogue with a live preview of every font, which downloads only the font you pick (open OFL fonts, straight from the public Google Fonts collection on GitHub, without Google Play services). Your own .ttf/.otf file works too. Or "follow the system font": Perihel uses the font chosen on the phone itself (for example the Samsung font style). This is the default. Size and weight adjustable |
| 0.6.3 | Widget stacks: several widgets of the same size on top of each other, swipe through them horizontally or vertically. Widgets without the default padding, and widgets that may overlap, for tight custom setups |
| 0.7 | Wallpaper "Sun of today", without Muzei (its last release is years old): Perihel fetches a fresh image of the sun every day and sets it itself through WallpaperManager. Two sources: NASA/SDO (sharpest, up to 4096 px, but sometimes hours behind) and NOAA GOES SUVI (near real time); Perihel takes the most recent image, or you pick one source. Placement: the sun sits partly outside the screen in a corner or at an edge you choose (for example only the upper-left quarter visible), with adjustable zoom; the rest stays black. Centred and fully visible is also a choice. Adjustable wavelength (colour of the sun) and refresh time, Wi-Fi only option, a wink around the perihelion in early January. In the spirit of Muzei: adjustable blur and dim, separately for home and lock screen; double tap on empty space shows the image sharp for a moment; long press for info about the image (date, wavelength, source) and "next image". Dock and tab colours taken from the wallpaper |
| 0.8 | Confirmation lock, switched on or off per widget: the first tap asks for a confirmation before it reaches the widget, for switches you don't want to hit by accident, such as a garage door. Per widget you choose how: hold (a ring fills up), slide, a Yes/No question, or fingerprint |
| 0.8.1 | Wider search, inspired by the [reference](docs/reference/nova-search-integrations.png): calendar events, settings pages, files on the phone and app shortcuts, each source with its own switch and off by default. The search bar also works as a calculator: type a sum such as 12*7+3 and see the answer straight away, tap to copy it. Unit conversion such as `150 km in miles` or `20 C in F`, and currency conversion with daily exchange rates from the European Central Bank (only fetched when you switch it on). Option: open an app straight away when only one search result is left |
| 0.8.2 | Search in your own content at connected services, as in the reference: for example Slack and Discord (channels, DMs), Dropbox, OneDrive and Google Drive (your files), GitHub (your repositories and pull requests), Deezer and Spotify (your playlists), Twitch (channels you follow). Every service is an option you switch on yourself and sign in to; nothing is shared with anyone else. No web search: for that you can place the Google search bar widget (after 0.6) |
| 0.9 | Polish, translations checked, ready for F-Droid |
| 1.0 | More languages next to English and Dutch: Chinese (Mandarin, simplified), Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian, Urdu, Indonesian, German, Japanese and Turkish. Right-to-left support for Arabic and Urdu, with a mirrored layout. Translations can come in through an open translation platform such as Weblate |

The order can still change.

## Releases

Signed APKs are on the [Releases](../../releases) page. Versions before 1.0 are published as pre-release (beta). Debug builds from the Actions tab are called "Perihel-debug" and install next to a release, so both can be on one phone.

## Testing and feedback

Testers are welcome. To get every new beta automatically, install [Obtainium](https://github.com/ImranR98/Obtainium) and add `https://github.com/perihellauncher/perihellauncher` with "Include prereleases" switched on. Or download the APK from the Releases page.

Perihel replaces your home screen. To go back to your old launcher, tap **Default home app** at the top of Perihel's settings and pick it again (or use the phone's Settings → Apps → Default apps → Home app). Your Perihel layout is not backed up yet (that comes in 0.5.6), so a reinstall starts from scratch.

### Play Protect warning

Because Perihel is not installed from the Play Store, Google Play Protect may warn about it or block the install. That is caused by two permissions in the app, both for optional features that are **off by default**:

- **Search in text messages** (`READ_SMS`): Settings → Search → Text messages. Perihel only reads messages to show matches in the search, on your phone.
- **Notification badges** (notification access): Settings → Notification badges. Perihel only counts notifications per app and never reads them.

Google treats these two permissions as risky for apps from outside the Play Store, whether or not you switch the features on. The code is open, so you can check what Perihel does with them.

What to do:

1. When Play Protect warns, tap **More details → Install anyway**.
2. If it blocks the install, open the Play Store → your profile picture → **Play Protect** → ⚙ and switch off **Scan apps with Play Protect** for a moment. Install Perihel, then switch it back on.
3. To use badges or SMS search, Android may say the setting is restricted. Open **Settings → Apps → Perihel Launcher → ⋮ → Allow restricted settings**, then switch the feature on again in Perihel.

Found a bug or have an idea? Use **Settings → Give feedback** in the app, or [open an issue](../../issues/new/choose). Perihel collects nothing; see [PRIVACY.md](PRIVACY.md).

## Building

Requirements: JDK 17 or newer and the Android SDK (Android Studio installs both).

```
./gradlew assembleDebug
```

The APK ends up in `app/build/outputs/apk/debug/`. Every push to GitHub also builds a debug APK; download it from the run's artifacts on the Actions tab.

Tests:

```
./gradlew :core:test                      # logic: sorting, search, dock, tabs, folders
./gradlew connectedDebugAndroidTest       # on an emulator or phone
```

## Project layout

- `core/`: plain Kotlin logic without Android, unit-tested on any JVM.
- `app/`: the Android app (Kotlin, Jetpack Compose, Material 3).

## Translations

Texts live in `app/src/main/res/values/strings.xml` (English) and `values-nl/` (Dutch). A new language is a new `values-xx/strings.xml` folder plus its code in `localeFilters` in `app/build.gradle.kts`.

## License

GPL-3.0-or-later. See [LICENSE](LICENSE).
