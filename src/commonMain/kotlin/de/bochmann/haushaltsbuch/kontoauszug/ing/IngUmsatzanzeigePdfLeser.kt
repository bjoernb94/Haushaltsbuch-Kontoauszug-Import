package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Buchung
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import de.bochmann.haushaltsbuch.kontoauszug.Datum
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Datei
import de.bochmann.haushaltsbuch.kontoauszug.lesen.DeutschesFormat
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Leser
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Pdfseite
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Pdfzeile
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Text
import de.bochmann.haushaltsbuch.kontoauszug.lesen.Textstueck
import de.bochmann.haushaltsbuch.kontoauszug.lesen.aufSeite
import de.bochmann.haushaltsbuch.kontoauszug.lesen.nichtLesbar
import kotlin.math.abs

/**
 * Liest die Umsatzanzeige der ING als PDF, für Girokonto und Tagesgeld, mit und ohne Saldo. Inhalt wie die CSV
 * ([IngCsvLeser]); Salden, Zeitraum und Sortierung wie in [IngUmsatzanzeige].
 *
 * Aufbau: Auf der ersten Seite ein Kopf mit Bezeichnung und Wert nebeneinander (`Bank`, `IBAN`, `Saldo`), darunter
 * die „Auswahlkriterien“ mit `Zeitraum`, `Filter / Sortierung` und der Zahl der `Transaktionen`. Auf jeder Seite
 * dann eine Tabelle; ihre Spalten findet der Leser über die Lage der Spaltenköpfe. Je Buchung:
 *
 * 1. Buchungsdatum, Auftraggeber/Empfänger, Saldo (ohne Saldo fehlt die Spalte) und Betrag, etwa `-3,33 €`.
 * 2. Wertstellungsdatum und Buchungstext.
 * 3. Verwendungszweck auf beliebig vielen Zeilen, danach die Notiz, die sich davon nicht unterscheiden lässt.
 *
 * Der Buchungstext ist geschrieben wie in der CSV. Mandat, Referenz und IBAN der Gegenseite nennt die PDF nicht.
 *
 * Die ING setzt den Verwendungszweck aus Stücken zusammen, hier ohne Leerzeichen dazwischen, auch wo eines war
 * („SebastianMeyer“). Er bleibt, wie er dasteht: Ob ein Leerzeichen fehlt, steht nicht in der PDF.
 *
 * Die Zahl der Transaktionen im Kopf muss zu den gelesenen Buchungen passen, sonst ist die Datei nicht lesbar.
 */
internal object IngUmsatzanzeigePdfLeser : Leser {

	override val bank: Bank = Bank.ING
	override val format: Dateiformat = Dateiformat.PDF

	/** So weit dürfen rechtsbündige Beträge vom rechten Rand ihres Spaltenkopfs abweichen. */
	private const val BUENDIG = 3.0

	/** So weit dürfen linksbündige Spalten vom linken Rand ihres Spaltenkopfs abweichen. */
	private const val SPALTE = 5.0

	/** Der Fuß jeder Seite, etwa `Seite 1/10`. */
	private val SEITE = Regex("""Seite ?\d+/\d+""")

	override fun erkennt(datei: Datei): Boolean {
		val seite = datei.pdf.seiten.firstOrNull() ?: return false
		return seite.zeilen.firstOrNull()?.text == "Umsatzanzeige" && seite.wertNeben("Bank") == "ING"
	}

	override fun lesen(datei: Datei): Kontoauszug {
		val seiten = datei.pdf.seiten
		val kopf = seiten.firstOrNull() ?: nichtLesbar("Die PDF hat keine Seite.")
		val sortierung = kopf.wertUnter("Filter / Sortierung")?.substringAfterLast("/")
		val absteigend = IngUmsatzanzeige.absteigend(sortierung)
		val anzahl = kopf.wertUnter("Transaktionen")?.toIntOrNull()
			?: nichtLesbar("Die Zahl der Transaktionen fehlt.")

		val buchungen = mutableListOf<Gelesen>()
		for ((index, seite) in seiten.withIndex()) aufSeite(index + 1) { buchungen(seite, buchungen) }
		if (buchungen.size != anzahl) nichtLesbar("Es sind nicht alle Transaktionen gelesen.")

		return IngUmsatzanzeige.kontoauszug(
			format = format,
			iban = kopf.wertNeben("IBAN"),
			waehrung = waehrung(kopf.wertNeben("Saldo"), buchungen),
			zeilen = buchungen.map { it.zeile() },
			absteigend = absteigend,
		)
	}

