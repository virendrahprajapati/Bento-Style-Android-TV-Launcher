# Trimdown Notes

This document summarizes what was removed from the upstream repository when creating **Bento-For-You** so the project stays focused, clean, and universal across Android TV devices.

## 1. Repository & Upstream Clutter Removed

- **Unused third-party add-ons (`addons/*`):** Removed 29 third-party add-on folders, keeping only `addons/bento-for-you/` and `addons/README.md`.
- **Upstream GitHub bots & templates:**
  - `.github/workflows/maintainer-bot.yml`
  - `.github/maintainer/`
  - `.github/FUNDING.yml`
  - `.github/ISSUE_TEMPLATE/`
- **Press, marketing & showcase files:**
  - `docs/press/`
  - `docs/PRESS.md`
  - `docs/trending-badge.png`
  - `docs/card.jpg`
  - `SHOWCASE.md`
  - `docs/workflows/press.md`
  - `docs/workflows/showcase.md`
- **Translated READMEs:**
  - `README.de.md`, `README.it.md`, `README.ja.md`, `README.nl.md`, `README.vi.md`, `README.zh-CN.md`, `README.zh-TW.md`
- **Obsolete tests:** Removed tests that only validated the deleted press, showcase, translated README, or removed add-on folders.

## 2. Launcher Code & Hardcoded Values Removed

- **Board-specific Dolby Atmos toggle & drawables:** Removed `isDolbyAtmosSystemEnabled()`, `toggleDolbyAtmos()`, `isSurroundEnabled()`, `setSurroundEnabled()`, `dolby_on_bg.xml`, and `dolby_off_bg.xml` (replaced with universal **AI Talk**).
- **Hardcoded greeting fallback:** Replaced with account-based lookup via `AccountGreeting.java` (with a **Greeting account** picker in launcher settings).
- **Hardcoded weather location:** Replaced with dynamic lookup via `WeatherService.java` (configured coordinates, `LocationManager` + `Geocoder`, or IP geolocation with Open-Meteo).
- **Hardcoded 9-app RAM kill list:** Replaced with dynamic `PackageManager` enumeration in `optimizeRam()`.
- **Personal theme presets:** Cleaned `themes/glass/config.json` to remove custom greeting name and personal dock app entries, using generic streaming defaults and `bento_home: false`.

## 3. Excluded via `.gitignore` (Never Committed)

- IDE metadata: `.idea/`, `launcher/.idea/`
- Add-on build outputs: `addons/*/.gradle/`, `addons/*/build/`, `addons/*/app/build/`, `addons/*/local.properties`
- Local session data: `backup/`, `shots/`, `work/`, `tools/adbkey/`

## 4. What Was Kept

- All 359 TV debloat lists in `examples/`
- Core ADB client and scripts in `tools/`
- Bento Home launcher in `launcher/` (`bento_home: true` default, classic fallback when `bento_home: false`, `INTERNET` permission enabled, 1 MB APK size gate in CI)
- Built-in themes in `themes/` (including `themes/bento/`)
- Standalone module-card add-on in `addons/bento-for-you/`
