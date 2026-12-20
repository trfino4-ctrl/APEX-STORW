# Native PS4 proof-of-life (not the game)

This isolated SDL2 diagnostic package is a toolchain/runtime smoke test for the `payback3-ps4-research` branch.

## What it checks

- OpenOrbis compiles and links a native PS4 x86-64 executable.
- `create-fself` produces the PS4 eboot.
- `PkgTool.Core` and `create-gp4` package and validate a test PKG.
- SDL2 initializes video, creates a fullscreen window, and renders frames.
- SDL game-controller input can be opened and polled.

Press **Circle / B** or Escape to exit.

## Important distinction

This is **not Payback 3**. It contains no Payback 3 code, data, assets, or proprietary libraries. A successful CI build proves the toolchain can compile and package this diagnostic application; it does not prove that the package boots on the physical console. Hardware testing is a separate step.

The next milestone after this smoke test is developer-authorized access to the game's source/engine and a documented platform/renderer compatibility assessment. The Android APK or ARM64 native library cannot be converted into a PS4 x86-64 game by repackaging.

## Build

The GitHub Actions workflow runs automatically when this project changes on `payback3-ps4-research`. It uploads a clearly labelled diagnostic-only PKG artifact for 14 days.
