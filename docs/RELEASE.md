# Distribution

FreeRoots 0.1.0 uses provisional package `org.freeroots.app`. The source repository is intended for `https://github.com/9kernel/FreeRoots`. Confirm the name in release markets and create the package in the owner’s Play Console before store distribution.

## Google Play

Mobile submissions currently target API 36, the current minimum for new submissions. The `Android CI` workflow publishes a successful `main` build to the Play internal testing track after all five release secrets are configured. It uses a monotonically increasing version code and a commit build name. This limited track lets maintainers test each passing main build. A tagged `vMAJOR.MINOR.PATCH` release creates signed APK and AAB assets on GitHub. Public production rollout remains a separately reviewed Play Console action.

Before automation can upload, create the app entry for `org.freeroots.app` in Play Console and perform its first upload there. Enable the Google Play Android Developer API in Google Cloud, create a service account, add it to Play Console with access limited to this app, and prepare an upload key registered through Play App Signing. Add these repository Actions secrets in `9kernel/FreeRoots`:

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | Base64 contents of the private upload JKS file |
| `ANDROID_KEYSTORE_PASSWORD` | JKS password |
| `ANDROID_KEY_ALIAS` | Upload key alias |
| `ANDROID_KEY_PASSWORD` | Upload key password |
| `PLAY_SERVICE_ACCOUNT_JSON` | Full JSON key for the Play service account |

Keep the upload keystore and service-account key out of Git and release assets. The workflow validates the keystore before signing. With missing secrets, CI and its unsigned development artifacts still run, and the Play upload job reports a notice and skips deployment.

Complete the Play listing, localized metadata, content declarations, Data safety form, public privacy-policy URL, screenshots, feature graphic, developer verification, and any account-specific testing requirements before inviting testers or requesting production access. The Play Console must accept the initial package before the automated upload can work.

```sh
jarsigner -keystore /owner/private/upload-key.jks -signedjar freeroots-upload.aab \
  dist/freeroots-release.aab upload
jarsigner -verify freeroots-upload.aab
```

## GitHub Releases

Push a semantic version tag such as `v0.2.0` after review. The `Signed GitHub release` workflow reruns tests and static checks, signs the APK and AAB using the upload key, verifies the signatures, and attaches them with SHA-256 checksums. Debug signatures are for local verification.

The CI actions are pinned to immutable commit SHAs. The Google Play uploader (`r0adkll/upload-google-play`, MIT) and GitHub release publisher (`softprops/action-gh-release`, MIT) are used only in their respective release workflows.

## F-Droid

Fastlane descriptions and assets are provided. Submit source and metadata for review, including MapLibre's native binary provenance and any requirements for building it from source. Verify the build with fdroidserver against the tag before claiming inclusion or reproducibility. Optional connected services must remain dispensable.

[Play target API requirements](https://support.google.com/googleplay/android-developer/answer/11926878) · [Play signing](https://support.google.com/googleplay/android-developer/answer/9842756) · [16 KiB support](https://developer.android.com/guide/practices/page-sizes) · [Play Data safety](https://support.google.com/googleplay/android-developer/answer/10787469) · [F-Droid inclusion](https://f-droid.org/docs/Inclusion_Policy/)
