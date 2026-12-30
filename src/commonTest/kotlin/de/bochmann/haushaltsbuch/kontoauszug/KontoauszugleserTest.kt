package de.bochmann.haushaltsbuch.kontoauszug

import de.bochmann.haushaltsbuch.kontoauszug.lesen.NichtLesbarException

import kotlin.test.Test
import kotlin.test.assertEquals

class KontoauszugleserTest {

	private val csv = "Umsatzanzeige;Datei erstellt am: 23.12.2026\nIBAN;DE00\n".encodeToByteArray()

	@Test
	fun ohneLeserIstJedesFormatUnbekannt() {
		assertEquals(
			Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT, "Kein Leser erkennt die Datei als CSV."),
			Kontoauszugleser.lesen(csv, emptyList()),
		)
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

		assertEquals(Grund.UNBEKANNTES_FORMAT, Kontoauszugleser.lesen(csv, leser).grund())
	}

	@Test
	fun dateinameBestimmtNichtDasFormat() {
		assertEquals(
			Leseergebnis.NichtGelesen(Grund.UNBEKANNTES_FORMAT, "Die Datei ist weder PDF noch CSV noch camt.053."),
			Kontoauszugleser.lesen("auszug.csv", byteArrayOf(0, 1, 2, 3)),
		)
	}

	@Test
	fun grundUndMeldungAusDemLeser() {
		val leser = listOf(
			TestLeser(Bank.ING, Dateiformat.CSV, fehler = NichtLesbarException(Grund.PASSWORT, "Passwort")),
		)

		assertEquals(Leseergebnis.NichtGelesen(Grund.PASSWORT, "Passwort"), Kontoauszugleser.lesen(csv, leser))
	}

	@Test
	fun fehlerBeimLesenWirdNichtLesbarOhneSeineMeldung() {
		val leser = listOf(TestLeser(Bank.ING, Dateiformat.CSV, fehler = IllegalStateException("IBAN DE02…")))

		assertEquals(
			Leseergebnis.NichtGelesen(Grund.NICHT_LESBAR, "Unerwarteter Fehler beim Lesen: IllegalStateException."),
			Kontoauszugleser.lesen(csv, leser),
		)
	}
}
