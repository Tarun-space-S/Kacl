# Chompass Fit — fork changelog

Personal fork of [Chompass](https://codeberg.org/fitguy/chompass) (GPL-3.0-or-later).
Upstream changes are tracked in `docs/CHANGELOG.md`; this file lists only what the
fork adds. Releases: bump `VERSION`, commit, then push a matching `v*` tag — the
`release.yml` workflow builds the APK and attaches it to a GitHub Release.

## [v0.2.8] - 2026-12-09

### Changed

- **Faster on-device photo analysis**: on phones with 11 GB+ RAM (e.g. Pixel 10
  Pro) Gemma E4B now runs photos fully on the GPU with multi-token prediction,
  instead of the CPU. One photo went from 60-80 s to about 25 s.
- The on-device model starts loading when you open the add-food sheet, so it is
  ready by the time you've taken the photo.
- On-device analysis uses **all your photos** of a meal (up to 3) on 11 GB+
  phones; it used only the first. Two photos take about 27 s.
- A photo of several dishes is treated as **one meal with each dish as an
  ingredient** (on-device too; it returned no ingredients before).

### Fixed

- Multi-dish meals no longer shrink when you tap the review sheet: the AI
  sometimes used one item's unit for the whole plate ("2 rotis" for a 750 g
  thali), so any change rescaled the meal to the rotis. A unit that doesn't
  cover the meal's weight is replaced by "1 serving", including for results
  analysed before this update.

## [v0.2.7] - 2026-12-04

### Added

- **Kacl's own burn estimate** on the Activity tab: resting calories from your
  BMR, each workout's calories from your watch's heart rate (Keytel formula) or
  the workout type, and walking from steps outside workouts. Each workout is
  listed with its length and average heart rate; the tracker's own total is
  shown for comparison. Needs the new Health Connect heart-rate permission
  (Kacl asks once after updating).
- **Pick any day** on the Activity tab with the same week calendar as Home, or
  tap a bar in the chart. The 14-day chart ends on the selected day and now
  includes today.
- **Sync button** in the Activity tab's top-right corner, with the last sync
  time.

### Changed

- Background Health Connect sync runs every hour (was every 6 hours) and also
  refreshes the Activity history.
- The daily learner and weekly target check use the new burn estimate.
- README: Activity guide, how calories burned are calculated, new screenshots.

### Fixed

- "Burned so far" today counted resting calories up to midnight (e.g. 1,542
  kcal at 2 am); it now counts only the hours so far.
- NoiseFit workouts: football saved as "American football" is named Football,
  and steps during workouts are no longer also counted as walking.

## [v0.2.6] - 2026-12-04

### Added

- **Activity tab** (bottom bar): today's calories burned from Health Connect /
  Google Fit, active vs resting, steps, workout minutes and calories eaten, plus
  a last-14-days burned vs eaten chart with averages.
- **Daily learning**: each day Kacl compares tracker burn with the maintenance
  implied by your logged food and weight trend, and learns a slow correction
  factor (at most 25% either way). The tab shows your learned maintenance.
- **Adjust my targets weekly** switch on the tab: turns on weekly Adaptive Goals
  plus Energy Burn, and shows the last and next check with a Check now button.

### Changed

- Weekly Adaptive Goals uses the learned maintenance instead of raw tracker burn.

## [v0.2.5] - 2026-12-03

### Added

- **Body scans on Progress**: a card with your latest InBody values (weight,
  muscle, fat, body fat %, lean mass) and the change since the previous scan,
  a chart of the chosen measure across scans in the selected range, the trend
  in one line, and when the next scan is due. Tap it to open Body scans.
- **Weekly scan reminder** option.

### Changed

- The Body chart on Progress plots your body scans when any fall in the selected
  range, and your manual / Health Connect entries otherwise. Log buttons open
  Body scans while scans are shown.
- Sparse readings (weekly or monthly) are drawn as one joined line instead of
  separate dots.
- Progress opens on **All** by default every time; a range you pick lasts for
  that visit.

## [v0.2.4] - 2026-12-03

### Added

- **Body scans** (Settings → Body scans): add the InBody app's CSV export
  (imports every scan in it), the result-sheet PDF, or a photo/screenshot of the
  sheet (read by the on-device model). A sheet from the same day merges into the
  CSV scan instead of duplicating it. Shows the latest metrics with changes, a
  trend analysis (recomp, lean gain, fat gain, muscle loss...), left/right
  balance, a suggested training mode, one-tap target recalculation
  (Katch-McArdle from lean mass) and the scan history.
- **Scan reminders**: choose every 2/4/6/8 weeks or off; a notification fires on
  the day the next scan is due (checked twice a day and when the app opens).
  The screen asks for notification permission if it is missing.

### Changed

- On-device model memory check: phones with 12 GB+ RAM only refuse to load the
  model when Android reports low memory, instead of comparing free RAM.

## [v0.2.3] - 2026-12-03

### Added

- **Google Drive backup** (Settings → Data & Backup → Sync): pick a folder in
  Drive once through Android's file picker (uses the Google account on the
  phone, no sign-in inside Kacl); Kacl keeps `Kacl-backup.json` there, backs up
  on demand and once a day when the app opens. Restore with Import sync JSON.

### Changed

- Removed the duplicate "< Today >" caption under the week strip.

## [v0.2.2] - 2026-12-03

### Changed

- Home calendar shows just the selected week. The month name and a calendar
  button open a date picker for any other day; a Today button appears when
  you're away from today. No more endless sideways scrolling.
