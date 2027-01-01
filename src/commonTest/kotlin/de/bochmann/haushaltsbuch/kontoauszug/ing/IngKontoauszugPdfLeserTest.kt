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
import de.bochmann.haushaltsbuch.kontoauszug.meldung
import de.bochmann.haushaltsbuch.kontoauszug.ing.IngPdfVorlagen.Posten
import de.bochmann.haushaltsbuch.kontoauszug.lesen.PdfVorlage
import kotlin.test.Test
import kotlin.test.assertEquals

class IngKontoauszugPdfLeserTest {

	private fun lesen(vorlage: PdfVorlage): Leseergebnis = Kontoauszugleser.lesen(vorlage.datei(), Leserverzeichnis.ALLE)

	private fun gelesen(vorlage: PdfVorlage): Kontoauszug {
		val ergebnis = lesen(vorlage)
		check(ergebnis is Leseergebnis.Gelesen) { ergebnis.toString() }
		return ergebnis.kontoauszug
	}

	@Test
	fun monatlicherKontoauszug() {
		assertEquals(Beispiele.NOVEMBER, gelesen(Beispiele.november()))
	}

	@Test
	fun fussnoteHinterDemBetragGehoertNichtDazu() {
		assertEquals(Beispiele.MIT_FUSSNOTE, gelesen(Beispiele.mitFussnote()).buchungen)
	}

	@Test
	fun mandatUndReferenzUeberDenSeitenumbruch() {
		val auszug = gelesen(
			IngPdfVorlagen.kontoauszug(
				listOf(
					Posten(
						"02.11.2026", "Lastschrift", "Stadtwerke Musterstadt GmbH", "-85,00",
						zweck = listOf("Abschlag Strom", "Vertrag 4711"),
						mandat = "MS0000000001",
						referenz = "AB000000-E00000001",
						umbruchNach = 1,
					),
					Posten(
						"03.11.2026", "Lastschrift", "Muster Versicherung AG", "-12,00",
						zweck = listOf("Beitrag 11/2026"),
						mandat = "MV0000000002",
						referenz = "0000000000002 PP.1234.PP PAYPAL",
						umbruchNach = 2,
					),
				),
				proSeite = 5,
			),
		)

		assertEquals(
			listOf(
				Buchung(
					Datum(2026, 11, 2), Betrag(-8500, 2), "Stadtwerke Musterstadt GmbH", "Abschlag Strom Vertrag 4711",
					buchungstext = "Lastschrift",
					mandat = "MS0000000001", referenz = "AB000000-E00000001", gegenIban = null,
				),
				Buchung(
					Datum(2026, 11, 3), Betrag(-1200, 2), "Muster Versicherung AG", "Beitrag 11/2026",
					buchungstext = "Lastschrift", mandat = "MV0000000002", referenz = "0000000000002 PP.1234.PP PAYPAL",
					gegenIban = null,
				),
			),
			auszug.buchungen,
		)
	}

	@Test
	fun abgekuerzteBuchungstexteWieInDerUmsatzanzeige() {
		val auszug = gelesen(
			IngPdfVorlagen.kontoauszug(
				listOf(
					Posten("02.11.2026", "Dauerauftrag/Terminueberw.", "Erika Mustermann", "-1,00"),
					Posten("03.11.2026", "Zins/Dividende WP", "Musterfonds", "1,00"),
					// Unbekannt, darum wie in der Datei.
					Posten("04.11.2026", "Neue Art/abgek.", "Muster AG", "1,00"),
				),
			),
		)

		assertEquals(
			listOf("Dauerauftrag / Terminueberweisung", "Zins / Dividende WP", "Neue Art/abgek."),
			auszug.buchungen.map { it.buchungstext },
		)
		assertEquals(listOf("Erika Mustermann", "Musterfonds", "Muster AG"), auszug.buchungen.map { it.name })
	}

