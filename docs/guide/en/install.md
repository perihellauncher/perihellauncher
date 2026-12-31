# Install

Perihel needs Android 12 or newer. Pick an [edition](editions.md) first: the standard edition has no internet permission; the full edition adds text message search, badges, a screen-lock gesture and online extras.

## With Obtainium (automatic updates)

[Obtainium](https://github.com/ImranR98/Obtainium) installs Perihel straight from GitHub and keeps it up to date. Install Obtainium, then on your phone tap:

- [Standard edition in Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522io.github.perihellauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fperihellauncher%252Fperihellauncher%2522%252C%2522author%2522%253A%2522perihellauncher%2522%252C%2522name%2522%253A%2522Perihel%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255Eperihel-launcher-%255B0-9%255D%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%257D%2522%257D)
- [Full edition in Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522io.github.perihellauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fperihellauncher%252Fperihellauncher%2522%252C%2522author%2522%253A%2522perihellauncher%2522%252C%2522name%2522%253A%2522Perihel%2520Launcher%2520%2528full%2529%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255Eperihel-launcher-full-%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%257D%2522%257D)

Or add `https://github.com/perihellauncher/perihellauncher` yourself, switch on **Include prereleases** and set the APK filter to `^perihel-launcher-[0-9]` (standard) or `^perihel-launcher-full-` (full).

## With F-Droid, Droid-ify or Neo Store

Perihel has its own repository for each edition. Add **one** of them; both hold the same app:

- [Standard edition repository](https://perihellauncher.github.io/perihellauncher/fdroid/standard/repo?fingerprint=691c909276959d260cb41f91a3b749e56a651f9ee190f107234e6f6ba425f186)
- [Full edition repository](https://perihellauncher.github.io/perihellauncher/fdroid/full/repo?fingerprint=9e33b928c98f2257084f2373e14e046cd3b8957ec70b5114240604b6a63d5a35)

Open the link on your phone and your store app offers to add it. The APKs are the same signed files as on GitHub, so you can switch from Obtainium without reinstalling.

## By hand

Download `perihel-launcher-<version>.apk` (standard) or `perihel-launcher-full-<version>.apk` (full) from the [Releases page](https://github.com/perihellauncher/perihellauncher/releases) and open it on your phone.

## Make Perihel your home screen

After installing, press the home button and pick Perihel, or open the phone's **Settings → Apps → Default apps → Home app**. To go back to your old launcher, use the same setting, or **Perihel settings → About Perihel → Default home app**.

!!! tip "Before you reinstall"
    Make a [backup](backup.md) first: a reinstall starts from scratch.

## Play Protect (full edition)

The standard edition installs without a warning. The full edition may get one, because it can read text messages and count notifications. Both stay off until you switch them on, and the code is open.

1. When Play Protect warns, tap **More details → Install anyway**.
2. If it blocks the install, open the Play Store → your profile picture → **Play Protect** → ⚙ and switch off **Scan apps with Play Protect** for a moment. Install Perihel, then switch it back on.
3. When Android says a setting is restricted while you switch on badges or text message search, open **Settings → Apps → Perihel Launcher → ⋮ → Allow restricted settings**, then switch the feature on again.
