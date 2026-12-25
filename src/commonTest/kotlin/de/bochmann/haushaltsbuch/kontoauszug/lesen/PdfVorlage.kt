package de.bochmann.haushaltsbuch.kontoauszug.lesen

/**
 * Inhalt einer PDF für Tests, Seite für Seite: wo welcher Text steht. In `commonTest` wird daraus direkt der Text,
 * den sonst [pdfAuslesen] liefert; in `jvmTest` wird daraus mit PDFBox eine echte PDF.
 */
internal class PdfVorlage(val seiten: List<List<Text>>) {

	/**
	 * Ein Text auf einer Seite, Maße in Punkt von der linken oberen Ecke.
	 *
	 * @property x linker Rand oder, wenn [rechtsbuendig], rechter Rand.
	 * @property oben Höhe der Grundlinie.
	 * @property gedreht um 90 Grad gedreht, wie die Kennzeichen am Rand echter Auszüge.
	 */
	data class Text(
		val text: String,
		val x: Double,
		val oben: Double,
		val groesse: Double = 9.0,
		val fett: Boolean = false,
		val rechtsbuendig: Boolean = false,
		val gedreht: Boolean = false,
	)

	/** Der Text, wie ihn [pdfAuslesen] liefern würde. Breiten sind geschätzt; rechtsbündiger Text endet genau bei x. */
	fun dokument(): Pdfdokument = Pdfdokument(
		seiten.map { texte ->
			Pdfseite(
				texte.filterNot { it.gedreht }.map { text ->
					val breite = text.text.length * text.groesse * 0.5
					val links = if (text.rechtsbuendig) text.x - breite else text.x
					Textstueck(text.text, links, links + breite, text.oben, text.groesse, text.fett)
				},
			)
		},
	)

	/** Eine Datei, deren PDF-Text diese Vorlage ist, ohne echte PDF. */
	fun datei(): Datei = Datei("%PDF-1.7\n".encodeToByteArray()) { dokument() }
}
