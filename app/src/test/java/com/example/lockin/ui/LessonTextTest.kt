package com.example.lockin.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class LessonTextTest {
    @Test fun plainTextKeepsItsParagraphs() {
        val text = "Opis materiału.\n\nDrugi akapit."
        assertEquals(listOf(LessonTextBlock(text)), parseLessonText(text))
    }

    @Test fun powerShellFenceSeparatesCodeFromSurroundingProseAndKeepsIndentation() {
        val text = "Przed kodem\n```powershell\nGet-Process | ForEach-Object {\n    \$_.Name\n}\n```\nPo kodzie"
        assertEquals(
            listOf(
                LessonTextBlock("Przed kodem"),
                LessonTextBlock("Get-Process | ForEach-Object {\n    \$_.Name\n}", "powershell"),
                LessonTextBlock("Po kodzie"),
            ),
            parseLessonText(text),
        )
    }

    @Test fun fencesWithoutALanguageAndTildeFencesAreCode() {
        assertEquals(
            listOf(LessonTextBlock("Get-Date", ""), LessonTextBlock("Write-Output 'OK'", "ps1")),
            parseLessonText("```\nGet-Date\n```\n~~~ps1\nWrite-Output 'OK'\n~~~"),
        )
    }

    @Test fun shorterAndWrongMarkersInsideCodeDoNotCloseItsFrame() {
        assertEquals(
            listOf(LessonTextBlock("```\n~~~\nGet-Date", "powershell")),
            parseLessonText("````powershell\n```\n~~~\nGet-Date\n`````"),
        )
    }

    @Test fun unfinishedFenceAndWindowsLineEndingsKeepTheRemainingCode() {
        assertEquals(
            listOf(LessonTextBlock("Get-Date\n\n    Get-Location", "powershell")),
            parseLessonText("```powershell\r\nGet-Date\r\n\r\n    Get-Location"),
        )
    }

    @Test fun inlineBackticksStayWithinTheirParagraph() {
        assertEquals(listOf(LessonTextBlock("Użyj `Get-Date`.")), parseLessonText("Użyj `Get-Date`."))
    }
}
