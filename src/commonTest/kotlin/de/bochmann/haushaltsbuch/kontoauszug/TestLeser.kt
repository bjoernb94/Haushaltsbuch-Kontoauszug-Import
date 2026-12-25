package de.bochmann.haushaltsbuch.kontoauszug

import de.bochmann.haushaltsbuch.kontoauszug.lesen.Datei
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Leser

/** Leser für Tests: erkennt Dateien, die mit [kennung] beginnen, und liefert [ergebnis] oder wirft [fehler]. */
internal class TestLeser(
	override val bank: Bank,
	override val format: Dateiformat,
	private val kennung: String = "",
	private val fehler: Exception? = null,
) : Leser {

	override fun erkennt(datei: Datei): Boolean = datei.inhalt.decodeToString().startsWith(kennung)

	override fun lesen(datei: Datei): Kontoauszug {
		fehler?.let { throw it }
		return ergebnis(bank, format)
	}

	companion object {
		fun ergebnis(bank: Bank, format: Dateiformat): Kontoauszug = Kontoauszug(
			bank = bank,
			format = format,
			iban = null,
			waehrung = "EUR",
			zeitraum = null,
			anfangssaldo = null,
			endsaldo = null,
			buchungen = emptyList(),
		)
	}
}
