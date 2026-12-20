# Payback 3 Android Build — Technical Assessment

Reviewed repository: [dvaustria741-a11y/Payback3Patch](https://github.com/dvaustria741-a11y/Payback3Patch)  
Reviewed files: `README.md`, `.github/workflows/build.yml`, `scripts/build.sh`, `scripts/patch_fps.py`, `scripts/patch_shaders.py`, `scripts/patch_menu.py`, `scripts/patch_native_res.py`.

## Verified facts

1. Package identity checked by the upstream build script: `net.apex_designs.pb3`.
2. The patch workflow supports Android package version codes 20 (v3.0.3) and 22 (v3.0.4), and aborts for other versions.
3. The input is a split Android `.apks` archive. The build script extracts it, stages its APK splits, optionally decodes/rebuilds `base.apk`, applies shader and binary patch scripts, zipaligns the APK splits, signs each split with one Android keystore, then creates a signed `.apks` archive.
4. The native patch scripts explicitly target `lib/arm64-v8a/libpayback3.so`. The FPS patch contains AArch64 instruction encoders and hard-coded per-version code locations.
5. The shader patch operates on the game's SPIR-V shader pack. The menu patch describes hooks around Vulkan shader module creation.
6. The output is an Android split APK archive, not an ELF/FSELF executable or PS4 PKG.

## Porting implications

- This repository does not provide a portable engine source tree or a PS4 backend.
- Android signing, APK alignment, split packaging, and Android runtime integration cannot be reused as a PS4 package pipeline.
- The ARM64 binary is not directly executable in the PS4 x86-64 environment. A translation layer would not solve the missing Android framework, graphics, audio, input, storage, and platform services by itself.
- SPIR-V shader data is useful evidence about the graphics pipeline, but shader availability alone does not provide the engine, asset streaming, renderer integration, or PS4 graphics backend.
- The binary patch scripts are version-specific reverse-engineering artefacts. They are not a practical substitute for source code and should not be transplanted into a PS4 executable.

## Decision

**Do not attempt an APK-to-PKG conversion.** It would only produce an invalid package or a package that cannot run the Android game.

The technically credible path is to obtain a lawful source/engine porting arrangement from the developer, including:
- written permission for a PS4 port and any planned distribution;
- engine project/source code and build system;
- rights and source access for game assets, audio, fonts, and middleware;
- documentation or source for platform-specific systems;
- permission to use the required SDK/toolchain components.

If that access is not available, a clean-room game with original/licensed assets is a separate alternative, but it is not a port of Payback 3.

## Next engineering task after access is granted

Create a tiny native PS4 proof-of-life application in a separate directory and confirm it boots on the user's GoldHEN 11.50 console. Only after that, map the engine's platform dependencies and implement the PS4 platform layer. Keep this isolated from the APEX STORE product code.
