package de.bochmann.haushaltsbuch.kontoauszug.lesen

/** Text aus Dateien: Zeichensatz erkennen und Felder bereinigen. */
internal object Text {

	/**
	 * Dekodiert UTF-8, wenn die Bytes gültiges UTF-8 sind, sonst Windows-1252. Deutsche Banken schreiben CSV meist in
	 * ISO-8859-1; Windows-1252 deckt das ab und kennt dazu etwa das €-Zeichen. Ein BOM wird entfernt.
	 */
	fun dekodieren(inhalt: ByteArray): String {
		val text = try {
			inhalt.decodeToString(throwOnInvalidSequence = true)
		}
		catch (e: CharacterCodingException) {
			windows1252(inhalt)
		}
		return text.removePrefix("\uFEFF")
	}

	/**
	 * Steuerzeichen und Leerraum (auch geschützte Leerzeichen und Zeilenumbrüche) werden zu einem Leerzeichen, Anfang
	 * und Ende getrimmt. Leer wird `null`.
	 */
	fun bereinigt(feld: String): String? {
		val ergebnis = StringBuilder(feld.length)
		var leerraum = false
		for (zeichen in feld) {
			if (zeichen.isISOControl() || zeichen.isWhitespace()) {
				leerraum = true
				continue
			}
			if (leerraum && ergebnis.isNotEmpty()) ergebnis.append(' ')
			leerraum = false
			ergebnis.append(zeichen)
		}
		return ergebnis.toString().ifEmpty { null }
	}

	private fun windows1252(inhalt: ByteArray): String {
		val zeichen = CharArray(inhalt.size)
		for (i in inhalt.indices) {
			val wert = inhalt[i].toInt() and 0xFF
			zeichen[i] = if (wert in 0x80..0x9F) WINDOWS_1252[wert - 0x80] else wert.toChar()
		}
		return zeichen.concatToString()
	}

	/** 0x80 bis 0x9F in Windows-1252; nicht belegte Stellen bleiben Steuerzeichen und fallen beim Bereinigen weg. */
	private val WINDOWS_1252: CharArray = charArrayOf(
		'\u20AC', '\u0081', '\u201A', '\u0192', '\u201E', '\u2026', '\u2020', '\u2021',
		'\u02C6', '\u2030', '\u0160', '\u2039', '\u0152', '\u008D', '\u017D', '\u008F',
		'\u0090', '\u2018', '\u2019', '\u201C', '\u201D', '\u2022', '\u2013', '\u2014',
		'\u02DC', '\u2122', '\u0161', '\u203A', '\u0153', '\u009D', '\u017E', '\u0178',
	)
}
