# Payback 3 — PS4 Port Research

**Target:** PlayStation 4 with GoldHEN 11.50  
**Workspace:** APEX-STORW, isolated branch `payback3-ps4-research`  
**Status:** An initial engine-neutral PS4 runtime foundation has been added to the diagnostic app. Its new modular build is awaiting CI verification. No Payback 3 game port exists.

## Current engineering milestone

The diagnostic project now has a reusable platform seam:
- `proof-of-life/platform.hpp` defines an engine-neutral runtime and input contract.
- `proof-of-life/sdl_runtime.cpp` implements video, rendering, controller events, left-stick sampling, and frame timing through SDL2.
- `proof-of-life/main.cpp` uses that API in a visual diagnostic shell.

The earlier OpenOrbis pipeline successfully compiled and linked a native PS4 x86-64 SDL2 diagnostic app, created its FSELF/eboot, packaged it as a PKG, and passed 28 structural PKG validation checks in GitHub Actions Run #12. The newly modularised runtime must pass its own CI run before it can be called build-verified.

This package remains **APEX PS4 Platform Foundation Test (not Payback 3)**. It contains no Payback 3 code, data, assets, or proprietary libraries. Neither the old nor the new CI results prove that the test app has booted on physical PS4 hardware.

See [PS4_RUNTIME_FOUNDATION.md](real-port/PS4_RUNTIME_FOUNDATION.md) for what the runtime API does and does not provide.

## Verified Android-side findings

The official Google Play listing identifies the publisher as Apex Designs Games LLP and the package as `net.apex_designs.pb3`. At the time of this review, the listing describes a large open world, campaign, multiple local/online modes, land/sea/air vehicles, day/night, weather, and vehicle damage. The listing's last update shown is December 18, 2026.

The public third-party repository [dvaustria741-a11y/Payback3Patch](https://github.com/dvaustria741-a11y/Payback3Patch) is an Android split-APK patch/repackaging workflow, not a game source repository or PS4 port. Its README and scripts target:
- package `net.apex_designs.pb3`;
- Android ARM64 native code at `lib/arm64-v8a/libpayback3.so`;
- version-specific ARM64 patch locations;
- SPIR-V shader modules and Vulkan shader-module hooks;
- Android split APK packaging and signing.

That repository does not establish that the engine is Unity, Unreal, or another publicly named engine. The engine identity and internal source architecture remain **unverified**. Internal labels in patch scripts are not enough to assign a commercial engine name.

A separate Android-on-x86_64 report documented a Vulkan surface-format initialization crash when Payback 3 ran through ARM64 translation. The issue was marked resolved on December 17, 2026, and the reporter confirmed that Payback 3 then launched on that Android PC configuration. This is not a PS4 test and does not provide a PS4 renderer.

## Why APK-to-PKG conversion is not a port

- Android's ARM64 `libpayback3.so` is not a native PS4 x86-64 executable.
- Android Activity/JNI, app lifecycle, storage, asset delivery, billing, ads, and platform services are not provided by a PS4 PKG.
- The observed Vulkan/SPIR-V renderer needs a PS4-compatible graphics backend and shader conversion/recompilation path.
- Re-signing Android splits or putting them into a PKG does not adapt those dependencies.

**Do not attempt an APK-to-PKG conversion.** It cannot produce a functioning native PS4 game.

## Required developer-supported route

The preferred path is a written arrangement with Apex Designs Games LLP covering:
1. permission to create and test a PS4 port, including the permitted distribution scope;
2. access to the actual game source project and its build system;
3. engine and renderer source or a supported platform abstraction;
4. game asset pipeline and rights to use the assets on PS4;
5. audio, physics, animation, networking, UI, and other middleware dependencies and their console licences;
6. replacement or licensed equivalents for Android-only services such as Google Play Asset Delivery, Play Games, ads, and billing;
7. supported PS4 SDK/toolchain access and any required platform approval.

A request for this access has been prepared in [DEVELOPER_ACCESS_REQUEST.md](real-port/DEVELOPER_ACCESS_REQUEST.md). It has **not** been sent.

If the developer cannot grant source access and porting rights, the lawful alternative is a clean-room game made with original or properly licensed assets. That would be a separate game inspired by broad gameplay ideas, not a Payback 3 port.

## Port milestones

| Stage | Work | Exit condition |
|---|---|---|
| 0 | Permission and source access | Written permission, source/engine access, asset and middleware rights |
| 1 | PS4 runtime proof | Diagnostic PKG boots on the physical GoldHEN 11.50 console |
| 2 | Engine audit | Full renderer, physics, audio, input, storage, streaming, and networking dependency map |
| 3 | Platform layer | PS4 lifecycle, file I/O, controller, audio, save, and network integrations |
| 4 | Renderer vertical slice | A licensed test scene runs with correct materials, lighting, shadows, and post-processing |
| 5 | Gameplay vertical slice | One vehicle, one character, a small test area, collision, camera, and audio work |
| 6 | Content/world streaming | Licensed asset pipeline and world streaming run within PS4 memory/performance budgets |
| 7 | Full integration | Missions, vehicles, weather, day/night, UI, saves, and online/offline modes are integrated |
| 8 | QA and release package | Repeated hardware tests, crash/performance reports, and legally approved PKG delivery |

## Current blocker

The initial platform foundation is useful preparation, but it does not replace the game source. The next actual-game milestone remains **developer permission and source access**. Continue to keep all work isolated in this branch. Do not copy proprietary game binaries, assets, keystores, or credentials into APEX-STORW.

## References

- [Official Google Play listing](https://play.google.com/store/apps/details?id=net.apex_designs.pb3)
- [Apex Designs official channel — Payback 3 trailer](https://www.youtube.com/watch?v=31t1_vfxiTQ)
- [Android patch/repackaging reference](https://github.com/dvaustria741-a11y/Payback3Patch)
- [Android ARM64-translation Vulkan issue and resolution](https://github.com/mateusseiboth/android_device_pc_x86_64/issues/378)
- [APEX-STORW diagnostic build #12](https://github.com/trfino4-ctrl/APEX-STORW/actions/runs/50678106655)
