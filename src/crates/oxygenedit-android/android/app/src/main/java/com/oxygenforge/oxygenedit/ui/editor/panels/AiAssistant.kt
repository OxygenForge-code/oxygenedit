// SPDX-License-Identifier: AGPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 OxygenEdit contributors
// Based on CapCraft for Android (see NOTICE at the repository root).

package com.oxygenforge.oxygenedit.ui.editor.panels

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.oxygenforge.oxygenedit.core.RowKind
import com.oxygenforge.oxygenedit.core.still
import com.oxygenforge.oxygenedit.engine.Threads
import com.oxygenforge.oxygenedit.engine.clock
import com.oxygenforge.oxygenedit.engine.toBitmap
import com.oxygenforge.oxygenedit.engine.userMessage
import com.oxygenforge.oxygenedit.ui.Glyph
import com.oxygenforge.oxygenedit.ui.LucideIcons
import com.oxygenforge.oxygenedit.ui.Palette
import com.oxygenforge.oxygenedit.ui.Type
import com.oxygenforge.oxygenedit.ui.editor.EditorViewModel
import com.oxygenforge.oxygenedit.ui.editor.Panel
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// ── Settings (BYOK: the user's own endpoint, kept only on this phone) ───────

/** Where the optional online vision model lives. No OxygenEdit account exists. */
private data class AiSettings(val endpoint: String, val model: String, val key: String) {
    val configured: Boolean get() = endpoint.isNotBlank() && model.isNotBlank() && key.isNotBlank()
}

private const val AI_PREFS = "oxygenedit-ai"

private fun loadAiSettings(context: Context): AiSettings {
    val p = context.getSharedPreferences(AI_PREFS, Context.MODE_PRIVATE)
    return AiSettings(
        endpoint = p.getString("endpoint", "https://api.openai.com/v1") ?: "",
        model = p.getString("model", "gpt-4o-mini") ?: "",
        key = p.getString("key", "") ?: "",
    )
}

private fun saveAiSettings(context: Context, s: AiSettings) {
    context.getSharedPreferences(AI_PREFS, Context.MODE_PRIVATE).edit()
        .putString("endpoint", s.endpoint.trim())
        .putString("model", s.model.trim())
        .putString("key", s.key.trim())
        .apply()
}

// ── Seeing the video: frames across the timeline, read off the phone ────────

/** Up to [maxFrames] pictures spread over the main track, at their timeline times. */
private fun sampleFrames(vm: EditorViewModel, maxFrames: Int = 6): List<Pair<Long, Bitmap>> {
    val timeline = vm.timeline ?: return emptyList()
    val main = timeline.rows.firstOrNull { it.kind == RowKind.MAIN } ?: return emptyList()
    val clips = main.clips.filter { it.kind == "video" || it.kind == "image" && it.path.isNotEmpty() }
    if (clips.isEmpty()) return emptyList()
    val duration = timeline.durationUs.coerceAtLeast(1L)
    val out = mutableListOf<Pair<Long, Bitmap>>()
    for (i in 0 until maxFrames) {
        val atTimeline = if (maxFrames == 1) duration / 2 else duration * i / (maxFrames - 1)
        val clip = clips.lastOrNull { atTimeline >= it.startUs } ?: clips.first()
        if (clip.path.isEmpty()) continue
        val local = (atTimeline - clip.startUs).coerceIn(0L, clip.durationUs)
        var src = clip.sourceStartUs + (local * clip.speed).toLong()
        if (clip.mediaDurationUs > 50_000L) {
            src = src.coerceIn(0L, clip.mediaDurationUs - 50_000L)
        }
        val bmp = runCatching { still(clip.path, src, 512u).toBitmap() }.getOrNull() ?: continue
        out += atTimeline to bmp
    }
    return out
}

