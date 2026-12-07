# Goals Journal: Android App Handoff Spec

Handoff document for the implementing agent =C2=B7 Prepared 7 December 2026

1. Summary

Goals Journal is a personal daily journal and habit tracker. The owner
built it from a life-goals mind map covering seven areas: Health, Career,
Finance, Social, Personal, Environment and Hobbies. Each day the user ticks
off habits, picks a mood, logs their weight and writes a few lines about
the day. The app also tracks monthly and yearly goal counters and shows
week or month trends.

The current version is a *single self-contained HTML file* (inline CSS and
JavaScript, vanilla JS, no libraries, no network calls, no build step). The
task is to ship it as an Android app with *minimal functional change*, plus
the Android hardening listed in section 8. The app is fully offline and
single-user.

*Do not rewrite it in another framework.* Wrap the existing file unless the
owner says otherwise.
2. Recommended approach

   1. *Capacitor* is the recommended wrapper. Place the HTML at
   www/index.html. Capacitor serves it from a stable origin, so storage is
   not lost between launches.
   2. Acceptable alternative: a native Android WebView that loads the file
   through WebViewAssetLoader (an https://appassets.androidplatform.net/...
   origin). Avoid loading from file://, because storage and origin
   behaviour are less reliable.
   3. Do not request the INTERNET permission. The app has no network
   features. The only external-looking strings are none: fonts are the syst=
em
   stack.
   4. If using a raw WebView, set domStorageEnabled =3D true and make sure
   algorithmic darkening / force-dark is *off*. The page implements its own
   dark theme and will look wrong if the system also inverts it.
   5. Set the app name, icon (a notebook motif works, the web favicon is
   =F0=9F=93=93), portrait orientation preferred (landscape should still wo=
rk) and a
   splash screen using the app background colours below.

3. Screens and features

The app has three tabs, in this order: *Today, Goals, Trends*.
Today

   - Date header with previous and next day buttons. Any day can be viewed
   and edited, including past days and future days.
   - *Habits* grouped by category and coloured by category. Tapping a habit
   toggles it done for the viewed date. A progress bar and done/active =C2=
=B7 %
   label sit above the list.
   - Habits with a weekly target below 7 show a line such as 2/3 this week,
   with a =E2=9C=93 once met. Weeks run *Monday to Sunday*.
   - Paused habits are hidden here, with a =E2=8F=B8 N paused (resume in Ed=
it) note.
   - *=E2=9C=8E Edit* button toggles an edit mode (details in section 5).
   - *Mood* selector of five emoji (=F0=9F=98=9E =F0=9F=98=95 =F0=9F=98=90 =
=F0=9F=99=82 =F0=9F=98=84, stored as 1 to 5).
   Tapping the selected mood clears it.
   - *Weight (kg)* numeric input with a note that the goal is 60.
   - *Journal note* textarea, saved on every keystroke.

Goals

   - Counters with =E2=88=92 and + buttons and a progress bar, split into *=
This
   month* and *This year*.
   - Monthly goals reset automatically because progress is keyed by
   calendar month. Yearly goals are keyed by calendar year.
   - *=E2=9C=8E Edit* lets the user rename goals, change targets, switch mo=
nthly or
   yearly, delete, and add new goals.
   - Each tap changes the counter by the goal's step. The step is derived
   from the target: target >=3D 100 ? round(target / 10) : 1. For example a
   target of 10000 uses steps of 1000.

Trends

   - Range selector: *Week* (7 days) or *Month* (30 days), ending today.
   - Three stat cards: overall completion %, days logged, average mood.
   - *Habit grid*: one row per active habit, one cell per day, coloured by
   category when done. Columns after the grid show completion % and a strea=
k.
   A mood row sits at the bottom. The grid scrolls horizontally on narrow
   screens.
   - *By area*: a progress bar per category.
   - *Weight chart*: an SVG line chart of the last 60 weigh-ins with a
   dashed line at 60 kg. It needs at least two weigh-ins.

