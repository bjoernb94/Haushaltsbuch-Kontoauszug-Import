# Haushaltsbuch-Kontoauszug-Import

Bibliothek, die Kontoauszüge von Banken liest (CSV, PDF, XML nach CAMT.053), für das
[Haushaltsbuch-Backend](https://github.com/bjoernb94/Haushaltsbuch-Backend). Sie bekommt eine Datei und gibt einen
Kontoauszug zurück: IBAN, Währung, Zeitraum, Anfangs- und Endsaldo und die Buchungen. Dazu kommt ein Bankkatalog,
der die Bank zu einer IBAN kennt und sagt, welche Formate sich für sie lesen lassen.

Warum eine eigene Bibliothek in Kotlin Multiplatform: ADR
[0043](https://github.com/bjoernb94/Haushaltsbuch-Backend/blob/main/docs/entscheidungen/0043-kontoauszuege-in-kotlin-bibliothek.md)
im Backend. Kurz: Eine spätere App ohne Backend soll Kontoauszüge mit demselben Code lesen. Die Bibliothek liest nur.
Dubletten, Anfangsbestand, Ausgleich und alles Rechnen bleiben im Backend.

## Einbinden

Die Bibliothek liegt auf Maven Central. Maven liest die Gradle-Metadaten von Kotlin Multiplatform nicht und braucht
deshalb das Artefakt für die JVM, mit der Endung `-jvm`:

```xml
<dependency>
	<groupId>io.github.bjoernb94</groupId>
	<artifactId>haushaltsbuch-kontoauszug-import-jvm</artifactId>
	<version>0.1.0</version>
</dependency>
```

Gradle findet über `io.github.bjoernb94:haushaltsbuch-kontoauszug-import` selbst das passende Artefakt. Die
Bibliothek bringt die Kotlin-Standardbibliothek mit. Der Bytecode ist für Java 25.

## Schnittstelle

Alles liegt im Paket `de.bochmann.haushaltsbuch.kontoauszug`.

```java
Leseergebnis ergebnis = Kontoauszugleser.lesen(dateiname, inhalt);
switch (ergebnis) {
	case Leseergebnis.Gelesen gelesen -> verarbeiten(gelesen.getKontoauszug());
	case Leseergebnis.NichtGelesen nichtGelesen -> auslassen(nichtGelesen.getGrund());
}
```

- **Lesen:** Das Format wird am Inhalt erkannt, nicht am Dateinamen. Für eine kaputte oder fremde Datei wirft
  `lesen` keine Exception, sondern liefert einen `Grund`:
  - `NICHT_LESBAR`: Das Format ist erkannt, aber die Datei ist kaputt oder anders aufgebaut.
  - `PASSWORT`: Die Datei ist mit einem Passwort geschützt.
  - `UNBEKANNTES_FORMAT`: Kein Leser kennt die Datei.
  - `ZU_UMFANGREICH`: Die Datei übersteigt eine Grenze beim Lesen; sie lässt sich aufteilen oder für einen kürzeren
    Zeitraum neu exportieren.

  Dazu nennt `meldung` auf Deutsch, woran es genau lag, bei PDFs mit der Seite, etwa „Seite 2: Eine Zeile der
  Tabelle ist unbekannt.“ Sie ist für Logs und die Fehlersuche gedacht, nicht für Nutzer, und enthält keine Inhalte
  der Datei: weder IBAN noch Namen noch Beträge. Von einer unerwarteten Exception steht nur die Klasse darin.

  Grenzen für PDFs, damit eine präparierte Datei den Speicher nicht sprengt (`Pdfgrenzen` in `src/jvmMain`):
  höchstens 500 Seiten, geprüft vor dem Auslesen; je Datenstrom entpackt höchstens 64 MB, alle zusammen 256 MB;
  höchstens 20.000 Zeichen je Seite und 1 Mio. Textstücke; der Stream-Cache von PDFBox (etwa für entschlüsselte
  Ströme) höchstens 64 MB. PDFBox entpackt Ströme unbegrenzt im Arbeitsspeicher, auch mit begrenztem Stream-Cache.
  Darum entpackt die Bibliothek jeden Strom vorab selbst und zählt nur die Bytes: vor dem Laden jeden Strom
  versuchsweise mit Flate, weil PDFBox Xref- und Objektströme schon beim Laden entpackt, nach dem Laden jeden mit
  allen seinen Filtern (ohne Bildfilter, die das Auslesen von Text nicht braucht). Offen bleibt ein Xref- oder
  Objektstrom, der erst hinter einem zweiten Filter oder mit LZW aufbläht. Eine Grenze für die Zeit setzt das
  Backend.
- **Kontoauszug:** Was in der Datei nicht steht, ist `null`. Das Backend prüft dann nichts dagegen.

  | Feld | Inhalt |
  |---|---|
  | `bank`, `format` | Bank und `Dateiformat` (`CSV`, `PDF`, `CAMT_053`) des Lesers |
  | `iban` | ohne Leerzeichen, in Großbuchstaben |
  | `waehrung` | ISO-4217-Code, etwa `EUR`; gilt für alle Beträge des Auszugs |
  | `zeitraum` | `von` und `bis`, beide eingeschlossen |
  | `anfangssaldo`, `endsaldo` | wie in der Datei, nicht nachgerechnet; nennt die Datei nur den Saldo je Buchung, ergibt sich der Anfangssaldo exakt aus der ältesten Buchung (siehe ING) |
  | `buchungen` | nach Buchungsdatum aufsteigend, an einem Tag in der Reihenfolge der Bank |

- **Buchung:**

  | Feld | Inhalt |
  |---|---|
  | `buchungsdatum` | Tag der Buchung, nicht der Wertstellung |
  | `betrag` | positiv für Einnahmen, negativ für Ausgaben |
  | `name` | Gegenseite (Empfänger oder Auftraggeber), wenn genannt |
  | `verwendungszweck` | mehrzeilige zu einer Zeile verbunden |
  | `buchungstext` | Art der Buchung, wie die Bank sie nennt, etwa `Lastschrift`; in allen Formaten einer Bank gleich geschrieben |
  | `mandat` | Mandatsreferenz einer SEPA-Lastschrift |
  | `referenz` | Referenz der Buchung, etwa die Ende-zu-Ende-Referenz |
  | `gegenIban` | IBAN der Gegenseite, ohne Leerzeichen, in Großbuchstaben |

  Was die Datei nicht nennt, ist `null`; welche Bank und welches Format was nennt, steht unter „Banken“. In allen
  Texten werden Steuerzeichen und Leerraum zu einem Leerzeichen, Anfang und Ende getrimmt; leer wird `null`.

  Vorgemerkte Umsätze liefert die Bibliothek nicht, weil sie sich bis zur Buchung noch ändern können.
- **Betrag:** ganze Zahl in der kleinsten Einheit und Anzahl der Nachkommastellen, also `-12,34` als
  `Betrag(-1234, 2)`. Im Backend wird daraus `BigDecimal.valueOf(kleinsteEinheit, nachkommastellen)`.
- **Datum:** `Datum(jahr, monat, tag)` ohne Java-Typen. Im Backend wird daraus `LocalDate.of(jahr, monat, tag)`.

## Banken

`Bankkatalog.bankZurIban(iban)` ermittelt die Bank aus der Bankleitzahl einer deutschen IBAN. Leerzeichen und
Kleinschreibung sind erlaubt, die Prüfsumme prüft das Backend. `Bankkatalog.lesbareFormate(bank)` nennt die Formate,
für die es einen Leser gibt; leer heißt, die Auszüge dieser Bank sind noch nicht lesbar.

| Bank (`Bank`) | Anzeigename | Bankleitzahlen | Lesbare Formate |
|---|---|---|---|
| `ING` | ING | ING-DiBa | CSV, PDF |
| `DEUTSCHE_BANK` | Deutsche Bank | „Deutsche Bank“, ohne Postbank und Deutsche Bank Europe | – |
| `FNZ` | FNZ Bank | FNZ Bank | – |

Der Name der Konstante ist der Schlüssel, unter dem Backend und SPA die Bank speichern. Er ändert sich nicht.

### ING

**CSV** ist die Umsatzanzeige aus dem Internetbanking, für Girokonto und Tagesgeld, mit und ohne Saldo (beim Export
abwählbar). Anonymisierte Beispiele liegen in `src/jvmTest/resources/ing`.

- Zeichensatz ISO-8859-1, Trennzeichen `;`. Oben ein Kopf mit `IBAN`, `Kontoname`, `Bank`, `Zeitraum`, `Saldo` und
  `Sortierung`, darunter die Spaltenzeile ab `Buchung;`. Die Spalten findet der Leser über ihre Namen. Ohne Saldo
  fehlen die Spalten `Saldo;Währung` und die Zeile `Saldo` im Kopf.
- Der `Saldo` im Kopf ist der heutige Kontostand, nicht der am Ende des Zeitraums, und wird nicht gelesen. Der
  Endsaldo ist der Saldo der neuesten Buchung, der Anfangssaldo der Saldo der ältesten Buchung minus deren Betrag:
  eine exakte Subtraktion, gerundet wird nichts. Ohne Saldo sind beide `null`.
- Der Zeitraum reicht von der ersten bis zur letzten Buchung, nicht über den beim Export gewählten Zeitraum (Spec
  KS-15). Ein Export ohne Buchungen ergibt einen Auszug ohne Zeitraum und Salden.
- Die ING sortiert nach Datum absteigend, der Leser dreht das um. So bleibt die Reihenfolge eines Tages erhalten.
- `Buchungstext` und `Referenz` kommen aus den gleichnamigen Spalten. Ältere Exporte haben sie nicht, dann sind
  die Angaben `null`. Ein Mandat nennt die CSV nicht.
- Den Verwendungszweck verbindet die ING aus Stücken von meist 35 Zeichen mit einem Leerzeichen, auch mitten im Wort
  („Musterl aden“). Es bleibt stehen, weil es sich nicht sicher von einem echten Leerzeichen unterscheiden lässt.

**PDF** gibt es in zwei Arten. Der Leser erkennt sie am Inhalt. Spalten und Kopf findet er über die Lage der Texte;
gedrehter Text am Rand zählt nicht. Anonymisierte Nachbauten beider Arten stehen in `IngPdfVorlagen` (`commonTest`),
die Tests machen daraus mit PDFBox echte PDFs.

- **Umsatzanzeige** aus dem Internetbanking, für Girokonto und Tagesgeld, mit und ohne Saldo. Inhalt, Salden,
  Zeitraum und Sortierung wie bei der CSV. Je Buchung stehen in der ersten Zeile Buchungsdatum, Name, Saldo und
  Betrag (`-3,33 €`), in der zweiten Wertstellung und Buchungstext, danach der Verwendungszweck. Der Buchungstext
  ist geschrieben wie in der CSV; Mandat und Referenz nennt diese PDF nicht. Die Spalte „Notiz“ lässt sich nicht vom
  Verwendungszweck unterscheiden und hängt an ihm. Die Zahl der `Transaktionen` im Kopf muss zu den gelesenen
  Buchungen passen.
- **Kontoauszug** aus der Postbox, monatlich fürs Girokonto. Anfangs- und Endsaldo sind `Alter Saldo` und `Neuer
  Saldo`, der Zeitraum ist der Monat aus dem Titel („Kontoauszug November 2026“); ohne Monat reicht er von der ersten
  bis zur letzten Buchung. Der Buchungstext ist fett und steht vor dem Namen. Der Kontoauszug kürzt ihn teils ab;
  bekannte Kürzel werden zur Schreibweise der CSV, damit Regeln für Kategorien in jedem Format greifen:
  `Dauerauftrag/Terminueberw.` wird `Dauerauftrag / Terminueberweisung`, `Zins/Dividende WP` wird
  `Zins / Dividende WP` (Tabelle `BUCHUNGSTEXTE` im Leser). Ein unbekannter Buchungstext bleibt, wie er dasteht;
  taucht ein neues Kürzel auf, kommt es in die Tabelle. Die Zeilen `Mandat:` und `Referenz:` gehören nicht zum
  Verwendungszweck, wie in der CSV, sondern werden `mandat` und `referenz`; die Referenz ist dieselbe wie in der
  CSV. Name und Verwendungszweck stimmen mit der CSV überein, mit denselben Leerzeichen. Weicht die Valuta vom Buchungsdatum ab, steht hinter dem
  Betrag hochgestellt eine Fußnote (`-100,00¹`); PDFBox hängt sie ohne Lücke an. Das Auslesen trennt darum auch an
  einem Wechsel der Schriftgröße, und der Leser übergeht kleine Ziffern am rechten Rand der Betragsspalte.
- In der Umsatzanzeige als PDF hängt die ING die Stücke von Name und Verwendungszweck ohne Leerzeichen aneinander,
  auch wo eines war: aus „HANNOVER DE KAUFUMSATZ 21.12“ in der CSV wird „HANNOVER DEKAUFUMSATZ21.12“. In der PDF
  steht jede Zeile als ein Text ohne Lücken, die Grenzen der Stücke lassen sich nicht wiederfinden. Der Text bleibt,
  wie er dasteht. Derselbe Umsatz unterscheidet sich zwischen CSV, Kontoauszug und Umsatzanzeige als PDF also nur
  im Leerraum; wer vergleicht, etwa bei Dubletten, lässt den Leerraum weg.
- Die IBAN der Gegenseite nennt kein Format der ING, `gegenIban` ist immer `null`.
- Eine PDF mit Passwort ergibt `PASSWORT`, bevor feststeht, von welcher Bank sie ist.

### Bankleitzahlen aktualisieren

Die Bankleitzahlen stammen aus der
[Bankleitzahlendatei der Deutschen Bundesbank](https://www.bundesbank.de/de/aufgaben/unbarer-zahlungsverkehr/serviceangebot/bankleitzahlen/download-bankleitzahlen-602592).
Quelle und Stand stehen in `Bankkatalog.QUELLE` und `Bankkatalog.STAND`. Die Bundesbank gibt die Datei vierteljährlich
neu heraus. Zum Aktualisieren die CSV-Datei laden und mit der Gültigkeit von der Seite das Skript ausführen:

```bash
python3 scripts/bankleitzahlen.py blz-aktuell-csv-data.csv "gültig vom 07.12.2026 bis 07.03.2027"
```

Es schreibt `Bankleitzahlen.kt` neu. Welche Einträge zu einer Bank gehören, steht im Skript in `BANKEN`. Eine neue
Bank kommt dort und in `Bank.kt` dazu.

## Entwicklung

- JDK 25, Gradle muss nicht installiert sein (`./gradlew`).
- `./gradlew build` baut und testet, `./gradlew publishToMavenLocal` legt die Bibliothek ins lokale Maven-Repo, um
  sie vor einem Release im Backend auszuprobieren.
- Der gemeinsame Code in `src/commonMain` nutzt keine Java-Klassen. Das prüft schon der Compiler, weil dort `java.*`
  nicht verfügbar ist. Nur `src/jvmMain` darf JVM-Bibliotheken nutzen, etwa für das Auslesen von PDFs.
- `src/jvmTest/java` ruft die Schnittstelle aus Java auf, so wie das Backend.
- Die Bibliothek sieht Kontodaten. Darum kommen weder in Logs noch in Meldungen von Exceptions Inhalte einer Datei,
  also keine IBAN, keine Namen, keine Beträge und keine Verwendungszwecke. Testdateien sind anonymisiert.
- Pakete: Die öffentliche Schnittstelle liegt in `de.bochmann.haushaltsbuch.kontoauszug` und zieht nicht um. Was
  alle Leser brauchen (`Leser`, `Datei`, Formaterkennung, CSV, Text aus PDFs), liegt in `….lesen`, die Leser einer
  Bank in einem eigenen Paket, etwa `….ing`. `internal` gilt im ganzen Modul, die Pakete ordnen nur.
- Ein neuer Leser implementiert `Leser` und kommt in `Leserverzeichnis.ALLE`. Damit steht sein Format auch im
  Bankkatalog. Die Tabelle unter „Banken“ wird angepasst.
- PDFs liest auf der JVM Apache PDFBox (`pdfAuslesen` in `src/jvmMain`) als Textstücke mit Lage, Schriftgröße und
  ob fett. Die Leser selbst sind gemeinsamer Code; ihre Tests geben den Text über `PdfVorlage` vor.

Git wie im Backend: Branch `feature|fix|docs|chore/<issue>-<kurzname>` von `main`, PR mit `Closes #<n>` und dem Label
des Präfixes (danach gruppieren sich die Release Notes), Merge nur mit grünem Build.

Die Skripte in `scripts/` (je mit `--help`) bilden diesen Ablauf ab, wie in Backend und Frontend:

- `ticket-starten.sh <typ> [<issue>] <kurzname>`: Branch vom frischen `main` ohne Upstream, dazu das Issue mit
  Kommentaren und dem Stand der darin genannten Issues und PRs, auch in Backend und Frontend
- `alles-pruefen.sh`: `./gradlew build` wie in der CI und Actions per Commit-SHA, mit Übersicht der Tests
- `pr-anlegen.sh <datei>`: Push und PR mit Label nach Präfix, Milestone aus dem Issue, `Closes #<n>` und Checkliste
- `ci-fehler.sh [<pr>|<branch>]`: warum die CI gescheitert ist, nur die aussagekräftigen Zeilen
- `release.sh [--trocken]`: Release, siehe „Veröffentlichen“

## Veröffentlichen

Jede Version gehört zu einem Milestone mit gleichem Namen, etwa `v0.2.0`. Sind alle Issues darin geschlossen:

1. Version in `gradle.properties` per PR auf die neue Version setzen, falls noch nicht geschehen.
2. Auf `main` `scripts/release.sh --trocken` ausführen: Es prüft, was `release.yml` verlangt (Version, Tag noch
   frei, Milestone offen ohne offene Issues und PRs, Build grün), und zeigt, welche Issues rausgehen.
3. `scripts/release.sh` setzt nach Rückfrage den Tag `v<version>`, verfolgt den Workflow und wartet, bis die Version
   auf Maven Central liegt; das dauert nach dem Workflow meist noch 10 bis 30 Minuten. Von Hand ginge es mit
   `git tag v0.2.0 && git push origin v0.2.0`.

Der Workflow `release.yml` prüft Tag, Version und Milestone, baut und testet, veröffentlicht auf Maven Central, legt
das GitHub Release mit Release Notes an und schließt den Milestone. Eine Version auf Maven Central lässt sich nicht
mehr löschen oder ersetzen. Vor 1.0 ist jedes Release eine Vorabversion. Das Backend zieht neue Versionen über
Dependabot nach.

Der Workflow braucht diese Secrets im Repo:

| Secret | Inhalt |
|---|---|
| `MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD` | User Token aus dem [Central Portal](https://central.sonatype.com) (Namespace `io.github.bjoernb94`) |
| `SIGNING_KEY` | privater GPG-Schlüssel, ASCII-armored (`gpg --armor --export-secret-keys <ID>`) |
| `SIGNING_KEY_PASSWORD` | Passphrase des Schlüssels |

Der öffentliche Schlüssel liegt auf `keyserver.ubuntu.com`, Maven Central prüft die Signatur dagegen.

## Lizenz

[AGPL-3.0-or-later](LICENSE)
