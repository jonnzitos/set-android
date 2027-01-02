# Set

Offline-first native Android app to track strength workouts, cardio, and body progress. Built with Kotlin, Views/XML, and SQLite, with ACSM/MET calorie estimates.

No account, no server, no ads, no tracking — everything is stored locally on the device in a private SQLite database. The only runtime permission is notifications (Android 13+), used for the ongoing-workout notification; the permission is optional and the session is preserved either way.

**[⬇ Download the latest APK](https://github.com/jonnzitos/set-android/releases/latest)** · Requires Android 8.0 (API 26) or newer.

## Features

- **Home** — weekly calories (strength + cardio, with the strength-calorie option in Settings), today's workout, an "ongoing workout" resume card, weekly progress with a "Ver evolução ›" link to the Progress screen, total volume, sets, cardio minutes, recent activity, and a gear icon next to the title that opens Settings.
- **Training (Workouts + Cardio tab)** — a glass segmented control switches between Workouts and Cardio. **Workouts**: weekly routine from Monday to Sunday, create/edit/duplicate/delete workouts, inline-editable exercises (sets, reps, weight), drag-and-drop reordering, and an optional sample routine (Push / Pull / Legs / Upper).
- **Workout session** — sets pre-filled from the most recent recorded session for each exercise (mirroring its sets, reps and weights; routine targets are used when there is no history), check off completed sets, adjust reps and weight, add extra sets, elapsed timer, and a live summary of volume and calories. Finishing a workout saves an **immutable snapshot** to history, so later changes to routines never rewrite the past.
- **Active session in the background** — the ongoing workout is saved to the database on every change and kept alive by a foreground service with a persistent notification (chronometer + tap to return). Closing/minimizing the app never loses progress; reopening it returns straight to the active session. Leaving the session keeps it running; it only ends when completed or explicitly discarded.
- **History** — session list, detail view with stats, sets grouped by exercise, comparison against the previous session, and session deletion.
- **Cardio** — treadmill, running, walking, bike, elliptical, rowing, and other activities; weekly summary and an editable history.
- **Progress** — opened from the Home screen: load chart per exercise (custom Canvas charts, no chart library), personal records (max weight, estimated 1RM, best volume), body-weight evolution, 8-week strength volume, and 8-week cardio calories.
- **Profile** — custom banner (pick an image or use the built-in graphite gradient that fades into the background) and a circular avatar overlapping the banner's bottom edge, aligned to the left with the text (the photo fills the circle with center-crop and a glass ring on top, like X/Twitter), name/age/height/sex plus a summary row (workouts, total volume, cardio minutes, current weight and change), a week streak badge, body-weight evolution with period filters (30 days / 3 months / 6 months / 1 year / all) and edit/delete weight entries, 8-week volume chart, personal records (max weight, estimated 1RM, gain since the first record), and a "Dados pessoais" dialog opened from the pencil icon to edit name/age/height/sex/weight.
- **Settings** — opened from the gear icon in the Home header: toggle whether estimated strength-training calories are included in the Home total (cardio is unaffected), delete all data (clears the active session, photos and banner), and an "Sobre" card with the app version, offline notice and calorie-estimate disclaimer.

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
- **UI:** XML layouts + ViewBinding, single `Activity` with `FragmentManager` back stack, floating glass `BottomNavigationView`, Material 3 dark theme with Liquid Glass-inspired translucent surfaces and a custom aurora background (no extra libraries)
- **Database:** raw SQLite (`SQLiteOpenHelper`), no ORM
- **Charts:** custom `View`s drawn on `Canvas`
- **Async:** Kotlin Coroutines
- **Build:** AGP 8.7.3, Gradle 8.9, JDK 17, `minSdk 26`, `targetSdk` / `compileSdk 35`
- **Dependencies:** AndroidX Core KTX, AppCompat, Material Components, RecyclerView, Lifecycle Runtime KTX, Coroutines Android — no Compose, Room, Hilt, or chart libraries.
- **Background session:** foreground service (`ActiveSessionService`, type `specialUse`) with an ongoing notification; the draft lives in SQLite, so it also survives process death.

## Project structure

```
app/src/main/java/com/set/app/
  MainActivity.kt            Single activity, tabs and navigation back stack
  data/                      Models, SQLiteOpenHelper and repository
  domain/                    Calories, OneRm, Week (weeks start on Monday), Fmt (pt-BR formatting), ProfileStats
  ui/
    common/                  AuroraBackgroundView, LineChartView and BarChartView (Canvas)
    dashboard/ training/ workouts/ session/ history/ cardio/ progress/ profile/ settings/ (ProfileImages saves avatar/banner locally)
    BaseFragment.kt, Ui.kt, Dialogs.kt
app/src/main/res/            Layouts, drawables, icons, theme and styles
app/src/test/java/com/set/app/   JVM unit tests (CaloriesTest, DomainTest, SessionPrefillTest, ProfileStatsTest)
```

Database `set.db` (version 3): tables `profile` (includes `include_strength_calories`, `avatar_path` and `banner_path`), `weight_log`, `workouts`, `exercises`, `sessions`, `session_sets`, `cardio`, `active_session`, `active_session_sets`. Avatar and banner images are downscaled and stored as JPEG files in the app's private `filesDir/profile` folder; the database stores only their paths.

The app UI is in Brazilian Portuguese (pt-BR).

## Getting started

Requirements: JDK 17 and the Android SDK with platform 35. Point `sdk.dir` in `local.properties` to your SDK installation (or set the `ANDROID_HOME` environment variable).

```powershell
# Build the debug APK
.\gradlew.bat assembleDebug

# Build the minified release APK (signed with keystore.properties when present)
.\gradlew.bat assembleRelease

# Run the JVM unit tests
.\gradlew.bat testDebugUnitTest

# Optional: static analysis
.\gradlew.bat lintDebug
```

The debug APK is written to:

```
app\build\outputs\apk\debug\app-debug.apk
```

## Installation

### Option 1 — Download the APK (recommended)

1. Go to the [**Releases**](https://github.com/jonnzitos/set-android/releases/latest) page and download the APK file (e.g. `Set-1.2.3.apk`) directly on your phone.
2. Open the downloaded file. If Android blocks the install, allow your browser or file manager to install unknown apps (**Settings → Apps → Special access → Install unknown apps**).
3. Tap **Install**, then open **Set**.

The release APK is minified, optimized with R8 and signed with the project's release key.

### Option 2 — Install with adb

1. Enable **Developer options → USB debugging** on your phone and connect it to your computer.
2. Install the downloaded or locally built APK:

```powershell
adb install -r Set-1.2.3.apk
# or, for a locally built debug APK:
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

### First launch

Open **Set**. Tap **Carregar rotina de exemplo** in the Treinos tab (Workouts section) to load the sample routine (Push / Pull / Legs / Upper) or create your own workouts. Tap the pencil in the Profile tab to fill in your personal data and weight so calorie estimates work.

## Data & privacy

All data stays on the device inside the app's private database. Uninstalling the app removes everything; inside the app, **Início → Configurações → Apagar todos os dados** clears workouts, history, cardio, weight entries, profile, avatar and banner.

Calorie values are estimates calculated with physiological equations (ACSM/MET) and are not medical advice.

## License

Released under the [MIT License](LICENSE).
