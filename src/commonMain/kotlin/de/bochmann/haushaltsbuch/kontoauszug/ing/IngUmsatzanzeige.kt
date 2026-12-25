package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Buchung
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug
import de.bochmann.haushaltsbuch.kontoauszug.Zeitraum
import de.bochmann.haushaltsbuch.kontoauszug.lesen.nichtLesbar

/**
 * Regeln der Umsatzanzeige der ING, als CSV wie als PDF.
 *
 * - Der Saldo im Kopf ist der heutige Kontostand, nicht der am Ende des Zeitraums, und wird darum nicht gelesen.
 *   Anfangs- und Endsaldo kommen aus dem Saldo je Buchung: der Endsaldo ist der Saldo der neuesten Buchung, der
 *   Anfangssaldo der Saldo der ältesten Buchung minus deren Betrag. Das ist exakt, gerundet wird nichts.
 * - Der Zeitraum im Kopf ist der gewählte Zeitraum des Exports. Der Zeitraum des Kontoauszugs reicht von der ersten
 *   bis zur letzten Buchung (Spec KS-15).
 * - Die ING sortiert meist absteigend nach Datum. Umgedreht ergibt das die Reihenfolge, in der sie gebucht hat.
 */
internal object IngUmsatzanzeige {

	/** Eine Buchung mit dem Saldo danach, falls exportiert. */
	class Zeile(val buchung: Buchung, val saldo: Betrag?)

	/** Ob die Buchungen absteigend sortiert sind, aus der Angabe der Sortierung im Kopf. */
	fun absteigend(sortierung: String?): Boolean = when (sortierung?.trim()) {
		"Datum absteigend" -> true
		"Datum aufsteigend" -> false
		else -> nichtLesbar("Die Sortierung fehlt oder ist unbekannt.")
	}

	/** Die [zeilen] in der Reihenfolge der Datei als Kontoauszug, die älteste Buchung zuerst. */
	fun kontoauszug(
		format: Dateiformat,
		iban: String?,
		waehrung: String?,
		zeilen: List<Zeile>,
		absteigend: Boolean,
	): Kontoauszug {
		val chronologisch = if (absteigend) zeilen.reversed() else zeilen
		chronologisch.zipWithNext().forEach { (frueher, spaeter) ->
			if (spaeter.buchung.buchungsdatum < frueher.buchung.buchungsdatum) {
				nichtLesbar("Die Buchungen sind nicht nach Datum sortiert.")
			}
		}
		return Kontoauszug(
			bank = Bank.ING,
			format = format,
			iban = iban?.filterNot { it.isWhitespace() }?.uppercase()?.ifEmpty { null },
			waehrung = waehrung,
			zeitraum = chronologisch.takeIf { it.isNotEmpty() }
				?.let { Zeitraum(it.first().buchung.buchungsdatum, it.last().buchung.buchungsdatum) },
			anfangssaldo = chronologisch.firstOrNull()?.let { erste -> erste.saldo?.minus(erste.buchung.betrag) },
			endsaldo = chronologisch.lastOrNull()?.saldo,
			buchungen = chronologisch.map { it.buchung },
		)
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
}
