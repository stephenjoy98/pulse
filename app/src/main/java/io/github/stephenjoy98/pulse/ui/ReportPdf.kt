package io.github.stephenjoy98.pulse.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.toArgb
import java.io.OutputStream

/** The report on A4 pages: black on white, whatever the app's theme. */
object ReportPdf {
    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val MARGIN = 40f
    private const val LINE = 18f
    /** Where each column starts; the last holds the app's name. */
    private val COLUMNS = floatArrayOf(MARGIN, 160f, 220f, 310f, 380f, 440f)

    /** A line of the table, or with one text a heading. */
    class Line(val cells: List<String>)

    private fun paint(size: Float, bold: Boolean = false, colour: Int = 0xFF1B1B1B.toInt()) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; color = colour; typeface = Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    /** [grid] with its [days]' names is drawn on the first page if there is one. */
    fun write(out: OutputStream, title: String, subtitle: String, head: List<String>, lines: List<Line>, days: List<String>, grid: Array<IntArray>?) {
        val text = paint(10f); val bold = paint(10f, bold = true); val grey = paint(9f, colour = 0xFF666666.toInt())
        val rule = Paint().apply { color = 0xFFDDDDDD.toInt(); strokeWidth = 0.5f }
        val pdf = PdfDocument()
        try {
            var number = 0
            var page: PdfDocument.Page? = null
            var y = 0f
            fun newPage(): Canvas {
                page?.let(pdf::finishPage)
                number++
                val next = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, number).create())
                page = next
                next.canvas.drawText("Pulse · page $number", MARGIN, HEIGHT - 24f, grey)
                y = MARGIN + 10f
                return next.canvas
            }
            fun header(c: Canvas) {
                head.forEachIndexed { i, h -> c.drawText(h, COLUMNS[i], y, grey) }
                y += 6f
                c.drawLine(MARGIN, y, WIDTH - MARGIN, y, rule)
                y += LINE - 4f
            }
            var c = newPage()
            c.drawText(title, MARGIN, y + 10f, paint(20f, bold = true)); y += 30f
            c.drawText(subtitle, MARGIN, y, grey); y += 26f
            if (grid != null) y = drawGrid(c, y, days, grid, grey) + 24f
            header(c)
            lines.forEachIndexed { i, line ->
                // A heading isn't left alone at the end of a page.
                val needs = if (line.cells.size == 1 && i < lines.lastIndex) 3 * LINE else LINE
                if (y + needs > HEIGHT - MARGIN - 10f) { c = newPage(); header(c) }
                if (line.cells.size == 1) { y += 6f; c.drawText(line.cells[0], MARGIN, y, bold) }
                else line.cells.forEachIndexed { k, s ->
                    val room = (COLUMNS.getOrNull(k + 1) ?: (WIDTH - MARGIN)) - COLUMNS[k] - 6f
                    val p = if (k == 1) bold else text
                    val fits = p.breakText(s, true, room, null)
                    c.drawText(if (fits < s.length) s.take((fits - 1).coerceAtLeast(0)) + "…" else s, COLUMNS[k], y, p)
                }
                y += LINE
            }
            page?.let(pdf::finishPage)
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    private fun drawGrid(c: Canvas, top: Float, days: List<String>, grid: Array<IntArray>, grey: Paint): Float {
        val left = MARGIN + 34f
        val cell = (WIDTH - MARGIN - left) / 24
        val height = 14f
        val most = grid.maxOf { it.max() }
        val fill = Paint()
        grid.forEachIndexed { d, hours ->
            c.drawText(days[d], MARGIN, top + d * height + 10f, grey)
            hours.forEachIndexed { h, n ->
                fill.color = if (n == 0) 0xFFEEEEEE.toInt() else colourAt(HoursOnPaper, shade(n, most)).toArgb()
                c.drawRect(left + h * cell, top + d * height, left + (h + 1) * cell - 2f, top + (d + 1) * height - 2f, fill)
            }
        }
        val bottom = top + 7 * height + 10f
        for (h in listOf(0, 6, 12, 18)) c.drawText("%02d".format(h), left + h * cell, bottom, grey)
        return bottom
    }
}
