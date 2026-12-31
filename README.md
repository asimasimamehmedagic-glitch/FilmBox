# FilmBox Balkan

Native Android app built with Kotlin and Jetpack Compose.

## Current features
- Live movie catalogue loaded from the Internet Archive advanced search API
- Search by title
- Film details and cover images
- Media3 video player for compatible MP4, M4V and WebM files
- SRT and WebVTT subtitle support when subtitle files are provided with an item

## Content and rights
The app currently searches Internet Archive's `feature_films` and `opensource_movies` collections. Availability, playback compatibility and rights vary by individual item. Only play or distribute content when you have permission or the item is clearly offered under a suitable public-domain or open licence. This is not a catalogue of current commercial releases.

## Build an APK
GitHub Actions builds a debug APK automatically on pushes to `main`.

1. Open the **Actions** tab.
2. Select **Build FilmBox Android APK**.
3. Open the latest run and wait for the build to finish.
4. Download the `FilmBox-debug-apk` artifact.

The APK is a development build for testing, not a Play Store release.
