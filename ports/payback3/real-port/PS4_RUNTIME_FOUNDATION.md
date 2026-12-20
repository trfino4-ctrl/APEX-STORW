# PS4 Runtime Foundation

**Status:** Initial reusable platform seam; not a Payback 3 port.

This foundation is being built independently of the commercial game's binaries and assets. It is intended to give a future, authorised source build a small platform-facing API instead of tying game logic directly to SDL2 or PS4-specific calls.

## Current implementation

The diagnostic executable now uses a small engine-neutral contract in `proof-of-life/platform.hpp` and an SDL2 backend in `proof-of-life/sdl_runtime.cpp`.

Implemented in this milestone:

- SDL video initialization and fullscreen/window creation;
- accelerated renderer selection with a software fallback;
- frame event polling and monotonic frame-delta measurement;
- controller discovery, connection and disconnection handling;
- abstract confirm/cancel and D-pad press events;
- left-stick axis sampling;
- simple rectangle drawing and presentation.

The abstract `InputState` is deliberately separate from a specific game engine. Confirm/cancel are SDL's generic controller A/B mapping and must be validated against the actual controller mapping on the target hardware; they are not hard-coded claims about a particular physical button layout.

## Not implemented yet

- Payback 3 engine integration or game logic;
- graphics API backend for the game's renderer;
- shader conversion or asset import;
- audio backend;
- save-data and game-storage policy;
- network or multiplayer services;
- streaming, physics, animation, missions, vehicles, or world content.

These require source/engine information and appropriate rights. The presence of an SDL2 window does not mean the game's Vulkan renderer can be reused.

## Build and evidence

The existing OpenOrbis CI job builds this foundation into the clearly labelled diagnostic-only PKG and runs structural PKG validation. A successful CI run verifies compilation/linking/package creation, not physical-console execution. Hardware results must be reported separately.

## Integration rule

When authorised game source becomes available, add adapters around the engine's own interfaces and keep platform-specific code behind this contract where practical. Do not copy Android APK binaries, proprietary assets, signing material, or credentials into this repository.
