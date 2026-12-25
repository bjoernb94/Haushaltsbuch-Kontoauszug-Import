package de.bochmann.haushaltsbuch.kontoauszug

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BankkatalogTest {

	@Test
	fun bankZurIbanFindetDieDreiBanken() {
		assertEquals(Bank.ING, Bankkatalog.bankZurIban("DE02500105170137075030"))
		assertEquals(Bank.DEUTSCHE_BANK, Bankkatalog.bankZurIban("DE12100700000123456789"))
		assertEquals(Bank.FNZ, Bankkatalog.bankZurIban("DE12700130000123456789"))
	}

	@Test
	fun bankZurIbanErlaubtLeerzeichenUndKleinschreibung() {
		assertEquals(Bank.ING, Bankkatalog.bankZurIban("de02 5001 0517 0137 0750 30"))
	}

	@Test
	fun bankZurIbanKenntAndereBankenNicht() {
		// Commerzbank
		assertNull(Bankkatalog.bankZurIban("DE89370400440532013000"))
		// ING Bank (Firmenkunden) und Postbank gehören nicht dazu.
		assertNull(Bankkatalog.bankZurIban("DE12500210000123456789"))
		assertNull(Bankkatalog.bankZurIban("DE12100100100123456789"))
	}

	@Test
	fun bankZurIbanNurFuerDeutscheIbans() {
		assertNull(Bankkatalog.bankZurIban("AT611904300234573201"))
		assertNull(Bankkatalog.bankZurIban("DE0250010517013707503"))
		assertNull(Bankkatalog.bankZurIban("DE02500105170137075030X"))
		assertNull(Bankkatalog.bankZurIban("DE025001051701370750AB"))
		assertNull(Bankkatalog.bankZurIban(""))
	}

	@Test
	fun bankenInFesterReihenfolge() {
		assertEquals(listOf(Bank.ING, Bank.DEUTSCHE_BANK, Bank.FNZ), Bankkatalog.banken())
	}

	@Test
	fun lesbareFormate() {
		assertEquals(listOf(Dateiformat.CSV, Dateiformat.PDF), Bankkatalog.lesbareFormate(Bank.ING))
		assertEquals(emptyList(), Bankkatalog.lesbareFormate(Bank.DEUTSCHE_BANK))
		assertEquals(emptyList(), Bankkatalog.lesbareFormate(Bank.FNZ))
	}

	@Test
	fun lesbareFormateKommenAusDenLesern() {
		val leser = listOf(
			TestLeser(Bank.ING, Dateiformat.PDF),
			TestLeser(Bank.ING, Dateiformat.CSV),
			TestLeser(Bank.ING, Dateiformat.CSV),
			TestLeser(Bank.FNZ, Dateiformat.CAMT_053),
		)

		assertEquals(listOf(Dateiformat.CSV, Dateiformat.PDF), Bankkatalog.lesbareFormate(Bank.ING, leser))
		assertEquals(emptyList(), Bankkatalog.lesbareFormate(Bank.DEUTSCHE_BANK, leser))
	}

	@Test
	fun quelleUndStandStehenFest() {
		assertTrue(Bankkatalog.QUELLE.startsWith("https://www.bundesbank.de/"))
		assertTrue(Bankkatalog.STAND.isNotBlank())
	}
}
