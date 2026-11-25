package com.example.lockin.importer

import com.example.lockin.data.CourseKind
import com.example.lockin.data.isCorrectAnswer
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.*
import org.junit.Test

class CourseImporterTest {
    private val importer = CourseImporter()
    private fun parse(text: String, kind: CourseKind = CourseKind.QUIZ, name: String = "kurs.json") =
        importer.import(name, text.toByteArray(), kind)
    private val question = """{"id":"q1","question":"Które?","options":["Pierwsze","Drugie","Trzecie"],"correct":["B"],"explanation":"Wyjaśnienie"}"""

    @Test fun readsJsonCourseAndAnswers() {
        val result = parse("""{"id":"sieci","title":"Sieci","items":[$question]}""")
        assertEquals("Sieci", result.title)
        assertEquals("B", result.items.single().content.correctIds.single())
        assertEquals("Drugie", result.items.single().content.options[1].text)
    }

    @Test fun acceptsNestedCourseAndPolishKeys() {
        val result = parse("""{"kurs":{"id":"kurs1","nazwa":"Sieci","materiały":[{"id":"p1","pytanie":"Które?","A":"Tak","B":"Nie","poprawna":"a"}]}}""")
        assertEquals("Sieci", result.title)
        assertEquals(listOf("A"), result.items.single().content.correctIds)
    }

    @Test fun rejectsDuplicateItemIdsBeforeSavingAnything() {
        assertThrows(ImportException::class.java) { parse("""{"items":[$question,$question]}""") }
    }

    @Test fun rejectsMissingCorrectAnswer() {
        assertThrows(ImportException::class.java) {
            parse("""[{"question":"Test","options":["A","B"]}]""")
        }
    }

    @Test fun rejectsUnknownCorrectAnswer() {
        assertThrows(ImportException::class.java) { parse("""[$question]""".replace("[\"B\"]", "[\"Z\"]")) }
    }

    @Test fun multipleChoiceRequiresExactSet() {
        val item = parse("""[$question]""".replace("[\"B\"]", "[\"A\",\"C\"]")).items.single().content
        assertTrue(isCorrectAnswer(item, listOf("C", "A")))
        assertFalse(isCorrectAnswer(item, listOf("A")))
        assertFalse(isCorrectAnswer(item, listOf("A", "B", "C")))
        assertFalse(isCorrectAnswer(item, emptyList()))
    }

    @Test fun numericAnswersAreOneBased() {
        val item = parse("""[$question]""".replace("[\"B\"]", "[2]")).items.single()
        assertEquals(listOf("B"), item.content.correctIds)
    }

    @Test fun parsesSemicolonCsvWithMultilineAndQuotes() {
        val csv = "id;question;A;B;correct;explanation\r\nq1;\"Co wypisze kod?\r\nprint(\"\"a\"\")\";a;b;A;\"Pierwsza; odpowiedź\"\r\n"
        val result = parse(csv, name = "kurs.csv")
        assertEquals("Co wypisze kod?\nprint(\"a\")", result.items.single().content.text)
        assertEquals("Pierwsza; odpowiedź", result.items.single().content.explanation)
    }

    @Test fun parsesCommaCsvAndTsv() {
        val csv = "id,question,A,B,correct\nq1,Pytanie,Tak,Nie,A\n"
        assertEquals(1, parse(csv, name = "kurs.csv").items.size)
        val tsv = "id\tquestion\tA\tB\tcorrect\nq1\tPytanie\tTak\tNie\tB\n"
        assertEquals(listOf("B"), parse(tsv, name = "kurs.tsv").items.single().content.correctIds)
    }

    @Test fun csvRejectsInvalidQuotesAndColumnCounts() {
        assertThrows(ImportException::class.java) { parse("question,A,B,correct\n\"abc,A,B,A", name = "kurs.csv") }
        assertThrows(ImportException::class.java) { parse("question,A,B,correct\nPytanie,Tak,A", name = "kurs.csv") }
    }

    @Test fun acceptsUtf8BomAndWindows1250() {
        assertEquals(1, parse("\uFEFF[$question]").items.size)
        val result = importer.import("teoria.txt", "Zażółć gęślą jaźń".toByteArray(Charset.forName("windows-1250")), CourseKind.THEORY)
        assertEquals("Zażółć gęślą jaźń", result.items.single().content.text)
        assertFalse(result.warnings.isEmpty())
    }

    @Test fun keepsCodeIndentationAndLanguage() {
        val code = "def test():\n    return 42\n"
        val result = parse(code, CourseKind.CODE, "funkcja.py")
        assertEquals(code, result.items.single().content.code)
        assertEquals("py", result.items.single().content.language)
    }

