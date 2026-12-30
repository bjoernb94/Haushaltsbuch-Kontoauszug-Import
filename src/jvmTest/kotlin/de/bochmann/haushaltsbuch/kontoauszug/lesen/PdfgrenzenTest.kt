package de.bochmann.haushaltsbuch.kontoauszug.lesen

import de.bochmann.haushaltsbuch.kontoauszug.Grund
import de.bochmann.haushaltsbuch.kontoauszug.Kontoauszugleser
import de.bochmann.haushaltsbuch.kontoauszug.Leseergebnis
import de.bochmann.haushaltsbuch.kontoauszug.grund
import org.apache.pdfbox.cos.COSName
import java.io.ByteArrayOutputStream
import java.util.zip.DeflaterOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Grenzen beim Auslesen von PDFs ([Pdfgrenzen]); meist mit kleinen Grenzen, damit die Tests schnell bleiben. */
class PdfgrenzenTest {

	private val klein = Pdfgrenzen(bytesJeStrom = MB, bytesGesamt = 3 * MB / 2)

	private val flate = listOf(COSName.FLATE_DECODE)

	private fun zuUmfangreich(inhalt: ByteArray, grenzen: Pdfgrenzen = klein): String {
		val fehler = assertFailsWith<NichtLesbarException> { pdfAuslesen(inhalt, grenzen) }
		assertEquals(Grund.ZU_UMFANGREICH, fehler.grund)
		return fehler.message.orEmpty()
	}

	@Test
	fun ueberDerSeitengrenzeUeberDieSchnittstelle() {
		val pdf = PdfErzeuger.pdf(PdfVorlage(List(Pdfgrenzen().seiten + 1) { emptyList() }))

		assertEquals(Grund.ZU_UMFANGREICH, Kontoauszugleser.lesen("auszug.pdf", pdf).grund())
	}

	@Test
	fun bisZurSeitengrenze() {
		val pdf = PdfErzeuger.pdf(PdfVorlage(List(3) { emptyList() }))

		assertEquals(3, pdfAuslesen(pdf, Pdfgrenzen(seiten = 3)).seiten.size)
		zuUmfangreich(pdf, Pdfgrenzen(seiten = 2))
	}

	@Test
	fun kompressionsbombeUeberDieSchnittstelle() {
		val pdf = PdfErzeuger.mitInhalt(listOf(Pdfgrenzen().bytesJeStrom + 1), flate)

		assertEquals(Grund.ZU_UMFANGREICH, Kontoauszugleser.lesen("auszug.pdf", pdf).grund())
	}

	@Test
	fun stromBisZurGrenze() {
		val pdf = PdfErzeuger.mitInhalt(listOf(MB), flate)

		assertEquals(1, pdfAuslesen(pdf, klein).seiten.size)
	}

	/** Ein Strom, den PDFBox schon beim Laden entpackte, etwa ein Xref-Strom; die Datei ist sonst keine PDF. */
	@Test
	fun bombeVorDemLaden() {
		val pdf = ByteArrayOutputStream().apply {
			write("%PDF-1.7\n1 0 obj\n<</Type /XRef /Filter /FlateDecode>>\nstream\r\n".encodeToByteArray())
			write(gepackt(MB + 1))
			write("\nendstream\nendobj\n".encodeToByteArray())
		}.toByteArray()

		zuUmfangreich(pdf)
	}

	/** Zweimal gepackt: Erst der zweite Filter bläht auf; das fällt nur beim Entpacken mit allen Filtern auf. */
	@Test
	fun bombeHinterZweitemFilter() {
		zuUmfangreich(PdfErzeuger.mitInhalt(listOf(MB + 1), listOf(COSName.FLATE_DECODE, COSName.FLATE_DECODE)))
	}

	@Test
	fun lzw() {
		zuUmfangreich(PdfErzeuger.mitInhalt(listOf(MB + 1), listOf(COSName.LZW_DECODE)))
	}

	/** Verschlüsselt lässt sich der Strom vor dem Laden nicht entpacken, erst danach. */
	@Test
	fun verschluesselt() {
		zuUmfangreich(PdfErzeuger.mitInhalt(listOf(MB + 1), flate, eigentuemerSchutz = true))
	}

	@Test
	fun alleStroemeZusammen() {
		val pdf = PdfErzeuger.mitInhalt(listOf(MB, MB), flate)

		zuUmfangreich(pdf)
		assertEquals(2, pdfAuslesen(pdf, klein.copy(bytesGesamt = 3 * MB)).seiten.size)
	}

	/** PDFBox legt den entschlüsselten Strom im Stream-Cache ab; der ist so groß wie ein entpackter Strom. */
	@Test
	fun streamCacheVoll() {
		val meldung = zuUmfangreich(PdfErzeuger.mitInhalt(listOf(MB + 1), emptyList(), eigentuemerSchutz = true))

		assertEquals("Der Speicher zum Lesen der PDF reicht nicht.", meldung)
	}

	@Test
	fun zeichenJeSeite() {
		val pdf = PdfErzeuger.pdf(PdfVorlage(listOf(listOf(PdfVorlage.Text("Lastschrift", 70.0, 100.0, 10.0)))))

		assertEquals(1, pdfAuslesen(pdf, Pdfgrenzen(zeichenJeSeite = 11)).seiten.size)
		zuUmfangreich(pdf, Pdfgrenzen(zeichenJeSeite = 10))
	}

	@Test
	fun textstuecke() {
		val text = PdfVorlage.Text("Lastschrift", 70.0, 100.0, 10.0)
		val pdf = PdfErzeuger.pdf(PdfVorlage(listOf(listOf(text), listOf(text))))

		assertEquals(2, pdfAuslesen(pdf, Pdfgrenzen(textstuecke = 2)).seiten.size)
		zuUmfangreich(pdf, Pdfgrenzen(textstuecke = 1))
	}

	private fun gepackt(bytes: Long): ByteArray = ByteArrayOutputStream().also { aus ->
		DeflaterOutputStream(aus).use { packer ->
			val block = ByteArray(64 * 1024)
			var rest = bytes
			while (rest > 0) {
				val n = minOf(rest, block.size.toLong()).toInt()
				packer.write(block, 0, n)
				rest -= n
			}
		}
	}.toByteArray()

	private companion object {
		const val MB = 1024L * 1024
	}
}
