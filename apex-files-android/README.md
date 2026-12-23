# APEX FILES SERVER (Android)

Android APK that stores shared files in the app's private storage and exposes the web UI through an anonymous Cloudflare Quick Tunnel. The phone supplies the compute, storage and network connection.

## Build
GitHub Actions workflow: **APEX FILES Android APK**. It builds arm64-v8a only. Download the APK from the successful workflow artifact.

## Important
- This is a user-started server. Keep the app running and disable battery optimization for reliability.
- The public Quick Tunnel URL is temporary and changes when restarted.
- The phone must remain powered and online. Upload/download traffic uses the phone's data plan and battery.
- Files use the phone's app-private storage; uninstalling the app deletes local copies.
- Public uploads are open to anyone who has the link. Do not share sensitive files. There is no public-user quota/authentication in this first build.
- Cloudflare Quick Tunnels are best-effort development tunnels, not guaranteed permanent hosting.
- The tunnel implementation is GPL-3.0; see LICENSE. The embedded Rust client has its own MIT/Apache notices in NOTICE.
