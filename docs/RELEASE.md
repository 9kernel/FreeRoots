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
4. Enable the Google Play Android Developer API in Google Cloud, grant a service account access to release to testing and production tracks for this app in Play Console, and add `PLAY_SERVICE_ACCOUNT_JSON` as a repository secret. To publish to the eligible track manually, run `Android CI` on `main` and explicitly select `publish_to_play`.
5. Set the repository variable `PLAY_AUTO_PUBLISH` to `true` to update the eligible track on pushes to `main`. CI requires a successful connected test, a verified signed bundle, credentials, the current main commit and a version code above the Play artifacts and tracks.

CI selects production once it has a fully published release. Until then, it selects the default closed track (`alpha`) once that track has a fully published release. The initial closed release and the first production release must be published manually in Play Console. CI never promotes a test release to production or starts a new track. Draft, pending review, staged and halted releases on the selected or higher-priority track cause publication to be skipped. If the release information cannot be verified, CI does not upload. A full production update is published to the existing production track after it is fully published.

The version and track check opens and deletes a temporary Play edit. Google invalidates an earlier edit from the same API user when a new one is opened. Console changes and committed edits can invalidate open API edits, so avoid editing releases concurrently with CI publication. The routing tests use simulated API responses. A live upload requires the account's permissions and an eligible published track.

GitHub increments the workflow run number for each new run, including manual runs. Rerunning an existing run retains its number, so CI skips Play publication on reruns. Start a new manual run for a fresh code. Publication is serialized and skips builds whose commit is no longer the head of `main`. Use CI artifacts for Play uploads. Tagged GitHub release bundles use a separate version-code scheme and must not be uploaded to Play without coordinating the shared version-code sequence.

Complete the Play listing, localized metadata, content declarations, Data safety form, public privacy-policy URL, screenshots, feature graphic, developer verification, and any account-specific testing requirements before inviting testers or requesting production access. The Play Console must accept the initial package before the automated upload can work.

## GitHub Releases

Push a semantic version tag such as `v0.2.0` after review. The `Signed GitHub release` workflow reruns tests and static checks, signs the APK and AAB using the upload key, verifies the signatures, and attaches them with SHA-256 checksums. Debug signatures are for local verification.

The CI actions are pinned to immutable commit SHAs. The Google Play uploader (`r0adkll/upload-google-play`, MIT) and GitHub release publisher (`softprops/action-gh-release`, MIT) are used for Play uploads and GitHub releases, respectively.

## F-Droid

Fastlane descriptions and assets are provided. Submit source and metadata for review, including MapLibre's native binary provenance and any requirements for building it from source. Verify the build with fdroidserver against the tag before claiming inclusion or reproducibility. Optional connected services must remain dispensable.

[Play target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878) · [Play signing](https://support.google.com/googleplay/android-developer/answer/9842756) · [16 KiB support](https://developer.android.com/guide/practices/page-sizes) · [Play Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) · [F-Droid inclusion](https://f-droid.org/docs/Inclusion_Policy/)
