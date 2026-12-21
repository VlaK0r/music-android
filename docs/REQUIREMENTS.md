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
- Support play, pause, next, previous, seeking, and queue management.
- Support shuffle and repeat modes.
- Support background playback with the screen off.
- Provide Android media notification and lock-screen controls.
- Preserve queue and playback position across ordinary process/device restarts.
- Apply ReplayGain according to user settings.
- Verify gapless behavior with a defined test fixture set.

### Connectivity

- Support a LAN address and a remote HTTPS/VPN address for the same server.
- Verify stable server identity before switching between configured addresses.
- Recover from temporary network loss without silently clearing the queue.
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
- Playlists
- Now Playing and queue
- Track details / all tags
- Server and application settings

## 4. Local persistence

Room stores only the data needed for a responsive client and recovery, such as cached catalogue pages, queue entries, and playback state.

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

Test playback with screen off, notification controls, Bluetooth disconnect/reconnect, Wi-Fi-to-mobile-data transitions, server failover, queue restoration, seeking, gapless test albums, and ReplayGain fixtures.
