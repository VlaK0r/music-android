# Android Architecture

**Document version:** 0.2

## 1. Technology direction

- Kotlin
- Jetpack Compose for UI
- AndroidX Media3 / ExoPlayer for playback
- `MediaLibraryService` and `MediaLibrarySession` for system media integration
- Room for local persistence
- DataStore for preferences
- Retrofit and OkHttp for REST communication
- Coil for authenticated artwork loading

Pinned implementation baseline: Android Gradle Plugin 8.9.2, Kotlin 2.1.20, Gradle 8.11.1, JDK 17, compileSdk 35, minSdk 26, targetSdk 35.

## 2. Architectural boundaries

Use a feature-oriented app with a small set of shared core modules.

Suggested modules:

- `app`: application entry point and dependency wiring
- `core/model`: domain models and identifiers
- `core/network`: API client, authentication, connectivity
- `core/database`: Room database and DAOs
- `core/data`: repositories coordinating remote and local data
- `core/queue`: Room-first queue repository, server synchronization, revision checks, and pending operations
- `core/player`: Media3 player, session, queue persistence, audio processing
- `feature/library`: home and library navigation
- `feature/artists`
- `feature/albums`
- `feature/genres`
- `feature/search`
- `feature/queues`: automatic queues, saved queues, queue editing, and queue selection
- `feature/player`
- `feature/settings`

The initial implementation keeps these boundaries in the `:app` module while APIs and UI are still small; extraction into Gradle modules should happen when ownership and dependency boundaries are stable.

## 3. Implemented catalogue flow

- Server identity is verified before login and a saved session is restored only against the same server ID.
- Native bearer credentials are encrypted with an AES-GCM key held by Android Keystore.
- Catalogue requests use authenticated API calls and server-side pagination.
- The library exposes artists, album groups, genres, and global search.
- Users can navigate from an artist to their album groups, from an album group to its release editions, and from a release to its track listing.
- A track detail shows the actual file variants and technical metadata returned by the server.
- Artwork requests include the bearer token; local filesystem paths are never used by the client.

The catalogue is currently loaded from the server on demand. A Room-backed offline catalogue cache is not implemented yet.

## 4. Playback service

The service owns:

- ExoPlayer instance
- MediaLibrarySession
- Active queue and current media item
- Playback state
- Audio focus and noisy-route handling
- Persistent playback snapshot
- ReplayGain audio processing, once implemented and tested

Compose screens must not own the lifetime of the player. The player belongs to the media service.

## 5. Data flow

- Browse/search requests go through repositories to the server API.
- Catalogue responses may be cached in Room.
- Each queue entry has a stable occurrence ID as well as a server audio-file ID. Duplicate occurrences of the same file are allowed. Android creates the occurrence UUID before writing an offline add to Room and persists it in the outbox so all retries reuse the same ID.
- With shuffle enabled, the device selects the next occurrence from its own shuffle sequence and passes its item ID to the server's consume operation.
- Room is the immediate local copy used by Media3; queue changes are recorded locally before network synchronization.
- The server stores shared queue contents and a monotonically increasing queue revision. All devices can list and open every queue.
- A manually named queue is the same mutable queue object. Saving it supplies a name; later adds, reorders, deletes, and consumed entries update that queue.
- When a device opens a different queue, the previous queue stays stored on the server and its queue-specific playback state remains in Room/server. The device changes only its active queue reference.
- Playback position, current item, playing-paused status, shuffle, and repeat are persisted per device and per queue. Switching away from a queue and returning restores that device's previous cursor; another device retains its own cursor.
- Network failures preserve local queue data and pending operations. Synchronization resumes after reconnection; stale revisions are not silently overwritten.

## 6. Server profile

A server profile contains:

- Stable server ID
- One or more base URLs (LAN and remote/VPN)
- Display name
- Authentication/session state
- Last successful connection metadata

The app must verify that alternate URLs belong to the same server before switching between them.

## 7. Resilience

- Separate UI state from playback state.
- Avoid coupling playback to a screen or navigation destination.
- Use bounded network retries and respect cancellation.
- Do not repeatedly retry a permanent authentication or not-found error.
- Preserve queue state when connectivity is lost.
- Restore the active queue and playback position for that specific queue after process recreation from Room, without requiring the server to be online.
- On reconnect or app resume, reconcile the local queue revision with the shared server queue.
- Use stable queue-item IDs for idempotent retries and revision checks for concurrent edits from another device.

## 8. Android system integration

Use the Media3 media session as the single source of truth for system controls. Support notification, lock-screen, headset/Bluetooth controls, audio focus changes, and Android Auto browsing/playback through the MediaLibrarySession.

Android Auto compatibility must be validated on a real or supported test environment; merely compiling the service is not acceptance.
