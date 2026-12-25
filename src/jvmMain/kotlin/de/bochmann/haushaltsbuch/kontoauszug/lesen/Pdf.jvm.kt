package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Grund
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.pdmodel.font.PDFont
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.io.IOException

/** Liest den Text mit Apache PDFBox, Seite für Seite, als Stücke mit Lage, Schriftgröße und ob fett. */
internal actual fun pdfAuslesen(inhalt: ByteArray): Pdfdokument {
	val dokument = try {
		Loader.loadPDF(inhalt)
	}
	catch (e: InvalidPasswordException) {
		throw NichtLesbarException(Grund.PASSWORT, "Die PDF ist mit einem Passwort geschützt.")
	}
	catch (e: IOException) {
		nichtLesbar("Die PDF lässt sich nicht öffnen.")
	}
	return dokument.use { Stuecke().seiten(it) }
}

/**
 * Sammelt die Wörter, die PDFBox beim Auslesen schreibt, statt Text zu schreiben. PDFBox trennt Wörter an
 * Leerzeichen-Lücken; ein Wechsel zwischen fett und normal trennt hier zusätzlich.
 */
private class Stuecke : PDFTextStripper() {

	private var seite = mutableListOf<Textstueck>()

	init {
		sortByPosition = true
	}

	fun seiten(dokument: PDDocument): Pdfdokument {
		val seiten = (1..dokument.numberOfPages).map { nummer ->
			seite = mutableListOf()
			startPage = nummer
			endPage = nummer
			getText(dokument)
			Pdfseite(seite)
		}
		return Pdfdokument(seiten)
	}

	override fun writeString(text: String, textPositions: List<TextPosition>) {
		// Nur waagerechter Text; gedrehter steht am Rand und gehört nicht zum Auszug.
		val waagerecht = textPositions.filter { it.dir == 0f }
		var anfang = 0
		for (i in 1..waagerecht.size) {
			if (i == waagerecht.size || fett(waagerecht[i].font) != fett(waagerecht[anfang].font)) {
				stueck(waagerecht.subList(anfang, i))?.let { seite += it }
				anfang = i
			}
		}
	}

	private fun stueck(positionen: List<TextPosition>): Textstueck? {
		val text = positionen.joinToString("") { it.unicode ?: "" }
		if (text.isBlank()) return null
		val erste = positionen.first()
		val letzte = positionen.last()
		return Textstueck(
			text = text,
			links = erste.xDirAdj.toDouble(),
			rechts = (letzte.xDirAdj + letzte.widthDirAdj).toDouble(),
			oben = erste.yDirAdj.toDouble(),
			groesse = erste.fontSizeInPt.toDouble(),
			fett = fett(erste.font),
		)
	}

	private fun fett(schrift: PDFont?): Boolean {
		if (schrift == null) return false
		val beschreibung = schrift.fontDescriptor
		return "bold" in schrift.name.orEmpty().lowercase() ||
			beschreibung?.isForceBold == true ||
			(beschreibung?.fontWeight ?: 0f) >= 600f
	}
}
