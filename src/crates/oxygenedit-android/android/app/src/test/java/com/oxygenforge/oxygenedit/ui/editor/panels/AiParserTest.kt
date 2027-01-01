// SPDX-License-Identifier: AGPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 OxygenEdit contributors

package com.oxygenforge.oxygenedit.ui.editor.panels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The offline parser behind the AI assistant: Turkish and English commands, no device needed. */
class AiParserTest {

    private fun kinds(text: String): List<AiKind> = AiParser.parse(text).map { it.kind }

    @Test
    fun silencesAreCut() {
        assertTrue(kinds("sessizlikleri kaldır").contains(AiKind.REMOVE_PAUSES))
        assertTrue(kinds("remove the pauses please").contains(AiKind.REMOVE_PAUSES))
    }

    @Test
    fun severalIntentsBecomeSeveralSteps() {
        val steps = AiParser.parse("altyazı ekle ve 9:16 yap")
        assertTrue(steps.any { it.kind == AiKind.OPEN_PANEL && it.text == "captions" })
        val ratio = steps.first { it.kind == AiKind.SET_RATIO }
        assertEquals(9.0, ratio.number, 0.001)
        assertEquals(16.0, ratio.number2, 0.001)
    }

    @Test
    fun speedAndVolumeNumbersAreRead() {
        val speed = AiParser.parse("hızı 2x yap").first { it.kind == AiKind.SET_SPEED }
        assertEquals(2.0, speed.number, 0.001)
        val volume = AiParser.parse("sesi %50 yap").first { it.kind == AiKind.SET_VOLUME }
        assertEquals(0.5, volume.number, 0.001)
        val mute = AiParser.parse("sesi kapat").first { it.kind == AiKind.SET_VOLUME }
        assertEquals(0.0, mute.number, 0.001)
    }

    @Test
    fun textToAddIsTakenFromTheCommand() {
        val afterColon = AiParser.parse("yazı ekle: Merhaba Dünya").first { it.kind == AiKind.ADD_TEXT }
        assertEquals("Merhaba Dünya", afterColon.text)
        val quoted = AiParser.parse("\"OxygenEdit\" yaz").first { it.kind == AiKind.ADD_TEXT }
        assertEquals("OxygenEdit", quoted.text)
    }

    @Test
    fun rotateAndFreezeStayApart() {
        // both words fold to the same ASCII; the parser must use the raw text
        assertTrue(kinds("klibi döndür").contains(AiKind.ROTATE))
        assertFalse(kinds("klibi döndür").contains(AiKind.FREEZE))
        assertTrue(kinds("burada dondur").contains(AiKind.FREEZE))
        assertFalse(kinds("burada dondur").contains(AiKind.ROTATE))
    }

    @Test
    fun trimStartReadsTheSeconds() {
        val step = AiParser.parse("başlangıcı 3 saniye kes").first { it.kind == AiKind.TRIM_START }
        assertEquals(3.0, step.number, 0.001)
    }

    @Test
    fun analysisAndUndoAreRecognised() {
        assertTrue(kinds("videoyu analiz et").contains(AiKind.ANALYZE))
        assertTrue(kinds("geri al").contains(AiKind.UNDO))
        assertFalse(kinds("geri al").contains(AiKind.REVERSE))
    }

    @Test
    fun nonsenseIsOneUnknownStep() {
        val steps = AiParser.parse("quantum flux capacitor")
        assertEquals(listOf(AiKind.UNKNOWN), steps.map { it.kind })
    }
}
