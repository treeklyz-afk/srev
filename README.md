# srev

## Build the Android APK

Pushes and pull requests targeting `main` or `master`, as well as manual runs, build the debug APK with GitHub Actions.

To download it, open the repository's **Actions** tab, select **Build Android APK**, open a successful run, and download the `srev-debug-apk` artifact. The APK is built at `app/build/outputs/apk/debug/app-debug.apk` and the workflow keeps the artifact for 14 days.

For a local build, use JDK 17, install Android SDK platform 36 and build-tools 36.0.0, then run:

```sh
gradle --no-daemon :app:assembleDebug
```
