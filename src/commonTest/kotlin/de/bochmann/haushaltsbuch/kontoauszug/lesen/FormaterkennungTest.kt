package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FormaterkennungTest {

	private fun erkennen(text: String) = Formaterkennung.erkennen(text.encodeToByteArray())

	@Test
	fun pdf() {
		assertEquals(Dateiformat.PDF, erkennen("%PDF-1.7\n%âãÏÓ\n1 0 obj"))
		// Laut Standard darf vor dem Kopf etwas stehen.
		assertEquals(Dateiformat.PDF, Formaterkennung.erkennen(ByteArray(100) + "%PDF-1.4".encodeToByteArray()))
	}

	@Test
	fun camt053() {
		assertEquals(
			Dateiformat.CAMT_053,
			erkennen("\uFEFF<?xml version=\"1.0\"?>\n<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:camt.053.001.08\">"),
		)
	}

	@Test
	fun anderesXmlIstUnbekannt() {
		assertNull(erkennen("<?xml version=\"1.0\"?>\n<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pain.001\">"))
	}

	@Test
	fun csv() {
		assertEquals(Dateiformat.CSV, erkennen("Umsatzanzeige;Datei erstellt am: 23.12.2026\n"))
		assertEquals(Dateiformat.CSV, erkennen("Buchungstag,Betrag\n"))
	}

	@Test
	fun csvInIso88591() {
		// "Empfänger;Betrag" mit ä als einzelnem Byte 0xE4
		val inhalt = "Empf".encodeToByteArray() + byteArrayOf(0xE4.toByte()) + "nger;Betrag\n".encodeToByteArray()

		assertEquals(Dateiformat.CSV, Formaterkennung.erkennen(inhalt))
	}

	@Test
	fun unbekannt() {
		assertNull(erkennen(""))
		assertNull(erkennen("Nur ein Satz ohne Spalten."))
		assertNull(Formaterkennung.erkennen(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0)))
	}
}
