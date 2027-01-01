package de.bochmann.haushaltsbuch.kontoauszug.ing

import de.bochmann.haushaltsbuch.kontoauszug.Bank
import de.bochmann.haushaltsbuch.kontoauszug.Betrag
import de.bochmann.haushaltsbuch.kontoauszug.Buchung
import de.bochmann.haushaltsbuch.kontoauszug.Dateiformat
import de.bochmann.haushaltsbuch.kontoauszug.Datum
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszug
import de.bochmann.haushaltsbuch.kontoauszug.Zeitraum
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
 * Liest den monatlichen Kontoauszug der ING als PDF, wie er in der Postbox liegt.
 *
 * Aufbau: Auf der ersten Seite ein Kopf mit Bezeichnung und Wert nebeneinander (`Alter Saldo`, `Neuer Saldo`,
 * `IBAN`), darüber der Titel, etwa „Kontoauszug November 2026“. Auf jeder Seite dann eine Tabelle; ihre Spalten
 * findet der Leser über die Lage der Spaltenköpfe. Je Buchung:
 *
 * 1. Buchungsdatum, fett der Buchungstext, danach der Name der Gegenseite und der Betrag, etwa `-845,00`.
 * 2. Valuta und die erste Zeile des Verwendungszwecks.
 * 3. Der Rest des Verwendungszwecks, dann `Mandat:` und `Referenz:`. Diese beiden gehören nicht zum
 *    Verwendungszweck, wie in der CSV der Umsatzanzeige, sondern werden [Buchung.mandat] und [Buchung.referenz].
 *
 * Den Buchungstext kürzt der Kontoauszug teils ab („Dauerauftrag/Terminueberw.“). Bekannte Kürzel werden zur
 * Schreibweise der Umsatzanzeige ([BUCHUNGSTEXTE]), damit eine Buchung in allen Formaten denselben Buchungstext hat.
 * Unbekannte bleiben, wie sie dastehen.
 *
 * Weicht die Valuta vom Buchungsdatum ab, steht hinter dem Betrag hochgestellt und kleiner eine Fußnote, etwa `1`.
 * Sie gehört nicht zum Betrag und wird übergangen.
 *
 * Die Tabelle endet mit `Neuer Saldo`, danach folgen Hinweise.
 *
 * - Anfangs- und Endsaldo sind `Alter Saldo` und `Neuer Saldo` aus dem Kopf.
 * - Der Zeitraum ist der Monat aus dem Titel, weil sich die Salden auf ihn beziehen. Fehlt er, reicht der Zeitraum
 *   von der ersten bis zur letzten Buchung (Spec KS-15).
 * - Den Verwendungszweck verbindet die ING wie in der CSV aus Stücken von 35 Zeichen mit einem Leerzeichen, auch
 *   mitten im Wort („Apple Se rvices“). Es bleibt stehen.
 */
internal object IngKontoauszugPdfLeser : Leser {

	override val bank: Bank = Bank.ING
	override val format: Dateiformat = Dateiformat.PDF

	/** So weit dürfen rechtsbündige Beträge vom rechten Rand ihres Spaltenkopfs abweichen. */
	private const val BUENDIG = 3.0

	/** So weit dürfen linksbündige Spalten vom linken Rand ihres Spaltenkopfs abweichen. */
	private const val SPALTE = 5.0

	/** Kleiner ist nur der Fuß einer Seite mit Angaben zur Bank. */
	private const val FUSS = 8.0

	private const val KOPF_BETRAG = "Betrag (EUR)"

	private val TITEL = Regex("""Kontoauszug (\p{L}+) (\d{4})""")

	private val MONATE = listOf(
		"Januar", "Februar", "März", "April", "Mai", "Juni",
		"Juli", "August", "September", "Oktober", "November", "Dezember",
	)

	private const val MANDAT = "Mandat:"
	private const val REFERENZ = "Referenz:"

	/**
	 * Buchungstexte, die der Kontoauszug anders schreibt als CSV und PDF der Umsatzanzeige, mit der Schreibweise dort.
	 * Verglichen an Kontoauszug und Umsatzanzeige derselben Buchungen, Stand Dezember 2026.
	 */
	private val BUCHUNGSTEXTE = mapOf(
		"Dauerauftrag/Terminueberw." to "Dauerauftrag / Terminueberweisung",
		"Zins/Dividende WP" to "Zins / Dividende WP",
	)

