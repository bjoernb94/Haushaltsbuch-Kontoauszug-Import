# CLAUDE.md

Kotlin-Multiplatform-Bibliothek, die Kontoauszüge liest, für das Haushaltsbuch-Backend. Doku, Kommentare und Namen
auf Deutsch wie im Backend (Begriffe aus dessen `docs/glossar.md`), englisch nur technische Endungen. Alles Weitere
steht im `README.md`.

## Befehle

```bash
./gradlew build                                   # bauen und testen
./gradlew jvmTest --tests '*BankkatalogTest'      # eine Testklasse
./gradlew publishToMavenLocal                     # ins lokale Maven-Repo, zum Ausprobieren im Backend
python3 scripts/bankleitzahlen.py <csv> "<Stand>" # Bankleitzahlen.kt neu erzeugen (README)
```

Ablauf-Skripte (`scripts/`, je mit `--help`); sie ersetzen die einzelnen Schritte:

```bash
scripts/ticket-starten.sh <typ> [<issue>] <kurzname>  # Branch vom frischen main ohne Upstream, Issue mit Verweisen
scripts/ticket-starten.sh --zeigen <issue>            # nur das Issue mit Kommentaren und genannten Issues/PRs
scripts/alles-pruefen.sh [-- <gradle-argumente>]      # Build wie in der CI, Log in build/pruefen
scripts/pr-anlegen.sh [-x <stichwort>]… <datei>       # Push, PR mit Label, Milestone, Closes #n, Checkliste
                                                      # (`--help`: `-t`, `-m`, `-n`, `--trocken`, `--claude`)
scripts/ci-fehler.sh [<pr>|<branch>] [-l <lauf-id>]   # warum die CI scheiterte: Schritte und wichtige Logzeilen
scripts/release.sh --trocken                          # prüft das Release der Version aus gradle.properties
```

`scripts/release.sh` ohne `--trocken` taggt und veröffentlicht; nur nach ausdrücklicher Freigabe, dann mit `--ja`.

## Umgebung

- JDK 25, kein `java` auf PATH: `JAVA_HOME` setzen, macOS `$(/usr/libexec/java_home -v 25)`, Linux
  `~/.jdks/graalvm-jdk-25`.
- Skripte laufen auch auf macOS: Python 3.9 (`from __future__ import annotations`).

## Fallstricke

- `src/commonMain` nutzt keine Java-Klassen und keine JVM-Bibliotheken, nur Multiplatform-Bibliotheken mit zu AGPL
  passender Lizenz. Nur `src/jvmMain` darf JVM-Bibliotheken nutzen (PDFBox).
- Keine Inhalte einer Datei in Logs oder Meldungen von Exceptions: keine IBAN, Namen, Beträge, Verwendungszwecke.
  Testdateien nur anonymisiert.
- Die Bibliothek liest nur, sie rechnet und rundet nicht (Backend-ADR 0010 und 0043). Einzige Ausnahme: ein
  Anfangssaldo aus dem Saldo je Buchung, exakt subtrahiert (README, ING).
- Öffentliche Typen aus Java aufrufbar halten (`@JvmStatic` an Objekten), `src/jvmTest/java` prüft das.
- `Bankleitzahlen.kt` ist erzeugt, nicht von Hand ändern.
- Actions per Commit-SHA mit Versionskommentar (`@<sha> # v1.2.3`), der Build prüft das.
- Nie auf `main` committen, eine Version auf Maven Central lässt sich nicht zurücknehmen.
