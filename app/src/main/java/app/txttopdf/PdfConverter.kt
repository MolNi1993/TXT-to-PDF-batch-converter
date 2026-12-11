package app.txttopdf

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import java.io.FilterInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Converts .txt files to PDF completely offline.
 * Uses only android.graphics.pdf.PdfDocument – no external libraries, no network.
 */
object PdfConverter {

    // A4 in PostScript points (72 dpi)
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 42f
    private const val FONT_SIZE = 11f
    private const val LINE_SPACING = 1.35f

    // Share of the per-file progress for each phase
    private const val P_READ = 0.25f
    private const val P_WRAP = 0.25f
    private const val P_DRAW = 0.40f
    // the remaining 0.10 is writing the file

    enum class Failure { CREATE_OUTPUT, OPEN_OUTPUT, READ, OUT_OF_MEMORY, CANCELLED, OTHER }

    sealed class Result {
        data class Success(val fileName: String, val pages: Int) : Result()
        data class Error(val fileName: String, val failure: Failure, val detail: String? = null) : Result()
    }

    class CancelledException : RuntimeException("cancelled")

    /**
     * Converts a single text file and writes the PDF to [outputDir].
     * @param sourceName display name of the source file (incl. .txt)
     * @param sizeHint file size in bytes (for the progress of the reading phase), 0 if unknown
     * @param onProgress progress of this file from 0 to 1
     * @param isCancelled checked regularly; conversion stops when it returns true
     */
    fun convertFile(
        context: Context,
        sourceUri: Uri,
        sourceName: String,
        outputDir: DocumentFile,
        sizeHint: Long = 0L,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): Result {
        var target: DocumentFile? = null
        var document: PdfDocument? = null
        return try {
            val text = readText(context, sourceUri, sizeHint, isCancelled) { onProgress(it * P_READ) }
                ?: return Result.Error(sourceName, Failure.READ)
            DebugLog.log("Read '$sourceName': ${text.length} characters")

            val baseName = sourceName.substringBeforeLast('.', sourceName)
            val pdfName = "$baseName.pdf"

            val paint = Paint().apply {
                typeface = Typeface.MONOSPACE
                textSize = FONT_SIZE
                isAntiAlias = true
                color = Color.BLACK
            }
            val lines = wrapText(text, paint, PAGE_WIDTH - 2 * MARGIN, isCancelled) {
                onProgress(P_READ + it * P_WRAP)
            }
            DebugLog.log("Wrapped '$sourceName' into ${lines.size} lines")

            val built = buildPdf(lines, paint, isCancelled) { onProgress(P_READ + P_WRAP + it * P_DRAW) }
            val doc = built.first
            document = doc
            val pages = built.second

            // Replace an existing PDF with the same name
            outputDir.findFile(pdfName)?.let {
                DebugLog.log("Replacing existing '$pdfName'")
                it.delete()
            }
            target = outputDir.createFile("application/pdf", pdfName)
                ?: return Result.Error(sourceName, Failure.CREATE_OUTPUT)

            val out = context.contentResolver.openOutputStream(target.uri)
                ?: return Result.Error(sourceName, Failure.OPEN_OUTPUT).also { target?.delete() }
            out.use { doc.writeTo(it) }
            onProgress(1f)
            DebugLog.log("Wrote '$pdfName' ($pages pages)")
            Result.Success(pdfName, pages)
        } catch (e: CancelledException) {
            target?.delete()
            DebugLog.log("Cancelled while converting '$sourceName'")
            Result.Error(sourceName, Failure.CANCELLED)
        } catch (e: OutOfMemoryError) {
            target?.delete()
            DebugLog.log("Out of memory while converting '$sourceName'")
            Result.Error(sourceName, Failure.OUT_OF_MEMORY)
        } catch (e: Exception) {
            target?.delete()
            DebugLog.log("Error while converting '$sourceName'", e)
            Result.Error(sourceName, Failure.OTHER, e.message ?: e.javaClass.simpleName)
        } finally {
            document?.close()
        }
    }

    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) count += it }
    }

    private fun readText(
        context: Context,
        uri: Uri,
        sizeHint: Long,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): String? {
        val input = context.contentResolver.openInputStream(uri) ?: return null
        CountingInputStream(input.buffered()).use { counting ->
            val reader = InputStreamReader(counting, StandardCharsets.UTF_8)
            val sb = StringBuilder(if (sizeHint in 1..Int.MAX_VALUE) sizeHint.toInt() else 16 * 1024)
            val buf = CharArray(64 * 1024)
            while (true) {
                if (isCancelled()) throw CancelledException()
                val n = reader.read(buf)
                if (n < 0) break
                sb.append(buf, 0, n)
                if (sizeHint > 0) onProgress((counting.count.toFloat() / sizeHint).coerceIn(0f, 1f))
            }
            onProgress(1f)
            if (sb.isNotEmpty() && sb[0] == '﻿') sb.deleteCharAt(0) // UTF-8 BOM
            return sb.toString()
        }
    }

    private fun buildPdf(
        lines: List<String>,
        paint: Paint,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): Pair<PdfDocument, Int> {
        val lineHeight = FONT_SIZE * LINE_SPACING
        val bottomLimit = PAGE_HEIGHT - MARGIN

        val document = PdfDocument()
        try {
            var pageNumber = 1
            var page = document.startPage(
                PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            )
            var canvas = page.canvas
            var y = MARGIN + FONT_SIZE

            lines.forEachIndexed { i, line ->
                if (y > bottomLimit) {
                    document.finishPage(page)
                    if (isCancelled()) throw CancelledException()
                    onProgress(i.toFloat() / lines.size)
                    pageNumber++
                    page = document.startPage(
                        PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                    )
                    canvas = page.canvas
                    y = MARGIN + FONT_SIZE
                }
                if (line.isNotEmpty()) canvas.drawText(line, MARGIN, y, paint)
                y += lineHeight
            }
            document.finishPage(page)
            onProgress(1f)
            return document to pageNumber
        } catch (e: Throwable) {
            document.close()
            throw e
        }
    }

    /**
     * Wraps the text so that every line fits into [maxWidth].
     * Empty lines are kept, tabs become four spaces, overlong words are split hard.
     */
    internal fun wrapText(
        text: String,
        paint: Paint,
        maxWidth: Float,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
    ): List<String> {
        val output = mutableListOf<String>()
        val logicalLines = text.replace("\t", "    ")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split("\n")

        logicalLines.forEachIndexed { index, line ->
            if (index % 500 == 0) {
                if (isCancelled()) throw CancelledException()
                onProgress(index.toFloat() / logicalLines.size)
            }
            if (line.isEmpty()) {
                output.add("")
                return@forEachIndexed
            }
            if (paint.measureText(line) <= maxWidth) {
                output.add(line)
                return@forEachIndexed
            }

            val current = StringBuilder()
            for (word in line.split(" ")) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current.setLength(0)
                    current.append(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        output.add(current.toString())
                        current.setLength(0)
                    }
                    // A single word wider than the page -> split character by character
                    if (paint.measureText(word) > maxWidth) {
                        val chunk = StringBuilder()
                        for (ch in word) {
                            if (paint.measureText(chunk.toString() + ch) <= maxWidth) {
                                chunk.append(ch)
                            } else {
                                output.add(chunk.toString())
                                chunk.setLength(0)
                                chunk.append(ch)
                            }
                        }
                        if (chunk.isNotEmpty()) current.append(chunk)
                    } else {
                        current.append(word)
                    }
                }
            }
            if (current.isNotEmpty()) output.add(current.toString())
        }
        onProgress(1f)
        return output
    }
}
