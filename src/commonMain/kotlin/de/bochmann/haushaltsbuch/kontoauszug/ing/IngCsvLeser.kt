package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Buchung
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Csv
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Datei
import de.bochmann.haushaltsbuch.kontoauszug.lesen.DeutschesFormat
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Leser
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Text
import de.bochmann.haushaltsbuch.kontoauszug.lesen.nichtLesbar

/**
 * Liest die Umsatzanzeige der ING als CSV, für Girokonto und Tagesgeld, mit und ohne Saldo.
 *
 * Aufbau: ein Kopf mit `Feld;Wert` (`IBAN`, `Kontoname`, `Bank`, `Zeitraum`, `Saldo`, `Sortierung`), darunter die
 * Spaltenzeile ab `Buchung;` und je Buchung eine Zeile. Zeichensatz ISO-8859-1, Trennzeichen `;`.
 *
 * - Die Spalten werden über ihre Namen gefunden, nicht über ihre Position. Ohne Saldo fehlen `Saldo;Währung`.
 * - `Buchungstext` und `Referenz` fehlen in älteren Exporten, die Angaben sind dann `null`. Mandat und IBAN der
 *   Gegenseite nennt die CSV nicht.
 * - Salden, Zeitraum und Sortierung wie in [IngUmsatzanzeige].
 * - Den Verwendungszweck verbindet die ING aus Stücken von 35 Zeichen mit einem Leerzeichen, auch mitten im Wort.
 *   Das Leerzeichen bleibt, weil sich ein eingefügtes nicht sicher von einem echten unterscheiden lässt.
 */
internal object IngCsvLeser : Leser {

	override val bank: Bank = Bank.ING
	override val format: Dateiformat = Dateiformat.CSV

	/** So weit in die Datei wird für die Erkennung geschaut. */
	private const val KOPF = 4096

	private const val SPALTE_BUCHUNG = "Buchung"
	private const val SPALTE_NAME = "Auftraggeber/Empfänger"
	private const val SPALTE_VERWENDUNGSZWECK = "Verwendungszweck"
	private const val SPALTE_BUCHUNGSTEXT = "Buchungstext"
	private const val SPALTE_REFERENZ = "Referenz"
	private const val SPALTE_SALDO = "Saldo"
	private const val SPALTE_BETRAG = "Betrag"
	private const val SPALTE_WAEHRUNG = "Währung"

	private val WAEHRUNG = Regex("[A-Z]{3}")

	override fun erkennt(datei: Datei): Boolean {
		val inhalt = datei.inhalt
		val zeilen = Text.dekodieren(inhalt.copyOf(minOf(inhalt.size, KOPF))).lineSequence()
			.map { it.trimEnd('\r') }
			.takeWhile { !it.startsWith("$SPALTE_BUCHUNG;") }
			.toList()
		return zeilen.firstOrNull()?.startsWith("Umsatzanzeige;") == true && "Bank;ING" in zeilen
	}

	override fun lesen(datei: Datei): Kontoauszug {
		val zeilen = Csv.zerlegen(Text.dekodieren(datei.inhalt))
		val spaltenzeile = zeilen.indexOfFirst { it.first() == SPALTE_BUCHUNG }
		if (spaltenzeile < 0) nichtLesbar("Die Spaltenzeile fehlt.")
		val kopf = zeilen.subList(0, spaltenzeile)
			.filter { it.size >= 2 }
			.associate { it[0] to it.drop(1) }
		val spalten = Spalten(zeilen[spaltenzeile])

		val absteigend = IngUmsatzanzeige.absteigend(kopf["Sortierung"]?.first())

		val gelesen = zeilen.withIndex()
			.drop(spaltenzeile + 1)
			.filterNot { (_, felder) -> felder.size == 1 && felder[0].isBlank() }
			.map { (index, felder) -> spalten.zeile(felder, index + 1) }

		return IngUmsatzanzeige.kontoauszug(
			format = format,
			iban = kopf["IBAN"]?.first(),
			waehrung = waehrung(kopf, gelesen),
			zeilen = gelesen.map { IngUmsatzanzeige.Zeile(it.buchung, it.saldo) },
			absteigend = absteigend,
		)
	}

