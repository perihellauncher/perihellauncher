# Je Spotify-afspeellijsten doorzoeken

*Enkel in de volledige editie.*

Spotify laat een app in "ontwikkelmodus" maximaal vijf gebruikers hebben, en geeft er pas meer aan bedrijven met veel gebruikers. Perihel kan dus niet met één Spotify-app voor iedereen komen. In de plaats maak je zelf een gratis Spotify-app en geef je Perihel de client-ID. Dat duurt ongeveer vijf minuten, en je hebt Spotify Premium nodig.

1. Ga naar [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard) en meld je aan met je Spotify-account. Aanvaard de voorwaarden voor ontwikkelaars als dat gevraagd wordt.
2. Kies **Create app**.
   - App name: wat je wil, bijvoorbeeld `Mijn Perihel`.
   - App description: wat je wil, bijvoorbeeld `Mijn afspeellijsten zoeken vanuit Perihel Launcher`.
   - Redirect URI: `io.github.perihellauncher://oauth` (klik **Add**).
   - Vink bij "Which API/SDKs are you planning to use?" **Web API** aan.
3. Aanvaard de voorwaarden en klik **Save**.
4. Open op de pagina van de app **Settings** en kopieer de **Client ID**. Het client secret heb je niet nodig; plak dat nergens.
5. In Perihel: Instellingen > Zoeken > Gekoppelde diensten > Spotify, plak de client-ID en tik **Aanmelden**.

Perihel leest enkel je afspeellijsten (`playlist-read-private` en `playlist-read-collaborative`). Je aanmelding blijft versleuteld op je telefoon en komt nooit in een back-up. Afmelden wist ze; je kan de app ook altijd verwijderen op het Spotify-dashboard.
