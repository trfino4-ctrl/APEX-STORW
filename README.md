# APEX STORE

A homebrew PlayStation 4 storefront prototype targeting PS4 firmware 9.00.

## Project status

This is the initial source scaffold. It is not yet a playable PS4 application or an installable PKG. The next stage is integrating the OpenOrbis PS4 toolchain and a supported graphics/input backend, then building and testing on the target console.

## Structure

- `src/main.cpp` — application entry point
- `src/renderer.*` — UI rendering interface
- `src/controller.*` — DualShock 4 input interface
- `src/store.*` — catalog loading and store data
- `catalog/games.json` — game catalog
- `config/settings.json` — app settings

## Target

- Console: PlayStation 4
- Target firmware: 9.00
- Input: DualShock 4
- Planned output: homebrew `.pkg`

## Build

A PS4 SDK/toolchain is required. A normal Android or desktop C++ compiler cannot produce a PS4 PKG. Build automation will be added after the OpenOrbis toolchain and graphics dependencies are pinned and verified.
