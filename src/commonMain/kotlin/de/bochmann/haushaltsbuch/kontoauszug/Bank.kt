package de.bochmann.haushaltsbuch.kontoauszug

/**
 * Bank, die die Bibliothek kennt. Welche Formate sich für sie lesen lassen, sagt [Bankkatalog.lesbareFormate].
 *
 * Der Name der Konstante ist der Schlüssel, unter dem Backend und SPA die Bank speichern; er ändert sich nicht.
 *
 * @property anzeigename Name der Bank in der Oberfläche.
 */
public enum class Bank(public val anzeigename: String) {
	ING("ING"),
	DEUTSCHE_BANK("Deutsche Bank"),
	FNZ("FNZ Bank"),
}
