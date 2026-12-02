# srev

## App screens and downloads

The app opens on **Home**, which loads a YouTube search feed through yt-dlp and allows searching or pasting a supported video-page URL. Tapping a result resolves a muxed audio/video stream and opens it in an in-app Media3 player. Arbitrary website URLs are handled by yt-dlp only when an extractor supports them; this is not a universal multi-site search feed, and pages that expose only separate audio/video streams, DRM, or unsupported formats may not play in the in-app player.

The **xHamster latest page** is a separate, opt-in Home panel. It remains off by default and is not loaded until both the Adult 18+ consent and the **Show xHamster latest page on Home** Settings switch are enabled. The panel and its separate full-screen `XHamsterActivity` show the provider's own live website/player; this is not a scraped/API-powered video catalog and the provider determines which content is shown by region/account. When the switch is off or consent is revoked, the panel is removed and its WebView is destroyed; consent revocation also turns the preference off. Playback and any protected/DRM media remain controlled by xHamster and the Android WebView/device DRM support. The app does not decrypt, bypass, or save protected streams. There is no guarantee that provider playback works on every Android device or that the provider permits a given video to play in WebView.

Use **Extract**, **Formats**, **Quality**, and **Downloads** for the download workflow. The **Adult** provider hub and saved adult media remain unavailable until the user explicitly confirms they are 18+ and legally permitted to view adult material. Other provider homepages can be opened in the external browser; users can copy a video URL and request yt-dlp analysis in the app when an extractor supports it.

Adult-source media downloads are saved in `/storage/emulated/0/.xoo` on primary shared storage, not on a removable microSD card. A `.nomedia` marker hides the folder from normal gallery scans, but it does not encrypt the files. The Settings cleanup option deletes files older than 24 hours when app-start, folder-access, or periodic WorkManager cleanup runs; Android may delay background execution, so deletion is best-effort rather than exact to the hour. Expired media is not fetched again automatically. Re-downloading requires the user to repeat the download while online and with consent enabled. The gated Adult hub lists the saved `.xoo` media alongside files in `Idz/` for local playback; live site pages and new downloads require internet.

Downloads run as long-running WorkManager foreground work with a persistent notification and their job state is stored locally. They are designed to continue when the activity is closed or swiped away from Recents. Android can still stop work after the user force-stops the app, uninstalls it, disables its notifications/restrictions, or when system/network conditions intervene; on Android 13 and newer, allow notifications so download progress is visible. Resuming depends on the source supporting yt-dlp's partial-file continuation.

Settings displays runtime versions, lets the user select 1–16 concurrent yt-dlp fragments for segmented sources, and can clear inactive download records without deleting saved files. Fragment concurrency may speed up HLS/DASH sources where supported, but cannot guarantee higher speed for every site or network. No official public developer API documentation was verified for XNXX or xHamster. Their direct media URLs use yt-dlp's built-in extractors when available and permitted; no unofficial scraper/API client is bundled. This is a staged settings update, not the full Advanced Settings checklist; implemented and pending features are listed in [settings feature status](docs/settings-feature-status.md) and [adult-source integration notes](docs/adult-source-integration.md).

## Build the Android APK

Pushes and pull requests targeting `main` or `master`, as well as manual runs, build the debug APK with GitHub Actions. CI uses the same checked-in Gradle Wrapper as local builds.

To download the APK, open the repository's **Actions** tab, select **Build Android APK**, open a successful run, and download the `srev-debug-apk` artifact. The workflow keeps it for 14 days.

For a local build, install JDK 17 and Android SDK platform 36 plus build-tools 36.0.0, then run from the repository root:

```sh
./gradlew --no-daemon :app:assembleDebug
```

The Gradle Wrapper files are committed in the repository and pin Gradle 8.13. The first build downloads that distribution automatically; you do not need to install Gradle separately.

## Build with AndroidIDE

In AndroidIDE, first install its terminal, JDK, SDK, and command-line tools as described in the [AndroidIDE setup guide](https://docs.androidide.com/user/installation.html). In the AndroidIDE terminal, install the SDK platform and build tools used by this project:

```sh
sdkmanager --install "platforms;android-36" "build-tools;36.0.0" "platform-tools"
```

Open the repository root (the folder containing `settings.gradle` and `gradlew`) as an existing project, wait for Gradle sync, and use **Run/Build**. The checked-in wrapper makes AndroidIDE use Gradle 8.13 instead of its fallback Gradle 7.4. The project requires JDK 17 and AGP 8.13.2. If the IDE toolbar does not invoke the wrapper, run this in its terminal from the repository root:

```sh
./gradlew --no-daemon :app:assembleDebug
```

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`. AndroidIDE's project says it is no longer maintained, so the exact experience can vary by IDE release and installed SDK components.

## Bundled Android media tools

The APK includes an Android-native `arm64-v8a` runtime: official yt-dlp `2026.11.23`, Python `3.11.10`, QuickJS, and FFmpeg. The Android wrapper and FFmpeg AARs use upstream `yt-dlp-android` `0.18.1`, currently its latest published release. The native files are checked into `app/src/main/jniLibs/arm64-v8a/`, and the yt-dlp resource is in `app/src/main/res/raw/ytdlp`; `third_party/youtubedl-android/` records versions, checksums, provenance, and license. On first media-tool initialization after updating the app, older cached yt-dlp copies are replaced by the bundled runtime, then the app best-effort checks yt-dlp's official stable channel. No Linux executables are renamed to `.so` files. This targets 64-bit ARM Android devices.

The upstream yt-dlp-android project is licensed under GNU GPL v3.0. Review the upstream license and source-distribution requirements before redistributing the APK: [license](https://github.com/yausername/youtubedl-android/blob/master/LICENSE), [source](https://github.com/yausername/youtubedl-android).
