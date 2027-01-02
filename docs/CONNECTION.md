# Server Connection and Network Resilience

**Document version:** 0.1

## 1. Connection model

A server profile may contain more than one base URL for the same server:

- LAN URL for home Wi-Fi
- Remote HTTPS or VPN URL for use away from home

The server exposes `GET /api/v1/server`, including a stable `server_id`. The app must compare this identity before treating URLs as alternate paths to one library.

## 2. Endpoint selection

- Prefer the LAN endpoint when it is reachable on the local network.
- Use the remote endpoint when LAN access is unavailable.
- Use bounded health checks and avoid rapid repeated switching.
- Do not switch to a URL that reports a different server ID.
- Preserve queue entries and playback state during endpoint changes.

## 3. Playback interruption

If a stream fails because the endpoint becomes unavailable:

1. Preserve the active media item and queue.
2. Save the last known playback position.
3. Check other configured URLs for the same server ID.
4. Rebuild the stream request using the alternate base URL.
5. Resume from the saved position where possible.
6. Show a recoverable error if no endpoint is reachable.

The implementation must distinguish connectivity errors from authentication failures, missing tracks, and unsupported media.

## 4. Security

- Require HTTPS for public Internet connections.
- Do not send credentials to a different host until the endpoint has been verified as belonging to the configured server.
- Store session credentials securely.
- Never log tokens or passwords.
- Support session revocation from the server.

## 5. Network setup is documented separately

The project will document direct HTTPS/reverse-proxy and VPN-based deployment patterns. The server itself must not require a VPS or external account to operate.