	override fun erkennt(datei: Datei): Boolean {
		val seite = datei.pdf.seiten.firstOrNull() ?: return false
		return seite.zeilen.any { it.text.startsWith("Kontoauszug ") } &&
			seite.wertNeben("Alter Saldo") != null &&
			seite.zeilen.any { zeile -> zeile.stuecke.any { it.text.startsWith("ING-DiBa AG") } }
	}

	override fun lesen(datei: Datei): Kontoauszug {
		val seiten = datei.pdf.seiten
		val kopf = seiten.firstOrNull() ?: nichtLesbar("Die PDF hat keine Seite.")
		val alterSaldo = saldo(kopf.wertNeben("Alter Saldo") ?: nichtLesbar("Der alte Saldo fehlt."))
		val neuerSaldo = saldo(kopf.wertNeben("Neuer Saldo") ?: nichtLesbar("Der neue Saldo fehlt."))

		val buchungen = mutableListOf<Gelesen>()
		var ende = false
		for ((index, seite) in seiten.withIndex()) {
			ende = aufSeite(index + 1) { buchungen(seite, buchungen) }
			if (ende) break
		}
		if (!ende) nichtLesbar("Das Ende der Buchungen fehlt.")
		buchungen.zipWithNext().forEach { (frueher, spaeter) ->
			if (spaeter.buchungsdatum < frueher.buchungsdatum) nichtLesbar("Die Buchungen sind nicht nach Datum sortiert.")
		}

		val waehrungen = setOf(alterSaldo.second, neuerSaldo.second)
		if (waehrungen.size > 1) nichtLesbar("Die Datei enthält mehrere Währungen.")
		return Kontoauszug(
			bank = bank,
			format = format,
			iban = kopf.wertNeben("IBAN")?.filterNot { it.isWhitespace() }?.uppercase()?.ifEmpty { null },
			waehrung = waehrungen.single(),
			zeitraum = monat(kopf) ?: buchungen.takeIf { it.isNotEmpty() }
				?.let { Zeitraum(it.first().buchungsdatum, it.last().buchungsdatum) },
			anfangssaldo = alterSaldo.first,
			endsaldo = neuerSaldo.first,
			buchungen = buchungen.map { it.buchung() },
		)
	}

	/**
	 * Liest die Buchungen der Tabelle einer Seite und hängt sie an [buchungen]. Zeilen vor der ersten Buchung einer
	 * Seite setzen den Verwendungszweck der letzten Buchung der Seite davor fort.
	 *
	 * @return ob die Tabelle auf dieser Seite mit `Neuer Saldo` endet.
	 */
	private fun buchungen(seite: Pdfseite, buchungen: MutableList<Gelesen>): Boolean {
		val zeilen = seite.zeilen
		val kopfzeile = zeilen.indexOfFirst { zeile -> zeile.stuecke.any { it.text.trim() == KOPF_BETRAG } }
		if (kopfzeile < 0) return false
		val spalten = Spalten(zeilen[kopfzeile])

		// Unter dem Spaltenkopf steht „Valuta“.
		if (zeilen.getOrNull(kopfzeile + 1)?.text != "Valuta") nichtLesbar("Der Spaltenkopf ist unvollständig.")
		for (ganzeZeile in zeilen.drop(kopfzeile + 2)) {
			// Eine Fußnote steht etwas höher als der Betrag und kann so eine eigene Zeile bilden.
			val zeile = Pdfzeile(ganzeZeile.stuecke.filterNot { spalten.istFussnote(it) })
			if (zeile.stuecke.isEmpty()) continue
			if (zeile.stuecke.all { it.groesse < FUSS }) break
			if (zeile.stuecke.first().text.trim() == "Neuer Saldo") return true
			val datum = spalten.datum(zeile)
			val betrag = spalten.betrag(zeile)
			val text = zeile.stuecke.filter { spalten.istText(it) }
			val letzte = buchungen.lastOrNull()
			when {
				datum != null && betrag != null -> buchungen += Gelesen(
					buchungsdatum = datum,
					betrag = betrag,
					// Fett ist der Buchungstext, danach der Name.
					name = Text.bereinigt(text.filterNot { it.fett }.joinToString(" ") { it.text }),
					buchungstext = Text.bereinigt(text.filter { it.fett }.joinToString(" ") { it.text })
						?.let { BUCHUNGSTEXTE[it] ?: it },
				)
				letzte == null -> nichtLesbar("Vor der ersten Buchung steht eine unbekannte Zeile.")
				betrag != null || text.size + (if (datum != null) 1 else 0) != zeile.stuecke.size ->
					nichtLesbar("Eine Zeile der Tabelle ist unbekannt.")
				// Die zweite Zeile beginnt mit der Valuta, sie steht nicht im Kontoauszug.
				datum != null && letzte.valuta -> nichtLesbar("Eine Buchung hat zwei Valuta.")
				else -> {
					if (datum != null) letzte.valuta = true
					val zweck = text.joinToString(" ") { it.text }
					val angabe = zweck.trim()
					when {
						angabe.startsWith(MANDAT) -> {
							if (letzte.mandat != null) nichtLesbar("Eine Buchung hat zwei Mandate.")
							letzte.mandat = Text.bereinigt(angabe.removePrefix(MANDAT))
						}
						angabe.startsWith(REFERENZ) -> {
							if (letzte.referenz != null) nichtLesbar("Eine Buchung hat zwei Referenzen.")
							letzte.referenz = Text.bereinigt(angabe.removePrefix(REFERENZ))
						}
						else -> letzte.verwendungszweck += zweck
					}
				}
			}
		}
		return false
	}

