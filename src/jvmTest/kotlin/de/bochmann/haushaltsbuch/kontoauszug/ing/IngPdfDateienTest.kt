package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Grund
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszugleser
import de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis
import de.bochmann.haushaltsbuch.kontoauszug.lesen.PdfErzeuger
import de.bochmann.haushaltsbuch.kontoauszug.lesen.PdfVorlage
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Liest PDFs der ING über die öffentliche Schnittstelle, mit dem Auslesen durch PDFBox. Die PDFs entstehen aus den
 * Vorlagen in [IngPdfVorlagen]: Lage der Texte wie in echten Dateien, alle Inhalte erfunden.
 */
class IngPdfDateienTest {

	private fun lesen(vorlage: PdfVorlage, passwort: String? = null): Leseergebnis =
		Kontoauszugleser.lesen("auszug.pdf", PdfErzeuger.pdf(vorlage, passwort))

	@Test
	fun umsatzanzeige() {
		assertEquals(
			Leseergebnis.Gelesen(IngUmsatzanzeigePdfLeserTest.Beispiele.GIRO),
			lesen(IngUmsatzanzeigePdfLeserTest.Beispiele.giro(mitSaldo = true)),
		)
	}

	@Test
	fun kontoauszug() {
		assertEquals(
			Leseergebnis.Gelesen(IngKontoauszugPdfLeserTest.Beispiele.NOVEMBER),
			lesen(IngKontoauszugPdfLeserTest.Beispiele.november()),
		)
	}

	/** PDFBox hängt die hochgestellte Fußnote ohne Lücke an den Betrag; sie ist kleiner und wird abgetrennt. */
	@Test
	fun kontoauszugMitFussnoteAmBetrag() {
		val ergebnis = lesen(IngKontoauszugPdfLeserTest.Beispiele.mitFussnote())

		check(ergebnis is Leseergebnis.Gelesen) { ergebnis.toString() }
		assertEquals(IngKontoauszugPdfLeserTest.Beispiele.MIT_FUSSNOTE, ergebnis.kontoauszug.buchungen)
	}

	@Test
	fun mitPasswort() {
		assertEquals(
			Leseergebnis.NichtGelesen(Grund.PASSWORT),
			lesen(IngKontoauszugPdfLeserTest.Beispiele.november(), passwort = "geheim"),
		)
	}

	@Test
	fun kaputtOderFremd() {
		assertEquals(
			Leseergebnis.NichtGelesen(Grund.NICHT_LESBAR),
			Kontoauszugleser.lesen("auszug.pdf", "%PDF-1.7\nkaputt".encodeToByteArray()),
		)
		assertEquals(
			Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT),
			lesen(PdfVorlage(listOf(listOf(PdfVorlage.Text("Rechnung", 70.0, 100.0))))),
		)
	}
}
