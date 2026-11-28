# srev

## Build the Android APK

Pushes and pull requests targeting `main` or `master`, as well as manual runs, build the debug APK with GitHub Actions.

To download it, open the repository's **Actions** tab, select **Build Android APK**, open a successful run, and download the `srev-debug-apk` artifact. The APK is built at `app/build/outputs/apk/debug/app-debug.apk` and the workflow keeps the artifact for 14 days.

For a local build, use JDK 17, install Android SDK platform 36 and build-tools 36.0.0, then run:

```sh
gradle --no-daemon :app:assembleDebug
```

## Bundled Android media tools

The APK includes the Android-native `arm64-v8a` runtime through the [yt-dlp-android library](https://github.com/yausername/youtubedl-android): yt-dlp, Python, QuickJS, and FFmpeg. Gradle merges the AARs' native libraries into the APK, so no Linux executables are downloaded or renamed to `.so` files at runtime. The app initializes the packaged runtime and uses the Android wrapper API for format inspection and downloads. This targets 64-bit ARM Android devices.

The upstream yt-dlp-android project is licensed under GNU GPL v3.0. Review the upstream license and source-distribution requirements before redistributing the APK: [license](https://github.com/yausername/youtubedl-android/blob/master/LICENSE), [source](https://github.com/yausername/youtubedl-android).
