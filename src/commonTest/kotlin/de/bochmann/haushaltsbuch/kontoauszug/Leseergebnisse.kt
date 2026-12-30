package de.bochmann.haushaltsbuch.kontoauszug

/** Der Grund, wenn die Datei nicht gelesen wurde, sonst `null`. Die Meldung prüfen eigene Tests. */
internal fun Leseergebnis.grund(): Grund? = (this as? Leseergebnis.NichtGelesen)?.grund

/** Die Meldung, wenn die Datei nicht gelesen wurde, sonst `null`. */
internal fun Leseergebnis.meldung(): String? = (this as? Leseergebnis.NichtGelesen)?.meldung