	/**
	 * Liest die Buchungen der Tabelle einer Seite und hängt sie an [buchungen]. Zeilen vor der ersten Buchung einer
	 * Seite setzen den Verwendungszweck der letzten Buchung der Seite davor fort.
	 */
	private fun buchungen(seite: Pdfseite, buchungen: MutableList<Gelesen>) {
		val zeilen = seite.zeilen
		val kopfzeile = zeilen.indexOfFirst { zeile -> zeile.hat("Buchung") && zeile.hat("Betrag") }
		if (kopfzeile < 0) return
		val spalten = Spalten(zeilen[kopfzeile])
		// Der Spaltenkopf reicht über vier Zeilen bis „Notiz“.
		val notiz = zeilen.drop(kopfzeile).indexOfFirst { it.hat("Notiz") }
		if (notiz < 0) nichtLesbar("Der Spaltenkopf ist unvollständig.")

		for (zeile in zeilen.drop(kopfzeile + notiz + 1)) {
			if (SEITE.matches(zeile.text)) break
			val datum = spalten.datum(zeile)
			val betrag = spalten.betrag(zeile)
			val letzte = buchungen.lastOrNull()
			when {
				datum != null && betrag != null -> buchungen += Gelesen(
					buchungsdatum = datum,
					betrag = betrag,
					saldo = spalten.saldo(zeile),
					name = Text.bereinigt(spalten.text(zeile)),
				)
				letzte == null -> nichtLesbar("Vor der ersten Buchung steht eine unbekannte Zeile.")
				// Die zweite Zeile: Wertstellungsdatum und Buchungstext; die Wertstellung steht nicht im Kontoauszug.
				datum != null && !letzte.wertstellung -> {
					letzte.wertstellung = true
					letzte.buchungstext = Text.bereinigt(spalten.text(zeile))
				}
				datum == null && betrag == null && zeile.stuecke.all { spalten.istText(it) } ->
					letzte.verwendungszweck += spalten.text(zeile)
				else -> nichtLesbar("Eine Zeile der Tabelle ist unbekannt.")
			}
		}
	}

	/** Eine Währung für alle Beträge, aus den Buchungen oder, ohne Buchungen, aus dem Saldo im Kopf. */
	private fun waehrung(kopfsaldo: String?, buchungen: List<Gelesen>): String? {
		val kopf = kopfsaldo?.takeIf { it != "-" }?.let { betrag(it)?.second ?: nichtLesbar("Der Saldo ist kein Betrag.") }
		val alle = (buchungen.flatMap { it.waehrungen } + listOfNotNull(kopf)).toSet()
		if (alle.size > 1) nichtLesbar("Die Datei enthält mehrere Währungen.")
		return alle.singleOrNull()
	}

	/** Betrag mit Währung, etwa `-1.234,56 €` oder `+5,00 €`. `null`, wenn der Text keiner ist. */
	private fun betrag(text: String): Pair<Betrag, String>? {
		val zahl = text.trim().substringBeforeLast(' ')
		val waehrung = when (text.trim().substringAfterLast(' ', "")) {
			"€" -> "EUR"
			else -> return null
		}
		return DeutschesFormat.betrag(zahl)?.let { it to waehrung }
	}

	private fun Pdfzeile.hat(text: String): Boolean = stuecke.any { it.text.trim() == text }

	/** Eine Buchung, wie sie gelesen wird. */
	private class Gelesen(
		val buchungsdatum: Datum,
		val betrag: Pair<Betrag, String>,
		val saldo: Pair<Betrag, String>?,
		val name: String?,
	) {
		var wertstellung = false
		var buchungstext: String? = null
		val verwendungszweck = mutableListOf<String>()
		val waehrungen: List<String> get() = listOfNotNull(betrag.second, saldo?.second)

		fun zeile(): IngUmsatzanzeige.Zeile = IngUmsatzanzeige.Zeile(
			Buchung(
				buchungsdatum = buchungsdatum,
				betrag = betrag.first,
				name = name,
				verwendungszweck = Text.bereinigt(verwendungszweck.joinToString(" ")),
				buchungstext = buchungstext,
				mandat = null,
				referenz = null,
				gegenIban = null,
			),
			saldo?.first,
		)
	}

	/** Lage der Spalten, aus den Spaltenköpfen. */
	private class Spalten(kopf: Pdfzeile) {
		private val datum = links(kopf, "Buchung")
		private val text = links(kopf, "Auftraggeber/Empfänger")
		private val betrag = rechts(kopf, "Betrag")
		private val saldo = kopf.stuecke.firstOrNull { it.text.trim() == "Saldo" }?.rechts

		/** Das Datum am Anfang der Zeile, falls eines dort steht. */
		fun datum(zeile: Pdfzeile): Datum? = zeile.stuecke.firstOrNull { abs(it.links - datum) < SPALTE }
			?.let { DeutschesFormat.datum(it.text) }

		fun betrag(zeile: Pdfzeile): Pair<Betrag, String>? = buendig(zeile, betrag)

		fun saldo(zeile: Pdfzeile): Pair<Betrag, String>? = saldo?.let { buendig(zeile, it) }

		fun istText(stueck: Textstueck): Boolean = stueck.links > text - SPALTE && !istBetrag(stueck)

		/** Der Text in der Spalte für Name, Buchungstext und Verwendungszweck. */
		fun text(zeile: Pdfzeile): String = zeile.stuecke.filter { istText(it) }.joinToString(" ") { it.text }

		private fun istBetrag(stueck: Textstueck): Boolean =
			abs(stueck.rechts - betrag) < BUENDIG || saldo != null && abs(stueck.rechts - saldo) < BUENDIG

		private fun buendig(zeile: Pdfzeile, rechts: Double): Pair<Betrag, String>? =
			zeile.stuecke.firstOrNull { abs(it.rechts - rechts) < BUENDIG }?.let { stueck ->
				betrag(stueck.text) ?: nichtLesbar("Ein Betrag ist kein Betrag.")
			}

		private companion object {
			fun links(kopf: Pdfzeile, name: String): Double = spaltenkopf(kopf, name).links

			fun rechts(kopf: Pdfzeile, name: String): Double = spaltenkopf(kopf, name).rechts

			fun spaltenkopf(kopf: Pdfzeile, name: String): Textstueck =
				kopf.stuecke.firstOrNull { it.text.trim() == name } ?: nichtLesbar("Eine Spalte fehlt: $name.")
		}
	}
}
