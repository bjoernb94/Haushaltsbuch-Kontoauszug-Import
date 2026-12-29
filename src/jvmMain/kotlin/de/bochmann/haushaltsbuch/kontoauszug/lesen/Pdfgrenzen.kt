package de.bochmann.haushaltsbuch.kontoauszug.lesen

import org.apache.pdfbox.cos.COSArray
import org.apache.pdfbox.cos.COSDocument
import org.apache.pdfbox.cos.COSName
import org.apache.pdfbox.cos.COSStream
import org.apache.pdfbox.filter.FilterFactory
import org.apache.pdfbox.io.RandomAccess
import org.apache.pdfbox.io.RandomAccessReadWriteBuffer
import org.apache.pdfbox.io.RandomAccessStreamCache
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.DataFormatException
import java.util.zip.Inflater

/**
 * Grenzen beim Auslesen einer PDF, damit eine präparierte Datei den Speicher nicht sprengt. Darüber
 * `Grund.ZU_UMFANGREICH`. Die Standardwerte lassen eine Umsatzanzeige über viele Jahre zu.
 *
 * @property seiten Höchstzahl an Seiten; geprüft, bevor eine Seite ausgelesen wird.
 * @property bytesJeStrom so viele Bytes darf ein Datenstrom entpackt höchstens haben; auch die Grenze für den
 *   [BegrenzterStreamCache].
 * @property bytesGesamt so viele Bytes dürfen alle Datenströme entpackt zusammen haben.
 * @property zeichenJeSeite Höchstzahl an Zeichen einer Seite; PDFBox hält alle Zeichen einer Seite auf einmal.
 * @property textstuecke Höchstzahl an Textstücken der ganzen PDF.
 */
internal data class Pdfgrenzen(
	val seiten: Int = 500,
	val bytesJeStrom: Long = 64L * 1024 * 1024,
	val bytesGesamt: Long = 256L * 1024 * 1024,
	val zeichenJeSeite: Int = 20_000,
	val textstuecke: Int = 1_000_000,
)

/**
 * Prüft, wie groß die Datenströme einer PDF entpackt sind, ohne sie zu behalten. PDFBox entpackt jeden Strom
 * unbegrenzt in den Arbeitsspeicher, auch mit begrenztem Stream-Cache; deshalb diese Prüfung vorab.
 */
internal class Entpackpruefung(private val grenzen: Pdfgrenzen) {

	private var gesamt = 0L

	/**
	 * Vor dem Laden: Xref- und Objektströme entpackt PDFBox schon beim Laden. Weil Ströme nie in Objektströmen
	 * liegen, steht jeder als `stream … endstream` in der Datei; jeder wird hier versuchsweise mit Flate entpackt.
	 * Was sich so nicht entpacken lässt, etwa verschlüsselt, prüft [nachDemLaden].
	 */
	fun vorDemLaden(inhalt: ByteArray) {
		var ab = 0
		while (true) {
			val stelle = suchen(inhalt, STREAM, ab)
			if (stelle < 0) return
			ab = stelle + STREAM.size
			if (stelle >= 3 && inhalt[stelle - 3] == 'e'.code.toByte() && inhalt[stelle - 2] == 'n'.code.toByte() &&
				inhalt[stelle - 1] == 'd'.code.toByte()
			) continue
			var daten = ab
			if (daten < inhalt.size && inhalt[daten] == '\r'.code.toByte()) daten++
			if (daten < inhalt.size && inhalt[daten] == '\n'.code.toByte()) daten++
			if (daten == ab) continue
			entpacken(inhalt, daten)
		}
	}

	/** Nach dem Laden: entpackt jeden Strom mit seinen Filtern, wie PDFBox es beim Auslesen täte. */
	fun nachDemLaden(dokument: COSDocument) {
		gesamt = 0
		// Ein negativer Wert steht für ein Objekt in einem Objektstrom; dort liegen keine Ströme.
		val schluessel = dokument.xrefTable.filterValues { it >= 0 }.keys.sortedBy { it.number }
		for (s in schluessel) {
			// Ein Objekt, das sich nicht lesen lässt, ist hier null; PDFBox fängt den Fehler selbst ab.
			val objekt = dokument.getObjectFromPool(s).`object`
			if (objekt is COSStream) pruefen(objekt)
		}
	}

