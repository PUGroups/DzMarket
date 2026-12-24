package com.dz.market.feature.reports

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.dz.market.domain.report.Cell
import com.dz.market.domain.report.ReportTable
import java.io.OutputStream

/** PDF أصلي A4 أفقي. يرسمه أندرويد نفسه فتظهر العربية موصولة وبالاتجاه الصحيح. */
object PdfWriter {
    private const val W = 842; private const val H = 595; private const val M = 28f; private const val PAD = 3f

    fun write(title: String, tables: List<ReportTable>, out: OutputStream, rtl: Boolean) {
        val doc = PdfDocument()
        val body = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 7.5f; color = Color.BLACK }
        val head = TextPaint(body).apply { isFakeBoldText = true; color = Color.WHITE }
        val h1 = TextPaint(body).apply { textSize = 15f; isFakeBoldText = true }
        val h2 = TextPaint(body).apply { textSize = 11f; isFakeBoldText = true }
        val fill = Paint().apply { color = Color.rgb(0, 105, 92) }; val line = Paint().apply { color = Color.LTGRAY; strokeWidth = .5f }

        var number = 0; var page: PdfDocument.Page? = null; var y = 0f
        val dir = if (rtl) TextDirectionHeuristics.FIRSTSTRONG_RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR
        // كل الخلايا تبدأ من جهة اللغة نفسها، حتى الاسم اللاتيني داخل جدول عربي
        fun layout(s: String, p: TextPaint, w: Float, lines: Int) = StaticLayout.Builder.obtain(s, 0, s.length, p, w.toInt().coerceAtLeast(8))
            .setTextDirection(dir)
            .setAlignment(if (dir.isRtl(s, 0, s.length) == rtl) Layout.Alignment.ALIGN_NORMAL else Layout.Alignment.ALIGN_OPPOSITE).setMaxLines(lines).setEllipsize(android.text.TextUtils.TruncateAt.END).build()
        fun Canvas.put(l: StaticLayout, x: Float, top: Float) { save(); translate(x, top); l.draw(this); restore() }
        fun newPage() {
            page?.let(doc::finishPage)
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, ++number).create()); y = M
            page!!.canvas.drawText(number.toString(), W / 2f, H - 12f, body)
        }
        fun paragraph(s: String, p: TextPaint) { val l = layout(s, p, W - 2 * M, 2); if (y + l.height > H - M) newPage(); page!!.canvas.put(l, M, y); y += l.height + 6 }

        newPage(); paragraph(title, h1)
        for (t in tables) {
            if (y > H - 100) newPage()
            paragraph("${t.title} (${t.rows.size})", h2)
            val widths = widths(t); val n = t.headers.size
            fun row(cells: List<String>, p: TextPaint, header: Boolean) {
                val ls = cells.mapIndexed { i, c -> layout(c, p, widths[i] - 2 * PAD, 3) }
                val h = ls.maxOf { it.height } + 2 * PAD
                if (y + h > H - M) { newPage(); if (!header) row(t.headers, head, true) }
                val c = page!!.canvas
                if (header) c.drawRect(M, y, W - M, y + h, fill)
                var x = if (rtl) W - M else M
                for (i in 0 until n) { if (rtl) x -= widths[i]; c.put(ls[i], x + PAD, y + PAD); if (!rtl) x += widths[i] }
                y += h; c.drawLine(M, y, W - M, y, line)
            }
            row(t.headers, head, true)
            for (r in t.rows) row(r.map { when (it) { is Cell.Num -> it.value; is Cell.Text -> it.value } }, body, false)
            y += 14
        }
        page?.let(doc::finishPage)
        try { doc.writeTo(out) } finally { doc.close() }
    }

    /** عرض كل عمود حسب متوسط طول محتواه، بحدود معقولة. */
    private fun widths(t: ReportTable): List<Float> {
        val w = t.headers.indices.map { i -> (t.rows.take(200).map { r -> when (val c = r[i]) { is Cell.Num -> c.value.length; is Cell.Text -> c.value.length } } + t.headers[i].length).average().coerceIn(6.0, 30.0) }
        return w.map { (it / w.sum() * (W - 2 * M)).toFloat() }
    }
}
