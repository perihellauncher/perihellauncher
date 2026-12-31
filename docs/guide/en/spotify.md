# Searching your Spotify playlists

*Full edition only.*

Spotify lets an app in "development mode" have at most five users, and it only gives more to companies with many users. So Perihel can't come with one Spotify app for everyone. Instead you make your own free Spotify app and give Perihel its client ID. It takes about five minutes, and you need Spotify Premium.

1. Go to [developer.spotify.com/dashboard](https://developer.spotify.com/dashboard) and log in with your Spotify account. Accept the developer terms if asked.
2. Choose **Create app**.
   - App name: anything, for example `My Perihel`.
   - App description: anything, for example `Search my playlists from Perihel Launcher`.
   - Redirect URI: `io.github.perihellauncher://oauth` (click **Add**).
   - Under "Which API/SDKs are you planning to use?", tick **Web API**.
3. Accept the terms and click **Save**.
4. On the app's page, open **Settings** and copy the **Client ID**. You don't need the client secret; never paste it anywhere.
5. In Perihel: Settings > Search > Connected services > Spotify, paste the client ID and tap **Sign in**.

Perihel only reads your playlists (`playlist-read-private` and `playlist-read-collaborative`). Your sign-in stays encrypted on your phone and is never part of a backup. Sign out removes it; you can also delete the app on the Spotify dashboard at any time.
