package de.bochmann.haushaltsbuch.kontoauszug

import de.bochmann.haushaltsbuch.kontoauszug.lesen.Datei
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Formaterkennung
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Leser
import de.bochmann.haushaltsbuch.kontoauszug.lesen.NichtLesbarException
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

	internal fun lesen(inhalt: ByteArray, leser: List<Leser>): Leseergebnis = lesen(Datei(inhalt), leser)

	internal fun lesen(datei: Datei, leser: List<Leser>): Leseergebnis {
		val format = Formaterkennung.erkennen(datei.inhalt) ?: return Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT)
		return try {
			// Schon das Erkennen liest eine PDF aus; braucht sie ein Passwort, ist das der Grund.
			val passender = leser.firstOrNull { it.format == format && it.erkennt(datei) }
				?: return Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT)
			Leseergebnis.Gelesen(passender.lesen(datei))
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