	@Test
	fun ohneMonatImTitelReichtDerZeitraumUeberDieBuchungen() {
		val auszug = gelesen(
			IngPdfVorlagen.kontoauszug(
				listOf(
					Posten("03.11.2026", "Gutschrift", "Muster AG", "1,00"),
					Posten("05.11.2026", "Gutschrift", "Muster AG", "2,00"),
				),
				titel = "Kontoauszug 4. Quartal 2026",
			),
		)

		assertEquals(Zeitraum(Datum(2026, 11, 3), Datum(2026, 11, 5)), auszug.zeitraum)
	}

	@Test
	fun februarImSchaltjahrUndNegativerSaldo() {
		val auszug = gelesen(
			IngPdfVorlagen.kontoauszug(
				emptyList(),
				titel = "Kontoauszug Februar 2028",
				alterSaldo = "-12,34 Euro",
				neuerSaldo = "-12,34 Euro",
			),
		)

		assertEquals(Zeitraum(Datum(2028, 2, 1), Datum(2028, 2, 29)), auszug.zeitraum)
		assertEquals(Betrag(-1234, 2), auszug.anfangssaldo)
		assertEquals(emptyList(), auszug.buchungen)
	}

	@Test
	fun kaputteDateienSindNichtLesbar() {
		val gut = Posten("02.11.2026", "Lastschrift", "Muster AG", "-1,00")

		assertEquals(Leseergebnis.Gelesen::class, lesen(IngPdfVorlagen.kontoauszug(listOf(gut)))::class)
		assertEquals(Grund.NICHT_LESBAR, lesen(IngPdfVorlagen.kontoauszug(listOf(gut), ende = false)).grund())
		assertEquals(
			Grund.NICHT_LESBAR,
			lesen(IngPdfVorlagen.kontoauszug(listOf(gut), alterSaldo = "1,00 Dollar")).grund(),
		)
		assertEquals(Grund.NICHT_LESBAR, lesen(IngPdfVorlagen.kontoauszug(listOf(gut.copy(betrag = "-1,0x")))).grund())
		assertEquals(
			Grund.NICHT_LESBAR,
			lesen(IngPdfVorlagen.kontoauszug(listOf(gut.copy(buchung = "31.11.2026")))).grund(),
		)
		assertEquals(
			Grund.NICHT_LESBAR,
			lesen(IngPdfVorlagen.kontoauszug(listOf(gut.copy(buchung = "03.11.2026"), gut))).grund(),
		)
		assertEquals(
			"Seite 1: Eine Buchung hat zwei Mandate.",
			lesen(IngPdfVorlagen.kontoauszug(listOf(gut.copy(zweck = listOf("Mandat: 1"), mandat = "2")))).meldung(),
		)
		assertEquals(
			"Seite 1: Eine Buchung hat zwei Referenzen.",
			lesen(IngPdfVorlagen.kontoauszug(listOf(gut.copy(zweck = listOf("Referenz: 1"), referenz = "2")))).meldung(),
		)
	}

	@Test
	fun meldungNenntDieSeite() {
		val gut = Posten("02.11.2026", "Lastschrift", "Muster AG", "-1,00")
		val kaputt = listOf(gut, gut, gut, gut.copy(betrag = "-1,0x"))

		assertEquals("Seite 2: Ein Betrag ist kein Betrag.", lesen(IngPdfVorlagen.kontoauszug(kaputt)).meldung())
		// Der Kopf ist keine Seite der Tabelle.
		assertEquals(
			"Die Währung eines Saldos ist unbekannt.",
			lesen(IngPdfVorlagen.kontoauszug(listOf(gut), alterSaldo = "1,00 Dollar")).meldung(),
		)
	}

	internal object Beispiele {

