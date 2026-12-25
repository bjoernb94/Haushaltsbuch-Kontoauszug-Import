package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Datum

/** Zahlen und Daten in deutscher Schreibweise, wie Banken sie in CSV und PDF schreiben. */
internal object DeutschesFormat {

	/**
	 * `-1.234,56`, `+0,5` oder `12`: Punkte trennen Tausender, das Komma die Nachkommastellen. Ein Plus steht in PDFs
	 * vor Einnahmen.
	 */
	private val BETRAG = Regex("""([-+]?)(\d{1,3}(?:\.\d{3})*|\d+)(?:,(\d+))?""")

	/** `24.12.2026` */
	private val DATUM = Regex("""(\d{2})\.(\d{2})\.(\d{4})""")

	/** Mehr Ziffern hat kein Betrag; so bleibt die kleinste Einheit sicher in einem Long. */
	private const val HOECHSTENS_ZIFFERN = 18

	/** Betrag mit den Nachkommastellen der Datei, ohne Runden. `null`, wenn [text] kein Betrag ist. */
	fun betrag(text: String): Betrag? {
		val treffer = BETRAG.matchEntire(text.trim()) ?: return null
		val (vorzeichen, ganz, nachkomma) = treffer.destructured
		val ziffern = ganz.replace(".", "") + nachkomma
		if (ziffern.length > HOECHSTENS_ZIFFERN) return null
		val wert = ziffern.toLong()
		return Betrag(if (vorzeichen == "-") -wert else wert, nachkomma.length)
	}

	/** Kalendertag in der Form `TT.MM.JJJJ`. `null`, wenn [text] keiner ist oder es den Tag nicht gibt. */
	fun datum(text: String): Datum? {
		val treffer = DATUM.matchEntire(text.trim()) ?: return null
		val (tag, monat, jahr) = treffer.destructured.toList().map { it.toInt() }
		return try {
			Datum(jahr, monat, tag)
		}
		catch (e: IllegalArgumentException) {
			null
		}
	}
}
