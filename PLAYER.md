# Playback Requirements

**Document version:** 0.1

## 1. Core playback behavior

- Play, pause, next, previous, seek, shuffle, and repeat.
- Queue contents are shared server resources. Every device can list and open every automatic or named queue.
- Room keeps a local operational copy; the player never waits for a network request to update its in-memory queue.
- Each occurrence has a stable queue-item ID and a server audio-file ID. Duplicate file occurrences are distinct.
- Generate the queue-item UUID locally before an offline add is placed in Room; persist that exact ID with the outbox operation and reuse it for every retry. Never generate a replacement ID after a timeout.
- When shuffle is enabled, choose the next occurrence from this device's shuffle order and send its item ID as `next_item_id` with consume when another occurrence remains. Consuming the final occurrence requires no successor ID. The server validates the selection; it must not choose a linear successor.
- Persist the device-local shuffled item-ID order per queue in Room, so process recreation and offline playback resume the same shuffle sequence; reconcile it when shared queue entries are added or removed.
- A queue belongs to the MediaLibraryService, not to an Activity.
- The current queue and pending mutations are persisted locally. Queue contents synchronize with the server; playback position/state remain per device and per queue. Switching away from a queue preserves that device's cursor so reopening restores the previous position.
- Manually saving a queue requires a name entered by the user and sends the target `queue_id`. It names the same mutable queue, not a frozen snapshot; a pending save can synchronize after the device has switched to another queue.
- Switching to another queue preserves the previous queue and changes only this device's active queue reference.
- With repeat off, natural completion removes the current occurrence through consume. With repeat one, natural completion restarts that same occurrence without consuming it. With repeat all, natural completion advances through this device's persisted linear/shuffle order and wraps to its first surviving occurrence without changing shared queue contents. An explicit Next always consumes the current occurrence, regardless of repeat mode.
- If a refreshed queue no longer contains this device's current item because another device removed it, reconcile against the previous Room queue and persisted shuffle order: choose the next surviving occurrence, wrap only for repeat all, reset position, and persist the corrected cursor using the server's expected device-state revision. If no successor remains, clear current_item_id and pause. Never send a stale item ID.
- Concurrent edits use the server queue revision. A stale mutation must refresh and reconcile rather than overwrite newer server data.
- Reconnect and resume behavior must be explicit and testable.

## 2. Queue synchronization and persistence

- Room is the local source of truth for immediate player operation and offline edits.
- The server is the shared source of truth for queue contents and queue names.
- Sync queue item additions, removals, ordering, and consumption using stable occurrence IDs and queue revisions.
- A repeated queue-add with the same item ID, queue, file, and insertion position is an acknowledgement of the same operation. Handle `200` as an already-present item and `204` as an already-accepted item that was subsequently removed; refresh the shared queue before clearing dependent local state.
- Every playback-state update, consume request, and save request carries its explicit `queue_id`; these operations must still synchronize after this device has activated a different queue. A consume retry reuses the same queue ID, item ID, next-item ID, and original request semantics; a durable receipt acknowledges it without consuming twice. Repeating a save with the same queue ID and name is also acknowledged without switching the active queue.
- Retry transient network failures with bounded backoff; do not discard pending local changes.
- When a queue revision conflict is returned, fetch the current server queue and reconcile pending operations by item ID. When a device-state revision conflict is returned for an inactive queue, fetch `GET /api/v1/queues/{queueId}/state` without activating it, then reconcile the local cursor. Never replace the server queue with a stale whole-queue copy.
- Refresh the queue when the app resumes, when the active queue is opened, after a local mutation, and while another device may be editing it. After refresh, reconcile the local cursor and shuffle order against the new occurrence IDs before resuming playback.
- Store playback position and transport state against the local device ID. Opening the same queue on another device must not seek or start/stop this device. Each device also retains its own cursor for the queue when it switches temporarily to another queue. State updates include `queue_id`, not merely the currently active queue, so delayed outbox updates can target an inactive queue without toggling the active pointer.

## 3. Bluetooth and audio route changes

A Bluetooth disconnect or audio route change must not be interpreted as a queue-clear command.

Expected behavior:

- Handle Android audio focus and audio becoming noisy events.
- Apply the configured pause behavior on route loss.
- Keep the current item, local queue copy, pending sync operations, and playback snapshot.
- Do not call queue-clear or release the player solely because a Bluetooth device disconnected.
- Allow the user to resume after reconnecting or selecting another audio route.
- Treat explicit user Stop/Clear actions separately from route changes.

The exact behavior for vehicle head units and different Bluetooth profiles must be tested on physical devices.

## 4. Gapless playback

Gapless playback is an MVP requirement for supported combinations of container, codec, and device decoder.

- Use Media3 capabilities appropriately.
- Avoid introducing unnecessary rebuffering or player recreation between adjacent tracks.
- Test albums with known encoder delay/padding and continuous transitions.
- Record device/codec-specific limitations rather than claiming universal gapless behavior.

Acceptance means no avoidable application-added gap on the supported test matrix. It does not imply every Android device/codec combination is bit-perfect.

## 5. ReplayGain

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

## 6. System controls

Support:

- Foreground media playback service
- Media notification controls
- Lock-screen controls
- Headset and Bluetooth media buttons
- Audio focus changes
- Android Auto media browsing/playback via MediaLibrarySession

## 7. Audio fidelity

The MVP streams the original server file and does not request transcoding.

The app must report or expose the source codec and technical properties where available. Do not promise bit-perfect output: Android's device decoder, audio mixer, effects, and hardware route may resample or otherwise process audio.

## 8. Test fixtures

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
