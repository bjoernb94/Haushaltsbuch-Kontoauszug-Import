package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.lesen.PdfVorlage
import de.bochmann.haushaltsbuch.kontoauszug.lesen.PdfVorlage.Text

/**
 * PDFs der ING für Tests, mit der Lage der Texte aus echten Dateien und erfundenen Inhalten. Gemessen an einer
 * Umsatzanzeige (Girokonto und Tagesgeld) und einem monatlichen Kontoauszug vom Girokonto, Stand Dezember 2026.
 */
internal object IngPdfVorlagen {

	const val IBAN_GIRO = "DE02 5001 0517 0137 0750 30"
	const val IBAN_TAGESGELD = "DE94 5001 0517 5550 0012 34"

	/** Ein Umsatz der Umsatzanzeige. Beträge wie in der PDF, etwa `-3,33 €`. */
	data class Umsatz(
		val buchung: String,
		val name: String?,
		val buchungstext: String?,
		val betrag: String,
		val saldo: String? = null,
		val zweck: List<String> = emptyList(),
		/** So viele Zeilen des Verwendungszwecks stehen noch auf der Seite, der Rest auf der nächsten. */
		val umbruchNach: Int? = null,
	)

	/**
	 * Eine Umsatzanzeige. [umsaetze] in der Reihenfolge der Datei, also bei `Datum absteigend` der neueste zuerst.
	 *
	 * @param kopfsaldo Saldo im Kopf, ohne Saldo `-`.
	 * @param proSeite so viele Umsätze je Seite.
	 */
	fun umsatzanzeige(
		umsaetze: List<Umsatz>,
		mitSaldo: Boolean = true,
		kopfsaldo: String = if (mitSaldo) "1.234,56 €" else "-",
		iban: String = IBAN_GIRO,
		kontoname: String = "Girokonto",
		bank: String = "ING",
		sortierung: String = "- / Datum absteigend",
		transaktionen: String = umsaetze.size.toString(),
		proSeite: Int = 3,
	): PdfVorlage {
		val seiten = mutableListOf<MutableList<Text>>()
		var y = 0.0

		fun neueSeite() {
			val erste = seiten.isEmpty()
			val seite = mutableListOf(Text("Umsatzanzeige", 46.0, 111.0, 18.0, fett = true))
			seiten += seite
			if (erste) {
				seite += listOf(
					Text("Erika Mustermann", 46.2, 157.6, 10.0, fett = true),
					Text("Musterstraße 1", 46.2, 175.7, 10.0, fett = true),
					Text("12345 Musterstadt", 46.2, 194.5, 10.0, fett = true),
				)
				val kopf = mutableListOf(
					"Erstellt am" to "25.12.2026, 16:47 Uhr",
					"Letztes Konto Update " to null,
					"Bank" to bank,
					"Kontoname" to kontoname,
					"IBAN" to iban,
				)
				if (kontoname == "Girokonto") kopf += "Eingeräumte Kontoüberziehung" to "0,00"
				kopf += "Saldo" to kopfsaldo
				kopf.forEachIndexed { i, (bezeichnung, wert) ->
					val oben = 158.0 + i * 18.1
					seite += Text(bezeichnung, 297.0, oben, 10.0)
					if (wert != null) seite += Text(wert, 561.0, oben, 10.0, fett = true, rechtsbuendig = true)
				}
				seite += listOf(
					Text("Auswahlkriterien", 46.0, 304.4, 12.0, fett = true),
					Text(" Zeitraum", 43.4, 337.7, 10.0),
					Text("Filter / Sortierung", 218.0, 338.0, 10.0),
					Text("Transaktionen", 563.0, 338.0, 10.0, rechtsbuendig = true),
					Text("01.12.2025 bis 30.11.2026", 46.2, 352.9, 10.0, fett = true),
					Text(sortierung, 217.8, 350.6, 10.0, fett = true),
					Text(transaktionen, 562.7, 353.3, 10.0, fett = true, rechtsbuendig = true),
					Text("Im PDF finden Sie alle bereits gebuchten Umsätze.", 45.7, 387.1, 10.0),
				)
			}
			else {
				seite += Text("Erstellt am", 297.0, 158.0, 10.0)
				seite += Text("Bank", 297.0, 194.1, 10.0)
			}
			val kopf = if (erste) 427.0 else 242.0
			seite += listOfNotNull(
				Text("Buchung", 47.0, kopf, 10.0, fett = true),
				Text("Auftraggeber/Empfänger", 125.0, kopf, 10.0, fett = true),
				if (mitSaldo) Text("Saldo", 469.0, kopf, 10.0, fett = true, rechtsbuendig = true) else null,
				Text("Betrag", 547.0, kopf, 10.0, fett = true, rechtsbuendig = true),
				Text("Wertstellun", 47.0, kopf + 10, 10.0, fett = true),
				Text("Buchungstext", 125.0, kopf + 10, 10.0, fett = true),
				Text("gsdatum", 47.0, kopf + 20, 10.0, fett = true),
				Text("Verwendungszweck", 125.0, kopf + 20, 10.0, fett = true),
				Text("Notiz", 125.0, kopf + 30, 10.0, fett = true),
				// Am Rand, gedreht.
				Text("© ING-DiBa AG - alle Rechte vorbehalten", 20.0, 700.0, 7.0, gedreht = true),
			)
			y = kopf + 59
		}

		neueSeite()
		umsaetze.forEachIndexed { i, umsatz ->
			if (i > 0 && i % proSeite == 0) neueSeite()
			val seite = seiten.last()
			seite += listOfNotNull(
				Text(umsatz.buchung, 47.0, y),
				umsatz.name?.let { Text(it, 125.0, y) },
				umsatz.saldo?.let { Text(it, 469.0, y, rechtsbuendig = true) },
				Text(umsatz.betrag, 547.0, y, rechtsbuendig = true),
				Text(umsatz.buchung, 47.0, y + 9),
				umsatz.buchungstext?.let { Text(it, 125.0, y + 9) },
			)
			var zeile = 2
			umsatz.zweck.forEachIndexed { j, text ->
				if (j == umsatz.umbruchNach) {
					neueSeite()
					zeile = 0
				}
				seiten.last() += Text(text, 125.0, y + zeile * 9)
				zeile++
			}
			y += maxOf(zeile, 3) * 9 + 15
		}
		seiten.forEachIndexed { i, seite ->
			seite += Text("Seite", 523.2, 807.0, 10.0)
			seite += Text("${i + 1}/${seiten.size}", 547.0, 807.0, 10.0)
		}
		return PdfVorlage(seiten)
	}

