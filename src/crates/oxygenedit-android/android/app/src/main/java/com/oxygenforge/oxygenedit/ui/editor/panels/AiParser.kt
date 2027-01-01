// SPDX-License-Identifier: AGPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 OxygenEdit contributors
// Based on CapCraft for Android (see NOTICE at the repository root).

package com.oxygenforge.oxygenedit.ui.editor.panels

/**
 * OxygenEdit AI Assistant — offline command parser.
 *
 * No account, no sign-in, no server: a typed (Turkish or English) instruction is
 * turned into a short plan of [AiStep]s here, on the phone, and the plan is only
 * applied (through the same engine commands every other tool uses, so every step
 * is one undoable edit) when the user taps Apply. An optional vision model the
 * user connects with their own API key (BYOK) may propose the same [AiKind]s;
 * see AiAssistant.kt. This file is deliberately free of Android types so the
 * parser can be unit-tested on the JVM.
 */

/** One thing the assistant can do to the timeline. */
enum class AiKind {
    ANALYZE,
    REMOVE_PAUSES,
    ADD_TEXT,
    OPEN_PANEL,
    SET_RATIO,
    SET_SPEED,
    SET_VOLUME,
    MIRROR,
    ROTATE,
    REVERSE,
    FREEZE,
    SPLIT_AT_PLAYHEAD,
    DELETE_SELECTED,
    TRIM_START,
    TRIM_END,
    CUT_RANGE,
    AUTO_ADJUST,
    DENOISE,
    ENHANCE_VOICE,
    UNDO,
    REDO,
    UNKNOWN,
}

/**
 * One planned edit. [text] carries a payload (the words for ADD_TEXT, the panel
 * name for OPEN_PANEL); [number]/[number2] carry numbers (seconds, a speed, a
 * volume 0..1, a ratio's width/height, a cut range's start/end in seconds).
 */
data class AiStep(
    val kind: AiKind,
    val label: String,
    val text: String = "",
    val number: Double = 0.0,
    val number2: Double = 0.0,
)

/** Suggestion chips shown under the prompt box. */
val AI_SUGGESTIONS: List<String> = listOf(
    "Videoyu analiz et",
    "Sessizlikleri kaldır",
    "Altyazı ekle",
    "9:16 dikey yap",
    "Parlaklığı düzelt",
    "Gürültüyü azalt",
    "Yazı ekle: OxygenEdit",
    "İlk 2 saniyeyi kes",
)

/** Folds Turkish letters to ASCII so keyword matching survives either keyboard. */
private fun fold(s: String): String {
    val out = StringBuilder(s.length)
    for (c in s) {
        out.append(
            when (c) {
                'ç', 'Ç' -> 'c'
                'ş', 'Ş' -> 's'
                'ğ', 'Ğ' -> 'g'
                'ü', 'Ü' -> 'u'
                'ö', 'Ö' -> 'o'
                'ı', 'İ' -> 'i'
                'â' -> 'a'
                'î' -> 'i'
                'û' -> 'u'
                else -> c
            },
        )
    }
    return out.toString()
}

private val NUMBER = Regex("""(\d+(?:[.,]\d+)?)""")

private fun firstNumber(folded: String): Double? =
    NUMBER.find(folded)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull()

private fun allNumbers(folded: String): List<Double> =
    NUMBER.findAll(folded).mapNotNull { it.groupValues[1].replace(',', '.').toDoubleOrNull() }.toList()

object AiParser {

