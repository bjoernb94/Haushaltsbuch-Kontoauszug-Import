package de.bochmann.haushaltsbuch.kontoauszug.lesen

import org.apache.pdfbox.cos.COSArray
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.encryption.AccessPermission
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.apache.pdfbox.util.Matrix
import java.io.ByteArrayOutputStream
import kotlin.math.PI

/** Schreibt eine [PdfVorlage] mit PDFBox als echte PDF, in Helvetica. */
internal object PdfErzeuger {

	fun pdf(vorlage: PdfVorlage, passwort: String? = null): ByteArray = PDDocument().use { dokument ->
		val normal = PDType1Font(Standard14Fonts.FontName.HELVETICA)
		val fett = PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD)
		for (texte in vorlage.seiten) {
			val seite = PDPage(PDRectangle.A4)
			dokument.addPage(seite)
			val hoehe = seite.mediaBox.height
			PDPageContentStream(dokument, seite).use { inhalt ->
				for (text in texte) {
					val schrift = if (text.fett) fett else normal
					val breite = schrift.getStringWidth(text.text) / 1000 * text.groesse
					val x = if (text.rechtsbuendig) text.x - breite else text.x
					val y = hoehe - text.oben
					inhalt.beginText()
					inhalt.setFont(schrift, text.groesse.toFloat())
					if (text.gedreht) inhalt.setTextMatrix(Matrix.getRotateInstance(PI / 2, x.toFloat(), y.toFloat()))
					else inhalt.newLineAtOffset(x.toFloat(), y.toFloat())
					inhalt.showText(text.text)
					inhalt.endText()
				}
			}
		}
		if (passwort != null) {
			dokument.protect(StandardProtectionPolicy("eigentuemer", passwort, AccessPermission()))
		}
		ByteArrayOutputStream().also { dokument.save(it) }.toByteArray()
	}

	/**
	 * Eine PDF, deren Seiten je einen Inhaltsstrom aus so vielen Leerzeichen haben, wie [groessen] sagt, gepackt mit
	 * den [filtern] in dieser Reihenfolge (ohne Filter ungepackt). Mit [eigentuemerSchutz] verschlüsselt, aber ohne
	 * Passwort zum Öffnen.
	 */
	fun mitInhalt(groessen: List<Long>, filtern: List<COSName>, eigentuemerSchutz: Boolean = false): ByteArray =
		PDDocument().use { dokument ->
			val block = ByteArray(64 * 1024) { ' '.code.toByte() }
			for (groesse in groessen) {
				val seite = PDPage(PDRectangle.A4)
				dokument.addPage(seite)
				val strom = dokument.document.createCOSStream()
				val filter = if (filtern.isEmpty()) null else COSArray(filtern)
				(if (filter == null) strom.createOutputStream() else strom.createOutputStream(filter)).use { aus ->
					var rest = groesse
					while (rest > 0) {
						val n = minOf(rest, block.size.toLong()).toInt()
						aus.write(block, 0, n)
						rest -= n
					}
				}
				seite.cosObject.setItem(COSName.CONTENTS, strom)
			}
			if (eigentuemerSchutz) {
				dokument.protect(StandardProtectionPolicy("eigentuemer", "", AccessPermission()))
			}
			ByteArrayOutputStream().also { dokument.save(it) }.toByteArray()
		}
}
