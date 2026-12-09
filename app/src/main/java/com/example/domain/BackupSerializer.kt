package com.example.domain

import com.example.data.local.ChapterEntity
import com.example.data.local.SavedWordEntity
import com.example.data.local.StoryEntity
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val stories: List<StoryEntity>,
    val chapters: List<ChapterEntity>,
    val words: List<SavedWordEntity>,
)

object BackupSerializer {

    fun exportWordsAsTxt(words: List<SavedWordEntity>): String {
        return words.joinToString("\n") { w ->
            listOf(
                w.word,
                w.arabicMeaning.orEmpty(),
                w.englishDefinition.orEmpty(),
                w.contextSentence.orEmpty(),
            ).joinToString("\t")
        }
    }

    fun exportFullBackupJson(
        stories: List<StoryEntity>,
        chapters: List<ChapterEntity>,
        words: List<SavedWordEntity>,
    ): String {
        val root = JSONObject()
        root.put("app", "jy-story-android")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val storiesArr = JSONArray()
        stories.forEach { s ->
            storiesArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("title", s.title)
                    put("colorIndex", s.colorIndex)
                    put("createdAt", s.createdAt)
                    put("isExpanded", s.isExpanded)
                },
            )
        }
        root.put("stories", storiesArr)

        val chaptersArr = JSONArray()
        chapters.forEach { c ->
            chaptersArr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("storyId", c.storyId)
                    put("name", c.name)
                    put("orderIndex", c.orderIndex)
                    put("text", c.text)
                    put("isLineMode", c.isLineMode)
                    put("syncedTimesJson", c.syncedTimesJson ?: JSONObject.NULL)
                    put("lastPositionMs", c.lastPositionMs)
                    put("durationMs", c.durationMs)
                    put("scrollIndex", c.scrollIndex)
                    put("updatedAt", c.updatedAt)
                },
            )
        }
        root.put("chapters", chaptersArr)

        val wordsArr = JSONArray()
        words.forEach { w ->
            wordsArr.put(
                JSONObject().apply {
                    put("word", w.word)
                    put("arabicMeaning", w.arabicMeaning ?: JSONObject.NULL)
                    put("englishDefinition", w.englishDefinition ?: JSONObject.NULL)
                    put("partOfSpeech", w.partOfSpeech ?: JSONObject.NULL)
                    put("phonetic", w.phonetic ?: JSONObject.NULL)
                    put("exampleSentence", w.exampleSentence ?: JSONObject.NULL)
                    put("contextSentence", w.contextSentence ?: JSONObject.NULL)
                    put("storyTitle", w.storyTitle ?: JSONObject.NULL)
                    put("masteryLevel", w.masteryLevel)
                    put("savedAt", w.savedAt)
                },
            )
        }
        root.put("words", wordsArr)

        return root.toString(2)
    }

    fun parseBackupJson(rawJson: String): BackupPayload {
        val root = JSONObject(rawJson)
        val stories = mutableListOf<StoryEntity>()
        val chapters = mutableListOf<ChapterEntity>()
        val words = mutableListOf<SavedWordEntity>()

        val storiesArr = root.optJSONArray("stories") ?: JSONArray()
        for (i in 0 until storiesArr.length()) {
            val o = storiesArr.getJSONObject(i)
            stories.add(
                StoryEntity(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    colorIndex = o.optInt("colorIndex", i),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    isExpanded = o.optBoolean("isExpanded", true),
                ),
            )
        }

        val chaptersArr = root.optJSONArray("chapters") ?: JSONArray()
        for (i in 0 until chaptersArr.length()) {
            val o = chaptersArr.getJSONObject(i)
            chapters.add(
                ChapterEntity(
                    id = o.getString("id"),
                    storyId = o.getString("storyId"),
                    name = o.getString("name"),
                    orderIndex = o.optInt("orderIndex", i),
                    text = o.getString("text"),
                    audioPath = null,
                    isLineMode = o.optBoolean("isLineMode", false),
                    syncedTimesJson = o.optString("syncedTimesJson").takeIf { it.isNotBlank() && it != "null" },
                    lastPositionMs = o.optLong("lastPositionMs", 0L),
                    durationMs = o.optLong("durationMs", 0L),
                    scrollIndex = o.optInt("scrollIndex", 0),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                ),
            )
        }

        val wordsArr = root.optJSONArray("words") ?: JSONArray()
        for (i in 0 until wordsArr.length()) {
            val o = wordsArr.getJSONObject(i)
            words.add(
                SavedWordEntity(
                    word = o.getString("word"),
                    arabicMeaning = o.optString("arabicMeaning").takeIf { it.isNotBlank() && it != "null" },
                    englishDefinition = o.optString("englishDefinition").takeIf { it.isNotBlank() && it != "null" },
                    partOfSpeech = o.optString("partOfSpeech").takeIf { it.isNotBlank() && it != "null" },
                    phonetic = o.optString("phonetic").takeIf { it.isNotBlank() && it != "null" },
                    exampleSentence = o.optString("exampleSentence").takeIf { it.isNotBlank() && it != "null" },
                    contextSentence = o.optString("contextSentence").takeIf { it.isNotBlank() && it != "null" },
                    storyTitle = o.optString("storyTitle").takeIf { it.isNotBlank() && it != "null" },
                    masteryLevel = o.optInt("masteryLevel", 0),
                    savedAt = o.optLong("savedAt", System.currentTimeMillis()),
                ),
            )
        }

        return BackupPayload(stories = stories, chapters = chapters, words = words)
    }

    fun encodeTimesMap(map: Map<Int, Long>?): String? {
        if (map.isNullOrEmpty()) return null
        return map.entries
            .sortedBy { it.key }
            .joinToString(prefix = "{", postfix = "}", separator = ",") { (k, v) ->
                "\"$k\":$v"
            }
    }

    fun decodeTimesMap(json: String?): Map<Int, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        val result = mutableMapOf<Int, Long>()
        Regex(""""(\d+)"\s*:\s*(-?\d+)""").findAll(json).forEach { match ->
            val idx = match.groupValues[1].toIntOrNull()
            val ms = match.groupValues[2].toLongOrNull()
            if (idx != null && ms != null && ms >= 0L) {
                result[idx] = ms
            }
        }
        return result
    }
}