    /**
     * Turns [raw] into a plan. Several intents in one sentence ("altyazı ekle ve
     * 9:16 yap") become several steps; the user approves the whole plan at once.
     */
    fun parse(raw: String): List<AiStep> {
        val original = raw.trim()
        if (original.isEmpty()) return emptyList()
        val t = fold(original.lowercase().replace("i̇", "i"))
        val steps = mutableListOf<AiStep>()

        fun has(vararg words: String) = words.any { t.contains(it) }

        // undo / redo first: "geri al" must not be read as "reverse the clip"
        if (has("geri al", "undo")) steps += AiStep(AiKind.UNDO, "Geri al")
        if (has("yinele", "yeniden yap", "redo")) steps += AiStep(AiKind.REDO, "Yinele")

        // look at the video (offline analysis, or the BYOK vision model)
        if (has("analiz", "ne goruyorsun", "ne goruyon", "anlat bakayim", "bu videoyu anlat", "describe", "analyze")) {
            steps += AiStep(AiKind.ANALYZE, "Videoyu gör ve analiz et")
        }

        // silences out of the talk
        if (has("sessizlik", "sessiz bolum", "bosluk", "pause", "durakla") &&
            has("kaldir", "kes", "temizle", "remove", "cut", "sil")
        ) {
            steps += AiStep(AiKind.REMOVE_PAUSES, "Sessizlikleri kes", number = 400_000.0)
        }

        // captions: the dedicated panel (on-device speech models live there)
        if (has("altyazi", "caption", "subtit")) {
            steps += AiStep(AiKind.OPEN_PANEL, "Altyazı: otomatik altyazı panelini aç", text = "captions")
        }

        // aspect ratio: "9:16 yap", "dikey", "kare", "16:9"
        val ratio = Regex("""(\d+(?:[.,]\d+)?)\s*[:/](\d+(?:[.,]\d+)?)""").find(t)
        when {
            ratio != null -> {
                val w = ratio.groupValues[1].replace(',', '.').toDouble()
                val h = ratio.groupValues[2].replace(',', '.').toDouble()
                steps += AiStep(AiKind.SET_RATIO, "En-boy oranını ${ratio.groupValues[1]}:${ratio.groupValues[2]} yap", number = w, number2 = h)
            }
            has("dikey") -> steps += AiStep(AiKind.SET_RATIO, "Dikey yap (9:16)", number = 9.0, number2 = 16.0)
            has("kare yap", "kare cikti", "en boy kare") -> steps += AiStep(AiKind.SET_RATIO, "Kare yap (1:1)", number = 1.0, number2 = 1.0)
            has("yatay", "genis ekran") -> steps += AiStep(AiKind.SET_RATIO, "Yatay yap (16:9)", number = 16.0, number2 = 9.0)
        }

        // speed: "2x hızlandır", "yarı hıza al", "0.5x"
        val speedMatch = Regex("""(\d+(?:[.,]\d+)?)\s*x\b""").find(t)
        when {
            speedMatch != null -> {
                val v = speedMatch.groupValues[1].replace(',', '.').toDoubleOrNull() ?: 1.0
                steps += AiStep(AiKind.SET_SPEED, "Hızı ${speedMatch.groupValues[1]}x yap", number = v)
            }
            has("yavaslat", "yarı hıza", "yari hiza") ->
                steps += AiStep(AiKind.SET_SPEED, "Yavaşlat (0.5x)", number = 0.5)
            has("hizlandir") -> steps += AiStep(AiKind.SET_SPEED, "Hızlandır (2x)", number = 2.0)
        }

        // loudness: a percentage, a mute, or back to full
        val percent = Regex("""%(\d+(?:[.,]\d+)?)|(\d+(?:[.,]\d+)?)\s*(?:%|yuzde)""").find(t)
        when {
            has("sesi kapat", "sessize al", "mute") ->
                steps += AiStep(AiKind.SET_VOLUME, "Seçili klibin sesini kapat", number = 0.0)
            percent != null && has("ses", "volume") -> {
                val v = (percent.groupValues[1].ifEmpty { percent.groupValues[2] }.replace(',', '.').toDoubleOrNull() ?: 100.0) / 100.0
                steps += AiStep(AiKind.SET_VOLUME, "Sesi %${(v * 100).toInt()} yap", number = v.coerceIn(0.0, 1.0))
            }
            has("sesi ac", "sesi geri") ->
                steps += AiStep(AiKind.SET_VOLUME, "Seçili klibin sesini aç", number = 1.0)
        }

        // picture operations on the selected (or playhead) clip
        if (has("ayna", "mirror", "yatay cevir")) {
            steps += AiStep(AiKind.MIRROR, "Ayna çevir (yatay)")
        } else if (has("tersine cevir", "ters cevir", "geri sar", "reverse")) {
            steps += AiStep(AiKind.REVERSE, "Klibi tersine çevir")
        }
        // "döndür" (rotate) and "dondur" (freeze) fold to the same ASCII, so
        // these two are told apart on the un-folded text.
        val rawLower = original.lowercase()
        if (rawLower.contains("döndür") || t.contains("rotate") || has("90 derece")) {
            steps += AiStep(AiKind.ROTATE, "90° döndür")
        }
        if (rawLower.contains("dondur") || t.contains("freeze")) {
            steps += AiStep(AiKind.FREEZE, "O karede dondur (freeze)")
        }

        // cutting: split here, trim an end, cut a range, delete
        if (has("bol ve kes", "burada bol", "split")) {
            steps += AiStep(AiKind.SPLIT_AT_PLAYHEAD, "Oynatma çubuğunda böl")
        }
        val secs = firstNumber(t)
        if ((has("baslangic") || (has("ilk") && secs != null)) && has("kes", "kirp", "at")) {
            steps += AiStep(AiKind.TRIM_START, "Baştan ${secs ?: 2.0} saniyeyi kes", number = secs ?: 2.0)
        }
        if ((has("sonunu", "sondan") || (has("son") && secs != null)) && has("kes", "kirp")) {
            steps += AiStep(AiKind.TRIM_END, "Sondan ${secs ?: 2.0} saniyeyi kes", number = secs ?: 2.0)
        }
        val pair = allNumbers(t)
        if (has("arasini kes", "arasi kes") && pair.size >= 2) {
            steps += AiStep(AiKind.CUT_RANGE, "${pair[0]}s – ${pair[1]}s arasını kes", number = pair[0], number2 = pair[1])
        }
        if (has("secili klibi sil", "bu klibi sil", "delete selected") || (has("sil") && has("klip") && steps.none { it.kind == AiKind.CUT_RANGE })) {
            steps += AiStep(AiKind.DELETE_SELECTED, "Seçili klibi sil")
        }

        // sound cleanup, then picture cleanup (noise words win over generic ones)
        if (has("gurultu", "noise")) {
            steps += AiStep(AiKind.DENOISE, "Gürültüyü azalt")
        } else if (has("sesi iyilestir", "ses net", "enhance voice")) {
            steps += AiStep(AiKind.ENHANCE_VOICE, "Sesi netleştir (voice enhance)")
        }
        if (has("aydinlat", "parlak", "renk duzelt", "auto adjust", "isigi duzelt", "isik duzelt", "otomatik renk")) {
            steps += AiStep(AiKind.AUTO_ADJUST, "Işığı ve rengi otomatik düzelt")
        }

        // words over the picture: quoted text wins, then "… ekle", then after ':'
        val quoted = Regex(""""([^"]{1,80})"""").find(original)?.groupValues?.get(1)
        // "altyazı ekle" contains "yazi ekle" but asks for captions, not a title
        val asksCaptions = has("altyazi", "caption", "subtit")
        val asksText = !asksCaptions &&
            (has("yazi ekle", "metin ekle", "baslik ekle", "text ekle") || (quoted != null && has("yaz", "ekle", "add")))
        if (asksText) {
            val words = quoted
                ?: original.substringAfter(':', "").trim().trim('"', '\'')
                    .takeIf { it.isNotEmpty() }
                ?: Regex("(?i)(?:ekle|add)\\s*:?\\s*(.+)$").find(original)?.groupValues?.get(1)?.trim()?.trim('"', '\'')
                ?: "OxygenEdit"
            steps += AiStep(AiKind.ADD_TEXT, "Yazı ekle: $words", text = words, number = 3.0)
        }

        // open the right shelf when the job needs picking (files, effects, music)
        when {
            has("sticker") -> steps += AiStep(AiKind.OPEN_PANEL, "Çıkartmalar panelini aç", text = "stickers")
            has("efekt ekle", "video efekti") -> steps += AiStep(AiKind.OPEN_PANEL, "Video efektleri panelini aç", text = "effect-layer")
            has("filtre") -> steps += AiStep(AiKind.OPEN_PANEL, "Filtreler panelini aç", text = "filter-layer")
            has("muzik ekle", "ses dosyasi ekle", "sarki ekle") -> steps += AiStep(AiKind.OPEN_PANEL, "Sesler panelini aç", text = "sounds")
            has("disa aktar", "disari aktar", "export", "paylasmak icin kaydet") ->
                steps += AiStep(AiKind.OPEN_PANEL, "Dışa aktar ekranını aç", text = "export")
        }

        if (steps.isEmpty()) {
            steps += AiStep(
                AiKind.UNKNOWN,
                "Şunu deneyin: «sessizlikleri kaldır», «altyazı ekle», «9:16 yap», «yazı ekle: Merhaba»",
            )
        }
        return steps
    }
}
