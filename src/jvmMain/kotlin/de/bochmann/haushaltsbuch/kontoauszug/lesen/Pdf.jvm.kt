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
internal actual fun pdfAuslesen(inhalt: ByteArray): Pdfdokument = pdfAuslesen(inhalt, Pdfgrenzen())

/** Wie [pdfAuslesen], mit anderen [grenzen]; über einer Grenze `Grund.ZU_UMFANGREICH`. */
internal fun pdfAuslesen(inhalt: ByteArray, grenzen: Pdfgrenzen): Pdfdokument {
	val pruefung = Entpackpruefung(grenzen)
	pruefung.vorDemLaden(inhalt)
	val cache = BegrenzterStreamCache(grenzen.bytesJeStrom)
	fun cacheVoll() {
		if (cache.voll) zuUmfangreich("Der Speicher zum Lesen der PDF reicht nicht.")
	}
	val dokument = try {
		Loader.loadPDF(inhalt, "", null, null) { cache }
	}
	catch (e: InvalidPasswordException) {
		throw NichtLesbarException(Grund.PASSWORT, "Die PDF ist mit einem Passwort geschützt.")
	}
	catch (e: IOException) {
		cacheVoll()
		nichtLesbar("Die PDF lässt sich nicht öffnen.")
	}
	return dokument.use {
		if (it.numberOfPages > grenzen.seiten) zuUmfangreich("Die PDF hat zu viele Seiten.")
		try {
			pruefung.nachDemLaden(it.document)
			Stuecke(grenzen).seiten(it).also { cacheVoll() }
		}
		catch (e: IOException) {
			cacheVoll()
			throw e
		}
	}
}

/**
 * Sammelt die Wörter, die PDFBox beim Auslesen schreibt, statt Text zu schreiben. PDFBox trennt Wörter an
 * Leerzeichen-Lücken; ein Wechsel zwischen fett und normal oder der Schriftgröße trennt hier zusätzlich. So wird eine
 * hochgestellte Fußnote, die ohne Lücke an einem Betrag hängt, ein eigenes Stück.
 */
private class Stuecke(private val grenzen: Pdfgrenzen) : PDFTextStripper() {

	private var seite = mutableListOf<Textstueck>()
	private var zeichen = 0
	private var stuecke = 0

	init {
		sortByPosition = true
	}

	fun seiten(dokument: PDDocument): Pdfdokument {
		val seiten = (1..dokument.numberOfPages).map { nummer ->
			seite = mutableListOf()
			zeichen = 0
			startPage = nummer
			endPage = nummer
			getText(dokument)
			Pdfseite(seite)
		}
		return Pdfdokument(seiten)
	}

	/** Jedes Zeichen kommt hier an, bevor PDFBox die Zeichen der Seite sammelt und sortiert. */
	override fun processTextPosition(text: TextPosition) {
		if (++zeichen > grenzen.zeichenJeSeite) zuUmfangreich("Eine Seite der PDF hat zu viele Zeichen.")
		super.processTextPosition(text)
	}

	override fun writeString(text: String, textPositions: List<TextPosition>) {
		// Nur waagerechter Text; gedrehter steht am Rand und gehört nicht zum Auszug.
		val waagerecht = textPositions.filter { it.dir == 0f }
		var anfang = 0
		for (i in 1..waagerecht.size) {
			if (i == waagerecht.size || !gleicheSchrift(waagerecht[i], waagerecht[anfang])) {
				stueck(waagerecht.subList(anfang, i))?.let {
					if (++stuecke > grenzen.textstuecke) zuUmfangreich("Die PDF hat zu viele Textstücke.")
					seite += it
				}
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

	private fun gleicheSchrift(eins: TextPosition, zwei: TextPosition): Boolean =
		fett(eins.font) == fett(zwei.font) && eins.fontSizeInPt == zwei.fontSizeInPt

	private fun fett(schrift: PDFont?): Boolean {
		if (schrift == null) return false
		val beschreibung = schrift.fontDescriptor
		return "bold" in schrift.name.orEmpty().lowercase() ||
			beschreibung?.isForceBold == true ||
			(beschreibung?.fontWeight ?: 0f) >= 600f
	}
}
