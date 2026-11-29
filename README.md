# AOSiOS

HyperiOS v1.0.0, rebranded. Identical dex, Xposed hooks, scope, assets and native libraries.

- Package: `berr.aosios.fact` (was `dev.hyperios.app`)
- Label: **AOSiOS**
- Version: `1.0.0` / code `1`
- Icon: custom AOSiOS mark, black background removed, adaptive + legacy densities

## Build

GitHub Actions downloads the reference APK from the `base-hyperios` release asset, patches it with apktool (`scripts/patch_apk.py`), rebuilds, signs, verifies and uploads `aosios-release` → `app-release.apk`.

## Install

1. Install LSPosed.
2. Uninstall any previous AOSiOS/HyperiOS build — package changed, signature changes per run.
3. Install `app-release.apk`.
4. Enable **AOSiOS** in LSPosed; scope comes from the reference APK.
5. Force-stop and reopen target apps.
