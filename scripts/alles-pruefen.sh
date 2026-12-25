#!/usr/bin/env bash
# Alle Prüfungen der CI lokal, vor dem Melden einer Änderung: ./gradlew build (bauen, alle Tests) und ob die
# Actions per Commit-SHA eingebunden sind. Zeigt am Ende eine Übersicht mit den fehlgeschlagenen Tests; die
# vollständige Ausgabe liegt in build/pruefen/build.log.
#
# Aufruf: scripts/alles-pruefen.sh [-- <gradle-argumente>]
#   -- <gradle-argumente>   zusätzlich an ./gradlew build, z. B. -- --rerun-tasks
#
# Setzt JAVA_HOME (~/.jdks/graalvm-jdk-25, unter macOS /usr/libexec/java_home -v 25), wenn es fehlt. Läuft auch
# mit der Bash 3.2 von macOS.
set -uo pipefail

ORDNER=$(cd "$(dirname "$0")/.." && pwd)
LOGS="$ORDNER/build/pruefen"
GRADLE=()

while [ $# -gt 0 ]; do
  case "$1" in
    --)
      shift
      GRADLE=("$@")
      break
      ;;
    -h | --help)
      sed -n '2,10p' "$0" | sed 's/^# \{0,1\}//'
      exit 0
      ;;
    *)
      echo "Unbekanntes Argument: $1 (Gradle-Argumente nach --)" >&2
      exit 2
      ;;
  esac
  shift
done

cd "$ORDNER" || exit 2

if [ -z "${JAVA_HOME:-}" ] && [ -d "$HOME/.jdks/graalvm-jdk-25" ]; then
  export JAVA_HOME="$HOME/.jdks/graalvm-jdk-25"
fi
if [ -z "${JAVA_HOME:-}" ] && [ -x /usr/libexec/java_home ] && /usr/libexec/java_home -v 25 >/dev/null 2>&1; then
  JAVA_HOME=$(/usr/libexec/java_home -v 25)
  export JAVA_HOME
fi
if [ -z "${JAVA_HOME:-}" ] && ! command -v java >/dev/null; then
  echo 'Kein JDK: JAVA_HOME setzen (JDK 25).' >&2
  exit 2
fi

rm -rf "$LOGS" build/test-results
mkdir -p "$LOGS"
NAMEN=()
ERGEBNISSE=()
ZUSAMMENFASSUNGEN=()
FEHLER=0

ergebnis() {
  NAMEN+=("$1")
  ERGEBNISSE+=("$2")
  ZUSAMMENFASSUNGEN+=("$3")
  if [[ "$2" == FEHLER* ]]; then FEHLER=1; fi
}

# Wie der Schritt „Actions per Commit-SHA“ in .github/workflows/build.yml.
printf '▶ %-8s %s\n' actions 'per Commit-SHA mit Versionskommentar'
falsch=$(grep -rnE '^\s*-?\s*uses:' .github | grep -vE 'uses: \./' \
  | grep -vE 'uses: [^@ ]+@[0-9a-f]{40} # v[0-9]+(\.[0-9]+)*$' || true)
if [ -z "$falsch" ]; then
  ergebnis actions ok 'alle per Commit-SHA'
else
  ergebnis actions FEHLER "$(echo "$falsch" | cut -d: -f1,2 | paste -sd ' ' -)"
fi

printf '▶ %-8s %s\n' build "./gradlew build ${GRADLE[*]:-}"
beginn=$SECONDS
# ${GRADLE[@]+…}: Ein leeres Array gilt in Bash 3.2 (macOS) unter set -u als ungesetzt.
./gradlew build --console=plain ${GRADLE[@]+"${GRADLE[@]}"} >"$LOGS/build.log" 2>&1
status=$?
dauer=$((SECONDS - beginn))
if [ $status -eq 0 ]; then
  ergebnis build "ok (${dauer}s)" "$(grep -m1 -E '^BUILD SUCCESSFUL' "$LOGS/build.log")"
else
  grund=$(grep -A1 -m1 '^\* What went wrong:' "$LOGS/build.log" | tail -1 | cut -c1-120)
  ergebnis build "FEHLER (${dauer}s)" "${grund:-siehe Log}"
fi

echo
printf '%-8s %-14s %s\n' 'Schritt' 'Ergebnis' 'Zusammenfassung'
for i in "${!NAMEN[@]}"; do
  printf '%-8s %-14s %s\n' "${NAMEN[$i]}" "${ERGEBNISSE[$i]}" "${ZUSAMMENFASSUNGEN[$i]}"
done

# Tests insgesamt und die fehlgeschlagenen mit der ersten Zeile ihrer Meldung, aus den JUnit-Berichten.
python3 -I - "$ORDNER/build/test-results" <<'ENDE_PYTHON'
import glob, os, sys, xml.etree.ElementTree as ET
anzahl = 0
zeilen = []
for datei in sorted(glob.glob(os.path.join(sys.argv[1], "**", "TEST-*.xml"), recursive=True)):
    for fall in ET.parse(datei).getroot().iter("testcase"):
        anzahl += 1
        for art in ("failure", "error"):
            for fehler in fall.findall(art):
                meldung = " ".join((fehler.get("message") or fehler.get("type") or art).split())
                klasse = fall.get("classname", "").rsplit(".", 1)[-1]
                zeilen.append(f"  {klasse}#{fall.get('name')}: {meldung[:150]}")
if anzahl:
    print(f"\nTests: {anzahl}, fehlgeschlagen: {len(zeilen)}")
if zeilen:
    print("\n".join(zeilen))
ENDE_PYTHON

echo "Log: $LOGS/build.log"
exit $FEHLER
