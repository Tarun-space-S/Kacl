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

<p align="center">
  <img src="docs/screenshots/kacl/home.png" width="200" alt="Home: calories left and today's meals">
  <img src="docs/screenshots/kacl/progress-body-scans.png" width="200" alt="Progress: body scan dashboard">
  <img src="docs/screenshots/kacl/activity-today.png" width="200" alt="Activity: a day's burn with workouts from heart rate">
  <img src="docs/screenshots/kacl/body-scans.png" width="200" alt="Body scans: latest InBody scan and analysis">
</p>

## What Kacl adds

| Feature | Where | What it does |
| --- | --- | --- |
| **Training modes** | Settings → Goals → Training mode | **Cut** (≈20 % under maintenance, 2.2 g protein/kg), **Lean mass build** (≈7 % over, 2.0 g/kg) or **Bulk** (≈15 % over, 1.8 g/kg). Calories are a % of your TDEE; protein is capped by lean mass. |
| **InBody PDF import** | Settings → Data → Import body metrics | Reads weight, body fat %, body-fat mass, skeletal muscle, fat-free mass, body water, BMR and visceral fat from your InBody report. Text PDFs are parsed directly; scanned/image PDFs are read by the AI model (on-device works). |
| **Personal meal memory** | Automatic | Every meal you log (with your note, ingredients and corrected numbers) becomes an example. New photo/text estimates get your most similar past meals as calibration, so accuracy improves the more you log and correct. |
| **Body scans** | Settings → Body scans | Add InBody CSV exports, result PDFs or photos of the sheet. Tracks every scan, analyses muscle vs fat trends and balance, suggests a training mode, recalculates targets, and reminds you when the next scan is due (weekly to every 8 weeks). Progress shows a scan dashboard and charts weight and body fat from your scans. |
| **Activity** | Activity tab | Kacl's own calories-burned estimate: resting from your BMR, each workout from your watch's heart rate (or the workout type), and steps outside workouts. Pick any day from the calendar to see its burn, workouts and food; a 14-day burned vs eaten chart (tap a bar to open that day); a learned maintenance that corrects the estimate from your food and weight; weekly target adjustment. Syncs with Health Connect every hour, or tap the sync button. |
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

## How to use Kacl

