# Kacl

Personal, offline-first diet and calorie tracker for Android. Snap a photo of your plate,
describe what's in it, and an AI model **running on your phone** estimates the calories and
macros, then tells you whether to eat more or less for your plan (cut, lean build or bulk).

Kacl is a fork of [Chompass](https://codeberg.org/fitguy/chompass) (GPL-3.0-or-later) with
features for body-composition-driven training. Everything stays on the device: no account,
no ads, no analytics.

[![CI](https://github.com/Tarun-space-S/Kacl/actions/workflows/ci.yml/badge.svg)](https://github.com/Tarun-space-S/Kacl/actions/workflows/ci.yml)
[![Release](https://github.com/Tarun-space-S/Kacl/actions/workflows/release.yml/badge.svg)](https://github.com/Tarun-space-S/Kacl/releases)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue?style=flat-square)](LICENSE)

## What Kacl adds

| Feature | Where | What it does |
| --- | --- | --- |
| **Training modes** | Settings → Goals → Training mode | **Cut** (≈20 % under maintenance, 2.2 g protein/kg), **Lean mass build** (≈7 % over, 2.0 g/kg) or **Bulk** (≈15 % over, 1.8 g/kg). Calories are a % of your TDEE; protein is capped by lean mass. |
| **InBody PDF import** | Settings → Data → Import body metrics | Reads weight, body fat %, body-fat mass, skeletal muscle, fat-free mass, body water, BMR and visceral fat from your InBody report. Text PDFs are parsed directly; scanned/image PDFs are read by the AI model (on-device works). |
| **Personal meal memory** | Automatic | Every meal you log (with your note, ingredients and corrected numbers) becomes an example. New photo/text estimates get your most similar past meals as calibration, so accuracy improves the more you log and correct. |
| **Body scans** | Settings → Body scans | Add InBody CSV exports, result PDFs or photos of the sheet. Tracks every scan, analyses muscle vs fat trends and balance, suggests a training mode, recalculates targets, and reminds you when the next scan is due (weekly to every 8 weeks). Progress shows a scan dashboard and charts weight and body fat from your scans. |
| **Activity** | Activity tab | Daily calories burned from Google Fit / Health Connect, burned vs eaten, a learned maintenance that corrects your tracker from your food and weight, and weekly target adjustment. |
| **Google Drive backup** | Settings → Data & Backup → Sync | Pick a Drive folder once; Kacl keeps `Kacl-backup.json` there and refreshes it daily. Restore with *Import sync JSON*. |
| **Eat more / eat less card** | Meal review sheet, before you log | Compares the meal with its share of the day for your mode, what you've already eaten and today's activity burn from Health Connect: *"Eat about 250 kcal less"*, *"Room for about 200 kcal more"* or *"This meal fits your plan"*, plus a protein top-up hint. |

Full list per version: [CHANGELOG-FORK.md](CHANGELOG-FORK.md).

Everything from Chompass is still there: photo / voice / barcode / text logging, editable
meal ingredients, recipes and saved meals, offline barcode and food-search databases,
progress charts, water/caffeine/fasting trackers, diary export and optional WebDAV sync.

## Install

1. Open the [latest release](https://github.com/Tarun-space-S/Kacl/releases/latest) on your phone.
2. Download `kacl-vX.Y.Z.apk` and open it (allow installs from your browser when Android asks).

Updates install over the previous version as long as releases are signed with the same key
(see [Releasing](#releasing)).

## First-time setup

1. **Profile**: finish onboarding (height, weight, age, activity level).
2. **InBody**: Settings → Data → **Import body metrics** → pick your InBody PDF. Then open
   Settings → Goals and tap **Recalculate** so the targets use your measured body fat
   (BMR switches to Katch-McArdle: `370 + 21.6 × lean mass kg`).
3. **Mode**: Settings → Goals → **Training mode** → Cut, Lean mass build or Bulk.
4. **On-device AI** (the default on supported phones): Settings → AI & Speech → **On-Device (Private)** → download Gemma 4
   (E2B ≈2.4 GB or E4B ≈3.4 GB, once). Needs an arm64 phone with 6 GB+ RAM. A cloud key
   (e.g. a free Google AI Studio key) is more accurate if you're happy to use one.
5. **Activity**: connect **Health Connect** (the replacement for the Google Fit APIs) so your
   burned calories raise the daily budget. Sync Google Fit, Samsung Health, Fitbit etc. into
   Health Connect from those apps.

### Logging tips for better estimates

- Always add a short note: ingredients, rough grams, cooking oil/ghee, e.g.
  *"200 g basmati rice, 150 g chicken breast curry, 1 tsp ghee"*.
- Fix the numbers on the review sheet before saving. That saved version is what the meal
  memory learns from.
- Put a spoon, fork or your hand in the photo for scale.

## How the numbers are calculated

- **BMR**: Katch-McArdle with a fresh InBody / body-fat reading, otherwise Mifflin-St Jeor.
- **TDEE**: BMR × activity factor (1.2–1.9).
- **Daily target**: TDEE × (1 − 20 %) for Cut, × 1.07 for Lean mass build, × 1.15 for Bulk,
  clamped to a safe range (never below BMR or 1200 kcal).
- **Meal shares** for the guidance card: breakfast 25 %, lunch 35 %, dinner 30 %, snack 10 %,
  re-balanced to what's actually left in the day.

Details of the upstream formulas: [`docs/CALCULATION_METHODS.md`](docs/CALCULATION_METHODS.md).

## Development

Requirements: JDK 17+ (JDK 21 to run the on-device LLM tests), Android SDK platform 36.1,
build-tools 36.1.0.

```bash
cd android
./gradlew :app:assembleDebug        # APKs in app/build/outputs/apk/debug/
./gradlew :app:testDebugUnitTest    # unit tests
```

Create `android/local.properties` with `sdk.dir=<path to your Android SDK>` first.
On Windows, a few file-store tests fail because they rely on Linux/Android file-rename
behaviour; CI runs on Linux, where they pass.

Kacl's own code lives in (under `android/app/src/main/java/app/chompass/`):

| Area | Files |
| --- | --- |
| Training modes | `models/TrainingMode.kt`, `models/UserProfile.kt` |
| InBody import | `export/InBodyReportParser.kt`, `export/InBodyPdfReader.kt` |
| Meal memory | `services/ai/PersonalMealMemory.kt` |
| Meal guidance | `models/MealGuidance.kt`, `ui/home/MealGuidanceCard.kt` |
| Strings | `res/values/strings_personal.xml` (English only) |

### CI and releasing

- **CI** ([`ci.yml`](.github/workflows/ci.yml)): unit tests and a debug build on every push and PR.
- **Release** ([`release.yml`](.github/workflows/release.yml)): push a `v*` tag and it builds the APK
  and attaches `kacl-<tag>.apk` to a GitHub Release. To make a release:

```bash
echo v0.1.2 > VERSION
git commit -am "release: v0.1.2"
git tag -a v0.1.2 -m "Kacl v0.1.2"
git push origin main v0.1.2
```

The workflow refuses to build if `VERSION` doesn't match the tag. Add the repo secret
`DEBUG_KEYSTORE_BASE64` (a base64-encoded `debug.keystore`) so every release is signed with the
same key and installs over the previous one without losing data.

### Pulling upstream Chompass updates

```bash
git fetch upstream
git merge upstream/main
```

## Privacy

No ads, analytics or tracking SDKs. Food logs, photos, body metrics and InBody data stay on
the phone unless you export them, sync through Health Connect or use WebDAV. With
**On-Device (Private)** AI, meal and InBody analysis never leave the device. If you choose a
cloud AI provider, requests go only to that provider. See [docs/PRIVACY.md](docs/PRIVACY.md).

## Attribution & license

Kacl is a modified version of [Chompass](https://codeberg.org/fitguy/chompass) by fitguy,
which is based on [Fud AI](https://github.com/apoorvdarshan/fud-ai).

- Copyright (c) 2026 Apoorv Darshan (upstream portions, previously MIT) (see [NOTICE](docs/NOTICE.md))
- Modifications Copyright (c) 2026 fitguy, [GPL-3.0-or-later](LICENSE)
- Kacl modifications (c) 2026 Tarun-space-S, [GPL-3.0-or-later](LICENSE)

See also [NOTICE](docs/NOTICE.md) and [ASSET_CREDITS.md](docs/ASSET_CREDITS.md).
