package app.chompass.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Turns an InBody result PDF into an [InBodyReading], fully on the phone:
 * 1. Text layer (LookinBody / InBody web exports) → [InBodyReportParser.parseText].
 * 2. Image-only PDF (a shared scan or photo) → first page rendered to JPEG and read by the
 *    configured AI model ([readWithVision]) — on-device Gemma when that provider is selected.
 */
object InBodyPdfReader {

    sealed class Outcome {
        data class Read(val reading: InBodyReading, val viaVision: Boolean) : Outcome()
        object Unreadable : Outcome()
    }

    fun isPdf(context: Context, uri: Uri, head: ByteArray? = null): Boolean {
        if (context.contentResolver.getType(uri) == "application/pdf") return true
        val bytes = head ?: context.contentResolver.openInputStream(uri)?.use { s ->
            ByteArray(5).also { s.read(it) }
        } ?: return false
        return String(bytes, Charsets.US_ASCII).startsWith("%PDF")
    }

    suspend fun read(
        context: Context,
        uri: Uri,
        readWithVision: suspend (jpeg: ByteArray) -> String,
    ): Outcome = withContext(Dispatchers.IO) {
        extractText(context, uri)?.let { InBodyReportParser.parseText(it) }?.let {
            return@withContext Outcome.Read(it, viaVision = false)
        }
        val jpeg = renderFirstPage(context, uri) ?: return@withContext Outcome.Unreadable
        val raw = runCatching { readWithVision(jpeg) }.getOrNull() ?: return@withContext Outcome.Unreadable
        InBodyReportParser.parseAiJson(raw)?.let { Outcome.Read(it, viaVision = true) } ?: Outcome.Unreadable
    }

    private fun extractText(context: Context, uri: Uri): String? = runCatching {
        PDFBoxResourceLoader.init(context.applicationContext)
        context.contentResolver.openInputStream(uri)?.use { input ->
            PDDocument.load(input).use { doc ->
                PDFTextStripper().apply { sortByPosition = true; endPage = minOf(doc.numberOfPages, 3) }
                    .getText(doc)
            }
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /** First page at ~1600 px wide on white, JPEG 90 — enough for small table digits. */
    private fun renderFirstPage(context: Context, uri: Uri): ByteArray? = runCatching {
        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd: ParcelFileDescriptor ->
            PdfRenderer(pfd).use { renderer ->
                if (renderer.pageCount == 0) return@use null
                renderer.openPage(0).use { page ->
                    val scale = 1600f / page.width
                    val bmp = Bitmap.createBitmap(
                        (page.width * scale).toInt(), (page.height * scale).toInt(), Bitmap.Config.ARGB_8888,
                    )
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    ByteArrayOutputStream().use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                        bmp.recycle()
                        out.toByteArray()
                    }
                }
            }
        }
    }.getOrNull()
}