	/** Eine Buchung im monatlichen Kontoauszug. Beträge wie in der PDF, etwa `-845,00`. */
	data class Posten(
		val buchung: String,
		val buchungstext: String,
		val name: String?,
		val betrag: String,
		val zweck: List<String> = emptyList(),
		val mandat: String? = null,
		val referenz: String? = null,
		val valuta: String = buchung,
		/** Hochgestellt direkt hinter dem Betrag, etwa `1`, wenn die Valuta vom Buchungsdatum abweicht. */
		val fussnote: String? = null,
		/** So viele Zeilen aus Verwendungszweck, Mandat und Referenz stehen noch auf der Seite, der Rest danach. */
		val umbruchNach: Int? = null,
	)

	/**
	 * Ein monatlicher Kontoauszug mit einer Seite Hinweise am Ende.
	 *
	 * @param proSeite so viele Buchungen je Seite.
	 * @param ende ob die Tabelle mit `Neuer Saldo` endet.
	 */
	fun kontoauszug(
		posten: List<Posten>,
		titel: String = "Kontoauszug November 2026",
		alterSaldo: String = "1.000,00 Euro",
		neuerSaldo: String = "1.500,00 Euro",
		proSeite: Int = 3,
		ende: Boolean = true,
	): PdfVorlage {
		val seitenzahl = (posten.size + proSeite - 1) / proSeite + 1 + posten.count { it.umbruchNach != null }
		val seiten = mutableListOf<MutableList<Text>>()
		var y = 0.0

		fun neueSeite() {
			val erste = seiten.isEmpty()
			val seite = mutableListOf<Text>()
			seiten += seite
			val nummer = "${seiten.size} von $seitenzahl"
			val kopf: Double
			if (erste) {
				seite += Text("ING-DiBa AG · 60628 Frankfurt am Main", 70.8, 135.9, 6.0)
				seite += listOf("Herrn", "Max Mustermann", "Musterstraße 1", "12345 Musterstadt")
					.mapIndexed { i, text -> Text(text, 70.8, 186.9 + i * 11.8, 10.0) }
				listOf(
					"Datum" to "30.11.2026",
					"Auszugsnummer" to "11",
					"Eingeräumte Kontoüberziehung" to "0,00 Euro",
					"Alter Saldo" to alterSaldo,
					"Neuer Saldo" to neuerSaldo,
					"IBAN" to IBAN_GIRO,
					"BIC" to "INGDDEFFXXX",
					"Seite" to nummer,
				).forEachIndexed { i, (bezeichnung, wert) ->
					val oben = 171.3 + i * 13.0
					seite += Text(bezeichnung, 311.7, oben, 10.0, fett = true)
					seite += Text(wert, 552.6, oben, 10.0, fett = true, rechtsbuendig = true)
				}
				seite += Text("Girokonto Nummer 0137075030", 70.8, 311.7, 10.0, fett = true)
				seite += Text(titel, 70.8, 324.0, 10.0, fett = true)
				kopf = 348.3
			}
			else {
				seite += Text("Girokonto Nummer 0137075030", 70.8, 93.3, 10.0, fett = true)
				seite += Text(titel, 70.8, 105.9, 10.0, fett = true)
				seite += Text("Datum", 425.1, 141.6, 10.0, fett = true)
				seite += Text("30.11.2026", 552.6, 141.6, 10.0, fett = true, rechtsbuendig = true)
				seite += Text("Seite", 425.1, 154.2, 10.0, fett = true)
				seite += Text(nummer, 552.5, 154.2, 10.0, fett = true, rechtsbuendig = true)
				kopf = 191.7
			}
			seite += listOf(
				Text("Buchung", 70.8, kopf, 10.0, fett = true),
				Text("Buchung / Verwendungszweck", 141.6, kopf, 10.0, fett = true),
				Text("Betrag (EUR)", 552.6, kopf, 10.0, fett = true, rechtsbuendig = true),
				Text("Valuta", 70.8, kopf + 12.6, 10.0, fett = true),
				Text("ING-DiBa AG · Theodor-Heuss-Allee 2 · 60486 Frankfurt am Main", 69.3, 800.7, 6.0),
				Text("Steuernummer: 000 000 0000 0", 69.3, 807.9, 6.0),
				// Am Rand, gedreht.
				Text("34GKKA0137075030_T", 20.0, 600.0, 9.0, gedreht = true),
			)
			y = kopf + 33.9
		}

		neueSeite()
		posten.forEachIndexed { i, p ->
			if (i > 0 && i % proSeite == 0) neueSeite()
			val seite = seiten.last()
			seite += listOfNotNull(
				Text(p.buchung, 70.8, y, 10.0),
				Text(p.buchungstext, 141.6, y, 10.0, fett = true),
				p.name?.let { Text(it, 141.6 + p.buchungstext.length * 5.0 + 3.4, y, 10.0) },
				Text(p.betrag, 552.8, y, 10.0, rechtsbuendig = true),
				p.fussnote?.let { Text(it, 552.8, y - 4.5, 6.0) },
				Text(p.valuta, 70.8, y + 11.7, 10.0),
			)
			val zeilen = p.zweck + listOfNotNull(p.mandat?.let { "Mandat: $it" }, p.referenz?.let { "Referenz: $it" })
			var unten = y + 11.7
			var oben = y + 11.7
			zeilen.forEachIndexed { j, text ->
				if (j == p.umbruchNach) {
					neueSeite()
					oben = y - 12.3 * j
				}
				unten = oben + j * 12.3
				seiten.last() += Text(text, 141.6, unten, 10.0)
			}
			y = unten + 18.6
		}
		val letzte = seiten.last()
		if (ende) {
			letzte += Text("Neuer Saldo", 141.6, y, 10.0, fett = true)
			letzte += Text(neuerSaldo.removeSuffix(" Euro"), 552.6, y, 10.0, fett = true, rechtsbuendig = true)
		}
		letzte += listOf(
			Text("Kunden-Information", 70.8, y + 27.6, 10.0, fett = true),
			Text("Vorliegender Freistellungsauftrag", 70.8, y + 39.3, 10.0),
			Text("1.000,00", 552.7, y + 39.3, 10.0, rechtsbuendig = true),
			Text("ING-DiBa AG", 70.8, y + 104.7, 10.0, fett = true),
		)
		seiten += mutableListOf(
			Text("Bitte beachten Sie die nachstehenden Hinweise:", 113.4, 90.3, 11.0, fett = true),
			Text("Rechnungsabschluss (Kontoübersicht)", 113.4, 114.9, 8.0, fett = true),
		)
		return PdfVorlage(seiten)
	}
}
