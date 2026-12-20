# APEX Bridge Android app

Single-button Android companion for the APEX STORE PS4 bridge.

## Important setup
This project uses GitHub OAuth Device Flow. Before the APK can authenticate, register a GitHub OAuth App with **Enable Device Flow** enabled, then replace `REPLACE_WITH_GITHUB_OAUTH_CLIENT_ID` in `app/build.gradle.kts` with its Client ID. Never put a client secret or personal access token in the app or repository.

The configured defaults are repository `trfino4-ctrl/APEX-STORW`, issue #1, and PS4 FTP `192.168.1.186:2121`. Change these in Gradle if the network address changes.

## Build
Run `gradle assembleDebug` from this directory. GitHub Actions also builds the APK and uploads it as the `apex-bridge-debug-apk` artifact.

## Current MVP scope
- One button: activate / deactivate.
- GitHub Device Flow sign-in in the browser on first activation.
- Foreground service polls issue #1.
- `!ps4 ping` checks whether the PS4 FTP port is reachable.
- File listing and all write/delete/install operations are deliberately not enabled yet.
- Keep the PS4 FTP server LAN-only; do not port-forward it to the internet.