	/** Eine Währung für alle Beträge, aus den Buchungen oder, ohne Buchungen, aus dem Saldo im Kopf. */
	private fun waehrung(kopf: Map<String, List<String>>, zeilen: List<Zeile>): String? {
		val kopfwaehrung = kopf[SPALTE_SALDO]?.getOrNull(1)?.trim()?.ifEmpty { null }
		val alle = (zeilen.flatMap { it.waehrungen } + listOfNotNull(kopfwaehrung)).toSet()
		if (alle.size > 1) nichtLesbar("Die Datei enthält mehrere Währungen.")
		val waehrung = alle.singleOrNull() ?: return null
		if (!WAEHRUNG.matches(waehrung)) nichtLesbar("Die Währung ist kein ISO-4217-Code.")
		return waehrung
	}

	/** Eine Buchung mit dem Saldo danach (falls exportiert) und den Währungen ihrer Zeile. */
	private class Zeile(val buchung: Buchung, val saldo: Betrag?, val waehrungen: List<String>)

	/** Positionen der Spalten, aus der Spaltenzeile. */
	private class Spalten(namen: List<String>) {
		private val anzahl = namen.size
		private val buchung = pflicht(namen, SPALTE_BUCHUNG)
		private val name = pflicht(namen, SPALTE_NAME)
		private val verwendungszweck = pflicht(namen, SPALTE_VERWENDUNGSZWECK)
		private val buchungstext = wahlweise(namen, SPALTE_BUCHUNGSTEXT)
		private val referenz = wahlweise(namen, SPALTE_REFERENZ)
		private val betrag = pflicht(namen, SPALTE_BETRAG)
		private val betragWaehrung = waehrungNach(namen, betrag)
		private val saldo = wahlweise(namen, SPALTE_SALDO)
		private val saldoWaehrung = saldo?.let { waehrungNach(namen, it) }

		fun zeile(felder: List<String>, nummer: Int): Zeile {
			if (felder.size != anzahl) nichtLesbar("Zeile $nummer hat ${felder.size} statt $anzahl Spalten.")
			val buchung = Buchung(
				buchungsdatum = DeutschesFormat.datum(felder[buchung])
					?: nichtLesbar("Das Buchungsdatum in Zeile $nummer ist kein Datum."),
				betrag = betrag(felder[betrag], nummer),
				name = Text.bereinigt(felder[name]),
				verwendungszweck = Text.bereinigt(felder[verwendungszweck]),
				buchungstext = buchungstext?.let { Text.bereinigt(felder[it]) },
				// Die CSV nennt weder Mandat noch IBAN der Gegenseite.
				mandat = null,
				referenz = referenz?.let { Text.bereinigt(felder[it]) },
				gegenIban = null,
			)
			return Zeile(
				buchung = buchung,
				saldo = saldo?.let { betrag(felder[it], nummer) },
				waehrungen = listOfNotNull(betragWaehrung, saldoWaehrung).map { felder[it].trim() },
			)
		}

		private fun betrag(feld: String, nummer: Int): Betrag =
			DeutschesFormat.betrag(feld) ?: nichtLesbar("Ein Betrag in Zeile $nummer ist kein Betrag.")

		private companion object {
			fun pflicht(namen: List<String>, spalte: String): Int =
				wahlweise(namen, spalte) ?: nichtLesbar("Eine Spalte fehlt: $spalte.")

			/** Eine Spalte, die ältere Exporte oder Exporte ohne Saldo nicht haben. */
			fun wahlweise(namen: List<String>, spalte: String): Int? = namen.indexOf(spalte).takeIf { it >= 0 }

			fun waehrungNach(namen: List<String>, spalte: Int): Int =
				(spalte + 1).takeIf { namen.getOrNull(it) == SPALTE_WAEHRUNG }
					?: nichtLesbar("Nach der Spalte ${namen[spalte]} fehlt die Währung.")
		}
	}
}
