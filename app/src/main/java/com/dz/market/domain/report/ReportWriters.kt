package com.dz.market.domain.report

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

sealed interface Cell {
    data class Text(val value: String) : Cell
    /** قيمة عشرية جاهزة بنقطة ("4500.50"): تبقى رقماً في Excel. */
    data class Num(val value: String) : Cell
}
fun text(s: String?) = Cell.Text(s.orEmpty())
fun money(minor: Long?): Cell = if (minor == null) Cell.Text("") else Cell.Num(java.math.BigDecimal(minor).movePointLeft(2).toPlainString())
fun num(v: Number?): Cell = if (v == null) Cell.Text("") else Cell.Num(v.toString())

data class ReportTable(val title: String, val headers: List<String>, val rows: List<List<Cell>>)

object CsvWriter {
    fun write(tables: List<ReportTable>): String = buildString {
        append('\uFEFF') // ليفتح Excel العربية بشكل صحيح
        tables.forEachIndexed { i, t ->
            if (i > 0) append("\r\n")
            if (tables.size > 1) append(quote(t.title)).append("\r\n")
            append(t.headers.joinToString(",") { quote(it) }).append("\r\n")
            for (r in t.rows) append(r.joinToString(",") { c -> when (c) { is Cell.Num -> c.value; is Cell.Text -> quote(safe(c.value)) } }).append("\r\n")
        }
    }

    /** عناوين الإعلانات تأتي من الإنترنت: نمنع تفسيرها كمعادلة في Excel. */
    fun safe(s: String) = if (s.isNotEmpty() && s[0] in "=+-@\t\r") "'$s" else s
    private fun quote(s: String) = if (s.any { it in ",\"\r\n;" }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}

/** ملف xlsx صغير بلا مكتبات: ورقة لكل جدول، نصوص مضمّنة، وأرقام حقيقية. */
object XlsxWriter {
    private const val NS = "http://schemas.openxmlformats.org"

    fun write(tables: List<ReportTable>, out: OutputStream, rtl: Boolean = false) {
        val names = sheetNames(tables.map { it.title })
        ZipOutputStream(out).use { z ->
            fun put(path: String, xml: String) {
                z.putNextEntry(ZipEntry(path)); z.write(("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" + xml).toByteArray()); z.closeEntry()
            }
            put("[Content_Types].xml", """<Types xmlns="$NS/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                names.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } + "</Types>")
            put("_rels/.rels", """<Relationships xmlns="$NS/package/2006/relationships"><Relationship Id="rId1" Type="$NS/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            put("xl/workbook.xml", """<workbook xmlns="$NS/spreadsheetml/2006/main" xmlns:r="$NS/officeDocument/2006/relationships"><sheets>""" +
                names.mapIndexed { i, n -> """<sheet name="${esc(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("") + "</sheets></workbook>")
            put("xl/_rels/workbook.xml.rels", """<Relationships xmlns="$NS/package/2006/relationships">""" +
                names.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="$NS/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } + "</Relationships>")
            tables.forEachIndexed { i, t ->
                val sb = StringBuilder("""<worksheet xmlns="$NS/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"${if (rtl) " rightToLeft=\"1\"" else ""}/></sheetViews><sheetData>""")
                (listOf(t.headers.map { Cell.Text(it) }) + t.rows).forEachIndexed { r, row ->
                    sb.append("<row r=\"${r + 1}\">")
                    row.forEachIndexed { c, cell ->
                        val ref = column(c) + (r + 1)
                        when (cell) {
                            is Cell.Num -> sb.append("<c r=\"$ref\"><v>${cell.value}</v></c>")
                            is Cell.Text -> if (cell.value.isNotEmpty()) sb.append("<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(cell.value.take(32_000))}</t></is></c>")
                        }
                    }
                    sb.append("</row>")
                }
                put("xl/worksheets/sheet${i + 1}.xml", sb.append("</sheetData></worksheet>").toString())
            }
        }
    }

    fun column(i: Int): String { var n = i; var s = ""; do { s = ('A' + n % 26) + s; n = n / 26 - 1 } while (n >= 0); return s }

    fun sheetNames(titles: List<String>): List<String> {
        val used = mutableSetOf<String>()
        return titles.map { t ->
            val base = t.map { if (it in "[]:*?/\\") ' ' else it }.joinToString("").trim().take(27).ifEmpty { "Sheet" }
            var n = base; var k = 2
            while (!used.add(n.lowercase())) n = "$base ${k++}"
            n
        }
    }

    private fun esc(s: String) = buildString {
        for (c in s) when {
            c == '&' -> append("&amp;"); c == '<' -> append("&lt;"); c == '>' -> append("&gt;"); c == '"' -> append("&quot;")
            c < ' ' && c !in "\t\n\r" -> {}
            c == '\uFFFE' || c == '\uFFFF' -> {}
            else -> append(c)
        }
    }
}
