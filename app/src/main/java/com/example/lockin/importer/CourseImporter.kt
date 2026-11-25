package com.example.lockin.importer

import com.example.lockin.data.AnswerOption
import com.example.lockin.data.ContentCodec
import com.example.lockin.data.CourseKind
import com.example.lockin.data.ImportItem
import com.example.lockin.data.ImportedCourse
import com.example.lockin.data.LessonContent
import com.example.lockin.data.stableHash
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.Charset
import java.text.Normalizer
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

class ImportException(message: String) : IllegalArgumentException(message)

/** No Android dependencies: import validation can be tested on the JVM. */
class CourseImporter {
    companion object {
        const val MAX_FILE_BYTES = 8 * 1024 * 1024
        private const val MAX_ARCHIVE_BYTES = 20 * 1024 * 1024
        private const val MAX_ITEMS = 5000
        private val sourceExtensions = setOf(
            "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "c", "cpp", "h", "cs",
            "go", "rs", "php", "rb", "swift", "sql", "sh", "bash", "ps1", "yaml", "yml",
            "xml", "html", "css", "dockerfile", "conf", "ini",
        )
    }

    private data class UnitData(
        val name: String,
        val id: String? = null,
        val title: String? = null,
        val items: List<ImportItem>,
    )

    fun import(
        fileName: String,
        bytes: ByteArray,
        kind: CourseKind,
        titleOverride: String = "",
    ): ImportedCourse {
        try {
            require(bytes.isNotEmpty()) { "Wybrany plik jest pusty." }
            require(bytes.size <= MAX_FILE_BYTES) { "Plik może mieć najwyżej 8 MB." }
            val warnings = mutableListOf<String>()
            val archive = isZip(bytes) || extension(fileName) == "zip"
            val units = if (archive) {
                readArchive(bytes, kind, warnings)
            } else listOf(readUnit(fileName, bytes, kind, warnings))
            require(units.isNotEmpty()) { "Brak materiałów zgodnych z wybraną kategorią." }

            val items = units.flatMap { unit ->
                if (units.size == 1 && (!archive || !unit.id.isNullOrBlank())) unit.items else unit.items.map {
                    it.copy(sourceId = "${stableHash(unit.name).take(16)}:${it.sourceId}")
                }
            }
            require(items.isNotEmpty()) { "Plik nie zawiera żadnych materiałów." }
            require(items.size <= MAX_ITEMS) { "Jeden kurs może mieć najwyżej 5000 materiałów." }
            require(items.map { it.sourceId }.distinct().size == items.size) {
                "Powtarzające się identyfikatory materiałów. Nadaj każdemu materiałowi inne pole id."
            }
            val mainUnit = units.singleOrNull()
            val sourceId = mainUnit?.id?.takeIf { it.isNotBlank() }
                ?: "file:${kind.name}:${fileName.substringAfterLast('/').lowercase(Locale.ROOT)}"
            val title = titleOverride.trim().ifEmpty {
                mainUnit?.title?.takeIf { it.isNotBlank() } ?: baseName(fileName)
            }
            require(title.length <= 200) { "Nazwa kursu może mieć najwyżej 200 znaków." }
            return ImportedCourse(
                id = "course:${stableHash(sourceId)}", title = title, kind = kind,
                items = items, sourceName = fileName, warnings = warnings.distinct(),
            )
        } catch (error: ImportException) {
            throw error
        } catch (error: Exception) {
            throw ImportException(error.message?.take(400) ?: "Nie udało się odczytać pliku.")
        }
    }

    private fun readUnit(
        name: String, bytes: ByteArray, kind: CourseKind, warnings: MutableList<String>,
    ): UnitData {
        val ext = extension(name)
        val text = decodeText(bytes, warnings)
        val trimmed = text.trimStart()
        return when {
            ext == "json" || (ext.isEmpty() && (trimmed.startsWith("{") || trimmed.startsWith("["))) ->
                readJson(name, text, kind)
            ext == "csv" || ext == "tsv" -> readCsv(name, text, kind, ext == "tsv")
            kind != CourseKind.QUIZ && (ext in setOf("txt", "md", "markdown") ||
                ext.isEmpty() || (kind == CourseKind.CODE && ext in sourceExtensions)) ->
                readText(name, text, kind)
            else -> throw ImportException(
                if (kind == CourseKind.QUIZ) "Pytania ABCD wymagają JSON, CSV, TSV albo ZIP z takimi plikami."
                else "Nieobsługiwany format .$ext. Użyj JSON, CSV, TSV, TXT, MD lub pliku z kodem.",
            )
        }
    }

