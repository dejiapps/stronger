#!/usr/bin/env bash
# Saves a PNG of a screen of the watch app (wear/), on a made-up workout, with no watch or emulator.
# Look at the PNG with the Read tool.
#
#   scripts/watch-screenshot.sh [SCREEN] [--tap TEXT]... [--large] [--lbs] [--out FILE]
#
#   SCREEN      set (default: the next set, ready to tick), none (no workout running, from a phone too old
#               to start one), start (what can be started), start-empty (the same with no templates), rest,
#               reps (a bodyweight set), timed (a timed set), timing (the phone's stopwatch running), done
#               (every set ticked, from a phone too old to finish), sets (the same as set: add --tap
#               "Set 3 of 4" for the list of sets), finish (every set ticked: the page for finishing; add
#               --tap Finish or --tap Cancel for what it asks), finish-early (the same with sets left),
#               suspect (a set the phone would query: add --tap Finish), summary (the workout just saved),
#               unreachable (taps fail: add --tap Done), updating (the watch app installing its own update,
#               sent by the phone), update-allow (it needs leave to install), update-confirm (Android asks
#               first), update-failed (a file it refused)
#               heart (the next set with the heart rate being measured), rest-heart (the same while
#               resting), heart-ask (the question before measuring for the first time)
#   --tap TEXT  then tap what has this text; repeat to go on.
#   --large     a 225 dp round screen instead of the smallest, 192 dp.
#   --lbs       weights in pounds.
#   --out FILE  default: build/screenshots/watch-SCREEN.png
set -euo pipefail
start=$PWD
cd "$(dirname "$(realpath "$0")")/.."

screen=set size=small unit=kg out="" taps=()
while (($#)); do
  case "$1" in
    --tap) taps+=("${2:?--tap needs a text}"); shift ;;
    --large) size=large ;;
    --lbs) unit=lbs ;;
    --out) out=${2:?--out needs a file}; case "$out" in /*) ;; *) out=$start/$out ;; esac; shift ;;
    -h|--help) sed -n '2,/^set -/{/^set -/!p;}' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    -*) echo "unknown option: $1" >&2; exit 2 ;;
    *) screen=$1 ;;
  esac
  shift
done
out=${out:-$PWD/build/screenshots/watch-$screen.png}
mkdir -p "$(dirname "$out")"
rm -f "$out"

[ -d /usr/lib/jvm/java-21-openjdk ] && export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}
SHOT_TAPS=$(printf '%s\n' ${taps[@]+"${taps[@]}"})
export SHOT_TAPS SHOT_OUT=$out SHOT_SCREEN=$screen SHOT_SIZE=$size SHOT_UNIT=$unit
if ! log=$(scripts/gradle.sh :wear:testDebugUnitTest --tests '*.WatchScreenshot' --rerun -q 2>&1) || [ ! -s "$out" ]; then
  report=$(ls wear/build/test-results/testDebugUnitTest/*WatchScreenshot.xml 2>/dev/null || true)
  { [ -n "$report" ] && grep -o -m1 '<failure message="[^"]*' "$report" 2>/dev/null | sed 's/^<failure message="//; s/&quot;/"/g' | cut -c1-600; } || printf '%s\n' "$log" | grep -v '^w: ' | tail -30
  echo "error: no screenshot saved" >&2
  exit 1
fi
echo "$out"
