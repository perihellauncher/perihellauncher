# Perihel Launcher bij F-Droid indienen

Enkel de standaardeditie gaat naar F-Droid: die heeft geen internettoestemming en
geen onvrije delen. De volledige editie blijft op GitHub en Obtainium.

Wat klaarstaat in deze repository:

- `fastlane/metadata/android/en-US` en `nl-NL`: titel, beschrijvingen, icoon,
  screenshots en een changelog per versionCode. F-Droid leest ze uit de tag.
- `docs/fdroid/io.github.perihellauncher.yml`: het bouwrecept voor fdroiddata.
  F-Droid bouwt de flavor `standard` uit de tag en publiceert, omdat `Binaries` en
  `AllowedAPKSigningKeys` ingevuld zijn, onze eigen ondertekende APK zodra zijn
  build daar byte voor byte mee overeenkomt (reproduceerbare build).
- CI-job `reproducible`: bouwt de standaard-release twee keer vanaf nul en faalt als
  ze verschillen.

Stappen (één keer):

1. Meld je aan op gitlab.com en maak een fork van https://gitlab.com/fdroid/fdroiddata.
2. Maak in je fork een branch `io.github.perihellauncher` en voeg het bestand
   `metadata/io.github.perihellauncher.yml` toe met de inhoud van
   `docs/fdroid/io.github.perihellauncher.yml`. F-Droid wil in `commit` de volledige commit-hash van
   de tag, niet de tagnaam, en als titel van de merge request "New app: Perihel Launcher".
3. Open een merge request naar fdroiddata met het sjabloon "App inclusion". Vink de
   vakjes aan en vermeld dat de app gemaakt is met hulp van een AI-assistent (Claude),
   zoals de README zegt.
4. De CI-pipeline van de merge request bouwt de app. Beantwoord de vragen van de
   reviewers in de merge request.

Daarna pikt F-Droid elke nieuwe tag `vX` met een nieuwe versionCode vanzelf op
(`UpdateCheckMode: Tags`). Voeg per release
`fastlane/metadata/android/*/changelogs/<versionCode>.txt` toe (hoogstens 500 tekens).