/** Mean luminance and the share of near-black / near-white pixels, 0..1. */
private fun frameStats(frame: Bitmap): Triple<Double, Double, Double> {
    val w = frame.width
    val h = frame.height
    if (w <= 0 || h <= 0) return Triple(0.5, 0.0, 0.0)
    val step = maxOf(1, (w * h) / 4096)
    val px = IntArray(w * h)
    frame.getPixels(px, 0, w, 0, 0, w, h)
    var sum = 0.0
    var dark = 0
    var bright = 0
    var n = 0
    var i = 0
    while (i < px.size) {
        val c = px[i]
        val lum = (0.2126 * (c shr 16 and 255) + 0.7152 * (c shr 8 and 255) + 0.0722 * (c and 255)) / 255.0
        sum += lum
        if (lum < 0.12) dark++
        if (lum > 0.9) bright++
        n++
        i += step
    }
    if (n == 0) return Triple(0.5, 0.0, 0.0)
    return Triple(sum / n, dark.toDouble() / n, bright.toDouble() / n)
}

/** A short, factual summary of the project the assistant (and a vision model) can read. */
private fun timelineSummary(vm: EditorViewModel, frames: List<Pair<Long, Bitmap>>): String {
    val t = vm.timeline ?: return "Proje açık değil."
    val main = t.rows.firstOrNull { it.kind == RowKind.MAIN }
    val totalClips = t.rows.sumOf { it.clips.size }
    val stats = frames.map { frameStats(it.second) }
    val avg = if (stats.isEmpty()) 0.5 else stats.map { it.first }.average()
    val dark = if (stats.isEmpty()) 0.0 else stats.map { it.second }.average()
    return """
        Süre: ${clock(t.durationUs)}
        Tuval: ${t.width}x${t.height}, ${t.fpsNum}/${t.fpsDen} fps
        Ana track klipleri: ${main?.clips?.size ?: 0}, toplam klip: $totalClips, satır: ${t.rows.size}
        Örneklenen kare: ${frames.size}, ortalama parlaklık: ${(avg * 100).toInt()}%, karanlık kare oranı: ${(dark * 100).toInt()}%
        Seçili klip: ${vm.selectedClip?.let { "${it.kind} ${clock(it.durationUs)}" } ?: "yok"}
    """.trimIndent()
}

/** Offline analysis: facts from the frames plus edits worth offering. Runs on the phone. */
private fun localAnalysis(vm: EditorViewModel, frames: List<Pair<Long, Bitmap>>): Pair<String, List<AiStep>> {
    val stats = frames.map { frameStats(it.second) }
    val avg = if (stats.isEmpty()) 0.5 else stats.map { it.first }.average()
    val dark = if (stats.isEmpty()) 0.0 else stats.map { it.second }.average()
    val bright = if (stats.isEmpty()) 0.0 else stats.map { it.third }.average()
    val notes = mutableListOf<String>()
    when {
        avg < 0.35 || dark > 0.35 -> notes += "Görüntü ortalamada karanlık; otomatik ışık düzeltme öneririm."
        avg > 0.78 || bright > 0.3 -> notes += "Görüntüde patlamış (beyaz) alanlar çok; ışığı dengelemek iyi olur."
        else -> notes += "Işık dengesi genel olarak yerinde görünüyor."
    }
    if (vm.captions.isEmpty()) notes += "Zaman çizelgesinde altyazı yok; konuşma varsa otomatik altyazı işi kolaylaştırır."
    val t = vm.timeline
    if (t != null && t.width > t.height) notes += "Video yatay; dikey platformlar için 9:16 da bir seçenek."
    val suggestions = mutableListOf<AiStep>()
    if (avg < 0.35 || avg > 0.78 || dark > 0.35 || bright > 0.3) {
        suggestions += AiStep(AiKind.AUTO_ADJUST, "Işığı ve rengi otomatik düzelt")
    }
    if (vm.captions.isEmpty()) {
        suggestions += AiStep(AiKind.OPEN_PANEL, "Altyazı: otomatik altyazı panelini aç", text = "captions")
    }
    suggestions += AiStep(AiKind.REMOVE_PAUSES, "Sessizlikleri kes (varsa)", number = 400_000.0)
    val text = timelineSummary(vm, frames) + "\n\n" + notes.joinToString("\n")
    return text to suggestions
}

