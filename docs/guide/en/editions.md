# Standard or full edition

Every release has two APKs, signed with the same key and with the same app id. You can switch by installing the other one over it; your layout stays.

| | Standard | Full |
|---|---|---|
| Everything on the other pages of this guide | ✓ | ✓ |
| Search in text messages | | ✓ |
| [Notification badges](full-edition.md#notification-badges) | | ✓ |
| Lock the screen with a gesture | | ✓ |
| Sort the drawer through an AI chat (copy and paste, free) | ✓ | ✓ |
| Sort the drawer with AI through your own API key | | ✓ |
| Fresh "Sun of today" and NASA's "Moon of today" pictures | | ✓ |
| Currency conversion with daily exchange rates | | ✓ |
| [Connected services](full-edition.md#connected-services) in the search | | ✓ |
| Font catalogue | | ✓ |
| Internet permission | no | yes, only for the features above |
| Play Protect warning | no | likely |

Text message search, notification badges and the lock gesture need permissions that Google treats as risky for apps from outside the Play Store. Play Protect looks at the permissions in the APK, not at whether you use them, so the standard edition simply leaves them out.

The standard edition has no internet permission at all: nothing can leave your phone. In the full edition, every internet feature is off until you turn it on. See [Privacy](privacy.md).
