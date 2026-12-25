package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Datum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class TextUndFormatTest {

	@Test
	fun dekodiertUtf8UndWindows1252() {
		assertEquals("Grüße", Text.dekodieren("\uFEFFGrüße".encodeToByteArray()))
		// "Grüße 5 €" in Windows-1252
		val bytes = byteArrayOf(0x47, 0x72, 0xFC.toByte(), 0xDF.toByte(), 0x65, 0x20, 0x35, 0x20, 0x80.toByte())
		assertEquals("Grüße 5 €", Text.dekodieren(bytes))
	}

	@Test
	fun bereinigt() {
		assertEquals("a b c", Text.bereinigt(" a \t b\r\n\u00A0c\u0007 "))
		assertNull(Text.bereinigt(""))
		assertNull(Text.bereinigt(" \t "))
	}

	@Test
	fun csvMitAnfuehrungszeichen() {
		assertEquals(
			listOf(listOf("a", "b;c", "d\"e"), listOf(""), listOf("f", "")),
			Csv.zerlegen("a;\"b;c\";\"d\"\"e\"\r\n\nf;"),
		)
		assertFailsWith<NichtLesbarException> { Csv.zerlegen("a;\"b") }
	}

	@Test
	fun betrag() {
		assertEquals(Betrag(-123456, 2), DeutschesFormat.betrag("-1.234,56"))
		assertEquals(Betrag(5, 1), DeutschesFormat.betrag("0,5"))
		assertEquals(Betrag(12, 0), DeutschesFormat.betrag("12"))
		assertEquals(Betrag(123456789, 2), DeutschesFormat.betrag("1.234.567,89"))
		assertEquals(Betrag(123456, 2), DeutschesFormat.betrag("1234,56"))
		assertNull(DeutschesFormat.betrag("1.23,45"))
		assertNull(DeutschesFormat.betrag("1,234.56"))
		assertNull(DeutschesFormat.betrag(""))
		assertNull(DeutschesFormat.betrag("1234567890123456789,00"))
	}

	@Test
	fun datum() {
		assertEquals(Datum(2026, 12, 24), DeutschesFormat.datum("24.12.2026"))
		assertNull(DeutschesFormat.datum("31.11.2026"))
		assertNull(DeutschesFormat.datum("2026-12-24"))
		assertNull(DeutschesFormat.datum("1.1.2026"))
	}
}