	/** Der Monat aus dem Titel, etwa „Kontoauszug November 2026“. `null`, wenn der Titel fehlt. */
	private fun monat(kopf: Pdfseite): Zeitraum? {
		val treffer = kopf.zeilen.firstNotNullOfOrNull { TITEL.matchEntire(it.text) } ?: return null
		val (name, jahrText) = treffer.destructured
		val monat = MONATE.indexOf(name) + 1
		if (monat == 0) return null
		val jahr = jahrText.toInt()
		return Zeitraum(Datum(jahr, monat, 1), Datum(jahr, monat, Datum.tageImMonat(jahr, monat)))
	}

	/** Ein Saldo im Kopf, etwa `3.466,66 Euro`, mit der Währung als ISO-4217-Code. */
	private fun saldo(text: String): Pair<Betrag, String> {
		val waehrung = when (text.trim().substringAfterLast(' ', "")) {
			"Euro" -> "EUR"
			else -> nichtLesbar("Die Währung eines Saldos ist unbekannt.")
		}
		val betrag = DeutschesFormat.betrag(text.trim().substringBeforeLast(' ')) ?: nichtLesbar("Ein Saldo ist kein Betrag.")
		return betrag to waehrung
	}

	/** Eine Buchung, wie sie gelesen wird. */
	private class Gelesen(val buchungsdatum: Datum, val betrag: Betrag, val name: String?, val buchungstext: String?) {
		var valuta = false
		var mandat: String? = null
		var referenz: String? = null
		val verwendungszweck = mutableListOf<String>()

		fun buchung(): Buchung = Buchung(
			buchungsdatum = buchungsdatum,
			betrag = betrag,
			name = name,
			verwendungszweck = Text.bereinigt(verwendungszweck.joinToString(" ")),
			buchungstext = buchungstext,
			mandat = mandat,
			referenz = referenz,
			// Der Kontoauszug nennt die IBAN der Gegenseite nicht.
			gegenIban = null,
		)
	}

	/** Lage der Spalten, aus den Spaltenköpfen. Die Beträge sind in Euro, wie der Spaltenkopf sagt. */
	private class Spalten(kopf: Pdfzeile) {
		private val datum = spaltenkopf(kopf, "Buchung").links
		private val text = spaltenkopf(kopf, "Buchung / Verwendungszweck").links
		private val betrag = spaltenkopf(kopf, KOPF_BETRAG).rechts

		/** Das Datum am Anfang der Zeile, falls eines dort steht. */
		fun datum(zeile: Pdfzeile): Datum? = zeile.stuecke.firstOrNull { abs(it.links - datum) < SPALTE }
			?.let { DeutschesFormat.datum(it.text) }

		fun betrag(zeile: Pdfzeile): Betrag? = zeile.stuecke.firstOrNull { abs(it.rechts - betrag) < BUENDIG }
			?.let { DeutschesFormat.betrag(it.text) ?: nichtLesbar("Ein Betrag ist kein Betrag.") }

		/** Eine Fußnote: kleine Ziffern, die am rechten Rand der Beträge beginnen. */
		fun istFussnote(stueck: Textstueck): Boolean = stueck.groesse < FUSS && abs(stueck.links - betrag) < BUENDIG &&
			stueck.text.trim().let { text -> text.isNotEmpty() && text.all { it.isDigit() } }

		fun istText(stueck: Textstueck): Boolean = stueck.links > text - SPALTE && abs(stueck.rechts - betrag) >= BUENDIG

		private companion object {
			fun spaltenkopf(kopf: Pdfzeile, name: String): Textstueck =
				kopf.stuecke.firstOrNull { it.text.trim() == name } ?: nichtLesbar("Eine Spalte fehlt: $name.")
		}
	}
}
