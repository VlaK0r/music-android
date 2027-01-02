# Server Connection and Network Resilience

**Document version:** 0.2

## 1. Connection model

A server profile may contain more than one base URL for the same server:

- LAN URL for home Wi-Fi
- Remote HTTPS or VPN URL for use away from home

The server exposes `GET /api/v1/server`, including a stable `server_id`. The app compares this identity before treating URLs as alternate paths to one server or restoring a session.

The current Android onboarding accepts HTTPS base URLs, including reverse-proxy paths. A base URL must not contain embedded credentials, query parameters, or a fragment.

## 2. Authentication

- Verify the server identity with the public `GET /api/v1/server` endpoint before sending credentials.
- Use `POST /api/v1/auth/login` with `client_type=native` and `platform=android`.
- Native login must return a bearer access token and a server-issued session/device identity.
- Use `GET /api/v1/auth/session` to validate a restored session.
- Use `POST /api/v1/auth/logout` to revoke the current session.
- The Android client encrypts the bearer token with an AES-GCM key held by Android Keystore.
- Never persist or log the account password. Never log access tokens.

## 3. Endpoint selection

- Prefer the LAN endpoint when it is reachable on the local network.
- Use the remote endpoint when LAN access is unavailable.
- Use bounded health checks and avoid rapid repeated switching.
- Do not switch to a URL that reports a different server ID.
- Preserve queue entries and playback state during endpoint changes.

## 4. Playback interruption

If a stream fails because the endpoint becomes unavailable:

1. Preserve the active media item and queue.
2. Save the last known playback position.
3. Check other configured URLs for the same server ID.
4. Rebuild the stream request using the alternate base URL.
5. Resume from the saved position where possible.
6. Show a recoverable error if no endpoint is reachable.

The implementation must distinguish connectivity errors from authentication failures, missing tracks, and unsupported media.

## 5. Security

- Require HTTPS for Android client connections.
- Do not send credentials to a different host until the endpoint has been verified as belonging to the configured server.
- Store session credentials securely using Android Keystore.
- Never log tokens or passwords.
- Support session revocation from the server.

The server itself does not require a VPS or external account to operate.
