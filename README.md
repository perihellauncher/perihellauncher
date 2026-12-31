# Perihel Launcher

An open-source Android launcher with a tabbed app drawer and a dock on the side of the screen.

> Status: beta (0.5.4). Usable, but expect changes between versions.

<p><img src="docs/screenshots/home.png" width="180" alt="Middle screen with the side dock"> <img src="docs/screenshots/drawer.png" width="180" alt="App drawer with tabs"> <img src="docs/screenshots/left.png" width="180" alt="Quick page: contacts and most used apps"> <img src="docs/screenshots/search.png" width="180" alt="Search"> <img src="docs/screenshots/desktop.png" width="180" alt="Desktop"> <img src="docs/screenshots/dark.png" width="180" alt="Dark, pure black, own colour"> <img src="docs/screenshots/settings.png" width="180" alt="Appearance settings"></p>

## How Perihel is made

Perihel is made with the help of AI. I decide what Perihel does and how it looks, and I test every version on an emulator and on my own phone. The code is written with [Claude](https://claude.com/claude-code), Anthropic's AI assistant: it writes the changes as pull requests, and nothing goes into a release before it has been tested. Commits made this way say so in a `Co-Authored-By: Claude` line, so you can see it in the history.

Because the whole project is open, you don't have to take my word for any of this: read the code, check the permissions in the manifest, or build the APK yourself. Questions about it are welcome in the issues.

## Features

- A calm middle screen: clock, date, a search bar at the bottom and nothing else.
- A vertical dock against the right edge with 4 to 9 places (5 by default). Drag apps onto it from the drawer, a folder or the search results; long-press a dock icon for its menu. The app drawer button can be hidden.
- An app drawer to the right of the middle screen: an A-Z list with letter headers and an alphabet bar.
- **Tabs in the drawer:** make your own tabs, plus the built-in "Unsorted" (apps in none of your tabs) and "All apps" tabs. An app can be in several tabs. Swipe or tap the tab bar to switch; the drawer opens on the first tab or the one you used last.
- **Fast scroll:** slide your thumb over the letter bar: a big letter shows where you are, apps under other letters fade (or fade and blur), and every new letter gives a short tick (each can be switched off). With "Within thumb reach" on, the drawer starts in the lower half of the screen.
- **Folders in the drawer:** drop an app on another app to make a folder; drag apps in and out.
- **Rename and hide apps:** the pencil in an app's menu renames it and picks its tabs; hidden apps are left out of the drawer and search.
- **Desktops:** swipe up on the middle screen for your desktop pages, down to go back. Put apps anywhere on an adjustable grid (4 × 6 by default, up to 8 × 10, optionally on half cells), make folders by dropping one app on another (swipe up on a folder opens its first app), and add pages by holding an icon at the right edge. While dragging from the drawer or search, hold the app on the "Desktop" button to get there.
- **Icon gestures:** on the desktops, swipe up or down on an icon; in the dock, swipe towards the screen. Each swipe can open another app, start one of the app's own shortcuts (such as a new chat) or open a hidden folder that only that swipe reaches. Set it with "Gestures" in the icon's long-press menu; an optional dot marks icons you can swipe.
- **Screen gestures:** on the middle screen and empty spots of the desktops, double tap, pinch and two-finger swipes up or down each run an action you choose: notifications, Quick Settings, search, the drawer, Perihel's settings, an app, showing the wallpaper sharp, or (in the [full edition](#editions)) locking the screen. Two fingers down opens Quick Settings out of the box, and a double tap shows a blurred or dimmed wallpaper sharp. Optionally, swiping up or down over the dock changes the brightness or the volume, or jumps to the last desktop.
- **Lock the layout:** one switch keeps everything on the desktops and in the dock in place, so nothing is moved or removed by accident. A separate switch locks the folders in the drawer.
- **Quick page:** swipe right from the middle screen. Within thumb reach: your starred contacts (tap for the contact, or call and text in one tap), apps you pin there yourself and your most used apps, counted by Perihel itself. Choose which parts show, their order and their height in the settings.
- **Search contacts and text messages:** besides apps, the search can find contacts and, in the [full edition](#editions), words in your text messages. Each source is a separate switch; contacts and messages are off until you turn them on and allow access. Everything stays on the phone.
- **Notification badges** ([full edition](#editions)): optional, off by default. A dot or the number of notifications, in the corner you choose. Perihel only counts notifications per app and never reads them.
- **Look:** follow the system or choose light or dark, with a Quick Settings tile and a switch in the middle screen's menu. Colours from the wallpaper (Material You), your own colour or the wallpaper's main colour, pure black for AMOLED screens, adjustable transparency for the dock, the drawer and folders/search, and an optional blur of the wallpaper behind the drawer, folders and search.
- **Wallpaper:** "Sun of today" (fresh from NASA or NOAA in the [full edition](#editions), with pictures that come along in the standard edition), "Moon of today" in its phase of the hour, the sun by day and the moon by night, your own photo or a folder of photos with another one every day. The lock screen can show the same or a wallpaper of its own. Optional blur and dim, separately for the lock screen; double tap shows it sharp, and a long press on an empty spot tells what the picture is and shows the next one.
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
| 0.5.1 ✓ | Grid editor as in the [reference](docs/reference/nova-desktop-grid.png): a live preview of the grid with + and − for desktop columns and rows (up to 8 × 10), drawer columns (3–7) and dock places (4–9, 5 by default), plus subgrid positioning on the desktops (place icons on half cells) |
| 0.5.2 ✓ | Icon gestures: tap opens the app, swiping on the same icon runs an action you choose per icon: one of the app's shortcuts (for example a new WhatsApp chat), another app, or a folder that stays hidden behind the icon (cover folder). Up and down on the desktops, towards the screen in the dock; not in the drawer, where swipes scroll and switch tabs |
| 0.5.3 ✓ | Screen gestures on the empty background, each with an action you choose: for example double tap to lock the screen (full edition only: it needs an accessibility service, which Play Protect flags for apps outside the Play Store; it keeps fingerprint unlock working), pinch for the settings, swipe down with two fingers to open Quick Settings (one finger keeps opening the notifications; works in both editions, with the same permission the notifications already use). Gestures on the dock: swipe up or down over the dock for brightness or volume, or to jump to the last desktop (an option, because the same swipe also scrolls between dock pages). Lock the layout: a switch that prevents apps, folders and pages from being moved or removed by accident |
| 0.5.4 ✓ | Fast scroll in the A-Z drawer: slide your thumb over the letter bar, a big letter pops up and every new letter gives a subtle vibration (can be switched off). Reachability in the drawer: an option that moves the icons to the lower half of the screen, within thumb reach, like the Quick page |
| 0.5.5 ✓ | Extra dock pages, endless scrolling of the dock (after the last dock page comes the first again, switchable on and off), dock on the left. The same endless scrolling as an option for the desktops, where holding an app at the right edge of the last page still makes a new page. Brightness, volume or last desktop by swiping along the screen edge across from the dock, and a switch that mirrors the drawer letter bar and the contact buttons for left-handed use |
| 0.5.6 ✓ | Automatic tabs by app kind (games, music, video, photos, social, news, maps, productivity) that keep taking in new apps, optional AI sorting with your own API key for Claude, ChatGPT, Gemini, Mistral or a server of your own such as Ollama (full edition only), backup and restore to a file. Give every drawer tab its own colour |
| 0.5.7 ✓ | The left page becomes the Quick page: an extra place for apps you pin there yourself, choose the order and height of each part (favourite contacts, pinned apps, most used apps, up to the whole screen), and reset the most used apps |
| 0.6 ✓ | Widgets on the middle screen and the desktops: add, move, resize and set up again; the clock and the app drawer button are widgets too (drag the drawer button in and out of the dock). Icon packs, with a different icon per app. A Secure tab for Android's private space (Android 15+), with lock and unlock |
| 0.6.1 ✓ | Icons: size in % separately for every place (middle screen, dock, desktops, drawer, folders, Quick page, search). Icon shapes as in the [reference](docs/reference/nova-icon-shape.png): round, squircle, rounded square, flower, more shapes and a custom one; reshape legacy icons, icon shadow on or off, wiggle while dragging. Resize a single icon on its own, on top of the size for its place |
| 0.6.2 ✓ | Fonts: one font for the whole launcher, with an optional own font and weight for the clock. Three open fonts ship with Perihel (Inter, Nunito, Space Grotesk), and your own .ttf/.otf file works too. The full edition adds an online catalogue with a live preview, which downloads only the font you pick (open OFL fonts, straight from the public Google Fonts collection on GitHub, without Google Play services). By default Perihel follows the system font, so the font chosen on the phone itself (for example the Samsung font style) is used. Label size and weight adjustable. [Where to find open fonts](docs/fonts.md) |
| 0.6.3 ✓ | Widget stacks: drag a widget onto another of the same size to stack them, and swipe through a stack up and down or sideways, with dots that show where you are. Manage a stack: order, take one out, swipe direction, take it apart. Widgets without the default margin, and a switch that lets widgets overlap, for tight custom setups |
| 0.6.4 ✓ | Layout per screen position: a separate arrangement and alignment for portrait, landscape and unfolded (foldables and tablets), for the desktops, the dock, the drawer and the middle screen. Each position remembers its own grid; a new position starts from the one you already have. Sideways the dock has two columns, the search bar keeps clear of it and the Quick page stands in two columns. A switch decides whether the home screen may rotate |
| 0.6.5 ✓ | Automatic backup: pick a folder or one backup file once (through Android's file picker: a folder on the phone, also one that a sync app such as FolderSync keeps in OneDrive or Nextcloud, or a file in Google Drive, Proton Drive and other apps that show up there), and Perihel writes a fresh backup there every day or week by itself, at night and only when something changed. A folder keeps the last few (1 to 10, 5 by default); a single file is replaced each time. Settings show when the last backup was made, and a notification only appears when one fails. Restoring lists the backups in the chosen folder, newest first. No internet permission needed, so it works in both editions |
| 0.7 ✓ | Wallpaper "Sun of today", without Muzei (its last release is years old): Perihel draws the sun on black and sets it as the home screen wallpaper itself through WallpaperManager, and on the lock screen too if you want. Five colours: gold (171), red (304), bronze (193), purple (211) and visible light. Placement: in a corner or at an edge partly outside the screen (top left with a quarter visible by default), or in the middle, with adjustable size. The full edition fetches a fresh image every 1, 3, 6, 12 or 24 hours (6 by default), only on Wi-Fi unless you allow mobile data, from NASA/SDO (sharpest, sometimes hours behind) or NOAA GOES SUVI (near real time), taking the most recent or the source you pick. The standard edition, without internet, uses sun images that come with Perihel, so it has the same look. A wink around the perihelion in early January |
| 0.7.1 ✓ | Wallpaper settings become "Wallpaper", with a source: Sun of today, your own photo (through Android's photo picker, filling the screen, with a crop you choose), a folder of photos (another one every day) or Off (Perihel leaves the wallpaper alone); in both editions. Blur and dim from 0 to 100 %, baked into the picture, with their own settings for the lock screen. A new screen gesture "Show the wallpaper sharp" (double tap by default when it was set to nothing) shows the picture sharp for three seconds or until you touch the screen. Long press on an empty spot: "About the wallpaper" (date and time, colour, source, the perihelion line) with "Next picture" (the full edition fetches a fresh sun, the standard edition moves to the next colour, a folder to its next photo). A new colour choice "From the wallpaper": the dock, tabs and accents take the wallpaper's main colour and follow it |
| 0.7.2 ✓ | The lock screen can leave its wallpaper alone, show the same picture as the home screen, or have a wallpaper of its own (sun with its own colour and place, moon, photo or folder), each with its own blur and dim. "Moon of today": the moon in its phase of the hour, its size following its distance, north up (or south up for the southern hemisphere), in one of nine places. The full edition shows NASA's picture of the hour when NASA has one for that year; otherwise, and in the standard edition, Perihel draws the phase itself from a NASA picture of the full moon that comes with it. "Sun and moon": the sun by day and the moon by night, turning at sunrise and sunset worked out from the phone's time zone (no location needed) or at two hours you choose. "About the wallpaper" shows the moon's phase, how much of it is lit and the next full moon |
| 0.8 ✓ | Confirmation lock, per widget: long-press it, then Confirmation. The first tap does not reach the widget until you confirm, for switches you don't want to hit by accident, such as a garage door. Choose how: hold a ring for a second, slide a bar, answer Yes or No, or use your fingerprint (or face, or screen lock). The tap then goes on to the spot you touched, and the widget stays open for 5 seconds. Scrolling and sliders inside it wait for the confirmation too. Every widget in a stack has its own lock; a small lock in the corner shows it (can be switched off) |
| 0.8.1 ✓ | Wider search, inspired by the [reference](docs/reference/nova-search-integrations.png): app shortcuts (such as "New message"), pages of the phone's settings and of Perihel (found by name or by words such as "brightness"), appointments in the coming year, and photos, videos and music by name (also in Download; other files Android keeps to their own app). Shortcuts to people, such as a chat with someone, only show with the contacts search on. Each source has its own switch; calendar and files are off until you turn them on and allow them. With more than one kind of result, each shows its first three and "More". When nothing is found, the search shows the app stores on the phone (for example Play Store, F-Droid or Aurora Store); one tap searches that store for what you typed |
| 0.8.2 ✓ | A smarter search bar. It works as a calculator: type a sum such as `12*7+3`, `(2,5+1)^2` or `50+10%` and see the answer at the top, tap to copy it. Unit conversion such as `150 km in miles` or `20 C to F` (length, weight, temperature, volume, speed, area, data and time; without a target it goes to the other system), and currency conversion such as `100 usd in eur` with the daily exchange rates of the European Central Bank (full edition, off by default, only fetched while it is on). With nothing typed, the search shows the last 5 apps you opened from it (kept only on the phone, never in a backup, can be cleared). Nicknames for apps in Edit: extra search words such as "b" for your banking app, found like the name, while the app keeps its normal name. Option, off by default: open the app straight away when after 2 letters it is the only result left |
| 0.8.3 ✓ | Search in your own content at connected services (full edition, each off until you sign in): GitHub (your repositories and pull requests), Twitch (channels you follow), Dropbox and OneDrive (your files by name), Slack (messages and channels) and Spotify (your playlists, with a free client ID of your own because Spotify allows only five users per app; see [docs/spotify.md](docs/spotify.md)). Perihel asks a service only from 3 letters on and after a pause in typing. Sign-ins stay encrypted on the phone and are never part of a backup. Not possible: Google Drive (searching all files needs a restricted permission with a paid security review, and Google no longer lets Android apps without Play services sign in through the browser), Discord (does not let apps search your own messages) and Deezer (gives no new API access to individuals). No web search: for that you can place the Google search bar widget |
| 0.8.4 | A shorter settings menu: one row per subject, in four groups (look, screens, controls, Perihel), with every setting in a clear page behind it, and a search in the settings |
| 0.9 ✓ | Polish: smooth animations everywhere (for example endless scrolling from the last desktop or dock page to the first slides on instead of rewinding back), translations checked, ready for F-Droid |
| 1.0 | More languages next to English and Dutch: Chinese (Mandarin, simplified), Hindi, Spanish, French, Arabic, Bengali, Portuguese, Russian, Urdu, Indonesian, German, Japanese and Turkish. Right-to-left support for Arabic and Urdu, with a mirrored layout. Translations can come in through an open translation platform such as Weblate |

### After 1.0

Ideas without a version number yet:

- A pinned widget that stays in place on every desktop page.
- Widget stacks that scroll by themselves.
- Widgets with a frosted glass effect.
- Hide the status bar and the navigation bar.
- Different transitions between pages.
- Tiles instead of separate icons in the drawer.

The order can still change.

## Releases

Signed APKs (standard and full, see [Editions](#editions)) are on the [Releases](../../releases) page. Versions before 1.0 are published as pre-release (beta). Debug builds from the Actions tab are called "Perihel-debug" and install next to a release, so both can be on one phone.

## Editions

Every release has two APKs, signed with the same key and with the same app id, so you can switch by installing the other one over it; your layout stays.

| | Standard | Full |
|---|---|---|
| Everything else | ✓ | ✓ |
| Search in text messages | | ✓ |
| Notification badges | | ✓ |
| Lock the screen with a gesture | | ✓ |
| Sort the drawer through an AI chat (copy the question, paste the answer; free, no API key) | ✓ | ✓ |
| Sort the drawer with AI (your own API key: Claude, ChatGPT, Gemini, Mistral or a server of your own) | | ✓ |
| Fresh "Sun of today" images every few hours (standard: sun images that come with Perihel) | | ✓ |
| NASA's "Moon of today" picture of the hour (standard: Perihel draws the moon's phase itself) | | ✓ |
| Play Protect warning | no | likely, see below |
| File | `perihel-launcher-<version>.apk` | `perihel-launcher-full-<version>.apk` |

Searching text messages, counting notifications and locking the screen need permissions (`READ_SMS`, notification access and an accessibility service) that Google treats as risky for apps from outside the Play Store. Play Protect looks at the permissions in the APK, not at whether you switch the features on, so the standard edition simply leaves them out. Take the full edition if you want those features. The accessibility service only locks the screen: it reads nothing and gets no events.

The standard edition has no internet permission at all. The full edition has it only for AI sorting and for fetching "Sun of today" and "Moon of today" (public images from NASA and NOAA; the standard edition uses sun images that come with Perihel and draws the moon itself). For AI sorting, when you start it, Perihel shows the app names it will send to the AI service you picked, and nothing goes out before you confirm. How to get an API key and set it up: [docs/ai-sorting.md](docs/ai-sorting.md).

## Testing and feedback

Testers are welcome. Get every new beta automatically with [Obtainium](https://github.com/ImranR98/Obtainium) (install Obtainium first, then tap a button on your phone):

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522io.github.perihellauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fperihellauncher%252Fperihellauncher%2522%252C%2522author%2522%253A%2522perihellauncher%2522%252C%2522name%2522%253A%2522Perihel%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255Eperihel-launcher-%255B0-9%255D%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%257D%2522%257D"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get Perihel Launcher on Obtainium" height="54"></a> &nbsp; standard edition

<a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522io.github.perihellauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fperihellauncher%252Fperihellauncher%2522%252C%2522author%2522%253A%2522perihellauncher%2522%252C%2522name%2522%253A%2522Perihel%2520Launcher%2520%2528full%2529%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255Eperihel-launcher-full-%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%257D%2522%257D"><img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get Perihel Launcher (full) on Obtainium" height="54"></a> &nbsp; full edition

Or add `https://github.com/perihellauncher/perihellauncher` in Obtainium yourself, switch on "Include prereleases" and set the APK filter to `^perihel-launcher-[0-9]` (standard) or `^perihel-launcher-full-` (full). You can also download the APK from the [Releases](../../releases) page.

In F-Droid, Droid-ify or Neo Store you can add Perihel's own repository, one per edition: see [docs/fdroid/own-repo.md](docs/fdroid/own-repo.md).

Perihel replaces your home screen. To go back to your old launcher, tap **Default home app** in Perihel's settings, under **About Perihel**, and pick it again (or use the phone's Settings → Apps → Default apps → Home app). Before a reinstall, make a backup in Perihel's settings (Backup → Make a backup) and restore it afterwards; otherwise a reinstall starts from scratch.

### Play Protect warning (full edition)

The standard edition installs without a warning. The full edition may get one from Google Play Protect, or be blocked, because of the two permissions above. The code is open, so you can check what Perihel does with them: it only reads messages to show matches in the search, and only counts notifications per app without reading them. Both features stay off until you switch them on.

1. When Play Protect warns, tap **More details → Install anyway**.
2. If it blocks the install, open the Play Store → your profile picture → **Play Protect** → ⚙ and switch off **Scan apps with Play Protect** for a moment. Install Perihel, then switch it back on.
3. When Android says a setting is restricted while you switch on badges or SMS search, open **Settings → Apps → Perihel Launcher → ⋮ → Allow restricted settings**, then switch the feature on again in Perihel.

Found a bug or have an idea? Use **Settings → About Perihel → Give feedback** in the app, or [open an issue](../../issues/new/choose). Perihel collects nothing; see [PRIVACY.md](PRIVACY.md).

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
