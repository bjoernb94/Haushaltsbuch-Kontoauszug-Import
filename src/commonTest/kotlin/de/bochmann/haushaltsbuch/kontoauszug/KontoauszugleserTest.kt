package de.bochmann.haushaltsbuch.kontoauszug

import de.bochmann.haushaltsbuch.kontoauszug.lesen.NichtLesbarException

import kotlin.test.Test
import kotlin.test.assertEquals

class KontoauszugleserTest {

	private val csv = "Umsatzanzeige;Datei erstellt am: 23.12.2026\nIBAN;DE00\n".encodeToByteArray()

	@Test
	fun ohneLeserIstJedesFormatUnbekannt() {
		assertEquals(Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT), Kontoauszugleser.lesen(csv, emptyList()))
	}

	@Test
	fun derPassendeLeserLiest() {
		val leser = listOf(
			TestLeser(Bank.FNZ, Dateiformat.PDF, kennung = "Umsatzanzeige"),
			TestLeser(Bank.DEUTSCHE_BANK, Dateiformat.CSV, kennung = "Buchungstag"),
			TestLeser(Bank.ING, Dateiformat.CSV, kennung = "Umsatzanzeige"),
		)

		assertEquals(
			Leseergebnis.Gelesen(TestLeser.ergebnis(Bank.ING, Dateiformat.CSV)),
			Kontoauszugleser.lesen(csv, leser),
		)
	}

	@Test
	fun keinLeserErkenntDieDatei() {
		val leser = listOf(TestLeser(Bank.ING, Dateiformat.CSV, kennung = "Buchungstag"))

		assertEquals(Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT), Kontoauszugleser.lesen(csv, leser))
	}

	@Test
	fun dateinameBestimmtNichtDasFormat() {
		assertEquals(
			Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT),
			Kontoauszugleser.lesen("auszug.csv", byteArrayOf(0, 1, 2, 3)),
		)
	}

	@Test
	fun grundAusDemLeser() {
		val leser = listOf(
			TestLeser(Bank.ING, Dateiformat.CSV, fehler = NichtLesbarException(Grund.PASSWORT, "Passwort")),
		)

		assertEquals(Leseergebnis.NichtGelesen(Grund.PASSWORT), Kontoauszugleser.lesen(csv, leser))
	}

	@Test
	fun fehlerBeimLesenWirdNichtLesbar() {
		val leser = listOf(TestLeser(Bank.ING, Dateiformat.CSV, fehler = IllegalStateException("kaputt")))

		assertEquals(Leseergebnis.NichtGelesen(Grund.NICHT_LESBAR), Kontoauszugleser.lesen(csv, leser))
	}
}
