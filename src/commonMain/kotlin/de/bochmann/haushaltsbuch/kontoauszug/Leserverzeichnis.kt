package de.bochmann.haushaltsbuch.kontoauszug

import de.bochmann.haushaltsbuch.kontoauszug.ing.IngCsvLeser
import de.bochmann.haushaltsbuch.kontoauszug.ing.IngKontoauszugPdfLeser
import de.bochmann.haushaltsbuch.kontoauszug.ing.IngUmsatzanzeigePdfLeser
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Leser

/** Alle Leser. Die Reihenfolge zählt, wenn zwei Leser dieselbe Datei erkennen: Es liest der erste. */
internal object 	Leserverzeichnis {
	val ALLE: List<Leser> = listOf(IngCsvLeser, IngUmsatzanzeigePdfLeser, IngKontoauszugPdfLeser)
}
