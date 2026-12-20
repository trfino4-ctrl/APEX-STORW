# Native PS4 proof-of-life (not the game)

This is the first isolated native PS4 build target for the Payback 3 research branch.

## Purpose

This tiny SDL2 diagnostic application is intended to verify that:
- the OpenOrbis toolchain can compile and link a native x86-64 PS4 executable;
- the FSELF and PKG packaging steps work;
- SDL2 can create a full-screen window and render a frame;
- the application receives controller button events.

Press **Circle / B** or Escape to exit.

## Important

This is **not Payback 3**, does not contain its code or assets, and does not prove that the game's engine can be ported. It is only a runtime/toolchain smoke test. A successful GitHub Actions build proves compilation and packaging, not that it boots on the physical console. Hardware testing is still required.

## Build

Run the branch-specific GitHub Actions workflow `Payback 3 native PS4 proof of life` manually. The resulting PKG is a diagnostic test package only. Install it only on a test console if you choose to perform the hardware check.
