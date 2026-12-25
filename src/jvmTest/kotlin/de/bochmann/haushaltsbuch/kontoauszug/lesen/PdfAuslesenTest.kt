package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Grund
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PdfAuslesenTest {

	private val vorlage = PdfVorlage(
		listOf(
			listOf(
				PdfVorlage.Text("Lastschrift", 141.6, 400.0, 10.0, fett = true),
				PdfVorlage.Text("Muster AG", 195.0, 400.2, 10.0),
				PdfVorlage.Text("-1,00 €", 552.8, 400.0, 10.0, rechtsbuendig = true),
				PdfVorlage.Text("gedreht am Rand", 20.0, 600.0, 9.0, gedreht = true),
			),
			listOf(PdfVorlage.Text("Zweite Seite", 70.8, 100.0, 8.0)),
		),
	)

	@Test
	fun stueckeMitLageSchriftgroesseUndFett() {
		val seiten = pdfAuslesen(PdfErzeuger.pdf(vorlage)).seiten

		assertEquals(2, seiten.size)
		val zeile = seiten[0].zeilen.single()
		assertEquals(listOf("Lastschrift", "Muster AG", "-1,00 €"), zeile.stuecke.map { it.text })
		assertEquals(listOf(true, false, false), zeile.stuecke.map { it.fett })
		assertEquals(141.6, zeile.stuecke[0].links, 0.5)
		assertEquals(400.0, zeile.stuecke[0].oben, 0.5)
		assertEquals(552.8, zeile.stuecke[2].rechts, 0.5)
		assertEquals(10.0, zeile.stuecke[0].groesse, 0.1)
		assertEquals("Zweite Seite", seiten[1].zeilen.single().text)
	}

	@Test
	fun mitPasswort() {
		val fehler = assertFailsWith<NichtLesbarException> { pdfAuslesen(PdfErzeuger.pdf(vorlage, passwort = "geheim")) }

		assertEquals(Grund.PASSWORT, fehler.grund)
	}

	@Test
	fun kaputt() {
		val fehler = assertFailsWith<NichtLesbarException> { pdfAuslesen("%PDF-1.7\nkaputt".encodeToByteArray()) }

		assertEquals(Grund.NICHT_LESBAR, fehler.grund)
		assertTrue(fehler.message.orEmpty().isNotEmpty())
	}
}
