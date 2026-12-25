package de.bochmann.haushaltsbuch.kontoauszug

/**
 * Liest die Umsatzanzeige der ING als CSV, für Girokonto und Tagesgeld, mit und ohne Saldo.
 *
 * Aufbau: ein Kopf mit `Feld;Wert` (`IBAN`, `Kontoname`, `Bank`, `Zeitraum`, `Saldo`, `Sortierung`), darunter die
 * Spaltenzeile ab `Buchung;` und je Buchung eine Zeile. Zeichensatz ISO-8859-1, Trennzeichen `;`.
 *
 * - Die Spalten werden über ihre Namen gefunden, nicht über ihre Position. Ohne Saldo fehlen `Saldo;Währung`.
 * - Der `Saldo` im Kopf ist der heutige Kontostand, nicht der am Ende des Zeitraums, und wird darum nicht gelesen.
 *   Anfangs- und Endsaldo kommen aus dem Saldo je Buchung: der Endsaldo ist der Saldo der neuesten Buchung, der
 *   Anfangssaldo der Saldo der ältesten Buchung minus deren Betrag. Das ist exakt, gerundet wird nichts.
 * - Der `Zeitraum` im Kopf ist der gewählte Zeitraum des Exports. Der Zeitraum des Kontoauszugs reicht von der ersten
 *   bis zur letzten Buchung (Spec KS-15).
 * - Die ING sortiert absteigend nach Datum. Umgedreht ergibt das die Reihenfolge, in der sie gebucht hat.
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
	private const val SPALTE_SALDO = "Saldo"
	private const val SPALTE_BETRAG = "Betrag"
	private const val SPALTE_WAEHRUNG = "Währung"

	private val WAEHRUNG = Regex("[A-Z]{3}")

	override fun erkennt(inhalt: ByteArray): Boolean {
		val zeilen = Text.dekodieren(inhalt.copyOf(minOf(inhalt.size, KOPF))).lineSequence()
			.map { it.trimEnd('\r') }
			.takeWhile { !it.startsWith("$SPALTE_BUCHUNG;") }
			.toList()
		return zeilen.firstOrNull()?.startsWith("Umsatzanzeige;") == true && "Bank;ING" in zeilen
	}

	override fun lesen(inhalt: ByteArray): Kontoauszug {
		val zeilen = Csv.zerlegen(Text.dekodieren(inhalt))
		val spaltenzeile = zeilen.indexOfFirst { it.first() == SPALTE_BUCHUNG }
		if (spaltenzeile < 0) nichtLesbar("Die Spaltenzeile fehlt.")
		val kopf = zeilen.subList(0, spaltenzeile)
			.filter { it.size >= 2 }
			.associate { it[0] to it.drop(1) }
		val spalten = Spalten(zeilen[spaltenzeile])

		val absteigend = when (kopf["Sortierung"]?.first()) {
			"Datum absteigend" -> true
			"Datum aufsteigend" -> false
			else -> nichtLesbar("Die Sortierung fehlt oder ist unbekannt.")
		}

		val gelesen = zeilen.withIndex()
			.drop(spaltenzeile + 1)
			.filterNot { (_, felder) -> felder.size == 1 && felder[0].isBlank() }
			.map { (index, felder) -> spalten.zeile(felder, index + 1) }
		val chronologisch = if (absteigend) gelesen.reversed() else gelesen
		chronologisch.zipWithNext().forEach { (frueher, spaeter) ->
			if (spaeter.buchung.buchungsdatum < frueher.buchung.buchungsdatum) {
				nichtLesbar("Die Buchungen sind nicht nach Datum sortiert.")
			}
		}

		return Kontoauszug(
			bank = bank,
			format = format,
			iban = kopf["IBAN"]?.first()?.filterNot { it.isWhitespace() }?.uppercase()?.ifEmpty { null },
			waehrung = waehrung(kopf, chronologisch),
			zeitraum = chronologisch.takeIf { it.isNotEmpty() }
				?.let { Zeitraum(it.first().buchung.buchungsdatum, it.last().buchung.buchungsdatum) },
			anfangssaldo = chronologisch.firstOrNull()?.let { erste -> erste.saldo?.minus(erste.buchung.betrag) },
			endsaldo = chronologisch.lastOrNull()?.saldo,
			buchungen = chronologisch.map { it.buchung },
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

	/** Dieser Saldo minus [betrag], exakt; bei verschieden vielen Nachkommastellen mit den meisten. */
	private fun Betrag.minus(betrag: Betrag): Betrag {
		val stellen = maxOf(nachkommastellen, betrag.nachkommastellen)
		return Betrag(skaliert(this, stellen) - skaliert(betrag, stellen), stellen)
	}

	private fun skaliert(betrag: Betrag, stellen: Int): Long {
		var wert = betrag.kleinsteEinheit
		repeat(stellen - betrag.nachkommastellen) { wert *= 10 }
		return wert
	}

	private fun nichtLesbar(meldung: String): Nothing = throw NichtLesbarException(Grund.NICHT_LESBAR, meldung)

	/** Eine Buchung mit dem Saldo danach (falls exportiert) und den Währungen ihrer Zeile. */
	private class Zeile(val buchung: Buchung, val saldo: Betrag?, val waehrungen: List<String>)

	/** Positionen der Spalten, aus der Spaltenzeile. */
	private class Spalten(namen: List<String>) {
		private val anzahl = namen.size
		private val buchung = pflicht(namen, SPALTE_BUCHUNG)
		private val name = pflicht(namen, SPALTE_NAME)
		private val verwendungszweck = pflicht(namen, SPALTE_VERWENDUNGSZWECK)
		private val betrag = pflicht(namen, SPALTE_BETRAG)
		private val betragWaehrung = waehrungNach(namen, betrag)
		private val saldo = namen.indexOf(SPALTE_SALDO).takeIf { it >= 0 }
		private val saldoWaehrung = saldo?.let { waehrungNach(namen, it) }

		fun zeile(felder: List<String>, nummer: Int): Zeile {
			if (felder.size != anzahl) nichtLesbar("Zeile $nummer hat ${felder.size} statt $anzahl Spalten.")
			val buchung = Buchung(
				buchungsdatum = DeutschesFormat.datum(felder[buchung])
					?: nichtLesbar("Das Buchungsdatum in Zeile $nummer ist kein Datum."),
				betrag = betrag(felder[betrag], nummer),
				name = Text.bereinigt(felder[name]),
				verwendungszweck = Text.bereinigt(felder[verwendungszweck]),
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
				namen.indexOf(spalte).takeIf { it >= 0 } ?: nichtLesbar("Eine Spalte fehlt: $spalte.")

			fun waehrungNach(namen: List<String>, spalte: Int): Int =
				(spalte + 1).takeIf { namen.getOrNull(it) == SPALTE_WAEHRUNG }
					?: nichtLesbar("Nach der Spalte ${namen[spalte]} fehlt die Währung.")
		}
	}
}
