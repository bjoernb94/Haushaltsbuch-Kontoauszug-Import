package de.bochmann.haushaltsbuch.kontoauszug

/**
 * Eine gelesene Datei: Auszug eines Kontos über einen Zeitraum.
 *
 * Was in der Datei nicht steht, ist `null`; das Backend prüft dann nichts dagegen (etwa die IBAN gegen das Bankkonto).
 * Alle Beträge sind in [waehrung].
 *
 * @property bank Bank, von deren Leser die Datei stammt.
 * @property format Format der Datei, am Inhalt erkannt.
 * @property iban IBAN ohne Leerzeichen, in Großbuchstaben.
 * @property waehrung Währung als ISO-4217-Code, etwa `EUR`.
 * @property zeitraum Zeitraum des Auszugs; `null`, wenn die Datei keinen nennt und keine Buchung enthält.
 * @property buchungen Buchungen nach Buchungsdatum aufsteigend; an einem Tag in der Reihenfolge, in der die Bank sie
 *   gebucht hat. Vorgemerkte Umsätze fehlen.
 */
public data class Kontoauszug(
	val bank: Bank,
	val format: Dateiformat,
	val iban: String?,
	val waehrung: String?,
	val zeitraum: Zeitraum?,
	val anfangssaldo: Betrag?,
	val endsaldo: Betrag?,
	val buchungen: List<Buchung>,
)

/**
 * Eine Ein- oder Ausgabe aus einem Kontoauszug.
 *
 * @property buchungsdatum Tag der Buchung, nicht der Wertstellung.
 * @property betrag Positiv für Einnahmen, negativ für Ausgaben.
 * @property name Name der Gegenseite (Empfänger oder Auftraggeber), wenn die Datei einen nennt.
 * @property verwendungszweck Verwendungszweck, mehrzeilige zu einer Zeile verbunden.
 */
public data class Buchung(
	val buchungsdatum: Datum,
	val betrag: Betrag,
	val name: String?,
	val verwendungszweck: String?,
)

/** Zeitraum eines Kontoauszugs, beide Tage eingeschlossen. */
public data class Zeitraum(
	val von: Datum,
	val bis: Datum,
) {
	init {
		require(von <= bis) { "Der Zeitraum endet vor seinem Beginn." }
	}
}
