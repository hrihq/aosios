# AOSiOS

LSPosed/Xposed module that replaces the bottom navbar of **YouTube**, **WhatsApp** and **Instagram** with a small liquid-glass style bar. Icons are rasterized from the host app's own tab drawables at runtime; taps are forwarded to the original tabs.

## Build

GitHub Actions builds a **signed** `app-release.apk` on every push. Download it from the workflow artifact.

Local (unsigned unless you set the signing env vars):

```bash
./gradlew :app:assembleRelease
```

APK: `app/build/outputs/apk/release/app-release.apk` (signed in CI) or `app-release-unsigned.apk` locally.

## Install

1. Install LSPosed (API 102+, e.g. recent LSPosed).
2. Install the signed APK from the GitHub Actions artifact.
3. Enable **AOSiOS** in LSPosed and check the scope: YouTube, WhatsApp, Instagram.
4. Force-stop and reopen the target apps.

## Per-app toggles

Module reads remote SharedPreferences group `aosios_prefs`; missing keys default to `true`:

- `youtube`
- `whatsapp`
- `instagram`

## What is implemented

- Hooks `View.onAttachedToWindow` in the three scoped apps.
- Finds stock nav by resource id (`bottom_bar_container`, `pivot_bar`, `tab_bar`) or class (`WDSBottomBar`), hides it, injects a `FrameLayout` tagged `aosios_overlay`.
- Extracts tab `Drawable`s, renders active/inactive bitmaps, forwards clicks via `performClick()`.
- YouTube: zeroes bottom system inset on player containers.
- Rounded translucent bar with optional `RenderEffect` blur on API 31+.

## Skipped on purpose

- No Compose / full liquid-glass shader pill.
- No settings UI, no per-tab reordering, no badge mirroring.
- No crash-recovery UI.

Add these only when the minimal bar proves too plain.
