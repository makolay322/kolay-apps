<p align="left">
  <img src="../../docs/assets/fit.png" width="72" alt="Kolay Fit">
</p>

# Kolay Fit

Offline-first adaptive Android fitness app with custom workouts, progressive overload, calorie/protein, and weight tracking (**TR / EN**).

- **Application ID:** `app.kolay.fit`
- **Launcher label:** `Fit`
- **Minimum Android:** Android 8.0 (API 26)
- **Release channel:** [`fit-latest`](https://github.com/makolay322/kolay-apps/releases/tag/fit-latest)

## Features

- **Personalized onboarding:** Configure age, sex, weight, height, activity level, goal, available equipment, focus areas, weekly training days, and session/program duration (4, 8, 12 weeks, or continuous).
- **77 exercises & 6 program templates:** Equipment-filtered exercise library (bodyweight, dumbbells, resistance bands, pull-up bar, kettlebell, barbell/gym) with form cues and bodyweight alternatives.
- **Injury exclusions & unilateral flow:** Filter six sensitive joints (`Knee`, `Lower Back`, `Shoulder`, `Wrist`, `Neck`, `Ankle`), swap exercises mid-workout with one tap, track unilateral Left/Right sets, and launch 10 / 20 / 30 min quick cardio/HIIT sessions.
- **Progressive overload:** Automatic set, rep, duration, weight, or progression suggestions from post-workout RPE feedback, with deload handling on tiring sessions.
- **Calorie, protein & weight tracking:** Quick protein chips (`+5g`..`+30g`), custom calorie/protein logging, Mifflin-St Jeor BMR/TDEE targets, 7-day / 30-day / all-time stats, 35-day activity heatmap, and weight trend chart.
- **Motivation & reminders:** Daily streak counter, Streak Freeze, daily quests, achievement badges, and local `WorkManager` reminders.
- **Two themes:** **System** (light/dark) and **Takımyıldız** (night purple), aligned with the shared Kolay UI kit.

## First use

1. Install **Kolay Fit** from [Kolay Hub](../hub/README.md).
2. Complete the short onboarding wizard to build your starting workout plan and daily nutrition targets.
3. Optionally grant notification permission for daily workout and streak reminders.

## Permissions

| Permission | Reason |
|---|---|
| `POST_NOTIFICATIONS` | Local `WorkManager` daily workout and evening streak-saver reminders |
| `VIBRATE` | Rest timer and workout haptic cues |
| `INTERNET`, `ACCESS_NETWORK_STATE` | Declared in manifest; all core workout, nutrition, and profile features operate completely offline |

## Privacy & data handling

- **100% on-device storage:** Workouts, body measurements, nutrition logs, and streaks are stored locally in atomic JSON files (`kotlinx.serialization`).
- **No accounts or cloud sync:** Nothing is sent to external analytics, ad networks, or third-party fitness servers.

## Installation & updates

Install and update Kolay Fit through **[Kolay Hub](../hub/README.md)**. Kolay Fit has no built-in updater; Hub verifies SHA-256, ECDSA P-256 signature, package ID, increasing `versionCode`, and APK signing certificate before installing updates (`YYYY.MM.NN`).

## Development

```bash
./gradlew :apps:fit:testGithubDebugUnitTest
./gradlew :apps:fit:assembleGithubRelease
```

## License

Licensed under [GPL-3.0](../../LICENSE). See [NOTICE](../../NOTICE) for font (`Sora`, `Lora`, `Plus Jakarta Sans` under SIL OFL 1.1) and third-party attributions.
