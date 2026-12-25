package de.bochmann.haushaltsbuch.kontoauszug

/**
 * Kalendertag ohne Zeitzone. Eigener Typ, weil der gemeinsame Code keine Java-Typen kennt.
 *
 * Im Backend wird daraus `LocalDate.of(jahr, monat, tag)`. [toString] liefert ISO 8601 (`2026-12-23`).
 */
public data class Datum(
	val jahr: Int,
	val monat: Int,
	val tag: Int,
) : Comparable<Datum> {
	init {
		require(jahr in 1..9999) { "Das Jahr liegt außerhalb von 1 bis 9999." }
		require(monat in 1..12) { "Den Monat gibt es nicht." }
		require(tag in 1..tageImMonat(jahr, monat)) { "Den Tag gibt es in diesem Monat nicht." }
	}

	override fun compareTo(other: Datum): Int = compareValuesBy(this, other, Datum::jahr, Datum::monat, Datum::tag)

	override fun toString(): String =
		"${jahr.toString().padStart(4, '0')}-${monat.toString().padStart(2, '0')}-${tag.toString().padStart(2, '0')}"

	internal companion object {
		/** Wie viele Tage der Monat hat. */
		fun tageImMonat(jahr: Int, monat: Int): Int = when (monat) {
			2 -> if (jahr % 4 == 0 && (jahr % 100 != 0 || jahr % 400 == 0)) 29 else 28
			4, 6, 9, 11 -> 30
			else -> 31
		}
	}
}
