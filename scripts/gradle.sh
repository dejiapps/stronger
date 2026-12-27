#!/usr/bin/env bash
# Runs ./gradlew for the other scripts here, one build at a time on this machine, whichever app it's for.
#
#   scripts/gradle.sh TASK... [GRADLE OPTION]...
set -euo pipefail
cd "$(dirname "$0")/.."
lock=$HOME/.cache/phantom-android-gradle.lock
mkdir -p "$(dirname "$lock")"
if command -v flock >/dev/null 2>&1; then
  exec flock "$lock" ./gradlew "$@" --no-daemon
fi
# macOS has no flock: perl takes the same kind of lock and then becomes Gradle. $^F keeps the lock's
# file open across exec, which is what holds the lock until the build ends.
exec perl -e '$^F = 255; open(my $f, ">>", shift) or die "lock: $!\n"; flock($f, 2) or die "lock: $!\n"; exec { $ARGV[0] } @ARGV or die "$ARGV[0]: $!\n"' "$lock" ./gradlew "$@" --no-daemon
