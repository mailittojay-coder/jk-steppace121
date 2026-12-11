package com.steppace.core

import java.util.Locale

/** Minimal RFC 4180 CSV writer. Doubles get a fixed three decimals and a dot separator. */
object Csv {
    fun escape(value: Any?): String {
        val text = when (value) {
            null -> ""
            is Double -> if (value.isFinite()) String.format(Locale.US, "%.3f", value) else ""
            else -> value.toString()
        }
        val needsQuotes = text.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + text.replace("\"", "\"\"") + "\"" else text
    }

    /** Parses CSV text (quoted fields, doubled quotes, CRLF or LF) into rows. Blank lines are skipped. */
    fun parse(text: String): List<List<String>> {
        val s = text.removePrefix("\uFEFF")
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0

        fun endField() {
            row.add(field.toString())
            field.setLength(0)
        }

        fun endRow() {
            endField()
            if (!(row.size == 1 && row[0].isEmpty())) rows.add(row)
            row = ArrayList()
        }

        while (i < s.length) {
            val c = s[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < s.length && s[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> endField()
                    '\r' -> Unit
                    '\n' -> endRow()
                    else -> field.append(c)
                }
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    fun build(header: List<String>, rows: List<List<Any?>>): String = buildString {
        append(header.joinToString(",") { escape(it) }).append("\r\n")
        for (row in rows) {
            append(row.joinToString(",") { escape(it) }).append("\r\n")
        }
    }
}