// ── BYOK vision model (optional, user-provided key, OpenAI-compatible) ──────

private fun jpegBase64(bitmap: Bitmap): String {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
    return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}

private const val AI_SYSTEM_HINT =
    "Sen OxygenEdit mobil video editörünün asistanısın. Kareleri ve zaman çizelgesi özetini " +
        "görüyorsun. Cevabının SONUNDA yalnızca şu JSON'u ver: " +
        "{\"steps\":[{\"kind\":\"SET_RATIO\",\"w\":9,\"h\":16},{\"kind\":\"ADD_TEXT\",\"text\":\"Merhaba\"}," +
        "{\"kind\":\"AUTO_ADJUST\"},{\"kind\":\"REMOVE_PAUSES\"},{\"kind\":\"DENOISE\"}," +
        "{\"kind\":\"ENHANCE_VOICE\"}]}. Kullanılabilir kind'ler: SET_RATIO (w,h), SET_SPEED (value), " +
        "SET_VOLUME (value 0..1), ADD_TEXT (text), AUTO_ADJUST, REMOVE_PAUSES, DENOISE, ENHANCE_VOICE, " +
        "MIRROR, REVERSE, FREEZE. Başka açıklama yazma gerekiyorsa JSON'dan önce kısa yaz."

private fun askVisionModel(
    settings: AiSettings,
    summary: String,
    frames: List<Pair<Long, Bitmap>>,
    userPrompt: String,
): String {
    val base = settings.endpoint.trim().trimEnd('/')
    val url = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
    val content = JSONArray()
    content.put(
        JSONObject()
            .put("type", "text")
            .put(
                "text",
                "Kullanıcı isteği: ${userPrompt.ifBlank { "Bu videoyu incele, ne görüyorsun ve nasıl iyileştiririm?" }}\n\n" +
                    "Zaman çizelgesi özeti:\n$summary",
            ),
    )
    frames.forEach { (_, bmp) ->
        content.put(
            JSONObject()
                .put("type", "image_url")
                .put("image_url", JSONObject().put("url", "data:image/jpeg;base64,${jpegBase64(bmp)}")),
        )
    }
    val body = JSONObject()
        .put("model", settings.model.trim())
        .put("temperature", 0.2)
        .put(
            "messages",
            JSONArray()
                .put(JSONObject().put("role", "system").put("content", AI_SYSTEM_HINT))
                .put(JSONObject().put("role", "user").put("content", content)),
        )
    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 30_000
        readTimeout = 90_000
        doOutput = true
        setRequestProperty("Authorization", "Bearer ${settings.key.trim()}")
        setRequestProperty("Content-Type", "application/json")
    }
    conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
    val code = conn.responseCode
    val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
        ?.readBytes()?.toString(Charsets.UTF_8).orEmpty()
    if (code !in 200..299) {
        throw IllegalStateException("AI sağlayıcı hata verdi (HTTP $code): ${text.take(300)}")
    }
    val choices = JSONObject(text).optJSONArray("choices") ?: throw IllegalStateException("AI cevabı okunamadı.")
    val message = choices.optJSONObject(0)?.optJSONObject("message")
    return message?.optString("content").orEmpty().ifBlank { throw IllegalStateException("AI cevabı boş geldi.") }
}

