# APEX FILES SERVER (Android)

Android APK that stores shared files in the app's private storage and exposes the web UI through an anonymous Cloudflare Quick Tunnel. The phone supplies the compute, storage and network connection.

## Build
GitHub Actions workflow: **APEX FILES Android APK**. It builds arm64-v8a only, uses Gradle 8.13 with Android Gradle Plugin 8.9.2, and pins the Cloudflare Quick Tunnel source to commit `485e881417e96dad8675ad51cedc880c371d9fd7`. The workflow builds the Android native library directly with the NDK linker (without cargo-ndk's failing copy stage), then checks the output is AArch64 before Gradle packaging. Download the APK from the successful workflow artifact.

## Important
- This is a user-started server. Keep the app running and disable battery optimization for reliability.
- The public Quick Tunnel URL is temporary and changes when restarted.
- The phone must remain powered and online. Upload/download traffic uses the phone's data plan and battery.
- Files use the phone's app-private storage; uninstalling the app deletes local copies.
- Public uploads are open to anyone who has the link. Do not share sensitive files. There is no public-user quota/authentication in this first build.
- Cloudflare Quick Tunnels are best-effort development tunnels, not guaranteed permanent hosting.
- The tunnel implementation is GPL-3.0; see LICENSE. The embedded Rust client has its own MIT/Apache notices in NOTICE.


## Launch interface

The Android launcher uses the native APEX FILES interface. The launcher link label uses the Android TextView selection API. Its start and stop controls call the foreground `ServerService` (NanoHTTPD on port 8765) and the bundled Quick Tunnel JNI library. The public URL is displayed only after the tunnel library returns a URL; this is not a simulated HTML-only toggle.
