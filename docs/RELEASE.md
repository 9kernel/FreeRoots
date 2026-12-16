# Distribution

FreeRoots 0.1.0 uses provisional package `org.freeroots.app`. The source repository is intended for `https://github.com/9kernel/FreeRoots`. Confirm the name in release markets and create the package in the owner’s Play Console before store distribution.

## Google Play

The `Android CI` workflow builds a signed AAB after verification on pushes to `main` and on manual runs. Download `freeroots-signed-aab` from the workflow run’s Artifacts section. The artifact requires the four signing secrets below and is available even without the Play service account. Pull requests never receive signing credentials.

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64 contents of the existing private upload JKS file |
| `ANDROID_KEYSTORE_PASSWORD` | JKS password |
| `ANDROID_KEY_ALIAS` | Upload key alias |
| `ANDROID_KEY_PASSWORD` | Upload key password |
| `PLAY_SERVICE_ACCOUNT_JSON` | Full JSON key for the Play service account |

Keep the upload keystore and service-account key out of Git and artifacts. CI checks the keystore, verifies the AAB signature and removes the temporary keystore after the build. Configure secrets in the repository’s Actions settings. No new signing key is generated.

### First upload and version codes

1. Create the app entry for `org.freeroots.app` in Play Console and configure Play App Signing with the existing upload key. Before the first upload, check the highest version code already used for this package, if any.
2. CI uses `PLAY_VERSION_CODE_BASE + GITHUB_RUN_NUMBER` for both manual and automatic AABs. The repository variable `PLAY_VERSION_CODE_BASE` defaults to `100000`. If an existing Play code is higher, set this variable before building so the resulting code exceeds every code already used. Keep the base fixed afterward. The result must be at most 2,100,000,000.
3. In Actions, run `Android CI` via **Run workflow** on `main`. Download the signed AAB from `freeroots-signed-aab` and upload it in Play Console for the first release. Let the run finish and avoid concurrent releases during this bootstrap. The publication option defaults to off.
4. Enable the Google Play Android Developer API in Google Cloud, grant a service account access limited to this app in Play Console, and add `PLAY_SERVICE_ACCOUNT_JSON` as a repository secret. To publish an internal test build, manually run `Android CI` on `main` and explicitly select `publish_to_play`.
5. To opt into automatic internal testing on pushes to `main`, set the repository variable `PLAY_AUTO_PUBLISH` to `true`. Publication requires a successful connected test, a verified signed bundle, credentials, the current main commit and a version code above the Play artifacts and tracks. Production is never selected.

The version check opens and deletes a temporary Play edit. Coordinate with anyone editing the same app in Play Console, since Google can invalidate earlier edits when a new one is opened. The API check and upload have not been exercised against the owner's account in this work.

GitHub increments the workflow run number for each new run, including manual runs. Rerunning an existing run retains its number, so CI skips Play publication on reruns. Start a new manual run for a fresh code. Publication is serialized and skips builds whose commit is no longer the head of `main`. Use CI artifacts for Play uploads. Tagged GitHub release bundles use a separate version-code scheme and must not be uploaded to Play without coordinating the shared version-code sequence.

Complete the Play listing, localized metadata, content declarations, Data safety form, public privacy-policy URL, screenshots, feature graphic, developer verification, and any account-specific testing requirements before inviting testers or requesting production access. The Play Console must accept the initial package before the automated upload can work.

## GitHub Releases

Push a semantic version tag such as `v0.2.0` after review. The `Signed GitHub release` workflow reruns tests and static checks, signs the APK and AAB using the upload key, verifies the signatures, and attaches them with SHA-256 checksums. Debug signatures are for local verification.

The CI actions are pinned to immutable commit SHAs. The Google Play uploader (`r0adkll/upload-google-play`, MIT) and GitHub release publisher (`softprops/action-gh-release`, MIT) are used for Play uploads and GitHub releases, respectively.

## F-Droid

Fastlane descriptions and assets are provided. Submit source and metadata for review, including MapLibre's native binary provenance and any requirements for building it from source. Verify the build with fdroidserver against the tag before claiming inclusion or reproducibility. Optional connected services must remain dispensable.

[Play target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878) · [Play signing](https://support.google.com/googleplay/android-developer/answer/9842756) · [16 KiB support](https://developer.android.com/guide/practices/page-sizes) · [Play Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) · [F-Droid inclusion](https://f-droid.org/docs/Inclusion_Policy/)
