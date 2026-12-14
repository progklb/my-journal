# My Journal (Android)

**Version 0.4**

A personal daily journal and habit tracker for Android: tick off habits, log mood,
weight and a few lines about your day, count up monthly and yearly goals, and see
how the week or month went. It's a native Kotlin and Jetpack Compose port of the
"Daily Journal & Habits" web page in `docs/`. It's tablet-first, works fully
offline and has no INTERNET permission.

## Screenshots

**Tablet** (two-pane layout, default *Edgy Punk Purple* theme)

| Today | Trends |
|---|---|
| ![Today on tablet](docs/screenshots/tablet-today.png) | ![Trends on tablet](docs/screenshots/tablet-trends.png) |

| Goals | Settings and themes |
|---|---|
| ![Goals on tablet](docs/screenshots/tablet-goals.png) | ![Settings on tablet](docs/screenshots/tablet-settings.png) |

| Snap of the week | Year in snaps |
|---|---|
| ![Snap of the week on tablet](docs/screenshots/tablet-snap.png) | ![Year in snaps on tablet](docs/screenshots/tablet-year-in-snaps.png) |

| Perfect week | Goals by year and quarter |
|---|---|
| ![Perfect week celebration](docs/screenshots/tablet-perfect-week.png) | ![Goals for later years](docs/screenshots/tablet-goals-years.png) |

**Phone**

| Today | Trends | Bubblegum Bruise theme |
|---|---|---|
| <img src="docs/screenshots/phone-today.png" width="260" alt="Today on phone"> | <img src="docs/screenshots/phone-trends.png" width="260" alt="Trends on phone"> | <img src="docs/screenshots/phone-today-bubblegum.png" width="260" alt="Light theme on phone"> |

The screenshots use made-up demo data.

## Install

Download `my-journal-0.4.apk` from the GitHub release and open it on your device.
You'll need to allow installs from that source. It runs on Android 8.0 (API 26) and up.

## What's in it

- **Today**: you can step to any day with ‹ › or by swiping the date card, or tap the
  date for a month calendar tinted by how much you ticked off each day. It has
  category-coloured habits with weekly targets (weeks run Monday to Sunday),
  a mood picker, weight, and a journal note. Edit mode lets you rename habits,
  change their category or frequency, pause or delete them (✕ then "Sure?"),
  and add new ones. ⇅ Reorder lets you drag habits by the ≡ handle (goals too).
  - Areas fold away once every habit in them is ticked. Tap the area's name to open or close it.
  - Streaks show as 🔥 at 3 days, 🔥🔥 at 7 and a glowing badge at 30 (2, 4 and 12 weeks
    for weekly habits).
  - Weekly habits that are running out of days are listed at the top, with any focus
    you set in last week's review.
- **Weekly review**: on Sundays, pick your best habit, set a focus for next week and add
  the week's snap, or skip it. If you miss Sunday, Monday offers it once more.
- **Snap of the week** (Today tab, under the journal): if you want, add one photo for
  each Monday-to-Sunday week, taken with the camera or picked from the gallery, with an
  optional caption. It's shown in an instant-film frame. Recent snaps line up on the
  Trends tab; tap one to jump to that week. Photos are saved as downscaled JPEGs (1600px)
  in the app's private storage. The app needs no camera or storage permission: it
  uses the camera app and Android's photo picker. **Year in snaps** (from Trends) shows a
  whole year's photos and saves them as one collage picture.
- **Plan**: a to-do list and tomorrow's plan (tomorrow's items show on Today when the day comes),
  plus a Sunday brain dump and a month review. Their prompts live in `data/Prompts.kt`.
- **Mood tree** (Trends): mood is picked as a colour on Today, and each day adds a leaf in that
  colour to a tree, for this month or this year.
- **Goals**: monthly, quarterly and yearly counters, each showing whether it's on track or
  behind for the time left. ＋ New goal asks when it's due: every month, every year, by the end of a
  given year, or a given quarter. Yearly goals can be set for a particular year or repeat every year,
  and quarterly goals for a particular quarter. The page shows this month, this quarter and this
  year; later years fold away in their own cards, and finished periods go under "Earlier". Each step is `target ≥ 100 ? round(target/10) : 1`.
