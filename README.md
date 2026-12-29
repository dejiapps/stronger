# Stronger

A workout tracker for Android in the spirit of Strong, built with Jetpack Compose and Material 3 Expressive so it feels at home on a Pixel: wallpaper colours (Material You), expressive springs and shapes, and Google Sans Flex type.

## Features

**Workout**
- Start an empty workout or one from a template; resume a workout in progress from anywhere, even after the app is killed.
- Weekly goal ring, a 7-day strip and a week streak.
- One reminder, half an hour before you usually train, only on days when skipping would break your weekly goal or week streak.
- "Up next": the template your rotation says comes next is listed first, and the info button beside "Templates" explains how that's worked out. Template cards show how long each usually takes.
- A recap of last month (workouts, time, volume, records, biggest est. 1RM gains, body-weight change) for the first week of each month. Once there are a few months of history it adds when you lift best: after 7h+ sleep or shorter nights, and at which time of day (each workout's strength against each exercise's usual, only when the gap is 3% or more).
- Muscle balance watch: when a body part you train has gone 9+ days without while you did 3+ other workouts, a card says so ("No legs in 11 days") with working sets per body part over the last 4 weeks. Pools draw an exercise for that body part first until you train it.
- An empty workout you didn't rename is saved by what you trained ("Back & Arms", "Upper Body", "Full Body") instead of "Evening Workout".
- Pools: a template that holds a big list of exercises and draws a few each time (you pick how many, the default is saved per pool). The draw goes round body parts and favours exercises you haven't done lately from that pool, in random order. During the workout: reshuffle before your first set, swap any exercise for another from the pool, or draw another. Finishing offers to update the pool with today's sets.
- Programs: a program has weeks, a week has days, and each day is a template (the same template can sit on many days, so editing it changes every one; a day can be given its own copy). Keep several programs and pick the one you're doing: the Workout tab then shows it in the templates' place, with the week you're in and the day that's next up. Tap the program's name there to see every week and start any day. Finishing a day's workout moves the program on to the day after it, whichever day you did, and after the last day of the last week it starts again at week 1. A missed day is never skipped, and workouts started outside the program don't move it. Templates stay a tap away and can still be started on their own.
- Templates: create, edit, duplicate, delete, preview before starting. Save any past workout as a template, or update a template with today's sets when you finish.

