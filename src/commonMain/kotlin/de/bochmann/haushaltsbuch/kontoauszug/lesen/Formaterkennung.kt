package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat

/** Erkennt das Format einer Datei an ihrem Inhalt. Welche Bank sie geschrieben hat, entscheiden danach die [Leser]. */
internal object Formaterkennung {

	/** So weit in die Datei wird geschaut. */
	private const val KOPF = 4096

	/** `%PDF-` darf laut PDF-Standard innerhalb der ersten 1024 Bytes stehen. */
	private const val PDF_KOPF = 1024

	fun erkennen(inhalt: ByteArray): Dateiformat? {
		val kopf = inhalt.copyOf(minOf(inhalt.size, KOPF))
		return when {
			enthaelt(kopf.copyOf(minOf(kopf.size, PDF_KOPF)), "%PDF-".encodeToByteArray()) -> Dateiformat.PDF
			0.toByte() in kopf -> null
			else -> textformat(text(kopf))
		}
	}

	private fun textformat(text: String): Dateiformat? {
		val ohneBom = text.removePrefix("\uFEFF").trimStart()
		return when {
			ohneBom.startsWith("<") -> if ("camt.053" in ohneBom) Dateiformat.CAMT_053 else null
			ohneBom.lineSequence().take(20).any { ';' in it || ',' in it || '\t' in it } -> Dateiformat.CSV
			else -> null
		}
	}

	/** Für die Erkennung genügen ASCII-Zeichen; Umlaute in UTF-8 oder ISO-8859-1 werden zu Ersatzzeichen. */
	private fun text(kopf: ByteArray): String = kopf.decodeToString()

	private fun enthaelt(daten: ByteArray, gesucht: ByteArray): Boolean =
		(0..daten.size - gesucht.size).any { start -> gesucht.indices.all { daten[start + it] == gesucht[it] } }
}
