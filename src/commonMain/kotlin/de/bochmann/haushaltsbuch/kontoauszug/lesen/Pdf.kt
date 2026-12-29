package de.bochmann.haushaltsbuch.kontoauszug.lesen

import kotlin.math.abs

/**
 * Liest den Text einer PDF aus, je Plattform anders (auf der JVM mit Apache PDFBox).
 *
 * Liefert nur waagerechten Text; gedrehter, etwa am Rand, fehlt. Wirft [NichtLesbarException], mit
 * `Grund.PASSWORT`, wenn die PDF ein Passwort braucht, und mit `Grund.ZU_UMFANGREICH`, wenn sie eine Grenze für Seiten,
 * Text oder Speicher übersteigt (auf der JVM `Pdfgrenzen`).
 */
internal expect fun pdfAuslesen(inhalt: ByteArray): Pdfdokument

/** Der Text einer PDF, Seite für Seite. */
internal class Pdfdokument(val seiten: List<Pdfseite>)

/** Der Text einer Seite, in Zeilen von oben nach unten. */
internal class Pdfseite(stuecke: List<Textstueck>) {

	/** Stücke auf etwa derselben Höhe bilden eine Zeile. */
	val zeilen: List<Pdfzeile> = zeilen(stuecke)

	/** Der Wert rechts neben einer Bezeichnung in derselben Zeile, etwa `IBAN` im Kopf. `null`, wenn sie fehlt. */
	fun wertNeben(bezeichnung: String): String? {
		val zeile = zeilen.firstOrNull { zeile -> zeile.stuecke.any { it.text.trim() == bezeichnung } } ?: return null
		val stueck = zeile.stuecke.first { it.text.trim() == bezeichnung }
		return zeile.stuecke.filter { it.links > stueck.rechts }.joinToString(" ") { it.text.trim() }.ifEmpty { null }
	}

	/**
	 * Der Wert unter einer Bezeichnung, etwa in einer Tabelle mit nur einer Zeile: die Stücke der nächsten Zeile, die
	 * waagerecht mit der Bezeichnung überlappen. `null`, wenn sie fehlt.
	 */
	fun wertUnter(bezeichnung: String): String? {
		val index = zeilen.indexOfFirst { zeile -> zeile.stuecke.any { it.text.trim() == bezeichnung } }
		if (index < 0) return null
		val stueck = zeilen[index].stuecke.first { it.text.trim() == bezeichnung }
		return zeilen.drop(index + 1).firstNotNullOfOrNull { zeile ->
			zeile.stuecke.filter { it.links < stueck.rechts && it.rechts > stueck.links }
				.takeIf { it.isNotEmpty() }
				?.joinToString(" ") { it.text.trim() }
		}
	}

	private companion object {
		/** So weit dürfen Stücke einer Zeile in der Höhe abweichen; Zeilen liegen mindestens 9 pt auseinander. */
		const val TOLERANZ = 3.0

		fun zeilen(stuecke: List<Textstueck>): List<Pdfzeile> {
			val zeilen = mutableListOf<MutableList<Textstueck>>()
			for (stueck in stuecke.sortedBy { it.oben }) {
				val zeile = zeilen.lastOrNull()
				if (zeile != null && abs(stueck.oben - zeile.first().oben) <= TOLERANZ) zeile += stueck
				else zeilen += mutableListOf(stueck)
			}
			return zeilen.map { Pdfzeile(it.sortedBy { stueck -> stueck.links }) }
		}
	}
}

/** Eine Zeile einer Seite, ihre Stücke von links nach rechts. */
internal class Pdfzeile(val stuecke: List<Textstueck>) {

	/** Der ganze Text der Zeile, die Stücke mit einem Leerzeichen verbunden. */
	val text: String get() = stuecke.joinToString(" ") { it.text.trim() }
}

/**
 * Ein Stück Text in einer Schrift, meist ein Wort oder mehrere. Maße in Punkt, von der linken oberen Ecke der Seite.
 *
 * @property oben Höhe der Grundlinie.
 * @property groesse Schriftgröße.
 */
internal data class Textstueck(
	val text: String,
	val links: Double,
	val rechts: Double,
	val oben: Double,
	val groesse: Double,
	val fett: Boolean,
)
