# Perihel's own F-Droid repositories

Until Perihel is in the main F-Droid repository, you can add the project's own
repository in F-Droid, Droid-ify or Neo Store. There is one per edition, because both
editions share one app id:

- Standard edition (no internet): `https://perihellauncher.github.io/perihellauncher/fdroid/standard/repo`
- Full edition: `https://perihellauncher.github.io/perihellauncher/fdroid/full/repo`

Add only one of the two. The page https://perihellauncher.github.io/perihellauncher/ has
links with the fingerprint: open it on your phone and tap the edition you want. The APKs are the same
signed files as on the Releases page, so you can switch from Obtainium or a manual
install without uninstalling.

## For the maintainer

The workflow `.github/workflows/fdroid-repo.yml` runs after every release (and by hand)
and publishes both repositories on GitHub Pages, with the last 3 releases.

One-time setup:

1. Create two repository keys, one per edition (separate from the app signing key):
   F-Droid knows a repository by its key, so with one key for both it sees the second one
   as a mirror of the first. Use `keytool` from a JDK or Android Studio (`jbr/bin/keytool`),
   with only letters and digits in the password:

   ```
   keytool -genkeypair -alias perihelrepo -keyalg RSA -keysize 4096 -validity 10000 -storetype PKCS12 -keystore perihel-fdroid-repo.p12 -dname "CN=Perihel Launcher"
   keytool -genkeypair -alias perihelrepo -keyalg RSA -keysize 4096 -validity 10000 -storetype PKCS12 -keystore perihel-fdroid-repo-full.p12 -dname "CN=Perihel Launcher full edition"
   ```

2. Turn each into base64. PowerShell: `[Convert]::ToBase64String([IO.File]::ReadAllBytes("perihel-fdroid-repo.p12")) | Set-Clipboard`
   (Linux/macOS: `base64 -w0 perihel-fdroid-repo.p12`).
3. Add four repository secrets (Settings > Secrets and variables > Actions):
   `FDROID_KEYSTORE_BASE64` and `FDROID_KEYSTORE_PASSWORD` for the standard edition,
   `FDROID_FULL_KEYSTORE_BASE64` and `FDROID_FULL_KEYSTORE_PASSWORD` for the full edition.
4. Settings > Pages: Source "GitHub Actions".
5. Actions > F-Droid repo > Run workflow.

Keep both `.p12` files safe and out of the repository: losing it means users have
to add the repository again with a new fingerprint.
