# Installeren

Perihel heeft Android 12 of nieuwer nodig. Kies eerst een [editie](editions.md): de standaardeditie heeft geen internettoestemming; de volledige editie voegt zoeken in sms'en, meldingsbolletjes, een vergrendelgebaar en online extra's toe.

## Met Obtainium (automatisch bijwerken)

[Obtainium](https://github.com/ImranR98/Obtainium) installeert Perihel rechtstreeks van GitHub en houdt het bij. Installeer Obtainium en tik dan op je telefoon op:

- [Standaardeditie in Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522io.github.perihellauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fperihellauncher%252Fperihellauncher%2522%252C%2522author%2522%253A%2522perihellauncher%2522%252C%2522name%2522%253A%2522Perihel%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255Eperihel-launcher-%255B0-9%255D%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%257D%2522%257D)
- [Volledige editie in Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522io.github.perihellauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Fperihellauncher%252Fperihellauncher%2522%252C%2522author%2522%253A%2522perihellauncher%2522%252C%2522name%2522%253A%2522Perihel%2520Launcher%2520%2528full%2529%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522%255Eperihel-launcher-full-%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%257D%2522%257D)

Of voeg `https://github.com/perihellauncher/perihellauncher` zelf toe, zet **Include prereleases** aan en stel de APK-filter in op `^perihel-launcher-[0-9]` (standaard) of `^perihel-launcher-full-` (volledig).

## Met F-Droid, Droid-ify of Neo Store

Perihel heeft voor elke editie een eigen repository. Voeg er **één** toe; beide bevatten dezelfde app:

- [Repository van de standaardeditie](https://perihellauncher.github.io/perihellauncher/fdroid/standard/repo?fingerprint=691c909276959d260cb41f91a3b749e56a651f9ee190f107234e6f6ba425f186)
- [Repository van de volledige editie](https://perihellauncher.github.io/perihellauncher/fdroid/full/repo?fingerprint=9e33b928c98f2257084f2373e14e046cd3b8957ec70b5114240604b6a63d5a35)

Open de link op je telefoon en je winkel-app stelt voor om hem toe te voegen. De APK's zijn dezelfde ondertekende bestanden als op GitHub, dus je kan overstappen van Obtainium zonder opnieuw te installeren.

## Met de hand

Download `perihel-launcher-<versie>.apk` (standaard) of `perihel-launcher-full-<versie>.apk` (volledig) van de [Releases-pagina](https://github.com/perihellauncher/perihellauncher/releases) en open het op je telefoon.

## Perihel als startscherm

Druk na het installeren op de thuisknop en kies Perihel, of open **Instellingen → Apps → Standaard-apps → Startscherm-app** van je telefoon. Terug naar je oude launcher kan via dezelfde instelling, of via **Perihel-instellingen → Over Perihel → Standaard startscherm-app**.

!!! tip "Voor je opnieuw installeert"
    Maak eerst een [back-up](backup.md): opnieuw installeren begint van nul.

## Play Protect (volledige editie)

De standaardeditie installeert zonder waarschuwing. De volledige editie kan er een krijgen, omdat ze sms'en kan lezen en meldingen kan tellen. Beide blijven uit tot je ze aanzet, en de code is open.

1. Waarschuwt Play Protect, tik dan op **Meer details → Toch installeren**.
2. Blokkeert het de installatie, open dan de Play Store → je profielfoto → **Play Protect** → ⚙ en zet **Apps scannen met Play Protect** even uit. Installeer Perihel en zet het daarna weer aan.
3. Zegt Android dat een instelling beperkt is als je meldingsbolletjes of zoeken in sms'en aanzet, open dan **Instellingen → Apps → Perihel Launcher → ⋮ → Beperkte instellingen toestaan** en zet de functie opnieuw aan.