4. Data model (must be preserved)

All data is one JSON object stored in localStorage under the key *gj*.

{
  d: { "YYYY-MM-DD": { h: [habitId, ...], n: "note text", m: 0-5, w: "68.5"=
 } },
  g: { "YYYY-MM:goalId": number, "YYYY:goalId": number },
  H: [ { id, c: categoryKey, t: "label", w?: 1-7, p?: true } ],
  G: [ [ id, "label", target, "m" | "y", step ] ]
}


   - Dates are *local-time* ISO strings, not UTC.
   - H[].w is the weekly target. If missing it means 7 (daily). H[].p means
   paused.
   - Weight w is stored as a string. Day entries are created lazily on
   first write.
   - Habit and goal ids are random strings for user-created items (h or g
   plus a base-36 timestamp) and short fixed strings for the defaults.
   - Deleting a habit or goal removes it from H or G only. Historical
   check-ins and counters stay in d and g (orphaned but harmless).
   - If H or G is absent on load, the defaults in section 6 are copied in.
   Keep this migration behaviour.

5. Business logic to preserve

   - *Editing habits:* rename (saves live), change category, set frequency
   (daily or 6=C3=97/week down to 1=C3=97/week), pause or resume, delete, a=
dd new.
   Delete is a two-step confirm (=E2=9C=95 then "Sure?"). The app deliberat=
ely avoids
   alert, confirm and prompt.
   - *Active habits* are those not paused. All progress and trend maths use
   active habits only.
   - *Weekly count* for a habit is the number of days ticked in the Monday
   to Sunday week containing a given date.
   - *Daily streak:* consecutive days ending today (or yesterday if today
   is not yet ticked).
   - *Weekly streak* (shown as e.g. 4w for habits with a weekly target
   below 7): consecutive Monday to Sunday weeks meeting the target, ending
   with the current week if met, otherwise the previous week.
   - *Trends completion:* per habit, min(daysDone, weeklyTarget =C3=97 rang=
e / 7)
   divided by weeklyTarget =C3=97 range / 7, capped at 100%. Area and overa=
ll
   figures sum these values across habits.
   - *Today progress* is ticked-today divided by the number of active
   habits.
   - Past months' goal counters are kept in storage but there is currently
   no screen to view them.

6. Default content (first run)

*Categories and colours* (key, label, colour): health Health #9fcdea; caree=
r
Career #f0b6bd; fin Finance #bfe0a8; social Social #cfc3f2; personal
Personal #e6cfa8; env Environment #e3b3ee; hobby Hobbies #f6dc7c.

*Default habits* (id, category, label):

   - cal health, Tracked calories
   - ex health, Exercise (run / ride / workout)
   - cnt career, Content, CPD or seminar work
   - trk fin, Tracked spending
   - ns fin, No-spend day
   - soc social, Connected with family or friends
   - rd personal, Read
   - sk personal, Skin routine
   - tidy env, Cleaning schedule / tidy
   - pl env, Plants & gardening
   - hob hobby, Hobby time (MTB, moto, art)

*Default goals* (id, label, target, period, step):

   - Monthly: reel Reels 2; web Webinars 2; pod Podcast episodes 4; own
   Owner questions post 1; pole Pole work post 1; sav Saved (target 10K)
   10000, step 1000
   - Yearly: bk Books read 6; xc XC races 6; end Enduros 3; car Car prints
   made 5; trail 3 day trail ride 1; sem Polework seminar 1; meet Yearly
   meetups 1

These came from the owner's own mind map and are all editable inside the
app.
7. Design and theming

   - Single column, max-width: 760px, centred, system font stack, rounded
   cards, pastel category colours with dark text for contrast.
   - Theme tokens are CSS variables on :root. Light: background #faf8f4,
   card #ffffff, text #2a2f36, muted #6b7280, border #e5e1d8, accent #6d5bd=
