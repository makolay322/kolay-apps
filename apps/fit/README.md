<p align="center">
  <img src="docs/assets/banner.svg" alt="Kolay Fit Banner" width="100%">
</p>

# Kolay Fit

A modern, fully offline Android fitness app offering personalized workout programs, effortless calorie/protein tracking, and Duolingo-style streak motivation (**TR / EN**).

---

## Download & Updates

- Download the latest signed APK (`Kolay-Fit.apk`, phone launcher name: **Fit**) from **[GitHub Releases](https://github.com/makolay322/kolay-apps/releases/tag/fit-latest)**.
- The app has no built-in updater. Updates are delivered only through the separate **Kolay Hub** app, which reads `manifest.json` from the latest release and verifies SHA-256, ECDSA P-256 signature, package, versionCode and signing certificate.
- Version format: `YYYY.MM.NN` (NN = Nth release of the month).

---

## Features

- **Personalized Onboarding:** Choose age, sex, weight, height, activity level, goal, available equipment, focus areas (upper body, lower body, cardio, core, full body, mobility), weekly days, and session/program duration.
- **77 Exercises & 6 Ready Program Templates:** Exercise library filtered by equipment (bodyweight, dumbbells, resistance bands, pull-up bar, kettlebell, barbell/gym), with form cues and bodyweight alternatives for every exercise. 4 / 8 / 12-week or continuous adaptive plans.
- **Injury Exclusions & Unilateral Symmetry:** Filter for 6 sensitive areas (`Knee`, `Lower Back`, `Shoulder`, `Wrist`, `Neck`, `Ankle`), one-tap **"Can't do · Swap"** safe alternative assignment mid-workout, unilateral (Left/Right) exercise flow, and **10 / 20 / 30 min** quick cardio/HIIT launcher.
- **Progressive Overload:** Automatic set, rep, duration, weight, or harder exercise variation recommendations based on post-workout RPE difficulty feedback (one-tap approve for +25 XP, or deload on tiring sessions).
- **Flexible Calorie, Protein & Weight Tracking:** Quick protein chips (`+5g`..`+30g`) and custom calorie/protein entry without complex food databases, Mifflin-St Jeor BMR/TDEE targets, `7 Days / 30 Days / All` stats, a 35-day activity heatmap, and a weight chart.
- **Gamification & Motivation:** Daily streak flame, **Streak Freeze** purchasable with XP and earned every 7 days, 3 daily quests + bonus chest, 18 stroke-free modern badges/achievements, celebration animations, and local WorkManager reminder notifications.
- **3 Switchable Themes:** **Takımyıldız** (Constellation, default dark), **Sıcak gece** (Warm Night), and **Kağıt atlas** (Paper Atlas, light).

---

## Tech Stack

- **Language & UI:** Kotlin 2.0, Jetpack Compose (Material 3), Custom Canvas visuals
- **Data & Persistence:** 100% on-device atomic JSON (`kotlinx.serialization`), `minSdk 26`, `targetSdk 34`
- **Notifications:** Android `WorkManager` daily workout and evening streak-saver notifications
- **Distribution:** signed GitHub Releases (`manifest.json` + ECDSA P-256 signature), installed via Kolay Hub

---

## Local Build

Requires JDK 17 and Android SDK (`compileSdk 34`):

```bash
./gradlew :app:testDebugUnitTest :app:assembleRelease
```

To produce a signed release APK, set `KEYSTORE_PATH`, `KEYSTORE_PASS_FILE`, and `KEY_ALIAS` (or use `./build.sh`; otherwise a debug-signed output is produced).

---

## License

The source code is licensed under [MIT](LICENSE). Embedded fonts (`Sora`, `Lora`, `Plus Jakarta Sans`) are subject to the **SIL Open Font License 1.1**.
