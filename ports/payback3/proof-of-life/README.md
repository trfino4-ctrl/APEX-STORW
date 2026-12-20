# Native PS4 platform foundation diagnostic (not the game)

This isolated SDL2 diagnostic package is a toolchain and platform-runtime smoke test for the `payback3-ps4-research` branch. It is **not Payback 3**.

## What it checks

- OpenOrbis compiles and links a native PS4 x86-64 executable.
- `create-fself` produces the PS4 eboot.
- `PkgTool.Core` and `create-gp4` package and validate a test PKG.
- SDL2 initializes video and creates a fullscreen window.
- The engine-neutral runtime API clears, draws, and presents frames.
- The SDL2 backend discovers controllers and handles connection/disconnection.
- Generic confirm/cancel, D-pad, and left-stick inputs are sampled.
- Frame delta is measured using SDL's performance counter.
- An accelerated renderer is preferred, with an SDL software-renderer fallback.

Press the controller's generic **B / cancel** input or Escape to exit. Exact physical-button mapping depends on the controller mapping supplied by SDL and must be checked on the actual console.

## Code layout

- `platform.hpp`: engine-neutral runtime contract.
- `sdl_runtime.cpp`: SDL2 implementation of that contract.
- `main.cpp`: visual diagnostic shell; no bundled game assets or font dependency.

The contract is intentionally small. It is a future integration seam, not a claim that Payback 3's existing renderer or game engine is supported.

## Important distinction

This is **not Payback 3**. It contains no Payback 3 code, data, assets, or proprietary libraries. A successful CI build proves the toolchain can compile and package this diagnostic application; it does not prove that the package boots on the physical console. Hardware testing is a separate step.

The actual game still requires written developer permission, source/engine access, asset rights, and middleware/platform licences. Android APK binaries and the ARM64 native library cannot be converted into a PS4 x86-64 game by repackaging.

## Build

The GitHub Actions workflow runs automatically when this project or the real-port foundation documentation changes on `payback3-ps4-research`. It uploads a clearly labelled diagnostic-only PKG for 14 days.
