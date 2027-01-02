# Music Android

Android client for the self-hosted Music Server.

## Goals

- Browse a personal music collection hosted on the owner's server.
- Search artists, releases, tracks, and genres; browse and open saved queues.
- Stream original audio files from the server.
- Provide reliable background playback and queue persistence.
- Support local-network and remote server addresses.
- Integrate with Android media controls, Bluetooth headsets, and Android Auto.

## Project status

**Stage:** version 0.5.0. Server connection, native authentication, catalogue browsing, authenticated artwork, Media3 streaming playback, and the first shared mutable queue implementation are included.

## Implemented

- HTTPS server URL entry and validation.
- Public server identity check through `GET /api/v1/server`.
- Native login, session restore, and logout.
- Bearer-token encryption at rest using Android Keystore (AES-GCM).
- Authenticated catalogue browsing: artists, album groups, genres, and search.
- Navigation from artist to albums, album group to editions, and edition to track listing.
- Track detail view with the real audio-file variants reported by the server.
- Authenticated album-artwork loading.
- Authenticated original-audio playback using Media3 and the server's byte-range streaming endpoint.
- Background playback service with media-session notification/lock-screen controls, audio focus, wake lock, and pause on audio-route loss.
- Playback controls for pause/resume, seeking, previous/next, shuffle, and repeat.
- Shared automatic and manually named queues, with save-as-name preserving the same mutable queue.
- Room-backed local queue copies and a durable outbox for offline add, remove, save, consume, and device-state updates.
- Stable queue occurrence IDs, preserving duplicate audio-file entries.
- Queue switching and per-device playback cursor/shuffle state.
- APK builds and unit tests in GitHub Actions.

## Not implemented yet

- Advanced multi-device conflict and offline-recovery testing on physical devices.
- Gapless transition verification, ReplayGain, and Android Auto browsing.
- Android Auto browsing and end-to-end physical-device testing.

## Documentation

- [Requirements](docs/REQUIREMENTS.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Playback requirements](docs/PLAYER.md)
- [Server connection](docs/CONNECTION.md)
- [Shared server API contract](https://github.com/VlaK0r/music-server/blob/main/docs/API_CONTRACT.md)
- [Metadata compatibility policy](https://github.com/VlaK0r/music-server/blob/main/docs/METADATA.md)

## Technology

- Kotlin and Jetpack Compose
- AndroidX Media3 / ExoPlayer
- Room for local queue persistence and offline operations
- DataStore for preferences
- Retrofit / OkHttp for API communication
- Coil for authenticated artwork loading

## Design principles

1. Playback must not depend on an Activity remaining open.
2. A Bluetooth disconnect must not silently clear the queue.
3. Queue contents must survive process/device restarts and synchronize across devices; playback position remains per device and per queue.
4. Local and remote addresses must resolve to the same verified server identity.
5. Server audio is streamed unchanged in the MVP; device decoding capabilities still apply.
6. Any automatic or manually named queue must be accessible from every authenticated device. Manual save uses a name entered by the user.
7. A named queue remains mutable; it is not an immutable playlist snapshot.
8. Duplicate files in a queue are separate occurrences with stable item IDs.

## License

This project is licensed under the **Apache License, Version 2.0**. See [LICENSE](LICENSE).

SPDX identifier: `Apache-2.0`.
