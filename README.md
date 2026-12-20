# APEX STORE

APEX STORE is a PlayStation 4 homebrew storefront prototype targeting firmware 9.00.

## Current prototype
- SDL2 full-screen interface with DualShock 4 navigation
- Asynchronous HTTPS PKG downloader with a live byte/progress display
- PKG header check before an installation request is made
- Local package installation through the console BGFT service when GoldHEN grants the required access
- Fallback that keeps the downloaded package in `/data/pkg/` for manual installation

## Configure package sources

The app reads `catalog/downloads.txt` from its package. Add one direct HTTPS package URL per line:

```text
game_id|https://host.example/path/to/package.pkg
```

Supported IDs are `gta5`, `rdr2`, `gowr`, `spiderman2`, `cyberpunk2077`, `gt7`, `eldenring`, `hogwartslegacy`, `tlou1`, `forzahorizon5`, `resident4`, and `ghosttsushima`.

The URL must return the raw PKG file. HTTPS redirects are followed (up to six hops), but the final response must be the PKG bytes, not a web page. The build workflow bundles its trusted CA root store and TLS certificate verification remains enabled. The repository ships with an empty source list; it does not bundle commercial games or copyrighted package files.

## Download and install flow

1. Open a game's details and press **X** on Download.
2. A worker downloads the configured HTTPS PKG to `/data/pkg/<game_id>.pkg`; the UI remains responsive and reports progress when the server provides a content length.
3. A completed file is checked for the PS4 PKG header before any installation request is made.
4. When GoldHEN's SDK interface and the console BGFT service are available, APEX registers the local file with BGFT and starts the install task. The task then appears in **Notifications > Downloads**.
5. If automatic installation is unavailable, the verified PKG remains in `/data/pkg/` and can be installed from the console's Package Installer.

This implementation uses the console's local BGFT installer; it does **not** scan for another device's payload IP and does not send the package to BinLoader. BinLoader, Remote Package Installer and BGFT are different interfaces.

## Build and verification

Build with the OpenOrbis PS4 Toolchain and SDL2 port using the repository's GitHub Actions workflow. A successful package build confirms compilation and packaging, not runtime installation on a physical PS4. The BGFT path still needs testing on the target firmware and GoldHEN version.

The project includes no game files. Configure only package URLs you are authorized to distribute and install.
