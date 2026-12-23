# APEX FILES Android

APEX FILES is built on the existing APEX Bridge Android project/package, but this edition is focused on the phone-hosted file server. PS4 FTP, PS4 browsing, PKG transfer, and PS4 command handling are not included.

## What it does
- The purple launch screen starts and stops a real Android foreground service.
- The service runs NanoHTTPD on port 8765 and stores uploaded files in the app-private `files/shared` directory.
- The build workflow compiles the pinned Cloudflare Quick Tunnel native client for arm64-v8a and packages it with the APK.
- A public HTTPS URL is shown only after the tunnel client returns a valid URL.
- The browser page at that URL supports file upload, listing, and download.

## Build
Run the **Build APEX FILES APK** GitHub Actions workflow. It builds the tunnel native library and then assembles the Android debug APK. Download the `APEX-FILES-APK` artifact only after the workflow succeeds.

## Notes
The public link is temporary and changes after restart. Anyone who has the link can upload and download files; do not share sensitive material. Uploaded files stay in app-private storage and are removed when the app is uninstalled. Keep the phone powered, online, and the foreground service active while sharing.