**Live workout**
- One exercise per page: swipe left and right between them. Ticking an exercise's last set turns to the next one that still has sets to do, about half a second later (Settings can turn that off). Under each exercise are its last five workouts, newest first, with the note written in each.
- The Overview page, before the first exercise, has the workout's name and notes and every exercise with its sets done: tap one to go to it, hold and drag to reorder, add exercises or cancel the workout.
- Per set: weight × reps, reps only, time, or distance + time, depending on the exercise category. Assisted/weighted bodyweight show −kg/+kg.
- Count plates: for a machine with no weights written on its plates, choose "Count plates" in the exercise's menu, name the machine once, and log "7 plates × 10". Previous sets, records, est. 1RM, targets and plateau checks then go by plates on that machine, apart from your sets in kg and from other machines. If you ever find out what a plate weighs, enter it: every set done there, past ones too, shows its kg and counts towards volume. Until then those sets stay out of volume totals.
- "Previous" column with last time's matching set (warm-ups pair with warm-ups). Tap it to copy; blank fields are filled from it when you tick the set (after a rest-paused set, with the reps before the first pause). An exercise added during a workout starts with as many sets as last time.
- Set types: warm-up, drop set, failure. Swipe a set left to delete it (Undo brings it back).
- Rest timer starts automatically when you complete a set (per-exercise or default rest, off per exercise). While you rest, the app bar shows the time left in a small pill; tap it for ±15 s and skip, which are also on the notification.
- Supersets: ticking a set turns to the superset's next exercise, and rest starts only once the round is done. Exercise notes (one-time for this workout, or sticky so they show every time; past notes appear in the exercise history), reorder, replace, remove. Hold an exercise's name and drag it anywhere, in the live workout's overview, a template or a past workout, including into another section; while you drag, only the names show, so the whole workout fits on the screen.
- Live PR detection: a trophy appears on the set the moment you beat a record. Before you lift, an outlined trophy marks sets whose numbers would set one, and "+1 rep" marks sets one rep short of one.
- Typo check: finishing with a set far beyond your best (225 kg for 22.5, 100 reps for 10) asks whether it's right before it becomes an unbeatable record. Editing or deleting an old workout re-awards trophies on the workouts after it.
- Estimated finish time ("done ~7:40 PM") from your usual pace per set, in the workout header and notification.
- Forgot to finish? After 20 minutes with no set ticked (an hour if none has been) you get a "Still training?" notification, and a workout finished more than 10 minutes after its last set ends one rest after that set. Once every set is ticked, the workout ends at the last one however late you finish, and the Done page says when the duration was cut back.
- Effort: after ticking a working set, a "Reps left?" row asks for reps in reserve (0–4+), with a guess from your best est. 1RM marked "~". Only tapped answers are saved; change them from the set-number menu, or turn the question off in Settings. Easy sets (3+ in reserve) make targets jump twice as far, and effort counts towards plateau detection, so a lift that's getting harder shows up before the numbers drop.
- Rep targets (double progression): give an exercise a rep range and each working set suggests last time's weight with one more rep; once every set reaches the top, the weight goes up (2.5 kg / 5 lb by default, or your own step) and reps reset. Assisted exercises take assistance off instead. Targets replace stale template numbers.
- "Ready to progress" badge: an exercise earns it when every working set meets its goal (the top of the rep range, the reps a template started the set with, or the time a duration set's timer ran to), and keeps it until a session falls short again, which the first heavier or longer one usually does.
- Pause the workout to go and do something else (top bar or notification) and resume later: the time in between doesn't count towards its duration. Ticking a set, or starting a timer, resumes it too.
- Set timer for duration sets: counts up to the time typed into the set (else last time's), with a tick and a short buzz where last time ended. Open it full screen for a clock you can read from the floor, inside a ring that fills towards the goal.
- Floating rest timer (Settings > Timers, off by default; needs "Display over other apps"): while you rest with Stronger minimized, a small circle shows the time left over whatever is on screen. Drag it anywhere, tap it to return to the workout, drag it to the X to dismiss it. When the rest runs out it stays and counts past zero until you return.
- Ongoing notification, promoted to an Android 16 Live Update, with rest progress, "up next", ±15 s, skip and "Complete set". A short vibration at 3, 2 and 1 seconds left, then vibration and sound when rest is over; the sound ducks music instead of pausing it.
- Keeps the screen on while a workout is open (setting).
- Focus metrics: pick per exercise what to watch (volume total/best set/average, top weight, best est. 1RM, total/most/average reps, total/longest/average time, distance), shown as chips beside the exercise in live workouts, workout history and the exercise page, with the % change since last session. Warm-ups don't count. Defaults to volume (reps for bodyweight/assisted, time for timed, distance for cardio).
- Finishing shows a celebration screen with duration, volume, sets and new records.

**Watch** (Wear OS)
- A remote for the workout running on the phone, which stays in your pocket or bag: the watch app shows the exercise you're on and its next set ("Set 3 of 4") with the weight and reps the phone would fill in. Tap a number and change it with − and +, or by turning the crown or bezel, then tap Done. The set is ticked on the phone, so blanks, records and the rest timer behave exactly as they do there.
- While you rest, the watch counts down with −15, +15 and Skip, and buzzes when the rest is over.
- Swipe sideways for the other exercises. Tap "Set 3 of 4" for the list of an exercise's sets, where a ticked set can be unticked and a set added. Timed and cardio sets can be ticked from the watch but only changed on the phone.
- Start a workout from the watch: with none running it lists what the Workout tab would start, the program's next day (or the template that's up next) first, then your templates (the first 20), and "Empty" at the bottom edge for an empty workout. It starts on the phone exactly as it would there, also while Stronger is closed. A pool draws as many exercises as it's set to.
- Finish it from the watch: swipe past the last exercise (the watch turns there by itself once every set is done) for the time so far, the sets done, Pause or Resume, Cancel and Finish. Finish and Cancel ask first, in the phone's words ("3 unfinished sets will be left out"). With nothing ticked there's nothing to finish, and a set that looks like a typo is left for the phone to ask about. Afterwards the watch shows the saved workout's duration, sets, volume and records for ten minutes, or until you tap Done.
- Heart rate: while a workout runs, the watch measures your heart rate and shows it beside the time. The lowest, average and highest are saved with the workout and show on its page in History. The watch asks once whether to measure; say no and nothing else changes. See [Watch app](#watch-app) for when it measures and what it costs the battery.
- Nothing is stored on the watch. See [Watch app](#watch-app) for installing it; after that the phone keeps it up to date.

**Exercises**
- 155 built-in exercises, named like Strong's ("Bench Press (Barbell)"), plus your own custom ones.
- New exercises fill in their body part and category from the name, offline and by fixed rules: the category from obvious words (Cable, Dumbbell, Smith…), the body part from exercises sharing a word ("Cable Fly" → Chest). Correcting a guess teaches it the new word for next time.
- Search, body-part filters, sort by name, frequency or recency, A–Z headers.
- Muscles worked: each exercise's page draws a front and a back body with its main muscles in a strong colour and the helping ones in a lighter shade, named underneath. It works offline. The 155 built-in exercises have their muscles listed; your own borrow from the built-in exercise with the closest name in the same body part, or get what that body part usually works, and say they're a guess. A past workout's page in History has the same bodies as a heat map of the whole workout: each working set counts in full for an exercise's main muscles and as half for the helping ones, and the more a muscle got, the stronger its colour. The body drawings are from [MuscleMap](https://github.com/melihcolpan/MuscleMap) (MIT), by way of its [Compose port](https://github.com/binarybeastt/musclemap).
- Exercise page: progress chart (est. 1RM, max weight, volume; reps or time for other categories), full history, records and a rep-records table.
- Plateau detection: each exercise shows whether it's progressing, stalled (no new best in 3+ sessions) or going backwards, with what to try, plus the rep targets and next session's sets. When several lifts stall at once, the Workout tab suggests a deload week.

**History & profile**
- Month calendar of workout days and month-grouped workout cards with best sets and PR counts.
- Workout detail with every set and its 1RM; edit, delete, "do it again" or save as template.
- Profile: all-time totals, workouts-per-week chart against your goal, recent records, plate calculator.

**Body and health**
- Body weight with a smoothed trend (so daily swings don't mislead) and 7/30/90-day changes, plus body fat and tape measurements (waist, chest, arms, …) in cm or inches.
- Health Connect: finished workouts are written as exercise sessions (strength, calisthenics or the cardio type), body weight and body fat go both ways, and edits and deletes follow. Weight from scales and other apps comes in, including deletions. The profile shows the last week's cardio against 150 minutes (a session two apps recorded counts once), and today's steps, sleep and heart figures against the week before. Tap that card for the health history: pick a metric (sleep, steps, resting heart rate, HRV, heart rate, SpO2, active calories, distance) and 30 days, 90 days or a year for its daily average, change against the period before and a trend chart, then every day below, newest first; tap a day for its full breakdown (with the night's sleep timeline: which stage you were in, hour by hour; tap or drag it for exact times) and other apps' workouts. Steps, resting heart rate, sleep and other apps' workouts are also stored per day (two years back on first connect, then the last two weeks refreshed on each open and every few hours in the background), so they sync to the cloud. Heart rate (daily range and during each workout), SpO2, HRV, active calories, distance and sleep stages come in too, and when several apps write the same data a band's or watch's app (e.g. Gadgetbridge for a Huawei band) is preferred over the phone's estimates (Settings → Preferred source).

**Data**
- Back up everything (including measurements and health history) to a JSON file and restore it on any phone.
- kg or lbs (stored internally as kg), km or miles for cardio (stored as km), default rest, weekly goal, bar weight and available plates.
- Cloud sync: mirror everything to your own Stronger server (a Cloudflare Worker over D1) and browse it in a Material 3 web app (including a Health page for steps, sleep, resting heart rate and other apps' workouts). It syncs by itself a few seconds after any change, on opening the app and every few hours, sending only the rows that changed. Workouts, sets, exercises, progressions, machines, templates, programs and measurements sync both ways: changes made in the cloud (in the web app with the edit token, where past workouts and templates can be changed, added and deleted, or by Claude through the stronger-data skill) come down to the phone, and the newest change of a row wins; see `cloud/`. Connecting a phone with fewer workouts than the cloud asks before replacing the cloud copy.

**About and updates** (Settings → About)
- About Stronger, with a link to this repo on GitHub, and the app's version at the bottom of Settings.
- Changelog: each version's notes from this repo's GitHub releases (saved for offline viewing). `scripts/release.sh --publish` writes them to `CHANGELOG.md` and the release.
- Looks for a new version once a day, when you open it, and offers it with its changelog (never during a workout). "Later" asks again the next day.
- Check for updates: if a newer GitHub release exists, its APK downloads in the background (progress in the row and a notification, so you can keep using the app), is checked to be Stronger, newer and signed with the same key, then handed to Android, which asks you to confirm the install. APKs are only taken from this repo's releases over https.

## Build

Requires JDK 21 and the Android SDK (compileSdk 37). The phone needs Android 13+.

```bash
scripts/check.sh                                   # schema guard, unit tests, debug builds (phone and watch)
./gradlew assembleRelease --no-daemon              # release APK
adb install -r app/build/outputs/apk/release/app-release.apk
```

The app installs as `com.dejiapps.stronger`. A debug build (`./gradlew assembleDebug`) installs next to it as `com.dejiapps.stronger.debug`, named "Stronger Debug"; the Kotlin package is `app.stronger` in both.

Low-memory settings (`--no-daemon`, 2 workers, 1.5 GB heap) are in `gradle.properties`; point Gradle at JDK 21 with `org.gradle.java.home` in `~/.gradle/gradle.properties` if it isn't the default. The release build is signed with the debug key so it installs locally, unless a gitignored `keystore.properties` exists, in which case it uses that release key ([docs/release-signing.md](docs/release-signing.md)).

## Watch app

`wear/` is the Wear OS app (Wear OS 6 and up, built for Wear OS 7; Compose Material 3 for Wear OS). `wearlink/` is the small plain-Kotlin module that both apps share: the workout as the watch sees it and the taps it sends back. The phone publishes the live workout as a data item on the Wearable Data Layer (and two more: what can be started, and the summary of the workout saved last) and the watch answers with messages, both carried by Google Play services while the two are in reach of each other. A message wakes the phone app if it isn't running.

Android only joins a phone app and a watch app that have **the same application id and the same signing key**. So there are two pairs, and they don't mix:

- **The released pair.** Every [release](https://github.com/dejiapps/stronger/releases) has two files with one version number: `stronger-X.Y.Z.apk` for the phone and `stronger-wear-X.Y.Z.apk` for the watch, both signed with the release key. This is the watch app that talks to the Stronger you use every day.
- **The debug pair** (`com.dejiapps.stronger.debug`, "Stronger Debug"), built here and signed with this computer's debug key. It has its own data and sits next to the released pair on both devices.

**The phone updates the watch app.** A phone can't install anything on a watch, so the watch app installs its own update, and the phone only fetches and delivers it. When the watch app is older than the phone app, *Settings → About → Watch app* on the phone offers to update it (the row is only there with a watch connected). A tap downloads `stronger-wear-X.Y.Z.apk` of the phone app's own version from the same GitHub release, held to the same rules as the phone's own update, and streams it to the watch over a Data Layer channel. The watch app checks that the file is this app, newer, and signed with the key it is itself signed with, refuses anything else and tells the phone why, and then installs it over itself. The phone's row follows along and ends with the watch's new version.

- **Once, on the watch:** Android only lets an app install anything after you allow it under *Install unknown apps*. The watch app shows "Allow updates" with a button to that setting, and carries on when you come back. After that an update needs no tap on the watch: Android lets an app that updates itself skip the confirmation (`UPDATE_PACKAGES_WITHOUT_USER_ACTION`). If Android asks anyway, the watch app shows its question.
- **Stronger 1.0.28 and older on the watch can't do this.** They never tell the phone their version, and the phone says so in that row and offers no update. Install a newer watch app once by hand, as below; from then on updates come through the phone.
- A debug phone app can't use a release (another id). It sends `stronger-wear-update.apk` from its own files folder (`Android/data/com.dejiapps.stronger.debug/files/`) if there is one, which is how the path is tried: `adb push` a debug watch build with a higher `versionCode` there.

An older watch app keeps working with a newer phone app in the meantime. The two only offer what the other side can do: a watch app from 1.0.27 goes on logging sets with a newer phone app, and a newer watch app with a phone still on 1.0.27 says to start a workout on the phone and has no page for finishing.

**Heart rate.** With a workout running and the watch app on screen, the watch starts a Health Services exercise in a foreground service (type `health`), which keeps the sensor going with the screen off; Health Services batches the readings while the watch sleeps. It needs Android 16's `READ_HEART_RATE` permission, asked for once after a plain question; a no, there or in Android's own dialog, is final until you allow it in the watch's settings. Things to know:

- Measuring starts when the watch app is **opened** during a workout, not by itself: Android doesn't let a health service start from the background. Open the app once per workout (starting the workout from the watch does it).
- It stops when the workout is finished or cancelled on either side, when another app starts an exercise, and at the latest five hours after it began, so a watch that lost its phone doesn't measure all night. After a watch restart it isn't running; opening the app with the workout still going picks up where it left off.
- The watch keeps only the lowest, the highest and the running mean, and hands them to the phone every half minute and at the end (a data item, so they arrive later if the phone was out of reach). The phone saves them with the workout when it is finished, from the watch or the phone.
- If Health Connect has heart rate samples of its own for the workout (a band's, say), the phone's daily health collection writes those over the watch's figures, as it always has for a workout's heart rate. Without Health Connect data the watch's figures stay.
- A phone app from before this (1.0.29 or older) doesn't ask for heart rate, and the watch then measures nothing.

With the watch on the same Wi-Fi, turn on *Settings → Developer options → Wireless debugging* on it (tap *Settings → System → About → Versions → Build number* seven times to get Developer options) and pair once:

```bash
adb pair 192.168.1.50:41234                        # the address and code under "Pair new device" on the watch
adb connect 192.168.1.50:5555                      # the address on the Wireless debugging screen
```

To install the released watch app by hand, the first time or over an older one:

```bash
gh release download --repo dejiapps/stronger --pattern 'stronger-wear-*.apk'   # or download it from the release's page
adb -s 192.168.1.50:5555 install -r stronger-wear-X.Y.Z.apk
```

`install -r` replaces an older copy; the watch app stores no data, so nothing is lost either way. It is refused (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`) only when the watch already has a `com.dejiapps.stronger` signed with a different key, such as a release build made on a computer without the release key. Then, and only then, remove that copy first with `adb -s 192.168.1.50:5555 uninstall com.dejiapps.stronger`. The debug watch app has another id (`.debug`), so it never gets in the way and needn't be removed.

To build and install the debug pair:

```bash
./gradlew :wear:assembleDebug :app:assembleDebug --no-daemon
adb -s 192.168.1.50:5555 install -r wear/build/outputs/apk/debug/wear-debug.apk
adb -s <phone> install -r app/build/outputs/apk/debug/app-debug.apk
scripts/watch-screenshot.sh --help                 # a PNG of any watch screen on a made-up workout, no watch needed
```

## Layout

```
app/src/main/java/app/stronger/
  data/      Room entities + DAOs, repository, the live workout (ActiveWorkout), pure session edits
             and records (SessionOps), plates per machine (Machines), targets, plateaus and trends (Insights), settings (DataStore), and JSON backup
  health/    HealthSync (Health Connect read/write) and the privacy screen it links to
  service/   WorkoutService: foreground notification / Live Update and rest alerts; RestBubble: the floating rest timer
  ui/        Navigation, theme, formatting, charts and one package per tab
  watch/     What the watch app is shown of the live workout, and what its taps do
wear/        The Wear OS app (see Watch app)
wearlink/    What the phone and the watch say to each other, shared by both
```

## Cloud

`cloud/` is the server: one Cloudflare Worker (`stronger-cloud`) with a D1 database (`stronger`) and the web app as static assets.

```
cloud/
  migrations/  D1 schema: a mirror of the Room tables in snake_case, plus meta (unit, weekly goal, wallpaper colour, timezone)
  worker/      POST /api/sync (phone writes), POST /api/edit and /api/undo (cloud edits), GET /api/changes (cloud edits the phone
               hasn't pulled), GET /api/* (reads; /api/export is every table at once), bearer-token auth;
               POST /mcp, a connector for the Claude apps (docs/claude-connector.md)
  web/         Preact + Vite web app, Material 3 with the phone's wallpaper colour
```

First time, in your own Cloudflare account: follow [docs/cloud-setup.md](docs/cloud-setup.md).

Three secrets: `SYNC_TOKEN` (the phone; reads and writes), `EDIT_TOKEN` (the stronger-data skill, and the web app when you want to change workouts there; reads, plus `/api/edit` and `/api/undo`, never `/api/sync`) and `READ_TOKEN` (the web app and anything else; read-only). Keep all three in `cloud/.secrets`. An optional fourth, `MCP_TOKEN`, lets the Claude apps read and edit through `/mcp` as a custom connector: [docs/claude-connector.md](docs/claude-connector.md).

```bash
cd cloud
npm install
npm run deploy                                    # build, apply migrations, deploy (needs CLOUDFLARE_API_TOKEN and CLOUDFLARE_ACCOUNT_ID, or wrangler login)
gh workflow run deploy-cloud.yml --ref master     # the same on GitHub, from any machine or cloud session
npx wrangler secret put SYNC_TOKEN                # once, and again to rotate
npx wrangler secret put READ_TOKEN
npx wrangler secret put EDIT_TOKEN
npm run dev                                       # web app locally against the deployed API
```

On the phone: Settings → Cloud sync, enter the server address and the sync token. The phone keeps a manifest of what the server holds (`files/cloud_manifest.json`) and diffs against it, so a sync after a workout is a few dozen rows. If the server's row counts ever disagree with the phone, it re-uploads everything.

Two-way sync: every editable row has a change time, on the phone (`sync_stamps`, kept by SQLite triggers) and on the server (`row_versions`). A sync first pulls cloud edits newer than the phone's own change of each row (`/api/changes`, from a saved cursor), then pushes; the server keeps a pushed row unless a newer cloud edit the phone hasn't pulled is waiting for it. Cloud edits are logged in `edit_log` and can be undone. Health Connect tables stay one-way (phone to cloud). A reset upload is refused (409) while cloud edits wait that the phone hasn't pulled, so an old app can't wipe them.

## Fonts

`res/font/gsf_*.ttf` are static instances of [Google Sans Flex](https://github.com/google/fonts/tree/main/ofl/googlesansflex) (OFL), cut with fontTools at roundness 100 (display, headline, title large) and 50 (everything else), weights 400–800, subset to Latin:

```bash
fonttools varLib.instancer GoogleSansFlex.ttf wght=700 ROND=100 opsz=18 wdth=100 slnt=0 --static -o i.ttf
pyftsubset i.ttf --unicodes="U+0020-007E,U+00A0-024F,U+2010-2027,U+2030-205E,U+2190-21FF,U+2212,U+2022,U+20AC" --layout-features='*' --output-file=gsf_r100_w700.ttf
```

Static files are used because Compose didn't apply the variable font's axes on this device.

## Credits

Maintained by [dejiapps](https://github.com/dejiapps). This is a fork of [Stronger](https://github.com/hassanaziz0012/stronger) by [Hassan Aziz](https://hassandev.me), who designed and built the original app; his [video of it](https://stronger.hassandev.me/#watch) shows what it does.
