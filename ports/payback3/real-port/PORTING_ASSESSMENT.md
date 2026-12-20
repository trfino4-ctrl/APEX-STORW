# Payback 3 — Real PS4 Port: Technical Assessment

**Status:** Pre-source feasibility assessment. The native PS4 diagnostic test PKG is built and passes package validation; the actual game is not ported. Physical-console boot of the diagnostic app is still unconfirmed.

## Executive decision

A real Payback 3 port is technically a large engine/platform port, not an APK conversion. No verified public game source tree or licensed PS4 project has been located. Work on the actual game must not begin by transplanting commercial binaries, proprietary assets, or Android libraries into a PS4 package.

The next gate is a written agreement with Apex Designs Games LLP and access to the game source project, asset pipeline, and middleware rights. A developer access request is prepared separately and has not been sent.

## Evidence table

| Area | Verified evidence | Port implication | Confidence |
|---|---|---|---|
| Publisher/package | Google Play identifies Apex Designs Games LLP and package `net.apex_designs.pb3` | Developer is the correct source for permission and source access | High |
| Android native code | Public patch workflow names `lib/arm64-v8a/libpayback3.so` | Android build contains ARM64 native code, not a PS4 executable | High |
| Graphics API | Patch project handles SPIR-V shader modules and hooks around Vulkan shader module creation | A PS4 renderer/shader path must be provided or implemented | High |
| Engine product | No official source or verified public metadata names Unity/Unreal/etc. | Engine identity remains unknown; do not assume one | High (as an uncertainty) |
| App architecture | The patch workflow works on split APKs and Android package versions; it modifies Android-native code and repackages/signs APK splits | Not a source build or cross-platform engine build | High |
| Game scope | Official listing describes large open world, campaign, online/local modes, many vehicle types, weather, time-of-day, vehicle damage | Content, physics, streaming, and online systems make this a substantial port | High |
| Android compatibility report | An ARM64-on-x86_64 Vulkan startup issue was reported and later marked fixed, with reporter confirmation | Does not establish PS4 compatibility or provide a PS4 backend | High |

## Architecture facts and unknowns

### Known

- Android application ID: `net.apex_designs.pb3`.
- Android native library path targeted by the public patch project: `lib/arm64-v8a/libpayback3.so`.
- Public patch scripts include version-specific ARM64 code patching.
- The graphics patching workflow manipulates SPIR-V modules and references Vulkan shader creation.
- The public patch repository builds signed Android split APK sets, not PS4 packages.
- The OpenOrbis diagnostic build produces a native PS4 x86-64 executable, FSELF, and structurally validated PKG.

### Unknown and must be obtained from the developer/source

- Engine name, source version, engine licence, and build configuration.
- Whether the source is portable or tightly coupled to Android.
- Renderer abstraction and the exact Vulkan features/extensions/shader stages used.
- Shader source availability versus SPIR-V-only source.
- Physics engine and whether it is licensed for PS4.
- Audio middleware, vehicle/character animation, AI, navigation, world streaming.
- Android-specific integrations (Activity/JNI, Play Asset Delivery, Play Games, billing, ads, permission model).
- Multiplayer server protocol, account services, backend ownership, and permission to operate a PS4 client.
- Asset formats, import pipeline, compression formats, memory budgets, and streaming assumptions.
- Whether the developer is willing and legally able to license a PS4 port.

## PS4 port architecture once access is granted

Keep game logic and content separate from platform-specific integration. The expected work areas are:

1. **Platform abstraction:** app lifecycle, threading, timers, filesystem, saves, controller, audio, network, logging, and crash reporting.
2. **Graphics backend:** PS4-compatible rendering path, resource lifetime, command submission, synchronization, render targets, shaders, post-processing, and dynamic resolution.
3. **Asset pipeline:** re-export/recompile content for supported texture, mesh, animation, audio, and shader formats.
4. **Gameplay integration:** input mapping, vehicle handling, character movement, collision, camera, AI, mission logic, and UI.
5. **Services:** replace or obtain licensed equivalents for Android/Google-only services; confirm server-side support before claiming online multiplayer.
6. **Performance/QA:** memory, CPU/GPU, streaming, frame pacing, thermal/stability behaviour, save integrity, controller coverage, and repeated hardware tests.

Do not assume the Android Vulkan shader binaries can be used directly on PS4. Source shaders and a supported PS4 compilation path are strongly preferred. If only SPIR-V is available, a per-feature audit and conversion/prototyping exercise is required before committing to full renderer work.

## Vertical-slice sequence

Build the smallest scene first, under developer permission:
1. launch to a licensed title/menu screen;
2. load one small licensed test environment;
3. render one static vehicle and one animated character;
4. add camera movement and DualShock 4 input;
5. add collision/physics and one vehicle driving loop;
6. add audio, save/load, and loading/streaming;
7. add a single offline mission;
8. evaluate network services only after the backend owner confirms support.

Each milestone needs reproducible hardware evidence, not just CI success.

## Current proof-of-life result

GitHub Actions Run #12 succeeded on branch `payback3-ps4-research`. It compiled the diagnostic source, linked a native PS4 ELF, generated eboot/FSELF, built a PKG, and passed 28 PKG validation checks with no reported errors or warnings.

This verifies the build/package pipeline. It does **not** prove:
- the test PKG boots on the physical PS4;
- the Payback 3 source can compile;
- Android libraries can load on PS4;
- any Payback 3 scene, asset, or gameplay system runs.

## Go / no-go gate

**GO** only after written permission and source/middleware/asset access are in place, followed by a minimal renderer+gameplay vertical slice.

**NO-GO for a claimed Payback 3 PKG** while these prerequisites are missing. If the rights/source route is unavailable, create a clearly separate original game rather than a disguised copy or unauthorized binary conversion.

## References

- Official Google Play listing: https://play.google.com/store/apps/details?id=net.apex_designs.pb3
- Public Android patch workflow: https://github.com/dvaustria741-a11y/Payback3Patch
- Patch README: https://github.com/dvaustria741-a11y/Payback3Patch/blob/main/README.md
- Android Vulkan issue, subsequently closed as fixed: https://github.com/mateusseiboth/android_device_pc_x86_64/issues/378
- APEX-STORW diagnostic build #12: https://github.com/trfino4-ctrl/APEX-STORW/actions/runs/50678106655
