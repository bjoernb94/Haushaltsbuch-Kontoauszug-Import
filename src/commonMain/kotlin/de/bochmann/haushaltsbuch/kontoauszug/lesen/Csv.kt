package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Grund

/** Zerlegt CSV in Zeilen und Felder. */
internal object Csv {

	/**
	 * Zerlegt [text] in Zeilen mit Feldern. Felder in Anführungszeichen dürfen [trenner], Zeilenumbrüche und
	 * verdoppelte Anführungszeichen enthalten. Zeilenenden LF oder CRLF. Leere Zeilen bleiben als eine Zeile mit einem
	 * leeren Feld erhalten, damit die Zeilennummern stimmen.
	 *
	 * Wirft [NichtLesbarException], wenn ein Anführungszeichen nicht geschlossen wird.
	 */
	fun zerlegen(text: String, trenner: Char = ';'): List<List<String>> {
		val zeilen = mutableListOf<List<String>>()
		var felder = mutableListOf<String>()
		val feld = StringBuilder()
		var inAnfuehrung = false
		var i = 0
		while (i < text.length) {
			val zeichen = text[i]
			when {
				inAnfuehrung && zeichen == '"' && text.getOrNull(i + 1) == '"' -> {
					feld.append('"')
					i++
				}
				inAnfuehrung && zeichen == '"' -> inAnfuehrung = false
				inAnfuehrung -> feld.append(zeichen)
				zeichen == '"' && feld.isEmpty() -> inAnfuehrung = true
				zeichen == trenner -> {
					felder.add(feld.toString())
					feld.clear()
				}
				zeichen == '\r' && text.getOrNull(i + 1) == '\n' -> Unit
				zeichen == '\n' -> {
					felder.add(feld.toString())
					feld.clear()
					zeilen.add(felder)
					felder = mutableListOf()
				}
				else -> feld.append(zeichen)
			}
			i++
		}
		if (inAnfuehrung) throw NichtLesbarException(Grund.NICHT_LESBAR, "Ein Anführungszeichen wird nicht geschlossen.")
		if (feld.isNotEmpty() || felder.isNotEmpty()) {
			felder.add(feld.toString())
			zeilen.add(felder)
		}
		return zeilen
	}
}