		/** Vier Buchungen auf zwei Seiten, dann der neue Saldo und eine Seite Hinweise. */
		fun november(): PdfVorlage = IngPdfVorlagen.kontoauszug(
			listOf(
				Posten(
					"02.11.2026", "Dauerauftrag/Terminueberw.", "Erika Mustermann", "-845,00",
					zweck = listOf("Miete Musterstraße 1"),
				),
				Posten(
					"02.11.2026", "Lastschrift", "Stadtwerke Musterstadt GmbH", "-85,00",
					// Wie in echten Auszügen: Stücke von 35 Zeichen mit einem Leerzeichen verbunden.
					zweck = listOf("Abschlag Strom Vertrag 4711 Muster", "stadt"),
					mandat = "MS0000000001",
					referenz = "AB000000-E00000001",
					valuta = "03.11.2026",
				),
				Posten("05.11.2026", "Wertpapierkauf", null, "-100,00", zweck = listOf("WP-ABRECHNUNG 0000000000001 Kauf")),
				Posten("30.11.2026", "Gehalt/Rente", "Muster AG", "1.530,00", zweck = listOf("Lohn/Gehalt 00000001/202611")),
			),
		)

		/**
		 * Eine Buchung, deren Valuta vor dem Buchungsdatum liegt: Die ING setzt hinter den Betrag eine hochgestellte
		 * Fußnote `1`, erklärt in der Kunden-Information. Davor eine gewöhnliche Buchung.
		 */
		fun mitFussnote(): PdfVorlage = IngPdfVorlagen.kontoauszug(
			listOf(
				Posten("02.11.2026", "Lastschrift", "Muster AG", "-22,50", zweck = listOf("Beitrag 4711")),
				Posten(
					"02.11.2026", "Lastschrift", "Bargeldauszahlung", "-100,00",
					zweck = listOf("Automat 0001"),
					valuta = "30.10.2026",
					fussnote = "1",
				),
				Posten("03.11.2026", "Gutschrift", "Muster AG", "1,00"),
			),
		)

		val MIT_FUSSNOTE = listOf(
			Buchung(
				Datum(2026, 11, 2), Betrag(-2250, 2), "Muster AG", "Beitrag 4711",
				buchungstext = "Lastschrift", mandat = null, referenz = null, gegenIban = null,
			),
			Buchung(
				Datum(2026, 11, 2), Betrag(-10000, 2), "Bargeldauszahlung", "Automat 0001",
				buchungstext = "Lastschrift", mandat = null, referenz = null, gegenIban = null,
			),
			Buchung(
				Datum(2026, 11, 3), Betrag(100, 2), "Muster AG", null,
				buchungstext = "Gutschrift", mandat = null, referenz = null, gegenIban = null,
			),
		)

		val NOVEMBER = Kontoauszug(
			bank = Bank.ING,
			format = Dateiformat.PDF,
			iban = "DE02500105170137075030",
			waehrung = "EUR",
			zeitraum = Zeitraum(Datum(2026, 11, 1), Datum(2026, 11, 30)),
			anfangssaldo = Betrag(100000, 2),
			endsaldo = Betrag(150000, 2),
			buchungen = listOf(
				Buchung(
					Datum(2026, 11, 2), Betrag(-84500, 2), "Erika Mustermann", "Miete Musterstraße 1",
					// Im Kontoauszug abgekürzt: „Dauerauftrag/Terminueberw.“.
					buchungstext = "Dauerauftrag / Terminueberweisung",
					mandat = null, referenz = null, gegenIban = null,
				),
				Buchung(
					Datum(2026, 11, 2),
					Betrag(-8500, 2),
					"Stadtwerke Musterstadt GmbH",
					"Abschlag Strom Vertrag 4711 Muster stadt",
					buchungstext = "Lastschrift",
					mandat = "MS0000000001", referenz = "AB000000-E00000001", gegenIban = null,
				),
				Buchung(
					Datum(2026, 11, 5), Betrag(-10000, 2), null, "WP-ABRECHNUNG 0000000000001 Kauf",
					buchungstext = "Wertpapierkauf", mandat = null, referenz = null, gegenIban = null,
				),
				Buchung(
					Datum(2026, 11, 30), Betrag(153000, 2), "Muster AG", "Lohn/Gehalt 00000001/202611",
					buchungstext = "Gehalt/Rente", mandat = null, referenz = null, gegenIban = null,
				),
			),
		)
	}
}
