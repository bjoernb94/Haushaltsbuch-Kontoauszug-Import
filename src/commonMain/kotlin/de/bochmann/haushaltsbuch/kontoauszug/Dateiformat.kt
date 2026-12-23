package de.bochmann.haushaltsbuch.kontoauszug

/** Format einer Datei mit Kontoauszügen. Die Bibliothek erkennt es am Inhalt, nicht an der Dateiendung. */
public enum class Dateiformat {

	/** Text mit Spalten, je Bank anders aufgebaut. */
	CSV,

	/** PDF, wie die Bank den Auszug verschickt. */
	PDF,

	/** XML nach ISO 20022 (`camt.053`), der Kontoauszug im SEPA-Format. */
	CAMT_053,
}