/** Reads the model's JSON plan back into steps; anything off-whitelist is dropped. */
private fun stepsFromModelJson(content: String): List<AiStep> {
    val start = content.indexOf('{')
    val end = content.lastIndexOf('}')
    if (start < 0 || end <= start) return emptyList()
    val arr = runCatching { JSONObject(content.substring(start, end + 1)).optJSONArray("steps") }.getOrNull()
        ?: return emptyList()
    val out = mutableListOf<AiStep>()
    for (i in 0 until arr.length()) {
        val o = arr.optJSONObject(i) ?: continue
        val kind = runCatching { AiKind.valueOf(o.optString("kind").uppercase()) }.getOrNull() ?: continue
        if (kind == AiKind.ANALYZE || kind == AiKind.UNKNOWN || kind == AiKind.OPEN_PANEL) continue
        val label = o.optString("label").ifBlank { kind.name }
        out += AiStep(
            kind = kind,
            label = label,
            text = o.optString("text").ifBlank { o.optString("content") },
            number = when {
                o.has("value") -> o.optDouble("value")
                o.has("w") -> o.optDouble("w")
                o.has("seconds") -> o.optDouble("seconds")
                else -> o.optDouble("number").takeIf { it > 0 } ?: 0.0
            },
            number2 = if (o.has("h")) o.optDouble("h") else o.optDouble("number2"),
        )
    }
    return out.take(8)
}

// ── Applying a plan: every step is an ordinary engine command (undoable) ────

