#!/usr/bin/env bash
# Saves a PNG of a screen of the app, on made-up workouts, with no phone or emulator. Works in cloud
# sessions too. Look at the PNG with the Read tool.
#
#   scripts/screenshot.sh [SCREEN] [--tap LABEL]... [--show TEXT] [--hold TEXT [--drag DP] [--swipe DP]] [--arrive MS] [--back MS | --back-swipe PERCENT] [--update] [--watch STATE] [--sync HOW] [--heart] [--program] [--dark [--palette NAME]] [--out FILE]
#
#   SCREEN       workout (default), history, profile, exercises, body, settings
#   --tap LABEL  then tap what has this text or description; repeat to go deeper. A label that isn't
#                there fails with the list of what is.
#   --show TEXT  then scroll down until this text is on screen.
#   --hold TEXT  then press and hold this text, and take the picture with the finger still down.
#   --drag DP    with --hold: move the finger this far down first (negative: up).
#   --swipe DP   with --hold: move the finger this far right first (negative: left).
#   --arrive MS  take the picture this many milliseconds after the last tap, with its screen still arriving.
#   --back MS    then go back, and take the picture this many milliseconds into the animation.
#   --back-swipe PERCENT  then start the back gesture, and take the picture with the finger held this far across.
#   --update     as if a newer version were out, so the update prompt shows.
#   --watch S    as if a watch were paired, for the "Watch app" row in settings: old (a watch app too old to
#                update from the phone), behind (one this phone can update), sending (its update on the way),
#                current (up to date).
#   --sync HOW   as if a cloud sync had just ended: done (3 changes sent, which says nothing) or failed (no connection).
#   --heart      with the heart rate the watch measured saved with the newest workout (history, then --tap its name).
#   --program    with a current program of four weeks of Upper, Lower and Cardio, part-way through week 2.
#   --dark       dark mode, in the colours a current Pixel makes from a purple wallpaper.
#   --palette N  with --dark: another wallpaper's colours, vibrantCyan or expressiveGreen (PhonePalettes.kt).
#   --out FILE   default: build/screenshots/SCREEN.png
set -euo pipefail
start=$PWD
cd "$(dirname "$(realpath "$0")")/.."

screen=workout dark=0 out="" hold="" drag="" swipe="" back="" backswipe="" arrive="" update=0 heart=0 watch="" sync="" show="" program=0 palette="" taps=()
while (($#)); do
  case "$1" in
    --tap) taps+=("${2:?--tap needs a label}"); shift ;;
    --hold) hold=${2:?--hold needs a text}; shift ;;
    --drag) drag=${2:?--drag needs a distance}; shift ;;
    --swipe) swipe=${2:?--swipe needs a distance}; shift ;;
    --back) back=${2:?--back needs a time}; shift ;;
    --back-swipe) backswipe=${2:?--back-swipe needs a percentage}; shift ;;
    --arrive) arrive=${2:?--arrive needs a time}; shift ;;
    --out) out=${2:?--out needs a file}; case "$out" in /*) ;; *) out=$start/$out ;; esac; shift ;;
    --dark) dark=1 ;;
    --palette) palette=${2:?--palette needs a name}; shift ;;
    --show) show=${2:?--show needs a text}; shift ;;
    --update) update=1 ;;
    --heart) heart=1 ;;
    --watch) watch=${2:?--watch needs a state}; shift ;;
    --sync) sync=${2:?--sync needs done or failed}; shift ;;
    --program) program=1 ;;
    -h|--help) sed -n '2,/^set -/{/^set -/!p;}' "$0" | sed 's/^# \{0,1\}//'; exit 0 ;;
    -*) echo "unknown option: $1" >&2; exit 2 ;;
    *) screen=$1 ;;
  esac
  shift
done
case "$screen" in
  workout) path=() ;;
  history) path=(History) ;;
  profile) path=(Profile) ;;
  exercises) path=(Exercises) ;;
  body) path=(Profile Body) ;;
  settings) path=(Profile Settings) ;;
  *) echo "unknown screen: $screen (see --help)" >&2; exit 2 ;;
esac
out=${out:-$PWD/build/screenshots/$screen.png}
mkdir -p "$(dirname "$out")"
rm -f "$out"

[ -d /usr/lib/jvm/java-21-openjdk ] && export JAVA_HOME=${JAVA_HOME:-/usr/lib/jvm/java-21-openjdk}
SHOT_TAPS=$(printf '%s\n' ${path[@]+"${path[@]}"} ${taps[@]+"${taps[@]}"})
export SHOT_TAPS SHOT_OUT=$out SHOT_DARK=$dark SHOT_PALETTE=$palette SHOT_HOLD=$hold SHOT_DRAG=$drag SHOT_SWIPE=$swipe SHOT_BACK=$back SHOT_BACK_SWIPE=$backswipe SHOT_ARRIVE=$arrive SHOT_UPDATE=$update SHOT_WATCH=$watch SHOT_SYNC=$sync SHOT_HEART=$heart SHOT_SHOW=$show SHOT_PROGRAM=$program
if ! log=$(scripts/gradle.sh :app:testDebugUnitTest --tests '*.Screenshot' --rerun -q 2>&1) || [ ! -s "$out" ]; then
  report=$(ls app/build/test-results/testDebugUnitTest/*Screenshot.xml 2>/dev/null || true)
  { [ -n "$report" ] && grep -o -m1 '<failure message="[^"]*' "$report" 2>/dev/null | sed 's/^<failure message="//; s/&quot;/"/g' | cut -c1-600; } || printf '%s\n' "$log" | grep -v '^w: ' | tail -30
  echo "error: no screenshot saved" >&2
  exit 1
fi
echo "$out"
