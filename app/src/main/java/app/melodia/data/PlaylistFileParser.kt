package app.melodia.data

/**
 * Разбор выгрузки плейлиста (CSV из Soundiiz / TuneMyMusic / Exportify или простой TXT)
 * в строки «Исполнитель — Название» для поиска в Яндекс Музыке.
 */
object PlaylistFileParser {

    private val titleKeys = listOf("track name", "track", "title", "song", "name", "название", "трек", "песня")
    private val artistKeys = listOf("artist name", "artist", "artists", "исполнитель", "артист")

    fun parse(text: String): List<String> {
        val lines = text.removePrefix("﻿").lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val sep = listOf(',', ';', '\t').maxByOrNull { c -> lines.first().count { it == c } } ?: ','
        val header = splitCsv(lines.first(), sep).map { it.trim().lowercase() }
        val titleCol = findColumn(header, titleKeys)
        val artistCol = findColumn(header, artistKeys)

        // Нет узнаваемых колонок — считаем, что это простой список: одна строка = один трек
        if (titleCol == null || header.size < 2) return lines.map { it.trim() }

        return lines.drop(1).mapNotNull { line ->
            val cells = splitCsv(line, sep)
            val title = cells.getOrNull(titleCol)?.trim().orEmpty()
            val artist = artistCol?.let { cells.getOrNull(it) }?.trim().orEmpty()
                .split(';', '|').first().trim() // из «A;B» берём первого исполнителя
            when {
                title.isBlank() -> null
                artist.isBlank() -> title
                else -> "$artist — $title"
            }
        }
    }

    private fun findColumn(header: List<String>, keys: List<String>): Int? {
        for (k in keys) {
            val exact = header.indexOfFirst { it == k }
            if (exact >= 0) return exact
        }
        for (k in keys) {
            val partial = header.indexOfFirst { it.contains(k) && !it.contains("uri") && !it.contains("id") }
            if (partial >= 0) return partial
        }
        return null
    }

    /** CSV с кавычками: "a, b","c ""d""" → [a, b] [c "d"]. */
    private fun splitCsv(line: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> { cur.append('"'); i++ }
                c == '"' -> quoted = !quoted
                c == sep && !quoted -> { out += cur.toString(); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out
    }
}
