package de.bochmann.haushaltsbuch.kontoauszug

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class DatumTest {

	@Test
	fun isoAlsText() {
		assertEquals("2026-01-05", Datum(2026, 1, 5).toString())
		assertEquals("0099-12-31", Datum(99, 12, 31).toString())
	}

	@Test
	fun schaltjahre() {
		Datum(2024, 2, 29)
		Datum(2000, 2, 29)
		assertFailsWith<IllegalArgumentException> { Datum(2026, 2, 29) }
		assertFailsWith<IllegalArgumentException> { Datum(1900, 2, 29) }
	}

	@Test
	fun ungueltigeTage() {
		assertFailsWith<IllegalArgumentException> { Datum(2026, 4, 31) }
		assertFailsWith<IllegalArgumentException> { Datum(2026, 13, 1) }
		assertFailsWith<IllegalArgumentException> { Datum(2026, 1, 0) }
		assertFailsWith<IllegalArgumentException> { Datum(0, 1, 1) }
	}

	@Test
	fun reihenfolge() {
		assertTrue(Datum(2025, 12, 31) < Datum(2026, 1, 1))
		assertTrue(Datum(2026, 1, 31) < Datum(2026, 2, 1))
		assertTrue(Datum(2026, 2, 1) < Datum(2026, 2, 2))
	}

	@Test
	fun zeitraumEndetNichtVorDemBeginn() {
		Zeitraum(Datum(2026, 1, 1), Datum(2026, 1, 1))
		assertFailsWith<IllegalArgumentException> { Zeitraum(Datum(2026, 1, 2), Datum(2026, 1, 1)) }
	}

	@Test
	fun betragOhneNegativeNachkommastellen() {
		Betrag(-1234, 2)
		assertFailsWith<IllegalArgumentException> { Betrag(1, -1) }
	}
}
