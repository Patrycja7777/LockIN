package com.example.lockin.importer

/** CSV with escaped quotes and multiline fields. Comma, semicolon and tab are supported. */
object CsvReader {
    fun read(input: String, forcedDelimiter: Char? = null): List<List<String>> {
        val text = input.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val delimiter = forcedDelimiter ?: detectDelimiter(text)
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var afterQuote = false
        var index = 0

        fun finishField() {
            require(row.size < 128) { "CSV ma zbyt wiele kolumn (maksymalnie 128)." }
            row.add(field.toString())
            field.setLength(0)
            afterQuote = false
        }
        fun finishRow() {
            finishField()
            if (row.any { it.isNotBlank() }) rows.add(row.toList())
            row.clear()
            require(rows.size <= 5001) { "CSV może zawierać najwyżej 5000 materiałów i nagłówek." }
        }

        while (index < text.length) {
            val char = text[index]
            if (quoted) {
                if (char == '"') {
                    if (index + 1 < text.length && text[index + 1] == '"') {
                        field.append('"')
                        index++
                    } else {
                        quoted = false
                        afterQuote = true
                    }
                } else field.append(char)
            } else {
                when {
                    char == delimiter -> finishField()
                    char == '\n' -> finishRow()
                    afterQuote && char.isWhitespace() -> Unit
                    afterQuote -> error("CSV: po zamykającym cudzysłowie oczekiwano separatora lub nowego wiersza.")
                    char == '"' && field.isEmpty() -> quoted = true
                    char == '"' -> error("CSV: cudzysłów wewnątrz pola musi być zapisany jako podwójny cudzysłów w polu cytowanym.")
                    else -> field.append(char)
                }
            }
            require(field.length <= 200_000) { "Pojedyncze pole CSV jest zbyt długie." }
            index++
        }
        require(!quoted) { "CSV: niezamknięty cudzysłów." }
        if (field.isNotEmpty() || row.isNotEmpty() || afterQuote) finishRow()
        return rows
    }

    private fun detectDelimiter(text: String): Char {
        val counts = mutableMapOf(',' to 0, ';' to 0, '\t' to 0)
        var quoted = false
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (char == '"') {
                if (quoted && index + 1 < text.length && text[index + 1] == '"') index++
                else quoted = !quoted
            } else if (!quoted) {
                if (char == '\n' || char == '\r') break
                if (char in counts) counts[char] = counts.getValue(char) + 1
            }
            index++
        }
        return counts.maxByOrNull { it.value }?.key ?: ','
    }
}
