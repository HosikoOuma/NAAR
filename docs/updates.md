# GitHub updates

NAAR checks GitHub's latest published release once when the app starts. **Settings → App updates → Check for updates** runs the same check manually. Startup checks only open a dialog when a newer version is available; offline errors and missing releases are silent. Manual checks show their result. Checks run off the main thread and survive activity recreation.

GitHub updates are available only in the `release` build (**NAAR**, `cum.nkds.naar`). The `debug` build (**NAAR Debug**, `cum.nkds.naar.debug`, version suffix `-debug`) skips update checks and hides update controls; its installed version remains visible in settings. Install new debug builds through Android Studio or `installDebug`. Both apps can coexist with separate app data.

The default source is `HosikoOuma/NAAR`. **This repository is currently private.** GitHub does not expose private releases to an unauthenticated app, so updates will become available after the source is made public or a separate public repository is configured. A 404 is shown as “No public release is available”, rather than claiming the installed version is current. No GitHub credentials are included in the app.

## Publishing a compatible update

1. Increase both `versionCode` and `versionName`. Defaults are in `app/build.gradle.kts`; they can also be supplied with `-PnaarVersionCode=2 -PnaarVersionName=1.1.0`.
2. Build an APK with application ID `cum.nkds.naar`, signed with the same signing key as the installed app. Android checks the signature during installation. A release APK cannot replace an app signed with a different debug key.
3. Create a published GitHub Release with a numeric tag matching the APK's `versionName`, such as `v1.1.0`. Both `1.1` and `1.1.0` are supported. Drafts and prereleases are excluded; release notes become the update dialog's description.
4. Attach the signed APK, for example `NAAR-v1.1.0.apk`, and mark the release as latest. Attaching a single universal APK is recommended. ABI-specific names containing `arm64-v8a`, `armeabi-v7a`, `x86_64` or `x86` are supported; files named `debug` are excluded. If no compatible APK is attached, the dialog offers the GitHub release page.

To keep the source repository private, publish APK releases to a separate public GitHub repository and build NAAR with, for example:

```powershell
.\gradlew.bat assembleRelease -PnaarUpdateRepository=OWNER/PUBLIC-RELEASES -PnaarVersionCode=2 -PnaarVersionName=1.1.0
```

Set this source on the initial distributed build too, so installed copies know where to check. Release APK signing can be configured through Android Studio's **Generate Signed App Bundle or APK** flow.

## Downloading and installing

Users can download the APK from the update dialog, cancel the download, or defer the update and reopen it from settings. Downloads follow HTTPS redirects and stay in the app's cache. The app verifies the complete asset size, GitHub's SHA-256 digest when supplied, application ID, version name, increasing Android version code and minimum Android version. Failed or cancelled partial downloads are removed.

After downloading, **Install update** opens Android's installer. If needed, Android's **Allow from this source** screen opens first; returning with permission granted continues to the installer. Installation always requires the system confirmation. The updater does not need media or shared-storage permissions. No release is downloaded or installed automatically.