private fun executeSteps(vm: EditorViewModel, scope: CoroutineScope, steps: List<AiStep>) {
    fun target() = vm.selectedClip ?: vm.mainClipAtPlayhead()
    for (step in steps) {
        when (step.kind) {
            AiKind.UNKNOWN, AiKind.ANALYZE -> vm.message = step.label
            AiKind.UNDO -> vm.step(back = true)
            AiKind.REDO -> vm.step(back = false)
            AiKind.REMOVE_PAUSES -> {
                val lines = vm.transcript.orEmpty()
                vm.edit {
                    val done = removePauses(step.number.toLong().let { if (it > 0) it else 400_000L }, lines)
                    scope.launch(Dispatchers.Main) { vm.transcript = done.lines }
                    done.view
                }
            }
            AiKind.ADD_TEXT -> {
                val words = step.text.ifBlank { "OxygenEdit" }
                val style = JSONObject()
                    .put("content", words)
                    .put("fontFamily", "Inter")
                    .put("fontSize", 0.06)
                    .put("fontWeight", 700)
                    .put("color", "#ffffff")
                    .put("shadow", true)
                vm.addText(style, (step.number.coerceAtLeast(1.0) * 1_000_000).toLong())
            }
            AiKind.OPEN_PANEL -> when (step.text) {
                "captions" -> vm.panel = Panel.Captions
                "stickers" -> vm.panel = Panel.Stickers
                "effect-layer" -> vm.panel = Panel.Packages("effect", Panel.Target.Layer)
                "filter-layer" -> vm.panel = Panel.Packages("filter", Panel.Target.Layer)
                "sounds" -> vm.panel = Panel.Sounds
                "export" -> {
                    vm.panel = null
                    vm.exportSheet = true
                }
                else -> vm.message = "O araç bu sürümde yok"
            }
            AiKind.SET_RATIO -> {
                val w = step.number.toInt().coerceAtLeast(1)
                val h = step.number2.toInt().coerceAtLeast(1)
                val (fw, fh) = frameFor(w, h)
                vm.edit { setCanvas(fw.toUInt(), fh.toUInt()) }
            }
            AiKind.SET_SPEED -> {
                val clip = target()
                if (clip == null) vm.message = "Önce bir klip seçin"
                else vm.command(
                    JSONObject().put("op", "setClipSpeed").put("clipId", clip.id)
                        .put("speed", step.number.coerceIn(0.1, 16.0)),
                )
            }
            AiKind.SET_VOLUME -> {
                val clip = target()
                if (clip == null) vm.message = "Önce bir klip seçin"
                else vm.patch(clip.id, JSONObject().put("volume", step.number.coerceIn(0.0, 1.0)))
            }
            AiKind.MIRROR -> target()?.let { vm.mirror(it) } ?: run { vm.message = "Önce bir klip seçin" }
            AiKind.ROTATE -> target()?.let { vm.rotate(it) } ?: run { vm.message = "Önce bir klip seçin" }
            AiKind.REVERSE -> target()?.let { vm.reverse(it) } ?: run { vm.message = "Önce bir klip seçin" }
            AiKind.FREEZE -> target()?.let { vm.freeze(it) } ?: run { vm.message = "Önce bir klip seçin" }
            AiKind.SPLIT_AT_PLAYHEAD -> {
                val clip = target()
                val inside = clip != null && vm.playhead > clip.startUs + 30_000 &&
                    vm.playhead < clip.startUs + clip.durationUs - 30_000
                if (clip == null || !inside) vm.message = "Bölmek için oynatma çubuğunu klibin içine getirin"
                else vm.edit { split(listOf(clip.id), vm.playhead) }
            }
            AiKind.DELETE_SELECTED -> {
                val id = vm.selected
                if (id == null) vm.message = "Silinecek seçili klip yok"
                else {
                    vm.edit { delete(listOf(id)) }
                    vm.select(null)
                }
            }
            AiKind.TRIM_START -> {
                val first = vm.timeline?.rows?.firstOrNull { it.kind == RowKind.MAIN }?.clips?.firstOrNull()
                val delta = (step.number.coerceAtLeast(0.1) * 1_000_000).toLong()
                if (first == null) vm.message = "Ana trackte klip yok"
                else vm.edit { trim(first.id, true, delta.coerceAtMost((first.durationUs - 100_000L).coerceAtLeast(0L))) }
            }
            AiKind.TRIM_END -> {
                val last = vm.timeline?.rows?.firstOrNull { it.kind == RowKind.MAIN }?.clips?.lastOrNull()
                val delta = (step.number.coerceAtLeast(0.1) * 1_000_000).toLong()
                if (last == null) vm.message = "Ana trackte klip yok"
                else vm.edit { trim(last.id, false, -delta.coerceAtMost((last.durationUs - 100_000L).coerceAtLeast(0L))) }
            }
            AiKind.CUT_RANGE -> vm.edit {
                cutRange((step.number * 1_000_000).toLong(), (step.number2 * 1_000_000).toLong())
            }
            AiKind.AUTO_ADJUST -> {
                val clip = target()
                if (clip == null || clip.path.isEmpty()) {
                    vm.message = "Düzeltilecek bir klip yok"
                } else {
                    scope.launch {
                        val at = (clip.sourceStartUs + ((vm.playhead - clip.startUs).coerceAtLeast(0L) * clip.speed).toLong())
                            .coerceAtLeast(0L)
                        val found = withContext(Threads.thumbnails) {
                            runCatching { still(clip.path, at, 160u).toBitmap()?.let(::autoAdjustments) }.getOrNull()
                        }
                        if (found == null || found.length() == 0) {
                            vm.message = "Kare okunamadı ya da ışık zaten dengeli"
                            return@launch
                        }
                        val chain = vm.clipJson(clip.id)?.optJSONArray("videoEffects") ?: JSONArray()
                        val next = JSONArray()
                        var merged = false
                        for (i in 0 until chain.length()) {
                            val link = JSONObject(chain.getJSONObject(i).toString())
                            if (!merged && link.optString("id") == "concat.adjust") {
                                val p = link.optJSONObject("params") ?: JSONObject()
                                found.keys().forEach { p.put(it, found.get(it)) }
                                link.put("params", p)
                                merged = true
                            }
                            next.put(link)
                        }
                        if (!merged) next.put(JSONObject().put("id", "concat.adjust").put("params", found))
                        vm.patch(clip.id, JSONObject().put("videoEffects", next))
                        vm.message = "AI: ışık ve renk düzeltildi (geri alınabilir)"
                    }
                }
            }
            AiKind.DENOISE -> target()?.let { vm.toggleCleaner(it, "concat.denoise", "Gürültü azaltma") }
                ?: run { vm.message = "Önce bir klip seçin" }
            AiKind.ENHANCE_VOICE -> target()?.let { vm.toggleCleaner(it, "concat.enhance-voice", "Ses iyileştirme") }
                ?: run { vm.message = "Önce bir klip seçin" }
        }
    }
}

