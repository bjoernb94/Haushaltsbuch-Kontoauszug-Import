#!/usr/bin/env python3
"""Erzeugt Bankleitzahlen.kt aus der Bankleitzahlendatei der Deutschen Bundesbank.

Aufruf:
    python3 scripts/bankleitzahlen.py <blz-aktuell-csv-data.csv> "<Stand>"

Die Datei gibt es unter QUELLE als CSV (ISO-8859-1, Semikolon). Der Stand ist die Gültigkeit, die auf der Seite der
Bundesbank steht, etwa "gültig vom 07.12.2026 bis 07.03.2027". Übernommen werden nur die Banken in BANKEN; neue
Banken kommen dort und in Bank.kt dazu. Ablauf siehe README „Bankleitzahlen aktualisieren“.
"""
from __future__ import annotations

import csv
import sys
from pathlib import Path
from typing import Callable

QUELLE = (
    "https://www.bundesbank.de/de/aufgaben/unbarer-zahlungsverkehr/serviceangebot/bankleitzahlen/"
    "download-bankleitzahlen-602592"
)

ZIEL = (
    Path(__file__).resolve().parent.parent
    / "src/commonMain/kotlin/de/bochmann/haushaltsbuch/kontoauszug/Bankleitzahlen.kt"
)

# Konstante in Bank.kt -> ob ein Eintrag der Datei (Spalte „Bezeichnung“) zu ihr gehört. Postbank und Deutsche Bank
# Europe sind eigene Marken bzw. Gesellschaften mit eigenen Auszügen; „ING Bank“ ist das Firmenkundengeschäft der ING.
BANKEN: dict[str, Callable[[str], bool]] = {
    "ING": lambda name: name == "ING-DiBa",
    "DEUTSCHE_BANK": lambda name: name == "Deutsche Bank" or name.startswith("Deutsche Bank Gf"),
    "FNZ": lambda name: name == "FNZ Bank",
}

JE_ZEILE = 9


def einlesen(datei: Path) -> dict[str, list[str]]:
    gefunden: dict[str, set[str]] = {bank: set() for bank in BANKEN}
    with datei.open(encoding="iso-8859-1", newline="") as f:
        for zeile in csv.DictReader(f, delimiter=";"):
            for bank, gehoert_dazu in BANKEN.items():
                if gehoert_dazu(zeile["Bezeichnung"]):
                    gefunden[bank].add(zeile["Bankleitzahl"])
    for bank, blz in gefunden.items():
        if not blz:
            sys.exit(f"Keine Bankleitzahl für {bank} gefunden; hat sich die Bezeichnung in der Datei geändert?")
    alle = [b for blz in gefunden.values() for b in blz]
    doppelt = {b for b in alle if alle.count(b) > 1}
    if doppelt:
        sys.exit(f"Bankleitzahlen gehören zu mehreren Banken: {sorted(doppelt)}")
    return {bank: sorted(blz) for bank, blz in gefunden.items()}


def kotlin(banken: dict[str, list[str]], stand: str) -> str:
    teile = [
        "package de.bochmann.haushaltsbuch.kontoauszug",
        "",
        "// Erzeugt von scripts/bankleitzahlen.py, nicht von Hand ändern.",
        "",
        "/** Bankleitzahlen der bekannten Banken aus der Bankleitzahlendatei der Deutschen Bundesbank. */",
        "internal object Bankleitzahlen {",
        f'\tconst val QUELLE: String = "{QUELLE}"',
        f'\tconst val STAND: String = "{stand}"',
        "",
        "\tval BANKEN: Map<String, Bank> = buildMap {",
    ]
    for bank, blz in banken.items():
        teile.append(f"\t\t// {bank}: {len(blz)}")
        teile.append("\t\tlistOf(")
        for i in range(0, len(blz), JE_ZEILE):
            teile.append("\t\t\t" + " ".join(f'"{b}",' for b in blz[i:i + JE_ZEILE]))
        teile.append(f"\t\t).forEach {{ put(it, Bank.{bank}) }}")
    teile += ["\t}", "}", ""]
    return "\n".join(teile)


def main() -> None:
    if len(sys.argv) != 3 or sys.argv[1] in ("-h", "--help"):
        print(__doc__)
        sys.exit(0 if len(sys.argv) == 2 else 2)
    banken = einlesen(Path(sys.argv[1]))
    ZIEL.write_text(kotlin(banken, sys.argv[2]), encoding="utf-8")
    print(f"{ZIEL.name}: " + ", ".join(f"{bank} {len(blz)}" for bank, blz in banken.items()))


if __name__ == "__main__":
    main()