    @Test fun markdownCreatesChaptersButKeepsCodeFenceHeadings() {
        val text = "## Obrazy\nOpis obrazów.\n## Wolumeny\n```sh\n## to jest komentarz\ndocker volume ls\n```\n"
        val result = parse(text, CourseKind.THEORY, "kontenery.md")
        assertEquals(2, result.items.size)
        assertTrue(result.items[1].content.text.contains("## to jest komentarz"))
    }

    @Test fun readsTheoryAndCodeFromJsonAndCsv() {
        val theory = parse("""{"title":"Teoria","items":[{"id":"t1","title":"Obrazy","text":"Opis"}]}""", CourseKind.THEORY)
        assertEquals("Opis", theory.items.single().content.text)
        val code = parse("id,title,code,language\nc1,Lista,docker ps,sh\n", CourseKind.CODE, "kod.csv")
        assertEquals("docker ps", code.items.single().content.code)
    }

    @Test fun stableCourseIdentityAllowsUpdatingFileAndRenamingTitle() {
        val first = parse("""{"id":"sieci","title":"Stary tytuł","items":[$question]}""")
        val second = parse("""{"id":"sieci","title":"Nowy tytuł","items":[$question]}""", name = "inna-nazwa.json")
        assertEquals(first.id, second.id)
    }

    @Test fun rejectsEmptyAndUnsupportedFiles() {
        assertThrows(ImportException::class.java) { parse("[]") }
        assertThrows(ImportException::class.java) { parse("treść", name = "test.pdf") }
        assertThrows(ImportException::class.java) { parse("", CourseKind.THEORY, "teoria.txt") }
    }

    @Test fun rejectsUnknownSchemaVersion() {
        assertThrows(ImportException::class.java) { parse("""{"schemaVersion":2,"items":[$question]}""") }
    }

    @Test fun addingFileToZipKeepsExistingSourceItemIdentity() {
        val first = importer.import("kod.zip", zip("a.py" to "print(1)"), CourseKind.CODE)
        val second = importer.import("kod.zip", zip("a.py" to "print(1)", "b.py" to "print(2)"), CourseKind.CODE)
        assertEquals(first.id, second.id)
        assertEquals(first.items[0].sourceId, second.items[0].sourceId)
    }

    @Test fun importsZipWithJsonAndReportsSkippedFiles() {
        val result = importer.import("kurs.zip", zip("course.json" to """{"title":"ZIP","items":[$question]}""", "README.txt" to "opis"), CourseKind.QUIZ)
        assertEquals("ZIP", result.title)
        assertEquals(1, result.items.size)
        assertEquals(1, result.warnings.size)
    }

    @Test fun zipMergesCodeFilesEvenWhenTheyUseSameContent() {
        val result = importer.import("kod.zip", zip("a.py" to "print(1)", "b.py" to "print(1)"), CourseKind.CODE)
        assertEquals(2, result.items.size)
        assertEquals(2, result.items.map { it.sourceId }.distinct().size)
    }

    @Test fun rejectsZipTraversalAndNestedArchives() {
        assertThrows(ImportException::class.java) {
            importer.import("bad.zip", zip("../course.json" to "[]"), CourseKind.QUIZ)
        }
        assertThrows(ImportException::class.java) {
            importer.import("bad.zip", zip("nested.zip" to "test"), CourseKind.QUIZ)
        }
    }

    @Test fun rejectsOverlargeArchiveMemberBeforeParsing() {
        val archive = zip("big.txt" to "x".repeat(CourseImporter.MAX_FILE_BYTES + 1))
        assertThrows(ImportException::class.java) { importer.import("big.zip", archive, CourseKind.THEORY) }
    }

    @Test fun allBundledExamplesCanBeImportedInTheirDocumentedCategory() {
        val folder = java.io.File(requireNotNull(System.getProperty("lockin.examplesDir")))
        val kinds = mapOf(
            "quiz_cisco.json" to CourseKind.QUIZ, "quiz_cisco.zip" to CourseKind.QUIZ,
            "quiz_przyklad.csv" to CourseKind.QUIZ, "teoria_kontenery.json" to CourseKind.THEORY,
            "teoria_notatki.md" to CourseKind.THEORY, "kod_przyklady.json" to CourseKind.CODE,
            "funkcja.py" to CourseKind.CODE, "kod_paczka.zip" to CourseKind.CODE,
        )
        kinds.forEach { (name, kind) ->
            val result = importer.import(name, java.io.File(folder, name).readBytes(), kind)
            assertTrue("Przykład $name musi zawierać materiały", result.items.isNotEmpty())
        }
    }

    private fun zip(vararg files: Pair<String, String>): ByteArray {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            files.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
}
