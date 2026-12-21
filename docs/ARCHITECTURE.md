# Android Architecture

**Document version:** 0.1

## 1. Technology direction

- Kotlin
- Jetpack Compose for UI
- AndroidX Media3 / ExoPlayer for playback
- `MediaLibraryService` and `MediaLibrarySession` for system media integration
- Room for local persistence
- DataStore for preferences
- Retrofit and OkHttp for REST communication

Exact dependency versions, min/target SDK, and build tooling will be selected and pinned when implementation begins.

## 2. Architectural boundaries

Use a feature-oriented app with a small set of shared core modules.

Suggested modules:

- `app`: application entry point and dependency wiring
- `core/model`: domain models and identifiers
- `core/network`: API client, authentication, connectivity
- `core/database`: Room database and DAOs
- `core/data`: repositories coordinating remote and local data
- `core/player`: Media3 player, session, queue persistence, audio processing
- `feature/library`: home and library navigation
- `feature/artists`
- `feature/albums`
- `feature/genres`
- `feature/search`
- `feature/playlists`
- `feature/player`
- `feature/settings`

Compose screens must not own the lifetime of the player. The player belongs to the media service.

## 3. Playback service

The service owns:

- ExoPlayer instance
- MediaLibrarySession
- Queue and current media item
- Playback state
- Audio focus and noisy-route handling
- Persistent playback snapshot
- ReplayGain audio processing, once implemented and tested

UI components observe state and send commands through the session/controller APIs. Destroying an Activity must not destroy playback.

## 4. Data flow

- Browse/search requests go through repositories to the server API.
- Catalogue responses may be cached in Room.
- Queue items use stable server track IDs, not only display titles or stream URLs.
- The player resolves a queue item to a stream endpoint using the active verified server profile.
- Network failures should preserve queue metadata and last known playback position.

## 5. Server profile

A server profile contains:

- Stable server ID
- One or more base URLs (LAN and remote/VPN)
- Display name
- Authentication/session state
- Last successful connection metadata

The app must verify that alternate URLs belong to the same server before switching between them.

## 6. Resilience

- Separate UI state from playback state.
- Avoid coupling playback to a screen or navigation destination.
- Use bounded network retries and respect cancellation.
- Do not repeatedly retry a permanent authentication or not-found error.
- Preserve queue state when connectivity is lost.
- Restore the queue and position after process recreation, subject to server availability.

## 7. Android system integration

Use the Media3 media session as the single source of truth for system controls. Support notification, lock-screen, headset/Bluetooth controls, and Android Auto browsing/playback through the media library session.

Android Auto compatibility must be validated on a real or supported test environment; merely compiling the service is not acceptance.
