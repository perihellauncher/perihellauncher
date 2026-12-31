# Submitting Perihel Launcher to F-Droid

Only the standard edition goes to F-Droid: it has no internet permission and no
non-free parts. The full edition stays on GitHub and Obtainium.

What is ready in this repository:

- `fastlane/metadata/android/en-US` and `nl-NL`: title, descriptions, icon,
  screenshots and a changelog per versionCode. F-Droid reads them from the tag.
- `docs/fdroid/io.github.perihellauncher.yml`: the build recipe for fdroiddata.
  F-Droid builds the `standard` flavor from the tag and, because
  `Binaries` and `AllowedAPKSigningKeys` are set, publishes our own signed APK once
  its build matches it byte for byte (reproducible build).
- CI job `reproducible`: builds the standard release twice from scratch and fails
  when the two differ.

Steps (one time):

1. Sign in on gitlab.com and fork https://gitlab.com/fdroid/fdroiddata.
2. In your fork, make a branch `io.github.perihellauncher` and add the file
   `metadata/io.github.perihellauncher.yml` with the content of
   `docs/fdroid/io.github.perihellauncher.yml`. F-Droid wants the full commit hash of the tag in
   `commit`, not the tag name, and the title of the merge request as "New app: Perihel Launcher".
3. Open a merge request to fdroiddata with the template "App inclusion". Tick the
   boxes, and mention that the app is made with help of an AI assistant (Claude),
   as the README says.
4. The CI pipeline of the merge request builds the app. Answer the reviewers'
   questions in the merge request.

After that, every new tag `vX` with a new versionCode is picked up by F-Droid by
itself (`UpdateCheckMode: Tags`). Add `fastlane/metadata/android/*/changelogs/<versionCode>.txt`
(at most 500 characters) for every release.
