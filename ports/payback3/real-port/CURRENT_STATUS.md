# Payback 3 PS4 Port — Current Status

Updated: 2026-12-20

## Honest project state

**Payback 3 itself has not been ported.** The current repository work is an independently written native PS4 platform diagnostic. It contains no Payback 3 executable, source, assets, or proprietary libraries.

## Latest verified build

- Branch: \`payback3-ps4-research\`
- GitHub Actions run: [50679012139](https://github.com/trfino4-ctrl/APEX-STORW/actions/runs/50679012139)
- Result: successful build and package validation.
- Artifact: [APEX-PS4-PLATFORM-FOUNDATION-DIAGNOSTIC-NOT-PAYBACK3](https://github.com/trfino4-ctrl/APEX-STORW/actions/runs/50679012139/artifacts/17387303343)
- Artifact ID: \`17387303343\`
- Size: 6,567,802 bytes
- Expiry: 2027-01-03
- PKG SHA-256: \`b7eebaa950704f33d0b00cc2f36066c52013bbba8b0f847765f960e3467ef5e1\`

CI proves that the OpenOrbis build and PKG validation pipeline works. It does **not** prove the package boots on a physical PS4. The diagnostic package still needs a hardware launch test on the target GoldHEN 11.50 console.

## Runtime foundation implemented

- Native PS4 build and package pipeline through OpenOrbis.
- SDL2 video/window initialization and accelerated-renderer fallback.
- Frame timing and event polling.
- Controller connect/disconnect handling.
- D-pad press and held-state reporting.
- Generic face-button press/held states.
- Start, Back, shoulder and stick-click inputs.
- Left and right analog sticks with a centre deadzone.
- Left and right trigger values.
- Simple drawing used by the diagnostic shell.

The input API uses SDL's generic controller layout. Actual DualShock 4 mapping must be verified on console hardware; this is not a claim that every physical button has already been tested.

## What is still missing for the actual game

The project does not have verified access to:
- Payback 3 game source and build project;
- the engine name/version and renderer source;
- asset export/import pipeline and content rights;
- audio, physics, animation and networking middleware licences;
- PS4-specific service and SDK access;
- written permission for a PS4 port and distribution.

The public Android split-APK patch project is not the game's source tree and does not provide a native PS4 executable. Repackaging Android files into a PKG is not a port.

## Next gates

1. Run the diagnostic PKG on the physical PS4 and report whether it launches and whether every controller input responds.
2. Obtain written permission and technical source access from Apex Designs Games LLP.
3. Audit the engine, renderer, assets and middleware.
4. Only then begin a real game vertical slice, starting with a licensed test scene and one controllable vehicle.

The developer-access email remains a draft and has not been sent.
