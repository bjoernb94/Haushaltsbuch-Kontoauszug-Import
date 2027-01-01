package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Buchung
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import de.bochmann.haushaltsbuch.kontoauszug.Datum
import de.bochmann.haushaltsbuch.kontoauszug.Grund
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszugleser
import de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis
import de.bochmann.haushaltsbuch.kontoauszug.Leserverzeichnis
import de.bochmann.haushaltsbuch.kontoauszug.Zeitraum
import de.bochmann.haushaltsbuch.kontoauszug.grund
import de.bochmann.haushaltsbuch.kontoauszug.ing.IngPdfVorlagen.Umsatz
import de.bochmann.haushaltsbuch.kontoauszug.lesen.PdfVorlage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class IngUmsatzanzeigePdfLeserTest {

	private fun lesen(vorlage: PdfVorlage): Leseergebnis = Kontoauszugleser.lesen(vorlage.datei(), Leserverzeichnis.ALLE)

	private fun gelesen(vorlage: PdfVorlage): Kontoauszug {
		val ergebnis = lesen(vorlage)
		check(ergebnis is Leseergebnis.Gelesen) { ergebnis.toString() }
		return ergebnis.kontoauszug
	}

	@Test
	fun girokontoMitSaldo() {
		assertEquals(Beispiele.GIRO, gelesen(Beispiele.giro(mitSaldo = true)))
	}

	@Test
	fun ohneSaldoFehlenDieSalden() {
		val auszug = gelesen(Beispiele.giro(mitSaldo = false))

		assertEquals(Beispiele.GIRO.copy(anfangssaldo = null, endsaldo = null), auszug)
	}

	@Test
	fun tagesgeldOhneName() {
		val auszug = gelesen(
			IngPdfVorlagen.umsatzanzeige(
				listOf(
					Umsatz("31.12.2025", null, "Abschluss", "+12,34 €", "5.012,34 €"),
					Umsatz("30.12.2025", "Erika Mustermann", "Überweisung", "+5.000,00 €", "5.000,00 €"),
				),
				iban = IngPdfVorlagen.IBAN_TAGESGELD,
				kontoname = "Tagesgeldkonto",
			),
		)

		assertEquals("DE94500105175550001234", auszug.iban)
		assertEquals(Betrag(0, 2), auszug.anfangssaldo)
		assertEquals(
			listOf(
				Buchung(
					Datum(2025, 12, 30), Betrag(500000, 2), "Erika Mustermann", null,
					buchungstext = "Überweisung", mandat = null, referenz = null, gegenIban = null,
				),
				Buchung(
					Datum(2025, 12, 31), Betrag(1234, 2), null, null,
					buchungstext = "Abschluss", mandat = null, referenz = null, gegenIban = null,
				),
			),
			auszug.buchungen,
		)
	}

	@Test
	fun ohneBuchungenWaehrungAusDemKopf() {
		val auszug = gelesen(IngPdfVorlagen.umsatzanzeige(emptyList(), mitSaldo = false, kopfsaldo = "5.406,55 €"))

		assertEquals("EUR", auszug.waehrung)
		assertNull(auszug.zeitraum)
		assertNull(auszug.anfangssaldo)
		assertEquals(emptyList(), auszug.buchungen)
	}

	@Test
	fun verwendungszweckUeberDenSeitenumbruch() {
		val auszug = gelesen(
			IngPdfVorlagen.umsatzanzeige(
				listOf(
					Umsatz(
						"02.11.2026", "Muster AG", "Gutschrift", "+1,00 €", "1,00 €",
						zweck = listOf("Erste Zeile", "zweite Zeile"),
						umbruchNach = 1,
					),
				),
			),
		)

		assertEquals("Erste Zeile zweite Zeile", auszug.buchungen.single().verwendungszweck)
		assertEquals("Gutschrift", auszug.buchungen.single().buchungstext)
	}

	@Test
	fun buchungstextWieInDerCsv() {
		val auszug = gelesen(
			IngPdfVorlagen.umsatzanzeige(
				listOf(
					Umsatz("02.11.2026", "Muster AG", null, "+1,00 €", "2,00 €", zweck = listOf("Ohne Buchungstext")),
					Umsatz("01.11.2026", "Erika Mustermann", "Dauerauftrag / Terminueberweisung", "+1,00 €", "1,00 €"),
				),
			),
		)

		assertEquals(listOf("Dauerauftrag / Terminueberweisung", null), auszug.buchungen.map { it.buchungstext })
		assertEquals(listOf(null, "Ohne Buchungstext"), auszug.buchungen.map { it.verwendungszweck })
		// Mandat, Referenz und IBAN der Gegenseite nennt die Umsatzanzeige nicht.
		assertEquals(
			listOf(null),
			auszug.buchungen.flatMap { listOf(it.mandat, it.referenz, it.gegenIban) }.distinct(),
		)
	}

	@Test
	fun aufsteigendSortiert() {
		val auszug = gelesen(
			IngPdfVorlagen.umsatzanzeige(
				listOf(
					Umsatz("01.11.2026", "Erste", "Lastschrift", "-1,00 €", "99,00 €"),
					Umsatz("02.11.2026", "Zweite", "Lastschrift", "-1,00 €", "98,00 €"),
				),
				sortierung = "- / Datum aufsteigend",
			),
		)

		assertEquals(listOf("Erste", "Zweite"), auszug.buchungen.map { it.name })
		assertEquals(Betrag(10000, 2), auszug.anfangssaldo)
		assertEquals(Betrag(9800, 2), auszug.endsaldo)
	}

	@Test
	fun andereBankIstUnbekannt() {
		assertEquals(
			Grund.UNBEKANNTES_FORMAT,
			lesen(IngPdfVorlagen.umsatzanzeige(emptyList(), bank = "Andere Bank")).grund(),
		)
	}

	@Test
	fun kaputteDateienSindNichtLesbar() {
		val gut = Umsatz("01.11.2026", "Muster AG", "Lastschrift", "-1,00 €", "99,00 €")

		fun mit(vararg umsaetze: Umsatz, sortierung: String = "- / Datum absteigend", transaktionen: String? = null) =
			lesen(
				IngPdfVorlagen.umsatzanzeige(
					umsaetze.toList(),
					sortierung = sortierung,
					transaktionen = transaktionen ?: umsaetze.size.toString(),
				),
			)

		assertEquals(Leseergebnis.Gelesen::class, mit(gut)::class)
		assertEquals(Grund.NICHT_LESBAR, mit(gut, transaktionen = "2").grund())
		assertEquals(Grund.NICHT_LESBAR, mit(gut, transaktionen = "viele").grund())
		assertEquals(Grund.NICHT_LESBAR, mit(gut, sortierung = "- / Betrag absteigend").grund())
		assertEquals(Grund.NICHT_LESBAR, mit(gut.copy(betrag = "-1,00 USD")).grund())
		assertEquals(Grund.NICHT_LESBAR, mit(gut.copy(saldo = "99,0x €")).grund())
		assertEquals(Grund.NICHT_LESBAR, mit(gut.copy(buchung = "31.11.2026")).grund())
		assertEquals(
			Grund.NICHT_LESBAR,
			mit(gut.copy(buchung = "02.11.2026"), gut.copy(buchung = "03.11.2026")).grund(),
		)
	}

	internal object Beispiele {

		/** Drei Umsätze auf zwei Seiten, der neueste zuerst. */
		fun giro(mitSaldo: Boolean): PdfVorlage {
			fun saldo(text: String) = text.takeIf { mitSaldo }
			return IngPdfVorlagen.umsatzanzeige(
				listOf(
					Umsatz(
						"20.11.2026", "PayPal Europe S.a.r.l. et Cie S.C.A", "Lastschrift", "-12,99 €", saldo("1.234,56 €"),
						// Wie in echten PDFs: die Stücke ohne Leerzeichen dazwischen.
						zweck = listOf("1000000000001/PP.1234.PP/. Musterladen GmbH, Ihr Einkauf bei", "MusterladenGmbH"),
					),
					Umsatz("15.11.2026", "Muster AG", "Gehalt/Rente", "+2.000,00 €", saldo("1.247,55 €"), listOf("Gehalt November")),
					Umsatz("15.11.2026", null, "Abschluss", "-2,45 €", saldo("-752,45 €")),
					Umsatz(
						"02.11.2026", "VISA BAECKEREI SCHOENBROT", "Lastschrift", "-4,20 €", saldo("-750,00 €"),
						zweck = listOf("NR XXXX 1234 MUSTERSTADT DEKAUFUMSATZ31.10", "4.20123456ARN00000000000000000000000Apple Pay"),
					),
				),
				mitSaldo = mitSaldo,
			)
		}

		val GIRO = Kontoauszug(
			bank = Bank.ING,
			format = Dateiformat.PDF,
			iban = "DE02500105170137075030",
			waehrung = "EUR",
			zeitraum = Zeitraum(Datum(2026, 11, 2), Datum(2026, 11, 20)),
			anfangssaldo = Betrag(-74580, 2),
			endsaldo = Betrag(123456, 2),
			buchungen = listOf(
				Buchung(
					Datum(2026, 11, 2),
					Betrag(-420, 2),
					"VISA BAECKEREI SCHOENBROT",
					"NR XXXX 1234 MUSTERSTADT DEKAUFUMSATZ31.10 4.20123456ARN00000000000000000000000Apple Pay",
					buchungstext = "Lastschrift", mandat = null, referenz = null, gegenIban = null,
				),
				Buchung(
					Datum(2026, 11, 15), Betrag(-245, 2), null, null,
					buchungstext = "Abschluss", mandat = null, referenz = null, gegenIban = null,
				),
				Buchung(
					Datum(2026, 11, 15), Betrag(200000, 2), "Muster AG", "Gehalt November",
					buchungstext = "Gehalt/Rente", mandat = null, referenz = null, gegenIban = null,
				),
				Buchung(
					Datum(2026, 11, 20),
					Betrag(-1299, 2),
					"PayPal Europe S.a.r.l. et Cie S.C.A",
					"1000000000001/PP.1234.PP/. Musterladen GmbH, Ihr Einkauf bei MusterladenGmbH",
					buchungstext = "Lastschrift", mandat = null, referenz = null, gegenIban = null,
				),
			),
		)
	}
}
