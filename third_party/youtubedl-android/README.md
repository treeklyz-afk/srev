# yt-dlp Android runtime assets

The arm64-v8a `.so` files under `app/src/main/jniLibs/arm64-v8a/` and the `app/src/main/res/raw/ytdlp` resource are copied from [`yausername/youtubedl-android`](https://github.com/yausername/youtubedl-android), upstream version `0.18.1`, source revision `d725d5c9a18c3a99a13ee0308bf78275dc310760`.

The files are:

- `libpython.so`, `libpython.zip.so`, and `libqjs.so` from the upstream `library` module.
- `libffmpeg.so`, `libffmpeg.zip.so`, and `libffprobe.so` from the upstream `ffmpeg` module.
- `ytdlp`, the bundled yt-dlp program resource from the upstream `library` module.

The app still uses the upstream Maven AARs for their Kotlin/Java wrapper APIs. The local JNI files are kept in the repository for review and reproducibility; Gradle resolves duplicate native-library paths by selecting one copy. The local files match the same pinned upstream version.

The upstream project is licensed under GNU GPL v3.0. Its license text is included here as `LICENSE`. Upstream source: https://github.com/yausername/youtubedl-android