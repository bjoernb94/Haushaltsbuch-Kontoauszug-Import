package de.bochmann.haushaltsbuch.kontoauszug

import de.bochmann.haushaltsbuch.kontoauszug.lesen.Leser
import kotlin.jvm.JvmStatic

/**
 * Die bekannten Banken: welche Bank zu einer IBAN gehört und welche Formate sich für sie lesen lassen.
 *
 * Die Bankleitzahlen stammen aus der Bankleitzahlendatei der Deutschen Bundesbank ([QUELLE], Stand [STAND]).
 */
public object Bankkatalog {

	/** Woher die Bankleitzahlen stammen. */
	public const val QUELLE: String = Bankleitzahlen.QUELLE

	/** Gültigkeit der Bankleitzahlendatei, aus der die Bankleitzahlen stammen. */
	public const val STAND: String = Bankleitzahlen.STAND

	/** Alle bekannten Banken in fester Reihenfolge. */
	@JvmStatic
	public fun banken(): List<Bank> = Bank.entries

	/**
	 * Bank zu einer deutschen IBAN, ermittelt aus der Bankleitzahl. Leerzeichen und Kleinschreibung sind erlaubt.
	 *
	 * Die Prüfsumme prüft das Backend. `null` heißt: keine deutsche IBAN oder keine bekannte Bank.
	 */
	@JvmStatic
	public fun bankZurIban(iban: String): Bank? {
		val bereinigt = iban.filterNot { it.isWhitespace() }.uppercase()
		if (bereinigt.length != 22 || !bereinigt.startsWith("DE") || !bereinigt.drop(2).all { it in '0'..'9' }) {
			return null
		}
		return Bankleitzahlen.BANKEN[bereinigt.substring(4, 12)]
	}

	/** Formate, die sich für die Bank lesen lassen, in der Reihenfolge von [Dateiformat]. Leer: noch nicht lesbar. */
	@JvmStatic
	public fun lesbareFormate(bank: Bank): List<Dateiformat> = lesbareFormate(bank, Leserverzeichnis.ALLE)

	internal fun lesbareFormate(bank: Bank, leser: List<Leser>): List<Dateiformat> =
		leser.filter { it.bank == bank }.map { it.format }.distinct().sorted()
}
