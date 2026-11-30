# Adult-source integration notes

Reviewed on 2026-11-30.

## What the app uses

The app does not call a site-owned API for XNXX or xHamster. I did not find official public developer API documentation for either provider during this review. The Adult tab is disabled until a user explicitly confirms they are 18+ and legally permitted to view the material. After consent, the app opens the provider's own homepage in the device browser; it does not fetch or embed an adult feed. A user can copy a video URL in that browser and explicitly request analysis in IDZ. The existing yt-dlp runtime then handles the pasted URL when its built-in extractor supports it and the site permits access.

Upstream yt-dlp lists both `XNXX` and `XHamster` extractors. Its XNXX extractor is for video URLs. Its xHamster extractor handles video URLs and has a separate user/creator playlist extractor. These are yt-dlp extractors, not provider APIs, and upstream support does not guarantee that a particular URL, region, or access state will work.

## Why third-party API wrappers are not embedded

The public Python projects found for [XNXX](https://github.com/EchterAlsFake/unofficial-api-for-xnxx) and [xHamster](https://github.com/EchterAlsFake/xhamster_api) explicitly identify themselves as unofficial, unaffiliated scraper/API wrappers and carry AGPLv3 licensing. They are not official provider APIs. The Android app does not bundle these wrappers or bypass provider access checks.

## Sources

- yt-dlp supported extractor list: https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md
- yt-dlp XNXX extractor: https://github.com/yt-dlp/yt-dlp/blob/master/yt_dlp/extractor/xnxx.py
- yt-dlp xHamster extractor: https://github.com/yt-dlp/yt-dlp/blob/master/yt_dlp/extractor/xhamster.py
- Unofficial XNXX wrapper and license note: https://github.com/EchterAlsFake/unofficial-api-for-xnxx
- Unofficial xHamster wrapper and license note: https://github.com/EchterAlsFake/xhamster_api
