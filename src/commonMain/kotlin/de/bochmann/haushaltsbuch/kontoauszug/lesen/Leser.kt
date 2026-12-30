package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import de.bochmann.haushaltsbuch.kontoauszug.Grund
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug

/**
 * Liest die Dateien einer Bank in einem Format. Jeder neue Leser kommt in `Leserverzeichnis.ALLE`; damit steht sein
 * Format auch im `Bankkatalog`.
 */
internal interface Leser {
	val bank: Bank
	val format: Dateiformat

	/** Ob die Datei von dieser Bank in diesem Format stammt. Prüft nur Merkmale, etwa den Kopf, und liest nicht alles. */
	fun erkennt(datei: Datei): Boolean

	/**
	 * Liest die Datei. Wirft [NichtLesbarException], wenn sie sich nicht lesen lässt.
	 *
	 * Meldungen von Exceptions enthalten keine Inhalte der Datei, also weder IBAN noch Namen noch Beträge.
	 */
	fun lesen(datei: Datei): Kontoauszug
}

/**
 * Eine Datei, wie sie die [Leser] bekommen. Den Text einer PDF liest sie erst bei Bedarf aus, und nur einmal, auch
 * wenn mehrere Leser ihn prüfen.
 *
 * @param pdfAuslesen liest den Text einer PDF; Tests geben hier Text ohne echte PDF vor.
 */
internal class Datei(
	val inhalt: ByteArray,
	pdfAuslesen: (ByteArray) -> Pdfdokument = ::pdfAuslesen,
) {

	/** Der Text der PDF. Wirft [NichtLesbarException], auch mit [Grund.PASSWORT]. */
	val pdf: Pdfdokument by lazy { pdfAuslesen(inhalt) }
}

/** Eine Datei lässt sich nicht lesen. Die [meldung] enthält keine Inhalte der Datei. */
internal class NichtLesbarException(val grund: Grund, val meldung: String) : Exception(meldung)

/** Wirft [NichtLesbarException] mit [Grund.NICHT_LESBAR]. Die [meldung] enthält keine Inhalte der Datei. */
internal fun nichtLesbar(meldung: String): Nothing = throw NichtLesbarException(Grund.NICHT_LESBAR, meldung)

/** Führt [lesen] für die Seite [nummer] aus; scheitert es, nennt die Meldung die Seite, etwa „Seite 2: …“. */
internal inline fun <T> aufSeite(nummer: Int, lesen: () -> T): T = try {
	lesen()
}
catch (e: NichtLesbarException) {
	throw NichtLesbarException(e.grund, "Seite $nummer: ${e.meldung}")
}

/** Wirft [NichtLesbarException] mit [Grund.ZU_UMFANGREICH]. Die [meldung] enthält keine Inhalte der Datei. */
internal fun zuUmfangreich(meldung: String): Nothing = throw NichtLesbarException(Grund.ZU_UMFANGREICH, meldung)
