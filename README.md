# JeKe StepPace

A step counter for Android that also measures walking pace. Kotlin, Jetpack Compose, Room. No GPS, no accounts, no network: everything stays on the phone.

## Open and run

1. Open this folder in **Android Studio** (Koala or newer, JDK 17). It will download Gradle 8.7 and sync.
2. Run on a real phone. Emulators have no step sensor.
3. Grant the **Physical activity** permission (and notifications on Android 13+) when asked.

Min SDK 26 (Android 8.0). Target and compile SDK 34.

## Build the APK on GitHub (no Android Studio needed)

1. Create a new GitHub repository and upload everything in this folder (keep the `.github` folder).
   With git: `git init && git add . && git commit -m "JeKe StepPace" && git branch -M main && git remote add origin <repo-url> && git push -u origin main`
2. Open the repo's **Actions** tab. The **Build APK** workflow runs on every push (you can also start it with **Run workflow**).
3. When it finishes (about 5 to 10 minutes the first time), open the run and download **JeKe-StepPace-debug-apk** from the Artifacts section. Unzip it to get `JeKe-StepPace-debug.apk`.
4. Copy the APK to your phone and install it (allow "install unknown apps" when asked).

The debug APK is signed with a debug key, which is fine for personal use. A Play Store release needs your own signing key.

## New in 1.2

- **First-run setup** for units, height, weight and goal
- **Walk detail**: tap a saved walk for a pace-over-time chart, splits and any records it set
- **Personal records** on History: fastest average pace, fastest split, longest walk, best day, best week, longest goal streak
- **Pace target**: set a target pace in Settings; during a walk the phone vibrates when you stay too slow (two short pulses) or too fast (one long pulse)
- **Reminders** (each can be switched off): evening nudge, inactivity prompt, Sunday weekly summary
- **CSV import** to restore the files you exported
- **Weekly goal widget**, light and dark widget colours, optional Material You colours, imperial height and weight, new icon

## Signed release APK (optional)

The normal Build APK workflow makes a debug-signed APK, which is fine for your own phone. To publish a properly signed APK on a GitHub release:

1. Create a key once: `keytool -genkeypair -v -keystore release.jks -alias jeke -keyalg RSA -keysize 2048 -validity 10000`
2. Convert it to text: `base64 -w0 release.jks` (on macOS: `base64 -i release.jks`)
3. In the repo go to Settings > Secrets and variables > Actions and add four secrets: `KEYSTORE_BASE64` (the text from step 2), `KEYSTORE_PASSWORD`, `KEY_ALIAS` (jeke) and `KEY_PASSWORD`
4. Tag a version: `git tag v1.2.0 && git push origin v1.2.0`. The Release APK workflow attaches the APK to a new GitHub release

Keep `release.jks` and its passwords safe. Without them you cannot publish updates that install over the old version.

## Features

**Today**
- Progress ring toward your daily goal, with steps, distance, calories and active time
- **Live pace** card: pace (min/km or min/mi), speed, and cadence (steps per minute)
- Steps-by-hour chart and goal streak
- Goal-reached notification

**Walk (recorded sessions)**
- Start, pause, resume and finish a walk
- Moving time (pauses excluded), distance, live pace, average pace, best pace, cadence, calories
- Automatic **splits** per km or mile, with fastest and slowest marked
- Saved walk history; a walk in progress survives the app or process being killed
- **Calibration**: after a walk of known distance, enter it and the app derives your real step length
- Screen can stay on during a walk

**Weekly goal**
- Set a weekly step goal in Settings (default 56,000). Progress for the current week (Monday to Sunday) shows on Today and History, with how many steps a day you still need

**Home-screen widget**
- Long-press the home screen, choose Widgets, then JeKe StepPace. It shows today's steps, goal progress, distance, calories and live pace; tap it to open the app

**History**
- 7 and 30 day charts with a goal line, daily average, best day, goals hit, total distance
- **Average steps per minute** over your active walking time, with a Reset button to start counting again

**Export**
- Settings > Export data as CSV shares two files (daily steps, and recorded walks with pace and splits) to any app: email, Drive, a spreadsheet, and so on

**Settings**
- Goal, height, weight, metric or imperial, optional speed-adaptive step length, background tracking, start after reboot, goal alert

**Background tracking**
- Foreground service with a live notification (steps, distance, kcal, pace; timer during a walk)
- Uses the hardware step counter, so steps taken while the service is not running are recovered afterwards
- Handles reboots and midnight rollover

## How pace is measured

Pace is derived from the step sensor, not GPS, so it works indoors and on a treadmill.

1. **Cadence** (steps/min) is computed over a 12 second sliding window of step events, smoothed, and drops to idle when steps stop (`core/PaceEstimator.kt`).
2. **Step length** is your calibrated stride if you set one, otherwise height times a factor. With "adapt step length to speed" on, the factor grows with cadence, because people take longer steps when they walk faster.
3. **Speed** = cadence / 60 x step length, and **pace** = 1000 / speed seconds per km.

Accuracy depends on step length. Out of the box, expect distance and pace to be roughly right; after one calibration walk they are typically much closer.

## Project layout

```
app/src/main/java/com/steppace/
  core/      pure Kotlin: Calc, PaceEstimator, SessionState, Stats, Format (unit tested)
  data/      Room database and settings
  tracking/  StepTracker: sensor events -> daily totals, sessions, persistence
  service/   StepService (foreground), notifications, boot receiver, permissions
  ui/        Compose screens and theme
app/src/test/  JUnit tests for core/
```

Run the tests from Android Studio (right-click `app/src/test`), or with `gradle :app:testDebugUnitTest` once you have run `gradle wrapper` to add `./gradlew`.

## Known limits

- Needs a phone with a step counter or step detector sensor (nearly all do). Otherwise the app says so.
- Some manufacturers aggressively kill background apps. If counting stops, set battery usage for JeKe StepPace to Unrestricted in system settings. The hardware counter keeps counting regardless, and steps are recovered when the app next runs.
- Android may refuse to start the service straight from boot on some devices. Opening the app starts it again.
- Pace is an estimate from cadence and stride, and can be thrown off by carrying the phone in a bag, or by pushing a stroller.
