# Volledige editie

Alles in deze handleiding werkt in beide edities, behalve wat op deze pagina staat. Zie [Standaard of volledige editie](editions.md) voor waarom die apart zijn.

## Sms'en in het zoeken

Zet **Sms-berichten** aan in **Instellingen → Bediening → Zoeken**; Perihel vraagt dan toegang. Een resultaat opent het gesprek. Berichten worden enkel gelezen terwijl je zoekt, op de telefoon.

## Meldingsbolletjes

**Instellingen → Bediening → Meldingsbolletjes** (standaard uit): een bolletje of het aantal meldingen op app-iconen, in de hoek die je kiest. Perihel heeft meldingstoegang nodig, maar telt enkel meldingen per app en leest ze nooit.

## Het scherm vergrendelen met een gebaar

Kies **Scherm vergrendelen** als actie van een [schermgebaar](middle-screen.md#schermgebaren), zoals dubbeltikken. Android vraagt om de toegankelijkheidsdienst van Perihel aan te zetten; die vergrendelt enkel het scherm en leest niets.

## Online extra's

Elk daarvan staat uit tot je het aanzet:

- Verse beelden **Zon van vandaag** en NASA's **Maan van vandaag**, zie [Achtergrond](wallpaper.md).
- **Valuta omrekenen** in het zoeken met de dagkoersen van de ECB, zie [Zoeken](search.md#rekenmachine-en-eenheden).
- De **lettertypecatalogus**, zie [Lettertypes](fonts.md).
- **De lade sorteren met AI** via je eigen API-sleutel, zie [Sorteren met AI](ai-sorting.md).

## Gekoppelde diensten

**Instellingen → Bediening → Zoeken → Gekoppelde diensten.** Meld je aan bij een dienst en het zoeken kijkt ook in je eigen spullen daar, vanaf 3 letters en na een korte pauze in het typen. Elke dienst krijgt een eigen groep resultaten.

| Dienst | Wat het vindt | Aanmelden |
|---|---|---|
| GitHub | Je repositories en pull requests | Een code die je op github.com invult |
| Twitch | Kanalen die je volgt | Een code die je op twitch.tv invult |
| Dropbox | Je bestanden op naam | In de browser |
| OneDrive | Je bestanden op naam | In de browser |
| Slack | Berichten en kanalen | In de browser |
| Spotify | Je afspeellijsten | Met een gratis eigen client-ID, zie [Spotify](spotify.md) |

Aanmeldingen blijven versleuteld op de telefoon, komen nooit in een back-up, en **Afmelden** wist ze. Wat je typt gaat enkel naar de diensten waarbij je aangemeld bent.

Niet mogelijk: Google Drive (vraagt een betaalde veiligheidskeuring en Play-services), Discord (apps kunnen je eigen berichten niet doorzoeken) en Deezer (geen nieuwe API-toegang).
