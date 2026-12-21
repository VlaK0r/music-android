# Playback Requirements

**Document version:** 0.1

## 1. Core playback behavior

- Play, pause, next, previous, seek, shuffle, and repeat.
- Queue entries retain stable server track IDs.
- The queue belongs to the client playback session, not to an Activity.
- Queue order and current position are persisted locally.
- A temporary server/network failure must not clear the queue.
- Reconnect and resume behavior must be explicit and testable.

## 2. Bluetooth and audio route changes

A Bluetooth disconnect or audio route change must not be interpreted as a queue-clear command.

Expected behavior:

- Handle Android audio focus and audio becoming noisy events.
- Apply the configured pause behavior on route loss.
- Keep the current item, queue, and playback snapshot.
- Do not call queue-clear or release the player solely because a Bluetooth device disconnected.
- Allow the user to resume after reconnecting or selecting another audio route.
- Treat explicit user Stop/Clear actions separately from route changes.

The exact behavior for vehicle head units and different Bluetooth profiles must be tested on physical devices.

## 3. Gapless playback

Gapless playback is an MVP requirement for supported combinations of container, codec, and device decoder.

- Use Media3 capabilities appropriately.
- Avoid introducing unnecessary rebuffering or player recreation between adjacent tracks.
- Test albums with known encoder delay/padding and continuous transitions.
- Record device/codec-specific limitations rather than claiming universal gapless behavior.

Acceptance means no avoidable application-added gap on the supported test matrix. It does not imply every Android device/codec combination is bit-perfect.

## 4. ReplayGain

Read Track Gain, Album Gain, Track Peak, and Album Peak where present.

User-selectable modes:

- Off
- Track gain
- Album gain

Requirements:

- Apply gain in the playback audio path without modifying source files.
- Prevent clipping according to the selected policy and available peak metadata.
- Preserve the user's selected mode.
- Define behavior when tags are missing or malformed.
- Test multiple formats and transitions between tracks/albums.

ReplayGain processing must be implemented as a tested Media3 audio-processing component; it must not be assumed to exist automatically in ExoPlayer.

## 5. System controls

Support:

- Foreground media playback service
- Media notification controls
- Lock-screen controls
- Headset and Bluetooth media buttons
- Audio focus changes
- Android Auto media browsing/playback via MediaLibrarySession

## 6. Audio fidelity

The MVP streams the original server file and does not request transcoding.

The app must report or expose the source codec and technical properties where available. Do not promise bit-perfect output: Android's device decoder, audio mixer, effects, and hardware route may resample or otherwise process audio.

## 7. Test fixtures

Maintain a playback test set containing:

- Gapless album transitions
- MP3 with encoder delay/padding metadata
- FLAC
- AAC/M4A
- Opus
- Ogg Vorbis
- ReplayGain track and album values
- Missing and malformed ReplayGain tags
- Bluetooth route loss and reconnect scenarios
- Server/network interruption during playback
