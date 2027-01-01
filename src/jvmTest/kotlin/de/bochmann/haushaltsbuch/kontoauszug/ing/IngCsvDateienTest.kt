package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Buchung
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import de.bochmann.haushaltsbuch.kontoauszug.Datum
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszugleser
import de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis
import de.bochmann.haushaltsbuch.kontoauszug.Zeitraum
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Liest die anonymisierten Exporte der ING aus `src/jvmTest/resources/ing` über die öffentliche Schnittstelle. Aufbau,
 * Zeichensatz und Kopf wie in echten Exporten, alle Inhalte erfunden.
 */
class IngCsvDateienTest {

	private fun lesen(datei: String): Kontoauszug {
		val inhalt = checkNotNull(javaClass.getResourceAsStream("/ing/$datei")) { datei }.use { it.readBytes() }
		val ergebnis = Kontoauszugleser.lesen(datei, inhalt)
		check(ergebnis is Leseergebnis.Gelesen) { "$datei: $ergebnis" }
		return ergebnis.kontoauszug
	}

	private fun summe(buchungen: List<Buchung>): Long = buchungen.sumOf { it.betrag.kleinsteEinheit }

	private val giro = listOf(
		Buchung(
			Datum(2026, 11, 2), Betrag(-8500, 2), "Stadtwerke Musterstadt GmbH", "Abschlag Strom Vertrag 4711",
			buchungstext = "Lastschrift", mandat = null, referenz = null, gegenIban = null,
		),
		Buchung(
			Datum(2026, 11, 2),
			Betrag(-420, 2),
			"VISA BAECKEREI SCHOENBROT",
			"NR XXXX 1234 MUSTERSTADT DE KAUFUMSATZ 31.10 4.20 123456 ARN00000000000000000000000 Apple Pay",
			buchungstext = "Lastschrift", mandat = null, referenz = null, gegenIban = null,
		),
		Buchung(
			Datum(2026, 11, 5),
			Betrag(-124999, 2),
			"PayPal Europe S.a.r.l. et Cie S.C.A",
			// Das Leerzeichen in „Musterl aden“ setzt die ING beim Verbinden der Zeilen; es bleibt.
			"1000000000001/PP.1234.PP/. Musterl aden GmbH, Ihr Einkauf bei Musterladen GmbH",
			buchungstext = "Lastschrift", mandat = null, referenz = "1000000000001", gegenIban = null,
		),
		Buchung(
			Datum(2026, 11, 5), Betrag(-123, 2), null, "Sollzinsen",
			buchungstext = "Abschluss", mandat = null, referenz = null, gegenIban = null,
		),
		Buchung(
			Datum(2026, 11, 15), Betrag(345678, 2), "Muster AG", "Gehalt November 2026",
			buchungstext = "Gehalt/Rente", mandat = null, referenz = null, gegenIban = null,
		),
		Buchung(
			Datum(2026, 11, 15), Betrag(-50000, 2), "Erika Mustermann", "Sparen",
			buchungstext = "Dauerauftrag / Terminueberweisung", mandat = null, referenz = null, gegenIban = null,
		),
		Buchung(
			Datum(2026, 11, 20), Betrag(2500, 2), "Jörg Müller", "Danke fürs Auslegen",
			buchungstext = "Echtzeitüberweisung", mandat = null, referenz = null, gegenIban = null,
		),
		Buchung(
			Datum(2026, 11, 28), Betrag(-10000, 2), "Musterbank Depot", "Sparplan ETF Depot 0000000001",
			buchungstext = "Wertpapierkauf", mandat = null, referenz = null, gegenIban = null,
		),
	)

	@Test
	fun giroMitSaldo() {
		val auszug = lesen("giro_mitsaldo.csv")

		assertEquals(
			Kontoauszug(
				bank = Bank.ING,
				format = Dateiformat.CSV,
				iban = "DE02500105170137075030",
				waehrung = "EUR",
				// Von der ersten bis zur letzten Buchung, nicht der Zeitraum aus dem Kopf.
				zeitraum = Zeitraum(Datum(2026, 11, 2), Datum(2026, 11, 28)),
				anfangssaldo = Betrag(25000, 2),
				// Saldo der neuesten Buchung, nicht der heutige Kontostand aus dem Kopf (2.000,00).
				endsaldo = Betrag(179136, 2),
				buchungen = giro,
			),
			auszug,
		)
		assertEquals(auszug.endsaldo!!.kleinsteEinheit - auszug.anfangssaldo!!.kleinsteEinheit, summe(auszug.buchungen))
	}

	@Test
	fun giroOhneSaldo() {
		assertEquals(
			Kontoauszug(
				bank = Bank.ING,
				format = Dateiformat.CSV,
				iban = "DE02500105170137075030",
				waehrung = "EUR",
				zeitraum = Zeitraum(Datum(2026, 11, 2), Datum(2026, 11, 28)),
				anfangssaldo = null,
				endsaldo = null,
				buchungen = giro,
			),
			lesen("giro_ohnesaldo.csv"),
		)
	}

	@Test
	fun tagesgeldMitSaldo() {
		val auszug = lesen("tagesgeld_mitsaldo.csv")

		assertEquals("DE94500105175550001234", auszug.iban)
		assertEquals(Zeitraum(Datum(2025, 12, 30), Datum(2026, 11, 30)), auszug.zeitraum)
		assertEquals(Betrag(1000000, 2), auszug.anfangssaldo)
		assertEquals(Betrag(976801, 2), auszug.endsaldo)
		assertEquals(5, auszug.buchungen.size)
		assertEquals(
			Buchung(
				Datum(2025, 12, 30), Betrag(1234, 2), null, null,
				buchungstext = "Abschluss", mandat = null, referenz = null, gegenIban = null,
			),
			auszug.buchungen.first(),
		)
		assertEquals(auszug.endsaldo!!.kleinsteEinheit - auszug.anfangssaldo!!.kleinsteEinheit, summe(auszug.buchungen))
	}

	@Test
	fun tagesgeldOhneSaldo() {
		val mit = lesen("tagesgeld_mitsaldo.csv")
		val ohne = lesen("tagesgeld_ohnesaldo.csv")

		assertEquals(mit.copy(anfangssaldo = null, endsaldo = null), ohne)
	}

	@Test
	fun exportOhneBuchungen() {
		val auszug = lesen("tagesgeld_leer.csv")

		assertEquals("DE94500105175550001234", auszug.iban)
		assertEquals("EUR", auszug.waehrung)
		assertNull(auszug.zeitraum)
		assertNull(auszug.anfangssaldo)
		assertNull(auszug.endsaldo)
		assertEquals(emptyList(), auszug.buchungen)
	}
}
