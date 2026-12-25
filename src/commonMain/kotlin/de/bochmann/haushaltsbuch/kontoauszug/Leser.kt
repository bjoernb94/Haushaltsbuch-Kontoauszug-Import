package de.bochmann.haushaltsbuch.kontoauszug

/**
 * Liest die Dateien einer Bank in einem Format. Jeder neue Leser kommt in [Leserverzeichnis.ALLE]; damit steht sein
 * Format auch im [Bankkatalog].
 */
internal interface Leser {
	val bank: Bank
	val format: Dateiformat

	/** Ob die Datei von dieser Bank in diesem Format stammt. Prüft nur Merkmale, etwa den Kopf, und liest nicht alles. */
	fun erkennt(inhalt: ByteArray): Boolean

	/**
	 * Liest die Datei. Wirft [NichtLesbarException], wenn sie sich nicht lesen lässt.
	 *
	 * Meldungen von Exceptions enthalten keine Inhalte der Datei, also weder IBAN noch Namen noch Beträge.
	 */
	fun lesen(inhalt: ByteArray): Kontoauszug
}

/** Alle Leser. Die Reihenfolge zählt, wenn zwei Leser dieselbe Datei erkennen: Es liest der erste. */
internal object Leserverzeichnis {
	val ALLE: List<Leser> = listOf(IngCsvLeser)
}

/** Eine Datei lässt sich nicht lesen. Die Meldung enthält keine Inhalte der Datei. */
internal class NichtLesbarException(val grund: Grund, meldung: String) : Exception(meldung)
