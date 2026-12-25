#!/usr/bin/env bash
# Veröffentlicht die Version aus gradle.properties: prüft vorher alles, was release.yml verlangt, setzt nach
# Rückfrage den Tag v<version> auf main, verfolgt den Workflow und wartet, bis die Version auf Maven Central liegt.
#
# Aufruf: scripts/release.sh [--trocken] [--ja] [-w <minuten>]
#   --trocken      nur prüfen und zeigen, was rausgeht; kein Tag
#   --ja           ohne Rückfrage taggen; nur, wenn der Betreiber das Release ausdrücklich freigegeben hat
#   -w <minuten>   so lange auf Maven Central warten (Standard 45)
#
# Eine Version auf Maven Central lässt sich nicht zurücknehmen. Die Version hebt vorher ein PR an (README
# „Veröffentlichen“); dieses Skript ändert keine Datei. Läuft auch mit der Bash 3.2 von macOS.
set -euo pipefail

ORDNER=$(cd "$(dirname "$0")/.." && pwd)
trocken=0
ja=0
warten=45

hilfe() {
  sed -n '2,11p' "$0" | sed 's/^# \{0,1\}//'
}

while [ $# -gt 0 ]; do
  case "$1" in
    --trocken) trocken=1 ;;
    --ja) ja=1 ;;
    -w) warten=${2:?-w braucht Minuten}; shift ;;
    -h | --help) hilfe; exit 0 ;;
    *) echo "Unbekanntes Argument: $1" >&2; exit 2 ;;
  esac
  shift
done
[[ "$warten" =~ ^[0-9]+$ ]] || { echo "-w braucht Minuten als Zahl, nicht „${warten}“." >&2; exit 2; }

cd "$ORDNER"
version=$(sed -n 's/^version=//p' gradle.properties)
tag="v$version"
gruppe=$(sed -n 's/^group = "\(.*\)"$/\1/p' build.gradle.kts)
artefakt=$(sed -n 's/^rootProject.name = "\(.*\)"$/\1/p' settings.gradle.kts)-jvm
pom="https://repo1.maven.org/maven2/${gruppe//.//}/$artefakt/$version/$artefakt-$version.pom"
repo=$(gh repo view --json nameWithOwner -q .nameWithOwner)

probleme=()
problem() { probleme+=("$1"); }

echo "Version $version (Tag $tag), $gruppe:$artefakt"

# main, sauber, auf dem Stand von origin
git fetch -q --tags origin
branch=$(git branch --show-current)
[ "$branch" = main ] || problem "Nicht auf main, sondern auf „${branch:-(kein Branch)}“."
[ -z "$(git status --porcelain)" ] || problem 'Das Arbeitsverzeichnis hat Änderungen.'
sha=$(git rev-parse HEAD)
[ "$sha" = "$(git rev-parse origin/main)" ] || problem 'main ist nicht auf dem Stand von origin/main (git pull).'

# Tag noch nicht vergeben, weder lokal noch auf GitHub
if git rev-parse -q --verify "refs/tags/$tag" >/dev/null || [ -n "$(git ls-remote --tags origin "refs/tags/$tag")" ]; then
  problem "Den Tag $tag gibt es schon: Version in gradle.properties per PR anheben."
fi

# Milestone offen, ohne offene Issues und PRs (release.yml prüft die Issues)
milestone=$(gh api "repos/$repo/milestones?state=all&per_page=100" \
  --jq ".[] | select(.title == \"$tag\") | .state")
if [ -z "$milestone" ]; then
  problem "Es gibt keinen Milestone $tag."
elif [ "$milestone" != open ]; then
  problem "Der Milestone $tag ist schon geschlossen."
else
  offen=$(gh issue list --milestone "$tag" --state open --limit 100 --json number,title -q '.[] | "  #\(.number) \(.title)"')
  [ -z "$offen" ] || problem "Im Milestone $tag sind noch Issues offen:"$'\n'"$offen"
  prs=$(gh pr list --search "milestone:$tag" --state open --limit 100 --json number,title -q '.[] | "  #\(.number) \(.title)"')
  [ -z "$prs" ] || problem "Im Milestone $tag sind noch PRs offen:"$'\n'"$prs"
fi

# Build des Commits grün
build=$(gh run list --commit "$sha" --workflow build.yml --limit 1 --json status,conclusion \
  -q '.[0] | "\(.status) \(.conclusion // "")"' 2>/dev/null || true)
case "$build" in
  'completed success') ;;
  '') problem "Kein Build zu ${sha:0:7}." ;;
  completed*) problem "Der Build zu ${sha:0:7} ist nicht grün (${build#completed }): scripts/ci-fehler.sh main" ;;
  *) problem "Der Build zu ${sha:0:7} läuft noch (${build% *})." ;;
esac

echo
echo "Geht raus (geschlossen in $tag):"
gh issue list --milestone "$tag" --state closed --limit 100 --json number,title,labels \
  -q '.[] | "  #\(.number) \(.title) [\([.labels[].name] | join(", "))]"' 2>/dev/null || true

if [ ${#probleme[@]} -gt 0 ]; then
  echo
  echo 'Nicht bereit:'
  for p in "${probleme[@]}"; do echo "- $p"; done
  exit 1
fi
echo
echo "Bereit: $tag auf ${sha:0:7} ($(git log -1 --format=%s))."
[ $trocken -eq 1 ] && exit 0

if [ $ja -eq 0 ]; then
  printf '%s' "$tag taggen und auf Maven Central veröffentlichen? Das lässt sich nicht zurücknehmen. [j/N] "
  read -r antwort </dev/tty
  [ "$antwort" = j ] || { echo 'Abgebrochen, nichts getaggt.'; exit 1; }
fi

git tag "$tag" "$sha"
git push -q origin "$tag"
echo "Tag $tag gepusht."

# Den Lauf von release.yml zum Tag finden; er erscheint erst nach ein paar Sekunden.
lauf=""
for _ in $(seq 1 30); do
  lauf=$(gh run list --workflow release.yml --branch "$tag" --limit 1 --json databaseId -q '.[0].databaseId // ""')
  [ -n "$lauf" ] && break
  sleep 5
done
[ -n "$lauf" ] || { echo "Kein Lauf von release.yml zu $tag gefunden: gh run list --workflow release.yml" >&2; exit 1; }
echo "Release-Workflow: $(gh run view "$lauf" --json url -q .url)"
if ! gh run watch "$lauf" --interval 20 --exit-status >/dev/null; then
  echo "Der Release-Workflow ist gescheitert:" >&2
  "$ORDNER/scripts/ci-fehler.sh" -l "$lauf" || true
  exit 1
fi
echo "Release-Workflow grün, GitHub Release: $(gh release view "$tag" --json url -q .url)"

# Maven Central braucht nach dem Veröffentlichen meist einige Minuten, bis die Dateien abrufbar sind.
echo "Warte auf Maven Central (höchstens $warten Minuten): $pom"
ende=$((SECONDS + warten * 60))
until [ "$(curl -s -o /dev/null -w '%{http_code}' "$pom")" = 200 ]; do
  if [ $SECONDS -ge $ende ]; then
    echo "Nach $warten Minuten noch nicht auf Maven Central. Später prüfen: curl -I $pom" >&2
    exit 1
  fi
  sleep 60
done
echo "$gruppe:$artefakt:$version liegt auf Maven Central."
echo 'Backend: Dependabot hebt die Version beim nächsten wöchentlichen Lauf an; früher von Hand in dessen pom.xml.'
