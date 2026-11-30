# Settings and offline feature status

## Working in this staged update

- Adult access switch in Settings. Enabling routes through an 18+ self-attestation screen; declining leaves access off. Consent is stored locally, can be revoked, and gates the Adult provider hub and its offline library.
- Fragment concurrency slider from 1 to 16. The selected value is saved in SharedPreferences and passed to yt-dlp as `--concurrent-fragments`. This applies to segmented HLS/DASH sources where supported; it cannot make every direct-file or network-bound download faster.
- Offline library that scans already-saved files in the app's `Idz/Video`, `Idz/Audio`, `Idz/Image`, and `Idz/Files` folders. Files open through a non-exported FileProvider with read-only URI permission. The library requires storage access and Adult consent in this app.
- Clearing inactive download records, without deleting the saved media files.
- Runtime version display and direct source URL analysis via the bundled yt-dlp extractor when supported.

## Not implemented in this update

This is not the complete 135-item Advanced Settings specification. The app still uses SharedPreferences and its existing JSON download-job store; Room and DataStore migration, settings search/modes, import/export, reset-all, schedules, speed limits, retries, simultaneous-job controls, custom paths, private/PIN/biometric locks, built-in browser, network proxy controls, diagnostics/export, and the other listed items are not implemented yet. No UI switch is shown for those unsupported options.

No official public developer API documentation was verified for XNXX or xHamster. The app opens the providers' own pages externally after consent and handles copied direct video URLs with yt-dlp where the provider permits access. Provider feeds/search and new downloads need internet; only files already downloaded to the device are available offline. See [adult source integration notes](adult-source-integration.md).
