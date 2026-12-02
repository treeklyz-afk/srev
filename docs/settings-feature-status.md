# Home, settings, and offline feature status

## Working in this staged update

- Home feed that uses yt-dlp's YouTube `ytsearch` for an initial popular-videos query and user searches. A user may paste a video-page URL from a supported extractor to add a result card. Tapping a card asks yt-dlp for a stream and plays it in the Media3 in-app player when one muxed audio/video format is available. This is not a universal search API for every yt-dlp-supported site; DRM, separate audio/video-only formats, extractor failures, or site changes can prevent in-app playback.
- Adult access switch in Settings. Enabling routes through an 18+ self-attestation screen; declining leaves access off. Consent is stored locally, can be revoked, and gates the Adult provider hub and its offline library. Revoking consent cancels queued, running, and paused adult-source download jobs.
- Fragment concurrency slider from 1 to 16. The selected value is saved in SharedPreferences and passed to yt-dlp as `--concurrent-fragments`. This applies to segmented HLS/DASH sources where supported; it cannot make every direct-file or network-bound download faster.
- Offline library that scans already-saved files in `Idz/Video`, `Idz/Audio`, `Idz/Image`, and `Idz/Files`, plus adult-source media in `/storage/emulated/0/.xoo`. Files open through a non-exported FileProvider with read-only URI permission. The library requires storage access and Adult consent in this app.
- Optional 24-hour cleanup for files older than 24 hours in `.xoo`. Cleanup runs when the app checks storage, before an adult download uses the folder, and through periodic WorkManager work. Android may defer periodic work, so deletion is best-effort, not guaranteed at the exact 24-hour mark. The directory is primary shared storage, not removable microSD. `.nomedia` hides content from ordinary gallery scans but does not encrypt it. Deleted media is not automatically downloaded again; a user must manually re-download it with internet access.
- Clearing inactive download records, without deleting the saved media files.
- Runtime version display and direct source URL analysis via the bundled yt-dlp extractor when supported.

## Not implemented in this update

This is not the complete 135-item Advanced Settings specification. The app still uses SharedPreferences and its existing JSON download-job store; Room and DataStore migration, settings search/modes, import/export, reset-all, schedules, speed limits, retries, simultaneous-job controls, custom paths, private/PIN/biometric locks, built-in browser, network proxy controls, diagnostics/export, and the other listed items are not implemented yet. No UI switch is shown for those unsupported options.

No official public developer API documentation was verified for XNXX or xHamster. The app opens the providers' own pages externally after consent and handles copied direct video URLs with yt-dlp where the provider permits access. Provider feeds/search and new downloads need internet; only files already downloaded to the device are available offline. See [adult source integration notes](adult-source-integration.md).
