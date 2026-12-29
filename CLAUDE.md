# Stronger

Android workout tracker (Kotlin, Compose, Material 3 Expressive). Features and layout: README.md.

The application ID is `com.dejiapps.stronger` (debug builds: `.debug`, named "Stronger Debug"; e2e builds: `.e2e`). The Kotlin package and namespace stay `app.stronger`. Releases and the in-app updater use `dejiapps/stronger`.

## Build and test

Gradle's flags live in gradle.properties. Don't run an emulator locally (the end-to-end tests run on GitHub's). Test on the user's phone over adb.

```bash
scripts/check.sh            # schema guard, unit tests, debug build
scripts/screenshot.sh --help # a PNG of any screen on made-up data, no phone needed (works in cloud sessions)
scripts/watch-screenshot.sh --help # the same for the watch app's screens
scripts/release.sh --help   # tests, release build, install and launch on the phone; --publish bumps the version, commits, tags, pushes and creates the GitHub release (needs a clean tree, so commit first)
scripts/release.sh --publish --ci # the same release built and tagged on GitHub, by pushing master only: use this in cloud sessions (they can't push tags) and on machines without the signing key
scripts/ship.sh "Title" # ships a finished branch (check, push, PR against `master`, wait about 5 min for GitHub's checks, squash-merge)
```

If `adb devices` shows nothing, ask the user to reconnect. For on-device UI checks, use the `device-tester` agent (Haiku).

## Notes
- After making any changes, respond with a before/after screenshot of the new feature, bug fix, etc. in the app instead of explaining the change you made.
- M3 Expressive APIs come from material3 1.5.0-beta01.
- The live workout is `ActiveWorkout` (mirrored to `files/active_session.json`); templates and history edits use `LocalEditor`. Both implement `SessionStore`, and all edits are pure functions in `SessionOps.kt`.
- Weights are stored in kg; convert only for display/input.
- The watch app (`wear/`) is a remote for the live workout: the phone sends it `watchSnapshot` (plus `watchStarts`, what can be started, and `watchSummary` after a finish) and applies its taps in `ActiveWorkout.handleWatch` (`app/.../watch/`); the words they exchange are in `wearlink/`, which must stay readable by an older app on the other side, back to 1.0.27 (its copy is in `WatchLinkTest`): add fields with defaults, add actions at the end, and only send a new action to a phone that said it takes it. Phone and watch app need the same application id and signing key (README, "Watch app"). A release carries both (`stronger-X.Y.Z.apk`, `stronger-wear-X.Y.Z.apk`); the watch app takes its version from `app/build.gradle.kts`, and the updater must only ever take the phone file (`updateApk`). The watch app updates itself from a file the phone sends (`WatchUpdater` on the phone picks it with `watchApk`; `SelfUpdate.kt` on the watch checks it with `updateRefusal` and installs it): the watch tells the phone its version in `WatchInfo`, which 1.0.28 and older never send. Heart rate is measured on the watch (`HeartRate.kt`: a Health Services exercise in a `health` foreground service, started only with the app on screen and stopped with the workout) and saved in the workout's existing heart rate columns (`Repository.saveWatchHeart`); Health Connect's samples still replace it when there are any.
- Room schema changes need a version bump plus an `AutoMigration` (schemas are exported to `app/schemas`); the phone has real data. MigrationTest checks the migrations; `scripts/schema-guard.sh` catches a rewritten schema file (run it after a build; on CI it also compares with the last release).
- Cloud sync mirrors Room to `cloud/` (Worker + D1). Before adding a column, read the steps (and how to deploy) at the top of `cloud/test/schema.test.ts`.
- End-to-end tests (Maestro, on GitHub's emulators only): `e2e/README.md`. Changing words or steps on screen can break a flow, so update it in the same change. A pull request's whole run is meant to take 5 minutes; "How it stays fast" in that README says what that rests on.
