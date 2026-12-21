# Crystal Player

Android TV and Fire TV IPTV player focused on Xtream Codes, live television, EPG and TMDB metadata enrichment.

## Product scope

- IPTV account and content access through Xtream Codes API only.
- No M3U support.
- Live TV categories, channels and playback.
- EPG sourced from the Xtream provider.
- TMDB integration to enrich EPG-linked programmes with metadata, artwork, synopsis, genres and film/series details.
- Media3 / ExoPlayer playback.
- Remote-control-first navigation (D-Pad).

## Platform compatibility

- Minimum Android version: Android 6.0 (API 23).
- Target and compile SDK: keep current stable Android SDK levels, independently of the minimum supported runtime.
- Target devices: Android TV / Google TV and Amazon Fire TV, including Fire OS 8.
- Core playback and navigation must not require Google Play Services.
- Declare touchscreen and Leanback features as optional where appropriate, so TV and compatible sideloaded devices are not unnecessarily filtered.
- Provide Android TV launcher banner and launcher entries.

## Technical baseline

- Kotlin and Android Gradle Kotlin DSL.
- Java 17 source and target compatibility.
- AndroidX Core, AppCompat and Leanback where required.
- Pin Media3 to a release verified to support API 23; do not upgrade Media3 without checking its minSdk, manifest merger and real-device playback.
- Keep provider access, EPG parsing/matching, TMDB metadata, persistence and playback in separate components.
- Prefer hardware-supported codecs and graceful fallback; do not force AV1, HEVC or HDR profiles on devices that may not support them.
- Keep cleartext traffic disabled in production unless a documented provider/device requirement justifies a narrowly scoped exception.

## Playback and TV requirements

- Handle player lifecycle correctly across activity start/stop and release resources.
- Support D-Pad focus and media keys.
- Validate HLS and other stream formats actually returned by Xtream providers.
- Test on Android 6/API 23 and newer Android TV devices, plus physical Fire OS 8 hardware.
- Verify audio/video codec combinations, buffering, TLS and provider compatibility on real devices.

## Signing and releases

- Release APKs must use the project's stable release signing identity.
- Never distribute debug builds as production releases.
- Increment versionCode and versionName for each release.
- Publish release APKs and notes only after build and device validation.

## Initial implementation stages

1. Establish Gradle project, manifest, launcher assets and CI build.
2. Implement Xtream authentication and account persistence.
3. Implement live TV categories, channel list and playback.
4. Implement EPG ingestion, programme timeline and matching.
5. Add TMDB enrichment and artwork.
6. Add settings, favorites, polish and compatibility testing.

## Secrets

Do not commit Xtream credentials, TMDB API credentials, signing keystores, passwords or private signing material. Use local untracked configuration or protected CI secrets.
