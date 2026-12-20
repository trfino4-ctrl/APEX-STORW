# Payback 3 — PS4 Port Research

**Target:** PlayStation 4 with GoldHEN 11.50  
**Workspace:** APEX-STORW, isolated branch `payback3-ps4-research`  
**Status:** Research/bootstrap only — no playable port or PKG exists yet.

## Current finding

The public GitHub repository [dvaustria741-a11y/Payback3Patch](https://github.com/dvaustria741-a11y/Payback3Patch) is a patching/repackaging project for the Android game package. Its README says it expects an externally supplied split `.apks` release asset for Payback 3 v3.0.3 or v3.0.4. Its build script decodes/repackages Android APK splits, patches the Android arm64 native library `lib/arm64-v8a/libpayback3.so`, edits SPIR-V shaders, and signs the Android splits.

That repository is useful as technical reference, but it does **not** contain the game's engine source code or a native PS4 port. Its GitHub Actions workflow builds an Android `.apks` set, not a PS4 `.pkg`.

The other repository found during the initial search, `Lambordiover-DEV/payback3-reverse-engineering`, could not be retrieved through GitHub during this review, so it is not treated as a verified source.

## Main compatibility gap

- The Android package includes an ARM64 native library (`arm64-v8a`).
- The OpenOrbis PS4 toolchain targets the PS4's x86-64 executable environment.
- The Android patch project works with Vulkan/SPIR-V shader modules. A PS4 build needs a renderer and platform integration compatible with the PS4 environment; Android APK packaging does not provide that.
- A PS4 homebrew package can launch native PS4 code, but it cannot turn an Android APK into that code by renaming or repackaging it.

## What is needed for a real port

At least one of these routes is required:

1. **Developer-supported port (preferred):** written permission to port/distribute, the game's source project, asset pipeline, build instructions, and permission to use the required middleware.
2. **Licensed engine/platform source:** the original engine project and all platform dependencies under a license that permits a PS4 port.
3. **Clean-room recreation:** independently implement the gameplay and rendering with original or properly licensed assets. This would be a new game inspired by broad gameplay concepts, not a binary conversion or a copy of proprietary code/assets.

Do not upload the commercial APK, game data, proprietary libraries, or signing material to this repository. Do not attempt to bypass Google Play licensing/signature checks.

## Port milestones

| Stage | Work | Exit condition |
|---|---|---|
| 0 | Source and permission check | Written port rights and usable source/engine access |
| 1 | PS4 runtime proof | A native OpenOrbis test PKG boots on the target PS4 |
| 2 | Engine assessment | Renderer, physics, audio, input, storage, and networking dependencies mapped |
| 3 | Platform layer | PS4 controller, save paths, audio, file I/O, and lifecycle work |
| 4 | Rendering | A small licensed test scene renders correctly on PS4 |
| 5 | Gameplay systems | Vehicles, character movement, world streaming, and missions function |
| 6 | Optimization | Memory, frame pacing, streaming, and stability meet agreed targets |
| 7 | Packaging | Installable test PKG with documented provenance and runtime test results |

## Immediate next actions

- Keep the Android patch repository as a reference only; inspect source files statically and do not execute untrusted patch scripts.
- Request porting permission and a source/build-access discussion from Apex Designs.
- Once access is available, make a minimal native PS4 proof-of-life build before attempting the full game.
- Keep all work on this branch until it is reviewed; the APEX STORE `main` branch is unchanged.

## Current deliverable

This branch is a documented research starting point only. It does not contain Payback 3 code or assets and does not claim to produce a playable game. No PKG should be presented as Payback 3 until a real port has been implemented and tested on hardware.
