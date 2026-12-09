package com.example.domain

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

data class ParsedSubtitleResult(
    val text: String,
    val timesMs: Map<Int, Long>,
)

data class ImportedTextResult(
    val text: String,
    val isLineMode: Boolean,
    val syncedTimesMs: Map<Int, Long>?,
    val fileName: String,
)

object SubtitleAndPdfImporter {

    private val LRC_LINE_REGEX = Regex("""^\s*\[(\d+):(\d+(?:[.:]\d+)?)]\s*(.*)$""")
    private val SRT_VTT_TIME_REGEX = Regex("""(?:(\d+):)?(\d+):(\d+)[,.](\d+)\s*-->""")
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")

    fun parseSubtitle(rawText: String, fileName: String): ParsedSubtitleResult? {
        val cleaned = rawText.replace("\r", "").removePrefix("\uFEFF")
        val lines = mutableListOf<String>()
        val times = mutableMapOf<Int, Long>()

        val isLrc = fileName.lowercase(Locale.US).endsWith(".lrc") ||
            (Regex("""^\s*\[\d+:\d+""", RegexOption.MULTILINE).containsMatchIn(cleaned) && !cleaned.contains("-->"))

        if (isLrc) {
            cleaned.split('\n').forEach { line ->
                val m = LRC_LINE_REGEX.find(line) ?: return@forEach
                val minutes = m.groupValues[1].toLongOrNull() ?: 0L
                val secondsFloat = m.groupValues[2].replace(':', '.').toDoubleOrNull() ?: 0.0
                val content = m.groupValues[3].trim()
                if (content.isNotEmpty()) {
                    times[lines.size] = (minutes * 60_000L) + (secondsFloat * 1000.0).toLong()
                    lines.add(content)
                }
            }
        } else {
            val blocks = cleaned.split(Regex("""\n\s*\n"""))
            for (block in blocks) {
                val blockLines = block.split('\n')
                val arrowIdx = blockLines.indexOfFirst { it.contains("-->") }
                if (arrowIdx < 0) continue
                val m = SRT_VTT_TIME_REGEX.find(blockLines[arrowIdx]) ?: continue
                val hours = m.groupValues[1].toLongOrNull() ?: 0L
                val mins = m.groupValues[2].toLongOrNull() ?: 0L
                val secs = m.groupValues[3].toLongOrNull() ?: 0L
                val fracStr = m.groupValues[4].padEnd(3, '0').take(3)
                val millis = fracStr.toLongOrNull() ?: 0L
                val totalMs = (hours * 3600L + mins * 60L + secs) * 1000L + millis

                val textBody = blockLines
                    .drop(arrowIdx + 1)
                    .joinToString(" ")
                    .replace(HTML_TAG_REGEX, "")
                    .replace(Regex("""\s+"""), " ")
                    .trim()

                if (textBody.isNotEmpty()) {
                    times[lines.size] = totalMs
                    lines.add(textBody)
                }
            }
        }

        return if (lines.isNotEmpty()) {
            ParsedSubtitleResult(text = lines.joinToString("\n"), timesMs = times)
        } else {
            null
        }
    }

    fun exportAsSrt(
        sentences: List<ParsedSentence>,
        timingsMs: List<Long>,
        totalDurationMs: Long,
    ): String {
        if (sentences.isEmpty() || timingsMs.size != sentences.size) return ""
        val sb = StringBuilder()
        for (i in sentences.indices) {
            val start = timingsMs[i]
            val end = if (i + 1 < timingsMs.size) timingsMs[i + 1] else maxOf(start + 2000L, totalDurationMs)
            sb.append(i + 1).append('\n')
            sb.append(formatSrtTime(start)).append(" --> ").append(formatSrtTime(maxOf(start + 300L, end))).append('\n')
            sb.append(sentences[i].text).append("\n\n")
        }
        return sb.toString()
    }

    private fun formatSrtTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val mins = (safe % 3_600_000L) / 60_000L
        val secs = (safe % 60_000L) / 1_000L
        val millis = safe % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, mins, secs, millis)
    }

    suspend fun importTextDocument(context: Context, uri: Uri): Result<ImportedTextResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val displayName = getDisplayName(context, uri) ?: "document.txt"
                val lower = displayName.lowercase(Locale.US)
                val mime = context.contentResolver.getType(uri).orEmpty()

                if (lower.endsWith(".pdf") || mime == "application/pdf") {
                    val extracted = context.contentResolver.openInputStream(uri)?.use { stream ->
                        PDDocument.load(stream).use { doc ->
                            val stripper = PDFTextStripper().apply {
                                sortByPosition = true
                            }
                            stripper.getText(doc)
                        }
                    } ?: throw IllegalStateException("Could not open PDF file")

                    val cleaned = cleanExtractedPdfText(extracted)
                    if (cleaned.isBlank()) {
                        throw IllegalStateException("This PDF has no selectable text (it may be a scanned image).")
                    }
                    ImportedTextResult(
                        text = cleaned,
                        isLineMode = false,
                        syncedTimesMs = null,
                        fileName = displayName,
                    )
                } else {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw IllegalStateException("Could not read text file")
                    if (lower.endsWith(".srt") || lower.endsWith(".vtt") || lower.endsWith(".lrc")) {
                        val sub = parseSubtitle(raw, displayName)
                        if (sub != null) {
                            return@runCatching ImportedTextResult(
                                text = sub.text,
                                isLineMode = true,
                                syncedTimesMs = sub.timesMs,
                                fileName = displayName,
                            )
                        }
                    }
                    ImportedTextResult(
                        text = raw,
                        isLineMode = false,
                        syncedTimesMs = null,
                        fileName = displayName,
                    )
                }
            }
        }

    private fun cleanExtractedPdfText(raw: String): String {
        val rawLines = raw.replace("\r", "").split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.matches(Regex("""^\d{1,4}$""")) }

        val joined = StringBuilder()
        for (line in rawLines) {
            if (joined.isEmpty()) {
                joined.append(line)
            } else {
                val current = joined.toString()
                if (Regex("""[A-Za-z]-$""").containsMatchIn(current) && Regex("""^[a-z]""").containsMatchIn(line)) {
                    joined.deleteCharAt(joined.length - 1)
                    joined.append(line)
                } else if (Regex("""[.!?…"”’')]$""").containsMatchIn(current)) {
                    joined.append('\n').append(line)
                } else {
                    joined.append(' ').append(line)
                }
            }
        }
        return joined.toString()
    }

    suspend fun copyAudioToAppStorage(context: Context, uri: Uri, chapterId: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val name = getDisplayName(context, uri) ?: "audio.mp3"
                val ext = name.substringAfterLast('.', "mp3").take(6).ifBlank { "mp3" }
                val audioDir = File(context.filesDir, "audio").apply { mkdirs() }
                // Clean any previous audio for this chapterId
                audioDir.listFiles()?.filter { it.nameWithoutExtension == chapterId }?.forEach { it.delete() }
                val dest = File(audioDir, "$chapterId.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalStateException("Could not read selected audio file")
                dest.absolutePath
            }
        }

    fun getDisplayName(context: Context, uri: Uri): String? {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        return uri.lastPathSegment
    }
}
