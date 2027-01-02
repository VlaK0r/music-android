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

**Stage:** architecture and repository foundation, version 0.1. No production app functionality has been implemented yet.

## Documentation

- [Requirements](docs/REQUIREMENTS.md)
- [Architecture](docs/ARCHITECTURE.md)
- [Playback requirements](docs/PLAYER.md)
- [Server connection](docs/CONNECTION.md)
- [Shared server API contract](https://github.com/VlaK0r/music-server/blob/main/docs/API_CONTRACT.md)
- [Metadata compatibility policy](https://github.com/VlaK0r/music-server/blob/main/docs/METADATA.md)

## Initial technology direction

- Kotlin
- Jetpack Compose
- AndroidX Media3 / ExoPlayer
- MediaLibraryService and MediaLibrarySession
- Room for cached catalogue data, local queue state, and pending queue sync
- DataStore for preferences
- Retrofit / OkHttp for API communication

Dependency versions and Android SDK levels will be pinned when implementation begins.

## Design principles

1. Playback must not depend on an Activity remaining open.
2. A Bluetooth disconnect must not silently clear the queue.
3. Queue contents must survive process/device restarts and synchronize across devices; playback position remains per device and per queue.
4. Local and remote addresses must resolve to the same verified server identity.
5. Server audio is streamed unchanged in the MVP; device decoding capabilities still apply.
6. Any automatic or manually named queue must be accessible from every authenticated device. Manual save uses a name entered by the user.

## License

This project is licensed under the **Apache License, Version 2.0**. See [LICENSE](LICENSE).

SPDX identifier: `Apache-2.0`.
