# AOSiOS

Identical to the supplied `HyperiOS-v1.0.0.apk`; only the displayed app name is changed to **AOSiOS**. Dex code, Xposed entry points, scope, assets and native libraries are untouched.

## Build

GitHub Actions downloads the reference APK from the `base-hyperios` release asset, patches the `app_name` string with apktool, rebuilds, signs, and uploads `aosios-release` → `app-release.apk`.

Download from the workflow artifact: https://github.com/hrihq/aosios/actions

## Install

1. Install LSPosed.
2. Uninstall any previous AOSiOS/HyperiOS build (signature differs per CI run).
3. Install the signed `app-release.apk`.
4. Enable **AOSiOS** in LSPosed; scope is taken from the reference APK (`YouTube`, `WhatsApp`, `Instagram`, MIUI/system apps, `system_server`).
5. Force-stop and reopen the target apps.

## Notes

- Internal package stays `dev.hyperios.app` — changing it would break the wired Xposed entries (`dev.hyperios.app.PhysicsHook`, `dev.hyperios.app.toggles.LiquidTogglesHook`). Only the launcher label differs, as requested.
- Keystore is generated per run, so every artifact has a different signature.
- Reference APK is hosted as a release asset to keep Git history small.