- **Trends**: Week or Month range, three stat cards, a habit grid with % and
  streaks, a by-area breakdown, and a weight chart.
- **Settings** (gear icon on phones, rail item on tablets): theme picker (with an option to
  follow the device's light or dark mode), weight goal in kg or lb, and
  JSON export and import in the web version's `gj` format, plus "With photos",
  a zip of `gj.json` and the `snaps/` photos. Import accepts either.

### Layout
- Phones (< 600dp): bottom navigation, single column.
- Tablets and landscape: navigation rail. Once the content area is 700dp or
  wider, each tab becomes two panes: habits | mood, weight and journal; this
  month | this year; habit grid | by area and weight.

### Themes
Edgy Punk Purple (the default), Acid Riot, Bubblegum Bruise, Cyber Teal,
Midnight (the web dark palette) and Paper (the web light palette). Colours
cross-fade when you switch. The punk themes use hard offset "sticker" shadows,
monospace shouty headings and thick borders.

### Animations
- Screens slide in the direction of the tab you pick, and days slide when you
  change day.
- Habit ticks have a bouncy check and a squash on the row. Confetti fires when
  you hit 100% for the day.
- Reaching a goal fires stars from the corners, and a perfect week (every habit's target
  met) gets spinning rays and confetti.
- Moods pop, progress bars spring, and goal counters roll up and down.
- The habit grid sweeps in, the weight line draws itself, and stats count up.
- The title stripe scrolls, buttons squash when pressed, and the settings gear spins.

## Spec hardening (section 8) covered
1. Storage: the journal is saved to `files/gj.json` with atomic writes rather
   than WebView localStorage, and Android Auto Backup is set up for it. If the
   file can't be read, it's moved aside and a banner says so. If saving fails,
   a banner warns you.
2. Export and import, with validation and a clear error message.
3. "Today" is recomputed on every resume.
4. Labels are plain Compose text, so nothing needs escaping.
5. Back closes Settings first, then edit mode, then returns to Today, then exits.
6. `adjustResize` plus IME padding keep fields above the keyboard.
7. Habit rows are checkboxes, moods are radio buttons, tabs carry labels, and
   all text is in `sp` so system font scaling works.

Edge-to-edge is on, and the system bar icons follow each theme's light or dark mode.
Force-dark is off.

## Build

Needs JDK 17 and the Android SDK (`local.properties` → `sdk.dir`).

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
./gradlew assembleDebug testDebugUnitTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. `./gradlew assembleRelease`
writes `app/build/outputs/apk/release/app-release.apk`. For now that build is signed with the debug key, so
it's fine for sideloading but not for the Play Store. Set up a real signing key before publishing there.

To test without touching the installed app's data, add `-PidSuffix=.test`. That builds a
separate copy that installs beside it.

The version lives in `app/build.gradle.kts` (`versionName` / `versionCode`).

## Project layout

```
app/src/main/java/app/myjournal/
  MainActivity.kt        edge-to-edge setup, resume/stop hooks
  JournalViewModel.kt    all state and actions, debounced saving
  data/Journal.kt        gj data model, JSON read/write, defaults
  data/Logic.kt          weeks, streaks, trend maths, goal keys
  data/Store.kt          atomic file storage and theme preference
  ui/App.kt              adaptive shell: rail or bottom nav, screen transitions
  ui/Theme.kt            theme tokens and the six themes
  ui/Components.kt       cards, buttons, progress bars, confetti
  ui/TodayScreen.kt, GoalsScreen.kt, TrendsScreen.kt, SettingsScreen.kt
  ui/CalendarDialog.kt, Reorder.kt, ReviewCard.kt, YearInSnaps.kt, CelebrationOverlay.kt
docs/                    original spec, HTML version, screenshots
```

Unit tests (`app/src/test`) cover week boundaries, both streak types, trend
capping, goal steps, keys and pacing, streak flames, perfect weeks, weight units, and an exact export→import round trip.

## Note on spec section 2
The spec recommended wrapping the HTML in a WebView. This build is a native
rewrite instead, because the owner asked for a tablet-first layout, animations
and a theme system. The data format is unchanged, so data exported from the web
version imports straight in. The web page itself has no export button yet; see
spec section 10.
