# Changelog

What changed in each release. `scripts/release.sh --publish` adds a section here and puts the same notes in the GitHub release, which the app's Settings > Changelog shows.

## 1.0.34 (2026-12-29)

- Add a Create a program button to the Workout tab (#46)

## 1.0.33 (2026-12-29)

- Put the Add exercises button back to its earlier size (#45)

## 1.0.32 (2026-12-29)

- Fade the reorder list with the theme's springs (#44)
- Use the larger Material 3 Expressive floating buttons (#43)
- Update Compose Material 3 to 1.5.0 (#42)
- Morph every button's shape while it is pressed (#41)
- Use Material 3 Expressive menus (#40)

## 1.0.31 (2026-12-29)

The numbers and labels on a past workout's summary card and the Profile card are readable in light and dark mode. No more pop-up after each cloud sync that worked; you are still told when one fails.

## 1.0.30 (2026-12-29)

Wear OS: the watch measures your heart rate during a workout, shows it beside the time, and the phone saves the lowest, average and highest with the workout. The watch asks for permission once. Update the watch app from Settings > About > Watch app.

## 1.0.29 (2026-12-29)

Wear OS: update the watch app from the phone. Settings > About > Watch app sends the new version to the watch, which installs it; allow Stronger to install apps on the watch the first time. A watch on 1.0.28 or older needs this version installed over adb once.

## 1.0.28 (2026-12-29)

Wear OS: start a workout from the watch (the program's next day, a template or an empty workout), and pause, finish or cancel it there, with a summary afterwards. Install stronger-wear-X.Y.Z.apk on the watch to get it.

## 1.0.27 (2026-12-29)

Wear OS: each release now includes the watch app (stronger-wear-X.Y.Z.apk), signed to work with this app. Install it on a Wear OS 6 or newer watch over adb; it shows the next set, lets you change weight and reps, tick sets and run the rest timer from your wrist.

## 1.0.26 (2026-12-29)

Wear OS: the phone can now show the live workout on a watch and take its taps for finishing sets and the rest timer. The watch app itself is not in this release yet.

## 1.0.25 (2026-12-28)

New app icon: a weight plate inside a violet progress ring, with a themed version for Android's themed icons.

## 1.0.24 (2026-12-28)

- Make sheets, dialogs and menus stand out from the page in dark mode (#31)
- Show a heat map of the muscles worked on a past workout's page (#30)
- Slide the page off to the right when swiping back (#29)
- Change, add and delete templates in the web app (#28)
- Stop the pause test racing the rest that a ticked set starts (#21)
- Fix, add and delete past workouts in the web app (#27)

## 1.0.23 (2026-12-28)

- Swipe left and right between the Workout, History, Exercises and Profile tabs. Tapping a tab slides to it
- The Settings button is in the app bar of all four tabs, not just Profile

## 1.0.22 (2026-12-28)

- Going back from a page, by the back button or the back gesture, shrinks it into a card and then slides it off to the right, following your finger. Pages arrive from the right to match

## 1.0.21 (2026-12-28)

- Every exercise's page shows the muscles it works on a front and back body map, with main muscles in a stronger shade than the ones that help. It works offline, and for your own exercises it's a guess from the name and body part
- Replacing an exercise in a workout started from a program or template asks whether it's just for this session or every time you do that workout

## 1.0.20 (2026-12-27)

- Removed the bar at the bottom of an exercise's page: sets are entered and ticked on their rows, and the page has its full height back

## 1.0.19 (2026-12-27)

- Live workout: each exercise is its own page, so swipe left and right between exercises. An Overview page lists them all
- Ticking a set moves on by itself: to the next exercise when all sets are done, or to the next exercise of a superset after each set (Settings can turn this off)
- In a superset, rest starts only once the round's sets are all done
- Each exercise's page shows its last sessions underneath, newest first
- A bar at the bottom enters and completes the next set, with steppers for weight and reps and a Comment button
- The rest timer shows as a pill in the app bar, floats over other apps when Stronger is minimized, and buzzes at 3, 2 and 1 seconds before the rest ends

## 1.0.18 (2026-12-27)

- Programs: build a program of weeks and days, with one of your templates on each day
- Keep several programs and pick the one you're doing. The Workout tab shows it with the workout that's next up
- Finishing a workout moves the program on to the next day, and after the last week it starts again
- Tap the program's name on the Workout tab to see every week and start any day
- Your templates are still there, one tap away, and can be started on their own

## 1.0.17 (2026-12-27)

- Cards stand out from the background in dark mode
- Cardio can be logged in miles: pick km or mi under Settings > Distance unit

## 1.0.16 (2026-12-27)

- The tab toolbar is centered on Workout, History and Profile

## 1.0.15 (2026-12-27)

- The tabs now sit in a floating toolbar, with a soft blur behind it
- The tabs are in a new order: Workout, History, Exercises, Profile
- First release as `com.dejiapps.stronger`. It installs as a new app next to an older Stronger: to bring your data over, save a backup in the old app (Settings) and restore it here
- Updates and the changelog now come from this repository's releases
- The About link opens this repository
- Cloud sync can be set up in your own Cloudflare account

## 1.0.14 (2026-12-26)

- Totals and weights no longer lose their zeros: 1,200 kg could show as "12"
- Moving to a new phone keeps your steps, sleep and heart-rate history, and backups now include it
- Editing a past workout can't duplicate its sets any more, and discarding the edit brings back sticky notes too
- An exercise you add during a workout starts with as many sets as last time
- After a rest-paused set, the next workout suggests the reps you did before the pause, so it can't log a false record
- "Do it again" starts fresh, without the old workout's goals and one-time notes
- Dragging an exercise within a superset keeps it together
- "Still training?" comes on time while the phone is locked
- Workouts that didn't reach Health Connect are sent the next time you open the app
- A run recorded by two apps counts once, and mixed cardio is no longer sent as strength training
- Cloud sync: sending everything again can't leave workouts out, and big histories sync faster
- Many small fixes: long lists in pop-ups scroll, half-filled forms survive turning the phone, and better screen reader support

## 1.0.13 (2026-12-24)

- Dark mode is properly dark again: the full-screen set timer no longer turns pale pink
- Cards, badges and buttons that came out too light in dark mode, depending on your wallpaper, are darker too
- On the full-screen timer in dark mode, the "last time" mark stays visible after you pass it

## 1.0.12 (2026-12-25)

- Set timer: open it full screen for a big clock inside a ring that fills towards your goal
- Finishing a workout spread evenly over six or more body parts no longer crashes
- Connecting to cloud sync warns you before replacing a cloud copy that has more workouts than this phone
- Weight and body fat from your scale are no longer lost after restoring a backup on a new phone
- Sleep recorded by two apps on the same night counts once
- Unsaved changes to a template or past workout come back if Android closes the app
- "Sync now" works straight away after a failed sync
- Replacing an exercise no longer keeps the old one's goals
- Templates added by Claude no longer show up empty
- Better exercise guesses, screen reader support, and many small fixes

## 1.0.11 (2026-12-24)

- Count plates on machines with no weights written on them. Choose "Count plates" in the exercise's menu, name the machine once, then log "7 plates × 10". Records, targets and progress are kept per machine, apart from your sets in kg.
- When you find out what a plate weighs, enter it: every set done on that machine, past ones too, shows its kg and counts towards your volume.
- Cloud sync: update your server too (`npm run deploy` in `cloud/`). Until then, sync stops at the first machine you add, and nothing is lost.

## 1.0.10 (2026-12-24)

- Pause and resume a workout. The time you're paused doesn't count towards its duration.
- Music comes back up after every timer sound.

## 1.0.9 (2026-12-24)

- While you reorder an exercise, only the names show, so the whole workout fits on the screen (#12)
- The app looks for a new version once a day and offers it with its changelog, never during a workout (#12)

## 1.0.8 (2026-12-22)

- Drag exercises to reorder them, across sections (#9)
- Trophies stay right when a cloud edit arrives and the next upload fails (#11)
- Swiping up or down from a line chart scrolls the page (#11)

## 1.0.7 (2026-12-13)

- Template sections (#7)
- README: link the product video (#6)

## 1.0.6 (2026-12-12)

- Settings: About Stronger slides up as a bottom sheet (#5)

## 1.0.5 (2026-12-12)

- Settings: About, changelog, update check and version label (#4)

## 1.0.4 (2026-12-12)

- Two-way cloud sync, so Claude can edit workout data (#3)

## 1.0.3 (2026-12-12)

- Auto-detect muscle balance, lift timing, workout names and exercise details (#2)

## 1.0.2 (2026-12-12)

- Add screenshot reporting note to CLAUDE.md
- Add progressions: easier-to-harder steps per exercise (#1)
- Make the emulator hook parse commands like a shell

## 1.0.1 (2026-12-08)

In-app toasts: a message slides up when a cloud sync finishes.

## 1.0.0 (2026-11-10)

First public release.
