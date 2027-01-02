# Android Client Requirements

**Document version:** 0.1  
**Status:** Initial baseline

## 1. Product scope

The Android app is the primary user interface and playback client for Music Server. It connects to a server owned by the user, browses its catalogue, and streams original audio.

The MVP is single-owner, but user-specific state must be modelled explicitly where practical.

## 2. MVP features

### Library browsing

- Browse artists, album artists, albums/releases, tracks, and genres.
- View track, album, and artist details.
- Search the server catalogue.
- Display embedded/sidecar artwork provided by the server.
- Display a detailed track information page with supported tags and MusicBrainz IDs.

### Playback

- Stream original server audio; no client-side transcoding is required.
- Support play, pause, next, previous, seeking, and shared queue management.
- Support shuffle and repeat modes.
- Support background playback with the screen off.
- Provide Android media notification and lock-screen controls.
- Persist a Room copy of queue contents and per-device playback state across ordinary process/device restarts.
- Synchronize queue contents with the server so every device can list and open all queues.
- Preserve the previous queue when opening a different queue.
- Allow manual saving under a user-entered name; saved queues remain mutable as entries are played, added, reordered, or removed.
- Preserve order and duplicate occurrences; use a stable ID for each occurrence. Generate each new occurrence ID before enqueueing locally and retain it across request retries so a response-lost add cannot create a duplicate.
- Keep playback position, current item, shuffle, repeat, and transport state separate per device and per queue, so switching away and back restores that device's progress.
- With repeat off, natural completion consumes the current occurrence; repeat one restarts the same occurrence without consuming it; repeat all advances and wraps through the device-local order without mutating shared queue contents. Explicit Next always consumes the current occurrence.
- When a remote edit removes this device's current occurrence, reconcile the stale cursor against the previous Room order and persisted shuffle order, select the next surviving item (wrap only for repeat all), reset position, and persist the valid cursor with the expected device-state revision. Pause and clear the current item when no successor remains.
- Resolve cross-device edits by server revision and stable item IDs, never by silently overwriting newer queue contents. Read an inactive queue's per-device state by queue ID during conflict recovery; reconciliation must not temporarily change the active queue.
- Apply ReplayGain according to user settings.
- Verify gapless behavior with a defined test fixture set.

### Connectivity

- Support a LAN address and a remote HTTPS/VPN address for the same server.
- Verify stable server identity before switching between configured addresses.
- Recover from temporary network loss without silently clearing the local queue or losing pending queue changes. Queue-scoped state, consume, and manual-save operations must remain syncable after the active queue changes; retries must reuse stable operation identity and never apply a consume twice.
- Show a clear connection state and actionable errors.

### System integration

- Handle audio becoming noisy and Bluetooth/audio route changes.
- Expose media controls through Android system media sessions.
- Provide the Media Library service structure needed for Android Auto integration.
- Do not treat Bluetooth disconnect as a request to delete or reset the queue.

## 3. Main screens

- Home/library
- Artists
- Albums/releases
- Tracks
- Genres
- Search
- Queues (automatic queues and manually named saved queues)
- Now Playing and queue
- Track details / all tags
- Server and application settings

## 4. Local persistence

Room stores the local queue mirror, queue-item IDs/order, server revision, pending sync operations, current queue reference, and per-device/per-queue playback state, alongside cached catalogue pages.

DataStore stores preferences and non-secret settings.

Credentials must be stored using an appropriate Android secure-storage approach, not as plaintext in ordinary preferences.

Offline audio downloads are out of scope for MVP.

## 5. Out of scope for MVP

- Full offline music library/download manager
- Multiple server accounts in one app profile
- Listening analytics and recommendation engine
- Tag editing on the server
- Cloud account or vendor-controlled backend

## 6. Acceptance criteria

Test playback with screen off, notification controls, Bluetooth disconnect/reconnect, Wi-Fi-to-mobile-data transitions, server failover, queue restoration and offline edits, queue synchronization between two devices, duplicate/reordered entries, revision-conflict recovery, seeking, gapless test albums, and ReplayGain fixtures.
