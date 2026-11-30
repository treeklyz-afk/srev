# yt-dlp Android runtime assets

The arm64-v8a `.so` files under `app/src/main/jniLibs/arm64-v8a/` are copied from [`yausername/youtubedl-android`](https://github.com/yausername/youtubedl-android), upstream version `0.18.1`, source revision `d725d5c9a18c3a99a13ee0308bf78275dc310760`. Version `0.18.1` is the latest upstream Android wrapper release currently published.

The files are:

- `libpython.so`, `libpython.zip.so`, and `libqjs.so` from the upstream `library` module.
- `libffmpeg.so`, `libffmpeg.zip.so`, and `libffprobe.so` from the upstream `ffmpeg` module.
- `ytdlp`, the official yt-dlp `2026.11.23` zipimport executable from [yt-dlp's release assets](https://github.com/yt-dlp/yt-dlp/releases/tag/2026.11.23). SHA-256: `e8665ed64d6b9172773e812f891fb707a0cb1ee8d9ef4fc1acb00cabee4c5256`.

The app still uses the latest published `0.18.1` upstream Maven AARs for the wrapper APIs and FFmpeg package. The app's initializer refreshes any older cached yt-dlp binary from the bundled release, then best-effort checks the official stable release channel. The Android runtime includes Python 3.11.10, compatible with yt-dlp 2026.11.23's Python 3.11+ requirement. The local JNI files are kept in the repository for review and reproducibility; Gradle resolves duplicate native-library paths by selecting one copy.

The upstream project is licensed under GNU GPL v3.0. Its license text is included here as `LICENSE`. Upstream source: https://github.com/yausername/youtubedl-android