    private fun readArchive(
        bytes: ByteArray, kind: CourseKind, warnings: MutableList<String>,
    ): List<UnitData> {
        val units = mutableListOf<UnitData>()
        var total = 0
        var entries = 0
        var skipped = 0
        val paths = mutableSetOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                require(entries <= 200) { "ZIP może zawierać najwyżej 200 wpisów." }
                val name = entry.name.replace('\\', '/')
                require(!name.startsWith('/') && !Regex("^[A-Za-z]:").containsMatchIn(name) &&
                    name.split('/').none { it == ".." }) { "ZIP zawiera niedozwoloną ścieżkę: $name" }
                require(paths.add(name)) { "ZIP zawiera powtórzoną ścieżkę: $name" }
                require(extension(name) != "zip") { "ZIP wewnątrz ZIP nie jest obsługiwany." }
                // Read every member with a limit; never extract archive paths to the device.
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_ARCHIVE_BYTES) { "ZIP po rozpakowaniu przekracza 20 MB." }
                    require(output.size() + count <= MAX_FILE_BYTES) { "Plik w ZIP przekracza 8 MB: $name" }
                    output.write(buffer, 0, count)
                }
                if (entry.isDirectory) { zip.closeEntry(); continue }
                val ext = extension(name)
                val hidden = name.split('/').any { it.startsWith('.') || it == "__MACOSX" }
                val compatible = ext in setOf("json", "csv", "tsv") ||
                    (kind != CourseKind.QUIZ && ext in setOf("txt", "md", "markdown")) ||
                    (kind == CourseKind.CODE && (ext in sourceExtensions || ext.isEmpty()))
                if (!hidden && compatible) {
                    try {
                        units.add(readUnit(name, output.toByteArray(), kind, warnings))
                    } catch (error: Exception) {
                        throw ImportException("ZIP / $name: ${error.message}")
                    }
                } else skipped++
                require(units.sumOf { it.items.size } <= MAX_ITEMS) { "ZIP ma więcej niż 5000 materiałów." }
                zip.closeEntry()
            }
        }
        require(units.isNotEmpty()) { "ZIP nie zawiera plików zgodnych z wybraną kategorią." }
        if (skipped > 0) warnings.add("Pominięto nieobsługiwane lub pomocnicze pliki z ZIP: $skipped.")
        return units
    }

    private fun readJson(name: String, text: String, kind: CourseKind): UnitData {
        val root = try { ContentCodec.json.parseToJsonElement(text) }
        catch (_: Exception) { throw ImportException("Niepoprawny JSON. Sprawdź przecinki, cudzysłowy i nawiasy.") }
        val metadata = (root as? JsonObject)?.let { (it.value("course", "kurs") as? JsonObject) ?: it }
        val version = metadata?.value("schemaVersion") ?: (root as? JsonObject)?.value("schemaVersion")
        require(version == null || (version as? JsonPrimitive)?.content == "1") {
            "Nieobsługiwana wersja formatu JSON. Ta wersja aplikacji obsługuje schemaVersion: 1."
        }
        val array = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                val container = metadata ?: root
                val elements = container.value("items", "questions", "materials", "lessons", "pytania", "materialy")
                    ?: root.value("items", "questions", "materials", "lessons", "pytania", "materialy")
                when (elements) {
                    null -> JsonArray(listOf(root))
                    is JsonArray -> elements
                    else -> throw ImportException("Pole items/questions musi być listą materiałów.")
                }
            }
            else -> throw ImportException("JSON musi zawierać obiekt kursu albo listę materiałów.")
        }
        require(array.size <= MAX_ITEMS) { "JSON ma więcej niż 5000 materiałów." }
        val items = array.mapIndexed { index, element ->
            try {
                val obj = element as? JsonObject ?: throw ImportException("Materiał musi być obiektem JSON.")
                itemFromObject(obj, index, kind)
            } catch (error: Exception) { throw ImportException("Materiał ${index + 1}: ${error.message}") }
        }
        return UnitData(name, metadata?.string("id", "courseId", "identyfikator"),
            metadata?.string("title", "name", "nazwa", "tytul"), items)
    }

    private fun itemFromObject(obj: JsonObject, index: Int, kind: CourseKind): ImportItem {
        val title = obj.string("title", "tytul", "name", "nazwa").orEmpty()
        val body = obj.string("question", "prompt", "pytanie", "text", "content", "body", "tresc", "theory").orEmpty()
        val code = obj.string("code", "kod", "snippet").orEmpty()
        val explanation = obj.string("explanation", "wyjasnienie", "solution", "rozwiazanie").orEmpty()
        val language = obj.string("language", "jezyk").orEmpty()
        val content = if (kind == CourseKind.QUIZ) {
            val options = readOptions(obj)
            val correct = readCorrect(obj.value("correct", "correctAnswers", "correctAnswer", "answer", "poprawne", "poprawna"), options)
            LessonContent(title, body.ifBlank { title }, code, language, options, correct, explanation)
        } else {
            val contentText = if (kind == CourseKind.CODE && code.isBlank()) "" else body
            LessonContent(
                title = title.ifBlank { "Materiał ${index + 1}" }, text = contentText,
                code = if (kind == CourseKind.CODE) code.ifBlank { body } else code,
                language = language, explanation = explanation,
            )
        }
        return validatedItem(obj.string("id", "identyfikator"), content, kind)
    }

    private fun readOptions(obj: JsonObject): List<AnswerOption> {
        val field = obj.value("options", "choices", "answers", "odpowiedzi")
        return when (field) {
            is JsonArray -> field.mapIndexed { index, element ->
                when (element) {
                    is JsonObject -> AnswerOption(
                        element.string("id", "key").orEmpty().ifBlank { letter(index) },
                        element.string("text", "content", "label", "tresc", "value").orEmpty(),
                    )
                    is JsonPrimitive -> AnswerOption(letter(index), element.content)
                    else -> throw ImportException("Niepoprawna odpowiedź do wyboru.")
                }
            }
            is JsonObject -> field.map { AnswerOption(it.key, (it.value as? JsonPrimitive)?.content.orEmpty()) }
            null -> ('A'..'Z').mapNotNull { key ->
                obj.string(key.toString(), "option_$key", "answer_$key", "odpowiedz_$key")
                    ?.takeIf { it.isNotBlank() }?.let { AnswerOption(key.toString(), it) }
            }
            else -> throw ImportException("Pole options musi być listą albo obiektem odpowiedzi.")
        }
    }

    private fun readCorrect(value: JsonElement?, options: List<AnswerOption>): List<String> {
        val values = when (value) {
            is JsonArray -> value.map { (it as? JsonPrimitive)?.content ?: "" }
            is JsonPrimitive -> value.content.split(Regex("[,;|\\s]+"))
            else -> emptyList()
        }.map { it.trim() }.filter { it.isNotEmpty() }
        return values.map { token ->
            options.firstOrNull { it.id == token }?.id
                ?: options.firstOrNull { it.id.equals(token, ignoreCase = true) }?.id
                ?: token.toIntOrNull()?.takeIf { it in 1..options.size }?.let { options[it - 1].id }
                ?: throw ImportException("Nieznana poprawna odpowiedź: $token. Użyj identyfikatora, np. A, albo numeru od 1.")
        }.distinct().sorted()
    }

    private fun readCsv(name: String, text: String, kind: CourseKind, tsv: Boolean): UnitData {
        val rows = CsvReader.read(text, if (tsv) '\t' else null)
        require(rows.size >= 2) { "CSV/TSV musi zawierać nagłówek oraz przynajmniej jeden materiał." }
        val headers = rows.first().map { normalizeKey(it) }
        require(headers.all { it.isNotEmpty() } && headers.distinct().size == headers.size) {
            "Nagłówki CSV muszą być niepuste i nie mogą się powtarzać."
        }
        val items = rows.drop(1).mapIndexed { index, row ->
            try {
                require(row.size == headers.size) {
                    "Liczba pól (${row.size}) różni się od liczby kolumn (${headers.size}). Sprawdź separator i cudzysłowy."
                }
                val fields = headers.zip(row).associate { (header, value) -> header to JsonPrimitive(value) }.toMutableMap()
                // A JSON array in the correct column is also allowed in CSV.
                val correctKey = fields.keys.firstOrNull { it in setOf("correct", "correctanswers", "correctanswer", "poprawne", "poprawna", "answer") }
                if (correctKey != null && fields.getValue(correctKey).content.trim().startsWith("[")) {
                    val parsed = ContentCodec.json.parseToJsonElement(fields.getValue(correctKey).content)
                    val obj = JsonObject(fields.filterKeys { it != correctKey } + (correctKey to parsed))
                    itemFromObject(obj, index, kind)
                } else itemFromObject(JsonObject(fields), index, kind)
            } catch (error: Exception) { throw ImportException("CSV, wiersz danych ${index + 1}: ${error.message}") }
        }
        return UnitData(name, title = baseName(name), items = items)
    }

    private fun readText(name: String, text: String, kind: CourseKind): UnitData {
        val title = baseName(name)
        if (kind == CourseKind.CODE) {
            return UnitData(name, title = title, items = listOf(validatedItem(
                null, LessonContent(title = title, code = text, language = extension(name)), kind,
            )))
        }
        val items = mutableListOf<ImportItem>()
        var heading = title
        val body = StringBuilder()
        var inCodeFence = false
        fun finish() {
            if (body.isNotBlank()) {
                items.add(validatedItem(null, LessonContent(title = heading, text = body.toString().trim()), kind))
            }
            body.setLength(0)
        }
        text.lineSequence().forEach { line ->
            if (line.trimStart().startsWith("```")) inCodeFence = !inCodeFence
            if (!inCodeFence && line.startsWith("## ")) {
                finish()
                heading = line.removePrefix("## ").trim().ifBlank { title }
            } else body.appendLine(line)
        }
        finish()
        return UnitData(name, title = title, items = items)
    }

    private fun validatedItem(rawId: String?, content: LessonContent, kind: CourseKind): ImportItem {
        require(content.title.length <= 500) { "Tytuł materiału może mieć najwyżej 500 znaków." }
        require(listOf(content.text, content.code, content.explanation).all { it.length <= 200_000 }) {
            "Treść pojedynczego materiału przekracza 200 000 znaków."
        }
        require(content.text.isNotBlank() || content.code.isNotBlank()) { "Brakuje treści materiału lub pytania." }
        if (kind == CourseKind.QUIZ) {
            require(content.text.isNotBlank()) { "Brakuje treści pytania." }
            require(content.options.size in 2..26) { "Pytanie musi mieć od 2 do 26 odpowiedzi do wyboru." }
            require(content.options.all { it.text.isNotBlank() && it.text.length <= 20_000 }) { "Odpowiedzi muszą mieć niepustą treść (do 20 000 znaków)." }
            require(content.options.all { Regex("[A-Za-z0-9_.-]{1,40}").matches(it.id) }) { "Identyfikatory odpowiedzi mogą zawierać litery łacińskie, cyfry, kropkę, myślnik i podkreślenie." }
            require(content.options.map { it.id.lowercase(Locale.ROOT) }.distinct().size == content.options.size) { "Identyfikatory odpowiedzi nie mogą się powtarzać." }
            require(content.correctIds.isNotEmpty()) { "Brakuje poprawnej odpowiedzi — dodaj pole correct, np. [\"A\"]." }
        }
        val id = rawId?.trim()?.takeIf { it.isNotEmpty() } ?: "item:${stableHash(ContentCodec.encode(content))}"
        require(id.length <= 160) { "Identyfikator materiału może mieć najwyżej 160 znaków." }
        return ImportItem(id, content)
    }

    private fun decodeText(bytes: ByteArray, warnings: MutableList<String>): String {
        val result = if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
        } else if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
        } else {
            try {
                Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString()
            } catch (_: CharacterCodingException) {
                warnings.add("Plik odczytano jako Windows-1250. Nowe zestawy najlepiej zapisywać w UTF-8.")
                String(bytes, Charset.forName("windows-1250"))
            }
        }
        require('\u0000' !in result) { "Plik wygląda na binarny. Wybierz plik tekstowy z materiałami." }
        return result.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
    }

    private fun JsonObject.value(vararg names: String): JsonElement? =
        entries.firstOrNull { entry -> names.any { normalizeKey(it) == normalizeKey(entry.key) } }?.value
            ?.takeUnless { it == JsonNull }
    private fun JsonObject.string(vararg names: String): String? = (value(*names) as? JsonPrimitive)?.contentOrNull
    private fun extension(name: String): String {
        val leaf = name.substringAfterLast('/').substringAfterLast('\\')
        if (leaf.equals("Dockerfile", true)) return "dockerfile"
        return leaf.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }
    private fun baseName(name: String): String = name.substringAfterLast('/').substringAfterLast('\\')
        .substringBeforeLast('.', name.substringAfterLast('/').substringAfterLast('\\')).ifBlank { "Nowy kurs" }
    private fun isZip(bytes: ByteArray) = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
    private fun letter(index: Int): String = if (index < 26) ('A' + index).toString() else "option${index + 1}"
    private fun normalizeKey(key: String): String = Normalizer.normalize(key, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace('ł', 'l')
        .replace(Regex("[^a-z0-9]"), "")
}
