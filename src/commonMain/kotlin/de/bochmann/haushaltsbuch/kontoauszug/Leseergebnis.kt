package de.bochmann.haushaltsbuch.kontoauszug

/** Ergebnis von [Kontoauszugleser.lesen]: ein Kontoauszug oder der Grund, warum die Datei nicht gelesen wurde. */
public sealed interface Leseergebnis {

	/** Die Datei wurde gelesen. */
	public data class Gelesen(val kontoauszug: Kontoauszug) : Leseergebnis

	/** Die Datei wurde nicht gelesen. */
	public data class NichtGelesen(val grund: Grund) : Leseergebnis
}

/** Warum eine Datei nicht gelesen wurde. */
public enum class Grund {

	/** Das Format ist erkannt, die Datei aber kaputt oder anders aufgebaut als erwartet. */
	NICHT_LESBAR,

	/** Die Datei ist mit einem Passwort geschützt. */
	PASSWORT,

	/** Kein Leser kennt die Datei: anderes Format, andere Bank oder gar kein Kontoauszug. */
	UNBEKANNTES_FORMAT,
}
