package de.bochmann.haushaltsbuch.kontoauszug

/**
 * Geldbetrag ohne Währung, als ganze Zahl in der kleinsten Einheit.
 *
 * `-12,34` ist `Betrag(-1234, 2)`. Im Backend wird daraus `BigDecimal.valueOf(kleinsteEinheit, nachkommastellen)`.
 * Die Bibliothek rechnet und rundet nicht, die Nachkommastellen sind die der Datei.
 */
public data class Betrag(
	val kleinsteEinheit: Long,
	val nachkommastellen: Int,
) {
	init {
		require(nachkommastellen >= 0) { "Die Anzahl der Nachkommastellen ist negativ." }
	}
}
