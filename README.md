# APEX STORE

APEX STORE is a PlayStation 4 homebrew storefront prototype targeting firmware 9.00.

## Current prototype
- SDL2-based full-screen interface
- DualShock 4 D-pad and face-button navigation
- Keyboard controls for desktop testing
- Featured-game UI and navigation tabs
- OpenOrbis toolchain target

The current catalog entries are visual placeholders. This prototype does not download, install, host, or distribute commercial games. A real catalog backend and lawful homebrew/app package sources must be integrated separately.

## Target
- Console: PlayStation 4
- Target firmware: 9.00
- Input: DualShock 4
- Planned package: PKG
- Toolchain: OpenOrbis PS4 Toolchain + SDL2 port

## Build status
The repository now contains the first SDL2 UI implementation. A PS4 package is not yet verified; it must be built with the OpenOrbis PS4 toolchain and tested on the target console.

See the official OpenOrbis PS4 Toolchain and its SDL2 sample for the PS4-specific compiler, libraries, and packaging requirements.