	private fun entpacken(inhalt: ByteArray, ab: Int) {
		val inflater = Inflater()
		try {
			inflater.setInput(inhalt, ab, inhalt.size - ab)
			val puffer = ByteArray(PUFFER)
			var laenge = 0L
			while (!inflater.finished()) {
				val n = inflater.inflate(puffer)
				if (n == 0) return
				laenge += n
				zaehlen(laenge, n.toLong())
			}
		}
		catch (e: DataFormatException) {
			// Kein Flate oder kaputt; PDFBox meldet das selbst, falls es den Strom braucht.
		}
		finally {
			inflater.end()
		}
	}

	private fun pruefen(strom: COSStream) {
		val namen = when (val filter = strom.filters) {
			is COSName -> listOf(filter)
			is COSArray -> filter.mapNotNull { it as? COSName }
			else -> emptyList()
		}
		if (namen.isEmpty() || namen.any { it.name !in ENTPACKBAR }) return
		try {
			var eingabe: InputStream = strom.createRawInputStream()
			namen.forEachIndexed { index, name ->
				val letzter = index == namen.lastIndex
				val ausgabe = Zaehler(behalten = !letzter)
				eingabe.use { FilterFactory.INSTANCE.getFilter(name).decode(it, ausgabe, strom, index) }
				eingabe = ByteArrayInputStream(ausgabe.behalten?.toByteArray() ?: ByteArray(0))
			}
		}
		catch (e: IOException) {
			// Kaputt; PDFBox meldet das selbst, falls es den Strom braucht.
		}
	}

	private fun zaehlen(laenge: Long, neu: Long) {
		gesamt += neu
		if (laenge > grenzen.bytesJeStrom) zuUmfangreich("Ein Datenstrom der PDF ist entpackt zu groß.")
		if (gesamt > grenzen.bytesGesamt) zuUmfangreich("Die Datenströme der PDF sind entpackt zu groß.")
	}

	/** Zählt die entpackten Bytes und verwirft sie, außer zwischen zwei Filtern, wo der nächste sie braucht. */
	private inner class Zaehler(behalten: Boolean) : OutputStream() {

		val behalten: ByteArrayOutputStream? = if (behalten) ByteArrayOutputStream() else null
		private var laenge = 0L

		override fun write(b: Int) {
			write(byteArrayOf(b.toByte()), 0, 1)
		}

		override fun write(b: ByteArray, off: Int, len: Int) {
			laenge += len
			zaehlen(laenge, len.toLong())
			behalten?.write(b, off, len)
		}
	}

	private companion object {
		val STREAM = "stream".encodeToByteArray()
		const val PUFFER = 64 * 1024

		/** Filter, die nur entpacken; Bildfilter wie `DCTDecode` braucht das Auslesen von Text nicht. */
		val ENTPACKBAR = setOf(
			"FlateDecode", "Fl", "LZWDecode", "LZW", "ASCIIHexDecode", "AHx", "ASCII85Decode", "A85",
			"RunLengthDecode", "RL", "Crypt",
		)

		fun suchen(inhalt: ByteArray, muster: ByteArray, ab: Int): Int {
			var i = ab
			val ende = inhalt.size - muster.size
			while (i <= ende) {
				if (inhalt[i] == muster[0] && (1 until muster.size).all { inhalt[i + it] == muster[it] }) return i
				i++
			}
			return -1
		}
	}
}

/**
 * Stream-Cache für PDFBox im Arbeitsspeicher, zusammen höchstens [grenze] Bytes; darin legt PDFBox etwa entschlüsselte
 * Ströme ab. Ist er voll, wirft das Schreiben eine [IOException]. Die fängt PDFBox teils selbst ab und liest ohne den
 * Strom weiter; deshalb merkt sich der Cache, dass er [voll] war.
 */
internal class BegrenzterStreamCache(private val grenze: Long) : RandomAccessStreamCache {

	var voll = false
		private set

	private var belegt = 0L

	override fun createBuffer(): RandomAccess = Puffer()

	override fun close() {}

	private fun belegen(bytes: Int) {
		belegt += bytes
		if (belegt > grenze) {
			voll = true
			throw IOException("Der Stream-Cache ist voll.")
		}
	}

	private inner class Puffer : RandomAccessReadWriteBuffer() {

		override fun write(b: Int) {
			belegen(1)
			super.write(b)
		}

		override fun write(b: ByteArray, off: Int, len: Int) {
			belegen(len)
			super.write(b, off, len)
		}
	}
}
