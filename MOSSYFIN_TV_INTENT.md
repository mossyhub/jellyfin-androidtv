# Mossyfin for Android TV — fork intent

This fork tracks `jellyfin/jellyfin-androidtv` and publishes a dedicated Android TV bundle to the existing Mossyfin Play listing.

## Release identity

- Package: `com.blazelink.mossyfin.aaos` (shared Play listing with Mossyfin AAOS)
- Play track: `tv:internal` only
- Build task: `:app:bundleRelease`
- JDK: 21
- Version codes are global across generic, automotive, and TV tracks. Always obtain the next value from `_signing/play-tracks.py`.

## Required behavior

1. The default startup experience is the normal Jellyfin TV server/profile picker.
2. Jellyfin server authentication is unchanged. Password, Quick Connect, saved access token, and session activation remain upstream behavior.
3. A directional lock is a client-only gate keyed by Jellyfin server ID + user ID. It runs before a saved access token is applied.
4. Protected profiles must never auto-login around their directional lock.
   Every session-activation path must require a short-lived, profile-bound,
   single-success in-memory unlock grant issued only after successful direction
   entry. A transient server validation failure may be retried until expiry, but
   backgrounding the app clears the grant immediately.
5. Direction entry is six D-pad presses. No direction, cursor movement, count, dots, or partial progress is shown.
6. Five incorrect sequences impose a 30-second per-profile cooldown. Failure count and cooldown survive activity/process recreation.
7. Setting, changing, or removing an existing profile lock requires the existing sequence. Deleting a protected stored profile requires it too.
8. Global options remain available only from authenticated settings:
   - select a profile on cold startup;
   - select a profile whenever the whole app is left;
   - require profile selection after 5/15/30/60 minutes in the background.
9. Timeout measurement uses the process lifecycle. It must never expire during browsing or playback.
10. Profile locking clears repository state, the singleton SDK client's live base URL/access token, and telemetry credentials before showing signed-out state.
11. Removing a stored Jellyfin profile also removes its local directional lock.
12. Lock credentials are signed with an app-local Android Keystore HMAC key; no sequence is sent to the Jellyfin server.
13. `authentication_store.json` is excluded from cloud backup and device
    transfer because it contains access tokens. A restored/new TV must perform
    normal Jellyfin authentication and configure its own local locks.

## Upstream merge checks

After every upstream merge:

- Run `:app:testDebugUnitTest`.
- Build `:app:bundleRelease` with the next unused Play version code.
- Confirm the AAB package is `com.blazelink.mossyfin.aaos`, the version code is the expected value, and Leanback is required.
- Confirm `ServerFragment` still gates protected profiles before `StartupViewModel.authenticate`.
- Confirm process-background handling does not use an Activity-only `onStop` timeout.
- Upload only to `tv:internal`, read it back through the Play API, then push the merge.