- CRED-style shapes: the bottom bar is a rounded rectangle (20 dp corners, like
  Coach chat bubbles) and pills, chips and input bars use 12 dp rounded
  rectangles instead of full capsules.

## [v0.2.1] - 2026-12-03

### Added

- **Neon macros** Home (new default calorie layout): concentric protein (blue),
  carbs (amber) and fat (pink) rings on black, with kcal left as the headline
  and a coloured macro legend. Switch back in Settings → Display → Home →
  Calorie layout.

### Changed

- Logo redrawn to spec: bottom-right corner puzzle piece (flat right and bottom
  edges, tab on top, socket on the left) with a 3-tooth bite out of the corner,
  sized to sit inside the launcher's circular mask.

## [v0.2.0] - 2026-12-03

### Changed (Kacl rebrand)

- New logo: white puzzle piece with a bitten corner on black (launcher icon,
  themed/monochrome icon, splash screen, welcome and About screens).
- AMOLED by default: pure-black background, neutral greys (no plum tint),
  flat background (ambient colour field off) and a champagne "Kacl gold" accent.
- About / Support / Privacy point to github.com/Tarun-space-S/Kacl; author is
  Tarun-space-S, credited as inspired by Chompass and Fud AI. Donate link removed.
- In-app update check uses this repo's GitHub releases (needs the repo to be
  public); Open Food Facts and OpenRouter requests identify as Kacl.
- App version now comes from the VERSION file (About shows 0.2.0, not 6.3.1);
  versionCode = 1000 + major*10000 + minor*100 + patch.

## [v0.1.7] - 2026-12-03

### Added

- Settings → AI Provider → **Check accuracy on my meals**: re-runs up to 8 saved
  photo meals through the active model (meal memory off, so it can't see the
  saved answer) and reports the average error against the calories you saved
  and how many land within ±20%. Run it per model to compare E2B, E4B or a
  cloud key on your own food.

## [v0.1.6] - 2026-12-03

### Added

- Coach works with the on-device model (offline). Upstream blocked Coach on
  on-device because its cloud version relies on tool calling; Kacl's on-device
  Coach instead sends Gemma a compact snapshot (profile, plan and targets,
  today's food, the last 7 days, weight trend, the last few chat turns) and
  lists the app's real screens so answers don't point at screens that don't
  exist. It can't log food or change settings; cloud Coach still can.

## [v0.1.5] - 2026-12-03

### Fixed

- On-device photo analysis no longer fails with "Not enough free memory" after
  the first meal. The memory check required free RAM for the whole model even
  when it was already loaded (its memory is already in use); a resident model
  now only needs the safety headroom.

## [v0.1.4] - 2026-12-03

### Fixed

- Meals no longer get stuck with "On-device model not downloaded yet": when the
  active provider is on-device and its model is missing, Kacl starts the
  download itself (honouring the Wi-Fi-only setting) and re-runs queued meals
  as soon as it finishes.
- Every on-device path in setup (including "skip AI setup") now picks Gemma E4B
  on phones with enough RAM.

## [v0.1.3] - 2026-12-03

### Fixed

- Release APK is now the universal build. v0.1.0-v0.1.2 could ship the 32-bit
  ARM APK, which 64-bit-only phones (e.g. Pixel 10) refuse to install
  (`INSTALL_FAILED_NO_MATCHING_ABIS`).

### Changed

- Offline first: a fresh setup on a phone that can run Gemma starts on the
  On-Device (Private) provider, with Gemma E4B when the phone has the RAM for
  it (E2B otherwise). Cloud keys can still be added as extra AI profiles or as
  the fallback provider.

## [v0.1.2] - 2026-12-02

### Changed

- The app is now called **Kacl** on the home screen, in widgets, notifications and
  in-app text (all 18 languages). The package id stays `app.chompass`, so it
  updates over v0.1.x without losing data. Exports keep the Chompass format tag
  so backups stay compatible with Chompass.

## [v0.1.1] - 2026-12-02

### Changed

- Release APK is now named `kacl-<tag>.apk`.

## [v0.1.0] - 2026-12-02

### Added

- **Training modes** (Settings → Goals → Training mode): Cut (≈20 % under
  maintenance, 2.2 g/kg protein), Lean mass build (≈7 % over, 2.0 g/kg) and
  Bulk (≈15 % over, 1.8 g/kg). Calories are a percentage of TDEE instead of a
  kg/week pace; protein is still capped by lean mass. BMR uses Katch-McArdle
  whenever a fresh body-fat or lean-mass reading exists.
- **InBody PDF import** (Settings → Data → Import body metrics, pick the PDF):
  reads weight, body-fat %, body-fat mass, skeletal muscle mass, fat-free mass,
  total body water, BMR and visceral fat level. Text PDFs (LookinBody export)
  are parsed on the phone; image-only PDFs are read by the selected AI model
  (on-device Gemma works offline). Sets the body-fat method to 8-electrode BIA.
- **Personal meal memory**: each photo/text analysis gets the user's most
  similar confirmed meals (their note, ingredients, grams and saved kcal) as
  calibration examples, so estimates converge on the user's real recipes and
  portions the more they log and correct.
- **Meal guidance card** on the meal review sheet: "eat ~N kcal less",
  "room for ~N kcal more" or "fits your plan", based on the training mode,
  the meal slot's share of the day, what is already logged and today's
  activity burn from Health Connect; plus a protein top-up hint.
- GitHub Actions: `ci.yml` (unit tests + debug build) and `release.yml`
  (tag → APK on a GitHub Release), modelled on the Promises repo.
