# My Journal v0.1: first release 📓

This is the first Android release of My Journal, a personal daily journal and habit tracker built from
my life-goals mind map. It's a native app (Kotlin and Jetpack Compose) designed for tablets first, and it works
on phones too.

## Download

**`my-journal-0.1.apk`** (in this folder). It runs on Android 8.0 or newer.

To install, open the APK on your device and allow installs from your browser or file manager when
Android asks. Updates to later versions will install over the top and keep your data.

## What's in it

### Today
- Tick off habits grouped and colour-coded by area: Health, Career, Finance, Social, Personal,
  Environment and Hobbies.
- Weekly-target habits (for example 3×/week) show "2/3 this week" progress. Weeks run Monday to Sunday.
- Mood picker (😞 to 😄), a weight log, and a journal note that saves as you type.
- View and edit any day with ‹ › or by swiping the date card.
- Edit mode lets you rename habits, change their area or frequency, pause or resume them, delete them, or add new ones.

### Goals
- Monthly and yearly counters with + and −. Big targets step in tenths (a 10,000 target steps by 1,000).
- Monthly goals reset each month and yearly goals each year. Past counts are kept.
- Rename goals, change targets, switch between monthly and yearly, add or delete them.

### Trends
- Week (7 days) or Month (30 days) view.
- Completion %, days logged and average mood.
- A habit grid with completion % and streaks (daily, or in weeks for weekly habits).
- A by-area breakdown and a weight chart against the 60 kg goal.

### Looks and feel
- **Tablet two-pane layout** with a side rail. Phones get a single column with bottom navigation.
- **Six colour themes**: Edgy Punk Purple (the default), Acid Riot, Bubblegum Bruise, Cyber Teal,
  Midnight and Paper. Switch themes in Settings and the colours cross-fade.
- **Animations**: confetti when you finish the day, bouncy check marks and mood picks, rolling goal
  counters, a weight line that draws itself in, a habit grid that sweeps in, and sliding tab and day transitions.

### Your data
- Everything stays on your device. The app has no internet permission, no accounts and no analytics.
- Your journal is included in Android's automatic backup, so it can follow you to a new phone.
- **Export and import** (Settings) save and load your whole journal as a JSON file. It's the same format as
  the original web version.
- If the app can't save or read your data, it shows a warning instead of failing silently.

## Known limitations
- This APK is signed with a development key and is meant for sideloading. It isn't a Play Store build.
- There's no screen yet for viewing past months' goal counts. They're stored but not shown.
- Entries from the hosted web version don't carry over automatically. That page needs an export
  button first; then you can import the file here.

## Screenshots

Saved in [`screenshots/`](screenshots/), using sample data.

**Today**

![Today](screenshots/tablet-today.png)

**Trends**

![Trends](screenshots/tablet-trends.png)

**Goals**

![Goals](screenshots/tablet-goals.png)

**Settings**

![Settings](screenshots/tablet-settings.png)

**Today on a phone**

![Today on a phone](screenshots/phone-today.png)

**Trends on a phone**

![Trends on a phone](screenshots/phone-trends.png)

**Light theme on a phone**

![Light theme on a phone](screenshots/phone-today-bubblegum.png)

