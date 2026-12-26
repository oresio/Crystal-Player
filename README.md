# Nexus IPTV

Nexus IPTV is a remote-first IPTV application for Android TV, Google TV and Amazon Fire TV.

## Product scope

- Xtream Codes API as the only IPTV source; no M3U support.
- Live TV with categories, channel list, playback and provider EPG.
- Movies and series libraries with detail pages and playback.
- TMDB metadata and artwork enrichment.
- Media3 / ExoPlayer playback.
- D-Pad-first navigation, favorites and settings.
- No Google Play Services requirement for core features.

## Platform

- Minimum Android version: Android 6.0 (API 23).
- Compile / target SDK: 35.
- Kotlin, Java 17 and Android Gradle Kotlin DSL.
- Target Android TV, Google TV and Fire TV, including Fire OS 8.
- Touchscreen and Leanback features remain optional for sideloading.

## Architecture

The application is being rebuilt from a clean baseline. Provider authentication, Xtream API access, EPG parsing, TMDB metadata, persistence and playback will be implemented as separate modules/components. UI navigation must remain usable with a TV remote.

## Security

Never commit Xtream credentials, TMDB credentials, signing keystores or passwords. Use local untracked configuration and protected CI secrets. Production cleartext traffic remains disabled unless a documented provider requirement justifies a narrowly scoped exception.

## Playback and validation

- Validate the stream types returned by real Xtream providers.
- Handle player lifecycle and release resources correctly.
- Prefer device-supported codecs and graceful fallback.
- Validate API 23 compatibility and physical Fire OS 8 playback.
- Release APKs must be signed with the project's established release identity; debug builds are not production releases.
- Increment versionCode and versionName for each release. Publish only after successful release build and device validation.

## Implementation stages

1. Establish the Android project and CI baseline.
2. Implement Xtream authentication and account persistence.
3. Implement live TV, categories and playback.
4. Implement EPG ingestion and programme matching.
5. Implement movies, series and TMDB enrichment.
6. Add favorites, settings, error handling and device validation.
