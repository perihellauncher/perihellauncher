# Full edition

Everything in this guide works in both editions, except what is on this page. See [Standard or full edition](editions.md) for why these are separate.

## Text messages in the search

Turn on **Text messages** in **Settings → Controls → Search**; Perihel then asks for access. A result opens the conversation. Messages are only read while you search, on the phone.

## Notification badges

**Settings → Controls → Notification badges** (off by default): a dot or the number of notifications on app icons, in the corner you choose. Perihel needs notification access, but only counts notifications per app and never reads them.

## Lock the screen with a gesture

Choose **Lock the screen** as the action of a [screen gesture](middle-screen.md#screen-gestures), such as a double tap. Android asks you to turn on Perihel's accessibility service; it only locks the screen and reads nothing.

## Online extras

Each of these is off until you turn it on:

- Fresh **Sun of today** and NASA's **Moon of today** pictures, see [Wallpaper](wallpaper.md).
- **Currency conversion** in the search with the ECB's daily rates, see [Search](search.md#calculator-and-units).
- The **font catalogue**, see [Fonts](fonts.md).
- **Sorting the drawer with AI** through your own API key, see [AI sorting](ai-sorting.md).

## Connected services

**Settings → Controls → Search → Connected services.** Sign in to a service and the search also looks in your own things there, from 3 letters on and after a short pause in typing. Each service gets its own group of results.

| Service | What it finds | Sign-in |
|---|---|---|
| GitHub | Your repositories and pull requests | A code you enter on github.com |
| Twitch | Channels you follow | A code you enter on twitch.tv |
| Dropbox | Your files by name | In the browser |
| OneDrive | Your files by name | In the browser |
| Slack | Messages and channels | In the browser |
| Spotify | Your playlists | With a free client ID of your own, see [Spotify](spotify.md) |

Sign-ins stay encrypted on the phone, are never part of a backup, and **Sign out** removes them. What you type only goes to the services you signed in to.

Not possible: Google Drive (it needs a paid security review and Play services), Discord (no way for apps to search your own messages) and Deezer (no new API access).