// ── The panel ────────────────────────────────────────────────────────────────

@Composable
private fun AiField(value: String, onChange: (String) -> Unit, hint: String, password: Boolean = false) {
    Row(
        Modifier.padding(horizontal = 4.dp, vertical = 4.dp).fillMaxWidth().height(38.dp)
            .clip(RoundedCornerShape(8.dp)).background(Color(0xFF3A3A3A)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(hint, style = Type.Body.copy(color = Palette.TextSecondary), maxLines = 1)
            }
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = Type.Body.copy(color = Palette.Text),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Palette.Accent),
                visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AiButton(label: String, primary: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(8.dp))
            .background(if (!enabled) Palette.Disabled else if (primary) Palette.Accent else Color(0xFF3A3A3A))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(
            label,
            style = Type.BodyStrong.copy(
                color = if (primary && enabled) Palette.OnAccent else Palette.Text,
                fontSize = 13.sp,
            ),
        )
    }
}

/**
 * OxygenEdit AI Assistant. No sign-in: the offline parser and the on-phone frame
 * analysis need no account and no network. A vision model is optional and uses
 * the user's own API key (BYOK), stored only in this app's private preferences;
 * frames are sent only when the user taps the online analysis button.
 */
@Composable
fun AiAssistantPanel(vm: EditorViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var prompt by remember { mutableStateOf("") }
    var plan by remember { mutableStateOf<List<AiStep>>(emptyList()) }
    var note by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(loadAiSettings(context)) }

    fun runAnalysis(online: Boolean) {
        working = true
        note = ""
        scope.launch {
            val result = withContext(Threads.thumbnails) {
                runCatching {
                    val frames = sampleFrames(vm)
                    if (frames.isEmpty()) throw IllegalStateException("Analiz için ana trackte video veya fotoğraf yok.")
                    val (text, suggestions) = localAnalysis(vm, frames)
                    if (!online) {
                        text to suggestions
                    } else {
                        if (!settings.configured) {
                            throw IllegalStateException("Önce aşağıdaki BYOK alanında uç adresi, modeli ve kendi API anahtarınızı girin.")
                        }
                        val raw = askVisionModel(settings, timelineSummary(vm, frames), frames, prompt)
                        val modelSteps = stepsFromModelJson(raw)
                        val shown = raw.substringBefore("{").trim()
                        val full = if (shown.isNotEmpty()) "$text\n\nAI modeli:\n$shown" else "$text\n\nAI modeli bir plan çıkardı."
                        full to modelSteps.ifEmpty { suggestions }
                    }
                }
            }
            working = false
            result.onSuccess { (txt, sugg) ->
                note = txt
                plan = sugg
            }.onFailure {
                note = "Analiz yapılamadı: ${it.userMessage}"
            }
        }
    }

    fun submit(text: String) {
        val parsed = AiParser.parse(text)
        if (parsed.any { it.kind == AiKind.ANALYZE }) {
            runAnalysis(online = false)
            plan = parsed.filter { it.kind != AiKind.ANALYZE }
        } else {
            plan = parsed
            note = ""
        }
    }

    PanelFrame("AI Asistan", vm, tall = true, titleOnTop = true) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(LucideIcons.Sparkles, Palette.Accent, size = 20.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Giriş yok, hesap yok. Komutu yazın, planı onaylayın; her adım geri alınabilir.",
                    style = Type.Small.copy(color = Palette.TextSecondary, fontSize = 12.sp),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    SearchField(prompt, { prompt = it }, "Örn. sessizlikleri kaldır, altyazı ekle, 9:16 yap")
                }
                Spacer(Modifier.width(8.dp))
                AiButton("Planla", primary = true, enabled = prompt.isNotBlank()) { submit(prompt) }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                AI_SUGGESTIONS.forEach { chip ->
                    Box(
                        Modifier.padding(end = 8.dp).clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF3A3A3A))
                            .clickable {
                                if (chip.contains("analiz", ignoreCase = true)) runAnalysis(online = false)
                                else {
                                    prompt = chip
                                    plan = AiParser.parse(chip)
                                    note = ""
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Text(chip, style = Type.Small.copy(color = Palette.DockText, fontSize = 12.sp))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AiButton("Videoyu gör (çevrimdışı)", enabled = !working) { runAnalysis(online = false) }
                Spacer(Modifier.width(8.dp))
                AiButton(
                    if (settings.configured) "AI ile gör (kendi anahtarım)" else "AI ile gör (BYOK gerekli)",
                    enabled = !working,
                ) { runAnalysis(online = true) }
            }
            if (working) {
                Spacer(Modifier.height(10.dp))
                Text("Video inceleniyor…", style = Type.Body.copy(color = Palette.TextSecondary))
            }
            if (note.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(note, style = Type.Body.copy(color = Palette.DockText, fontSize = 13.sp))
            }
            if (plan.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text("Plan", style = Type.BodyStrong.copy(color = Palette.Text, fontSize = 15.sp))
                plan.forEachIndexed { index, step ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${index + 1}.",
                            style = Type.Small.copy(color = Palette.Accent, fontSize = 13.sp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            step.label,
                            style = Type.Body.copy(color = Palette.DockText, fontSize = 13.sp),
                            modifier = Modifier.weight(1f),
                        )
                        AiButton("Yap") {
                            executeSteps(vm, scope, listOf(step))
                            plan = plan - step
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AiButton("Tümünü uygula", primary = true) {
                        executeSteps(vm, scope, plan)
                        plan = emptyList()
                    }
                    Spacer(Modifier.width(8.dp))
                    AiButton("Temizle") { plan = emptyList() }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.fillMaxWidth().clickable { showSettings = !showSettings }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Çevrimiçi AI (BYOK — kendi anahtarınız)",
                    style = Type.BodyStrong.copy(color = Palette.Text, fontSize = 14.sp),
                    modifier = Modifier.weight(1f),
                )
                Glyph(
                    if (showSettings) LucideIcons.ChevronUp else LucideIcons.ChevronDown,
                    Palette.TextSecondary,
                    size = 18.dp,
                )
            }
            if (showSettings) {
                Text(
                    "İsteğe bağlı. Anahtar yalnızca bu telefonda, uygulamanın özel alanında saklanır; " +
                        "OxygenEdit sunucusu yoktur, kareler yalnızca siz dokununca girdiğiniz adrese gider.",
                    style = Type.Small.copy(color = Palette.TextSecondary, fontSize = 12.sp),
                )
                Spacer(Modifier.height(6.dp))
                AiField(settings.endpoint, { settings = settings.copy(endpoint = it) }, "Uç adres (örn. https://api.openai.com/v1)")
                AiField(settings.model, { settings = settings.copy(model = it) }, "Model (örn. gpt-4o-mini)")
                AiField(settings.key, { settings = settings.copy(key = it) }, "API anahtarınız", password = true)
                Spacer(Modifier.height(6.dp))
                AiButton("Kaydet", primary = true) {
                    saveAiSettings(context, settings)
                    vm.message = "AI ayarları bu telefona kaydedildi"
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "OpenAI uyumlu /chat/completions uçları çalışır (OpenAI, OpenRouter, yerel sunucunuz…).",
                    style = Type.Small.copy(color = Palette.TextTertiary, fontSize = 11.sp),
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