0.
   Dark: background #1b1d22, card #25282f, text #eceae4, muted #9aa0aa,
   border #363a43, accent #a99bf5.
   - Dark mode follows prefers-color-scheme. A data-theme attribute can
   force light or dark.
   - The viewport uses viewport-fit=3Dcover and the root applies
   env(safe-area-inset-top/bottom) padding. In the Android shell, make the
   status and navigation bars match the page background and keep this paddi=
ng
   working (edge-to-edge).
   - Tab bar and buttons should keep touch targets of roughly 44 px or more=
.

8. Required Android hardening and known issues

These are known gaps in the web version. Please address them, most
important first.

   1. *Storage durability.* localStorage in a WebView can be wiped by the
   OS or by clearing app data. Preferably mirror the gj JSON into durable
   storage (Capacitor Preferences or SQLite) and restore it if localStorage
   is empty on launch. Enable Android Auto Backup for the app so data survi=
ves
   reinstalls and device changes.
   2. *Export and import.* Add a Settings control to export the full gj
   JSON to a file (share sheet or save dialog) and import it back with
   validation. The web version has neither, and this is the owner's only ro=
ute
   to move data between devices. It also protects against data loss.
   3. *Stale "today".* today is computed once when the page loads. If the
   app stays in the background past midnight it will show the wrong date.
   Recompute on resume (visibilitychange or the app resume event) and
   redraw.
   4. *Unescaped goal labels.* Goal names are rendered into HTML without
   escaping on the Goals tab. Habit names are escaped. Apply the same esc()
   helper to goal labels.
   5. *Back button.* Map Android back to sensible behaviour: leave edit
   mode first, then return to the Today tab, then exit.
   6. *Keyboard handling.* Make sure the journal textarea and weight field
   scroll into view when the keyboard opens.
   7. *Accessibility.* Habit rows and tabs are clickable divs and buttons
   without ARIA roles. Add labels and roles where cheap, and respect system
   font scaling.

9. Optional enhancements (only if the owner asks)

   - Daily reminder notification (local notification at a user-set time).
   - A view of past months' goal progress.
   - Per-habit notes or a weekly review prompt.
   - Home screen widget showing today's habit progress.
   - Cloud sync. This is a large change and is out of scope by default.

10. Important note on existing data

The owner has been using the HTML as a hosted web page. Browser storage
there is separate from the Android app, so *existing entries will not
appear automatically* in the new app. If the owner wants to keep their
history, build the export and import feature (section 8, item 2) into the
web version first, export, then import into the app. If they are only
starting out, this may not matter.
11. Technical notes on the code

   - All state lives in one object S. Functions are global and wired
   through inline onclick and oninput attributes. This works as is. Do not
   modernise unless asked.
   - The UI is re-rendered by replacing the contents of #v with generated
   HTML. Text inputs for renaming save on input without a re-render so the
   keyboard keeps focus. Selects, pause and delete re-render.
   - The journal textarea value is set from state after each render, not
   interpolated into HTML.
   - There are no external requests, analytics or third-party scripts.
   - All storage reads and writes are wrapped in try/catch. If storage
   fails the app still runs, but nothing persists. In the Android build,
   surface a visible warning in that case.

12. Acceptance checklist

   - App installs, launches offline and shows the Today tab with the
   default habits.
   - Ticking habits, choosing a mood, entering weight and writing a note
   all persist after force-closing and reopening the app.
   - Adding, renaming, pausing, changing frequency and deleting habits and
   goals work and persist.
   - Weekly-target habits show correct x/y this week counts across a Sunday
   to Monday boundary.
   - Trends render for both the Week and Month ranges, including the weight
   chart once two weights are logged.
   - Goal counters change by the correct step and reset when the month or
   year changes.
   - Light and dark themes both look correct with no double inversion, and
   the layout respects the status bar, navigation bar and display cutouts.
   - Rotating the device keeps all entered data and the current tab.
   - Export then import round-trips the data exactly.
   - The date updates correctly after the app has been in the background
   overnight.

Source file: goals-journal.html (single file, roughly 20 KB). Treat it as
the source of truth for behaviour.