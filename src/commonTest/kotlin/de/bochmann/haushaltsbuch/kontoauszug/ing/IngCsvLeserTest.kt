package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Buchung
import de.bochmann.haushaltsbuch.kontoauszug.Datum
import de.bochmann.haushaltsbuch.kontoauszug.Grund
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszugleser
import de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis
import de.bochmann.haushaltsbuch.kontoauszug.Zeitraum
import de.bochmann.haushaltsbuch.kontoauszug.grund
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Datei
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IngCsvLeserTest {

	private val kopf = """
		Umsatzanzeige;Datei erstellt am: 25.12.2026 16:47

		IBAN;DE02 5001 0517 0137 0750 30
		Kontoname;Girokonto
		Bank;ING
		Kunde;Erika Mustermann
		Zeitraum;01.11.2026 - 30.11.2026
		Saldo;2.000,00;EUR

		Sortierung;Datum absteigend

		In der CSV-Datei finden Sie alle bereits gebuchten Umsätze.

	""".trimIndent()

	private val spalten =
		"Buchung;Wertstellungsdatum;Auftraggeber/Empfänger;Buchungstext;Verwendungszweck;Referenz;Saldo;Währung;Betrag;Währung"

	private fun datei(vararg zeilen: String, kopf: String = this.kopf, spalten: String = this.spalten): ByteArray =
		(kopf + "\n" + spalten + "\n" + zeilen.joinToString("") { "$it\n" }).encodeToByteArray()

	private fun lesen(inhalt: ByteArray): Leseergebnis = Kontoauszugleser.lesen("umsaetze.csv", inhalt)

	private fun gelesen(inhalt: ByteArray): Kontoauszug {
		val ergebnis = lesen(inhalt)
		check(ergebnis is Leseergebnis.Gelesen) { ergebnis.toString() }
		return ergebnis.kontoauszug
	}

	@Test
	fun erkenntDieUmsatzanzeige() {
		assertTrue(IngCsvLeser.erkennt(Datei(datei())))
		assertFalse(IngCsvLeser.erkennt(Datei(datei(kopf = kopf.replace("Bank;ING", "Bank;Andere Bank")))))
		assertFalse(IngCsvLeser.erkennt(Datei("Buchungstag;Betrag\n01.11.2026;1,00\n".encodeToByteArray())))
	}

	@Test
	fun innerhalbEinesTagesInDerReihenfolgeDerBank() {
		val auszug = gelesen(
			datei(
				"02.11.2026;02.11.2026;Dritte;Lastschrift;c;;97,00;EUR;-1,00;EUR",
				"02.11.2026;02.11.2026;Zweite;Lastschrift;b;;98,00;EUR;-1,00;EUR",
				"01.11.2026;01.11.2026;Erste;Lastschrift;a;;99,00;EUR;-1,00;EUR",
			),
		)

		assertEquals(listOf("Erste", "Zweite", "Dritte"), auszug.buchungen.map { it.name })
		assertEquals(Betrag(10000, 2), auszug.anfangssaldo)
		assertEquals(Betrag(9700, 2), auszug.endsaldo)
	}

	@Test
	fun aufsteigendSortiert() {
		val auszug = gelesen(
			datei(
				"01.11.2026;01.11.2026;Erste;Lastschrift;a;;99,00;EUR;-1,00;EUR",
				"02.11.2026;02.11.2026;Zweite;Lastschrift;b;;98,00;EUR;-1,00;EUR",
				kopf = kopf.replace("Datum absteigend", "Datum aufsteigend"),
			),
		)

		assertEquals(listOf("Erste", "Zweite"), auszug.buchungen.map { it.name })
		assertEquals(Betrag(10000, 2), auszug.anfangssaldo)
	}

	@Test
	fun anfangssaldoUeberNull() {
		val auszug = gelesen(datei("01.11.2026;01.11.2026;Muster AG;Gehalt/Rente;Gehalt;;1.234,56;EUR;2.000,00;EUR"))

		assertEquals(Betrag(-76544, 2), auszug.anfangssaldo)
		assertEquals(Betrag(123456, 2), auszug.endsaldo)
	}

	@Test
	fun spaltenUeberIhreNamen() {
		// Ältere Exporte hatten weitere Spalten, etwa Notiz und Kategorie.
		val auszug = gelesen(
			datei(
				"01.11.2026;01.11.2026;Muster AG;Gehalt/Rente;Notiz;Gehalt;Kategorie;99,00;EUR;-1,00;EUR",
				spalten = "Buchung;Valuta;Auftraggeber/Empfänger;Buchungstext;Notiz;Verwendungszweck;Kategorie;" +
					"Saldo;Währung;Betrag;Währung",
			),
		)

		assertEquals(
			Buchung(
				Datum(2026, 11, 1), Betrag(-100, 2), "Muster AG", "Gehalt",
				// Ohne die Spalte Referenz bleibt sie leer.
				buchungstext = "Gehalt/Rente", mandat = null, referenz = null, gegenIban = null,
			),
			auszug.buchungen.single(),
		)
	}

	@Test
	fun buchungstextUndReferenz() {
		val auszug = gelesen(
			datei(
				"02.11.2026;02.11.2026;Stadtwerke;Lastschrift;Abschlag; AB000000-E00000001 ;98,00;EUR;-1,00;EUR",
				"01.11.2026;01.11.2026;Muster AG;;Gehalt;;99,00;EUR;-1,00;EUR",
			),
		)

		assertEquals(listOf("Gehalt", "Abschlag"), auszug.buchungen.map { it.verwendungszweck })
		assertEquals(listOf(null, "Lastschrift"), auszug.buchungen.map { it.buchungstext })
		assertEquals(listOf(null, "AB000000-E00000001"), auszug.buchungen.map { it.referenz })
		assertEquals(listOf(null, null), auszug.buchungen.map { it.mandat })
		assertEquals(listOf(null, null), auszug.buchungen.map { it.gegenIban })
	}

	@Test
	fun ohneSpaltenBuchungstextUndReferenz() {
		val auszug = gelesen(
			datei(
				"01.11.2026;01.11.2026;Muster AG;Gehalt;99,00;EUR;-1,00;EUR",
				spalten = "Buchung;Wertstellungsdatum;Auftraggeber/Empfänger;Verwendungszweck;" +
					"Saldo;Währung;Betrag;Währung",
			),
		)

		val buchung = auszug.buchungen.single()
		assertEquals("Gehalt", buchung.verwendungszweck)
		assertEquals(null, buchung.buchungstext)
		assertEquals(null, buchung.referenz)
	}

	@Test
	fun felderWerdenBereinigt() {
		val auszug = gelesen(
			datei("01.11.2026;01.11.2026;  Muster\u00A0AG ;Lastschrift;\"Zeile 1\r\nZeile\t2;3\";;99,00;EUR;-1,00;EUR"),
		)

		assertEquals("Muster AG", auszug.buchungen.single().name)
		assertEquals("Zeile 1 Zeile 2;3", auszug.buchungen.single().verwendungszweck)
	}

	@Test
	fun crlfUndBom() {
		val inhalt = "\uFEFF" + datei("01.11.2026;01.11.2026;Muster AG;Lastschrift;a;;99,00;EUR;-1,00;EUR")
			.decodeToString().replace("\n", "\r\n")

		assertEquals(1, gelesen(inhalt.encodeToByteArray()).buchungen.size)
	}

	@Test
	fun iso88591() {
		val zeile = "01.11.2026;01.11.2026;Jörg Müller;Lastschrift;Grüße;;99,00;EUR;-1,00;EUR"
		val inhalt = (kopf + "\n" + spalten + "\n" + zeile + "\n").map { it.code.toByte() }.toByteArray()

		val buchung = gelesen(inhalt).buchungen.single()
		assertEquals("Jörg Müller", buchung.name)
		assertEquals("Grüße", buchung.verwendungszweck)
	}

	@Test
	fun kaputteDateienSindNichtLesbar() {
		val gut = "01.11.2026;01.11.2026;Muster AG;Lastschrift;a;;99,00;EUR;-1,00;EUR"

		assertEquals(Grund.NICHT_LESBAR, lesen(datei(gut.replace("01.11.2026;01", "31.11.2026;01"))).grund())
		assertEquals(Grund.NICHT_LESBAR, lesen(datei(gut.replace("-1,00", "-1,0x"))).grund())
		assertEquals(Grund.NICHT_LESBAR, lesen(datei(gut.replace("-1,00;EUR", "-1,00;USD"))).grund())
		assertEquals(Grund.NICHT_LESBAR, lesen(datei(gut.replace(";;", ";"))).grund())
		assertEquals(Grund.NICHT_LESBAR, lesen(datei(gut, spalten = spalten.replace("Betrag", "Summe"))).grund())
		assertEquals(
			Grund.NICHT_LESBAR,
			lesen(datei(gut, kopf = kopf.replace("Sortierung;Datum absteigend", ""))).grund(),
		)
		assertEquals(
			Grund.NICHT_LESBAR,
			lesen(datei(gut, kopf = kopf.replace("Datum absteigend", "Betrag absteigend"))).grund(),
		)
		// Absteigend angekündigt, aber aufsteigend geschrieben.
		assertEquals(
			Grund.NICHT_LESBAR,
			lesen(datei(gut, "02.11.2026;02.11.2026;Muster AG;Lastschrift;b;;98,00;EUR;-1,00;EUR")).grund(),
		)
		assertEquals(Grund.NICHT_LESBAR, lesen(kopf.encodeToByteArray()).grund())
	}
}
