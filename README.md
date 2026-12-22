# Set

Offline-first native Android app to track strength workouts, cardio, and body progress. Built with Kotlin, Views/XML, and SQLite, with ACSM/MET calorie estimates.

No account, no server, no ads, no user permissions — everything is stored locally on the device in a private SQLite database.

## Features

- **Home** — weekly calories (strength + cardio), today's workout, weekly progress, total volume, sets, cardio minutes, and recent activity.
- **Workouts** — weekly routine from Monday to Sunday, create/edit/duplicate/delete workouts, inline-editable exercises (sets, reps, weight), drag-and-drop reordering, and an optional sample routine (Push / Pull / Legs / Upper).
- **Workout session** — sets pre-filled from the routine targets, check off completed sets, adjust reps and weight, add extra sets, elapsed timer, last-session hints, and a live summary of volume and calories. Finishing a workout saves an **immutable snapshot** to history, so later changes to routines never rewrite the past.
- **History** — session list, detail view with stats, sets grouped by exercise, comparison against the previous session, and session deletion.
- **Cardio** — treadmill, running, walking, bike, elliptical, rowing, and other activities; weekly summary and an editable history.
- **Progress** — load chart per exercise (custom Canvas charts, no chart library), personal records (max weight, estimated 1RM, best volume), body-weight evolution, 8-week strength volume, and 8-week cardio calories.
- **Profile** — name, age, height, sex, body weight, weight history with chart, edit/delete weight entries, and a "delete all data" option.

## Calorie estimates

Every value is an **estimate** (the UI states this clearly) and uses the most recent body weight from the profile:

- **Treadmill / walking / running (ACSM)**
  - walking (≤ 8 km/h): `VO2 = 0.1·S + 1.8·S·G + 3.5`
  - running (> 8 km/h): `VO2 = 0.2·S + 0.9·S·G + 3.5`
  - `kcal = VO2 · weight / 1000 · 5.0 · minutes` (S in m/min, G = incline / 100)
- **Other cardio (MET)**: `kcal = MET · 3.5 · weight / 200 · minutes`
  - bike without power: 6.8 / 8.0 / 10.0 / 12.0 depending on speed; elliptical 5.0; rowing 7.0; other 6.0; running/walking without speed fall back to 9.8 / 4.3.
- **Strength training**: MET 3.5 / 5.0 / 6.0 based on set density per minute (< 0.25 / < 0.5 / ≥ 0.5).
- **Estimated 1RM**: Epley formula, `weight · (1 + reps / 30)`.

## Tech stack

- **Language:** Kotlin 2.0.21
- **UI:** XML layouts + ViewBinding, single `Activity` with `FragmentManager` back stack, `BottomNavigationView`, Material 3 dark theme
- **Database:** raw SQLite (`SQLiteOpenHelper`), no ORM
- **Charts:** custom `View`s drawn on `Canvas`
- **Async:** Kotlin Coroutines
- **Build:** AGP 8.7.3, Gradle 8.9, JDK 17, `minSdk 26`, `targetSdk` / `compileSdk 35`
- **Dependencies:** AndroidX Core KTX, AppCompat, Material Components, RecyclerView, Lifecycle Runtime KTX, Coroutines Android — no Compose, Room, Hilt, or chart libraries.

## Project structure

```
app/src/main/java/com/set/app/
  MainActivity.kt            Single activity, tabs and navigation back stack
  data/                      Models, SQLiteOpenHelper and repository
  domain/                    Calories, OneRm, Week (weeks start on Monday), Fmt (pt-BR formatting)
  ui/
    common/                  LineChartView and BarChartView (Canvas)
    dashboard/ workouts/ session/ history/ cardio/ progress/ profile/
    BaseFragment.kt, Ui.kt, Dialogs.kt
app/src/main/res/            Layouts, drawables, icons, theme and styles
app/src/test/java/com/set/app/   JVM unit tests (CaloriesTest, DomainTest)
```

Database `set.db` (version 1): tables `profile`, `weight_log`, `workouts`, `exercises`, `sessions`, `session_sets`, `cardio`.

The app UI is in Brazilian Portuguese (pt-BR).

## Getting started

Requirements: JDK 17 and the Android SDK with platform 35. Point `sdk.dir` in `local.properties` to your SDK installation (or set the `ANDROID_HOME` environment variable).

```powershell
# Build the debug APK
.\gradlew.bat assembleDebug

# Run the JVM unit tests
.\gradlew.bat testDebugUnitTest

# Optional: static analysis
.\gradlew.bat lintDebug
```

The debug APK is written to:

```
app\build\outputs\apk\debug\app-debug.apk
```

## Install on a device

1. Enable **Developer options → USB debugging** on your Android phone and connect it to your computer.
2. Install with `adb`:

```powershell
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

   Alternatively, copy `app-debug.apk` to the phone and open it to install (allowing installs from unknown sources for the file manager).

3. Open **Set**. On first launch, tap **Carregar rotina de exemplo** in the Workouts tab or create your own workouts. Add your weight in the Profile tab so calorie estimates work.

## Data & privacy

All data stays on the device inside the app's private database. Uninstalling the app removes everything; inside the app, **Perfil → Apagar todos os dados** clears workouts, history, cardio, weight entries, and profile.

Calorie values are estimates calculated with physiological equations (ACSM/MET) and are not medical advice.