The app has five tabs: **Home** (today's food), **Progress** (body and trends),
**Activity** (calories burned and what Kacl has learned), **Coach** (chat about your plan)
and **Settings**.

### 1. First-time setup (about 5 minutes)

1. **Profile**: finish onboarding (height, weight, age, activity level).
2. **Goal and mode**: Settings → Goals & Nutrition → set **Goal Weight**, then **Training mode**
   → Cut, Lean mass build or Bulk.
3. **On-device AI** (the default on supported phones): Settings → AI Provider →
   **On-Device (Private)** → download Gemma 4 (E2B ≈2.4 GB or E4B ≈3.4 GB, once). Needs an
   arm64 phone with 6 GB+ RAM. A cloud key (e.g. a free Google AI Studio key) is more accurate
   if you're happy to use one.
4. **Health Connect**: Settings → Health Data → connect and allow the permissions, including
   **Heart rate** (used for workout calories). Kacl reads steps, workouts, heart rate and
   calories from whatever writes to Health Connect (your watch app such as NoiseFit, Google
   Fit, Samsung Health, Fitbit). Turn on Health Connect syncing inside those apps, and turn on
   **Background sync** in Health Data so Kacl checks for new data every hour.
5. **First body scan** (optional, recommended): see [Body scans](#4-body-scans-weekly-or-whenever-you-scan).

<p>
  <img src="docs/screenshots/kacl/settings.png" width="220" alt="Settings hub">
  <img src="docs/screenshots/kacl/goals.png" width="220" alt="Goals & Nutrition: training mode, goal weight, adaptive goals">
</p>

### 2. Log food (every meal)

Tap **+** on Home. Search or speak a food, pick from **Recents / Frequent / Favorites /
Recipes**, scan a **Barcode**, or take a **Photo** of the plate and let the AI estimate it.
Before you save, the review sheet shows the **eat more / eat less** card for your mode.

<p>
  <img src="docs/screenshots/kacl/home.png" width="220" alt="Home: a logged day with calories and macros">
  <img src="docs/screenshots/kacl/home-meals.png" width="220" alt="Home: meals grouped by lunch, dinner and snack">
  <img src="docs/screenshots/kacl/add-food.png" width="220" alt="Add food: search, photo, barcode, recents">
</p>

Tips for better estimates:

- Add a short note with ingredients, rough grams and cooking oil/ghee, e.g.
  *"200 g basmati rice, 150 g chicken breast curry, 1 tsp ghee"*.
- Fix the numbers on the review sheet before saving. The saved version is what the meal
  memory learns from.
- Put a spoon, fork or your hand in the photo for scale.
- Log **every** meal of the day. Fully logged days are what the Activity learner uses to
  check your tracker (see below).

### 3. Check Activity (daily, nothing to do)

The **Activity** tab shows how many calories you burned, worked out by Kacl itself:

- **Resting**: your BMR (from your latest scan), counting only the hours so far for today.
- **Workouts**: each session from your watch, with its length and average heart rate.
  Calories come from your heart rate (Keytel formula, using your age, weight and sex);
  sessions without heart rate fall back to the workout type.
- **Walking**: steps outside workouts.

Watch apps often write a low total-calories number to Health Connect (NoiseFit, for example,
leaves out workout calories), so Kacl shows that **tracker total** only for comparison.

Use the **calendar** at the top (the same one as Home) to open any past day, or tap a bar in
the **burned vs eaten** chart. The chart shows the 14 days up to the selected day, including
today so far. Kacl syncs with Health Connect every hour in the background; tap the **sync**
button in the top-right corner to fetch new data now (open your watch app first if a workout
hasn't come through yet).

Once a day Kacl also learns from your data. It compares the measured burn with the
maintenance your logged food and weight trend imply, and slowly learns how far the measured
burn reads high or low for you. **Your learned maintenance** is the number your targets use.
It needs about 10 fully logged days and weigh-ins or scans spread over 10+ days before it
starts correcting; until then it uses the measured burn as is.

Turn on **Adjust my targets weekly** and once a week Kacl moves your calorie target by up to
150 kcal toward your goal. The card shows the current target, the last and next check, and
what changed. **Check now** runs the check immediately.

<p>
  <img src="docs/screenshots/kacl/activity-today.png" width="220" alt="Activity: calendar and a day's burn with workouts from heart rate">
  <img src="docs/screenshots/kacl/activity-chart.png" width="220" alt="Activity: 14 days of burned vs eaten up to the selected day">
  <img src="docs/screenshots/kacl/activity-learned.png" width="220" alt="Activity: learned maintenance and weekly target adjustment">
</p>

### 4. Body scans (weekly, or whenever you scan)

Settings → **Body scans** → **Add InBody report** and pick the CSV export from the InBody app
(imports every scan in it), the result-sheet PDF, or a photo of the sheet. Kacl shows the
latest scan, analyses muscle vs fat since the last and first scan, and suggests a training
mode. From there you can **Update my calorie targets** or switch mode in one tap. Set **Scan
reminders** (every week up to every 8 weeks) to get a notification when the next scan is due.

<p>
  <img src="docs/screenshots/kacl/body-scans.png" width="220" alt="Body scans: latest scan and analysis">
  <img src="docs/screenshots/kacl/body-scans-reminders.png" width="220" alt="Body scans: history and reminders">
</p>

### 5. Review Progress (weekly)

**Progress** opens on **All** time; use the chips to zoom to 1W–1Y. With scans, the **Body**
chart and stats come from your scans, so you don't need to log weight by hand (manual
weigh-ins are used when no scan falls in the range). The **Body scans** card shows the latest
weight, muscle, fat, body fat % and lean mass with the change since the previous scan, a chart
for the selected range, and whether a scan is due.

<p>
  <img src="docs/screenshots/kacl/progress-body.png" width="220" alt="Progress: body chart from scans">
  <img src="docs/screenshots/kacl/progress-body-scans.png" width="220" alt="Progress: body scan dashboard">
</p>

### A typical week

| When | What you do | What Kacl does |
| --- | --- | --- |
| Every meal | Log it on Home (photo, search or barcode) | Estimates calories, says eat more / less |
| Every hour | Nothing (or tap sync on Activity) | Reads workouts, heart rate and steps from Health Connect |
| Every day | Nothing | Works out your burn and learns your maintenance |
| Once a week | Do an InBody scan and add it (or weigh in) | Updates Progress, analyses muscle vs fat |
| Once a week | Glance at Progress and Activity | Adjusts your calorie target by up to 150 kcal |

## How the numbers are calculated

- **BMR**: Katch-McArdle with a fresh InBody / body-fat reading, otherwise Mifflin-St Jeor.
- **TDEE**: BMR × activity factor (1.2–1.9), or your learned maintenance once Activity has
  enough data.
- **Calories burned** (Activity): BMR for the elapsed part of the day + workout calories +
  walking. Workout kcal/min from heart rate (Keytel 2005), e.g. for men
  `(−55.0969 + 0.6309 × HR + 0.1988 × kg + 0.2017 × age) / 4.184`, minus resting calories for
  the same minutes; without heart rate, MET × kg × hours. Walking ≈ 0.0005 kcal per step per kg.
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
| Body scans | `models/InBodyAnalysis.kt`, `ui/progress/ProgressBodyScanSection.kt`, `services/BodyScanReminderWorker.kt` |
| Activity | `models/BurnEstimate.kt`, `models/ActivityLearning.kt`, `services/ActivityLearningService.kt`, `ui/progress/ActivityScreen.kt` |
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
