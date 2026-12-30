package de.bochmann.haushaltsbuch.kontoauszug;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** So ruft das Backend die Bibliothek auf: ohne Kotlin-Typen außer denen der Schnittstelle. */
class AufrufAusJavaTest {

	@Test
	void ergebnisPerSwitchAuswerten() {
		Leseergebnis ergebnis = Kontoauszugleser.lesen("auszug.csv", "Buchung;Betrag".getBytes(StandardCharsets.UTF_8));

		// Kotlin schreibt die erlaubten Unterklassen ins Bytecode, der switch ist ohne default vollständig.
		Grund grund = switch (ergebnis) {
			case Leseergebnis.Gelesen gelesen -> null;
			case Leseergebnis.NichtGelesen nichtGelesen -> nichtGelesen.getGrund();
		};
		assertEquals(Grund.UNBEKANNTES_FORMAT, grund);
		assertEquals("Kein Leser erkennt die Datei als CSV.", ((Leseergebnis.NichtGelesen) ergebnis).getMeldung());
	}

	@Test
	void bankkatalog() {
		assertEquals(Bank.ING, Bankkatalog.bankZurIban("DE02500105170137075030"));
		assertEquals("Deutsche Bank", Bank.DEUTSCHE_BANK.getAnzeigename());
		assertEquals(List.of(Dateiformat.CSV, Dateiformat.PDF), Bankkatalog.lesbareFormate(Bank.ING));
		assertTrue(Bankkatalog.STAND.contains("2027"));
	}

	@Test
	void betragUndDatumUmwandeln() {
		Betrag betrag = new Betrag(-1234, 2);
		Datum datum = new Datum(2026, 12, 23);

		assertEquals(new BigDecimal("-12.34"), BigDecimal.valueOf(betrag.getKleinsteEinheit(), betrag.getNachkommastellen()));
		assertEquals(LocalDate.of(2026, 12, 23), LocalDate.of(datum.getJahr(), datum.getMonat(), datum.getTag()));
	}
}
