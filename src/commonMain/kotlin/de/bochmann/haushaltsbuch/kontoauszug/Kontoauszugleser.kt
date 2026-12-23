package de.bochmann.haushaltsbuch.kontoauszug

import kotlin.jvm.JvmStatic

/** Liest eine Datei mit Kontoauszügen. */
public object Kontoauszugleser {

	/**
	 * Liest die Datei. Das Format wird am [inhalt] erkannt, nicht am [dateiname]; den vergeben die Nutzer.
	 *
	 * Wirft keine Exception für kaputte oder fremde Dateien, sondern gibt dann [Leseergebnis.NichtGelesen] zurück.
	 *
	 * @param dateiname Name der Datei, wie hochgeladen. Er bestimmt nicht das Format.
	 */
	@JvmStatic
	@Suppress("UNUSED_PARAMETER")
	public fun lesen(dateiname: String, inhalt: ByteArray): Leseergebnis = lesen(inhalt, Leserverzeichnis.ALLE)

	internal fun lesen(inhalt: ByteArray, leser: List<Leser>): Leseergebnis {
		val format = Formaterkennung.erkennen(inhalt) ?: return Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT)
		return try {
			val passender = leser.firstOrNull { it.format == format && it.erkennt(inhalt) }
				?: return Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT)
			Leseergebnis.Gelesen(passender.lesen(inhalt))
		}
		catch (e: NichtLesbarException) {
			Leseergebnis.NichtGelesen(e.grund)
		}
		// Ein Fehler beim Lesen einer Datei ist ein Ergebnis, kein Absturz (Backend: der Import läuft weiter).
		catch (e: Exception) {
			Leseergebnis.NichtGelesen(Grund.NICHT_LESBAR)
		}
	}
}
