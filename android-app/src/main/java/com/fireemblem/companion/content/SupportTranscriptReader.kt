package com.fireemblem.companion.content

import android.database.sqlite.SQLiteDatabase
import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.nonNullString(key: String): String? {
    if (isNull(key)) return null
    return optString(key).takeIf { it.isNotBlank() && it != "null" }
}

internal fun readSupportTranscripts(
    database: SQLiteDatabase,
    pairKey: String,
): List<SupportDialogueTranscript> {
    val available = database.rawQuery(
        "SELECT 1 FROM sqlite_master WHERE type='table' AND name='support_transcripts' LIMIT 1",
        null,
    ).use { it.moveToFirst() }
    if (!available) return emptyList()
    val hasTranslationMetadata = database.rawQuery(
        "SELECT 1 FROM sqlite_master WHERE type='table' AND name='support_transcript_translations' LIMIT 1",
        null,
    ).use { it.moveToFirst() }
    val translations = if (hasTranslationMetadata) database.rawQuery(
        "SELECT language_tag,provider_name,provider_url,provider_revision,source_language_tag,source_sha256,cache_sha256 " +
            "FROM support_transcript_translations WHERE pair_key=?",
        arrayOf(pairKey),
    ).use { cursor ->
        buildMap {
            while (cursor.moveToNext()) put(cursor.getString(0), SupportTranslationInfo(
                providerName = cursor.getString(1),
                providerUrl = cursor.getString(2),
                providerRevision = cursor.getString(3),
                sourceLanguageTag = cursor.getString(4),
                sourceSha256 = cursor.getString(5),
                cacheSha256 = cursor.getString(6),
            ))
        }
    } else emptyMap()
    return database.rawQuery(
        "SELECT language_tag,language_label,conversations_json,source_title,source_url,source_revision,source_sha256 " +
            "FROM support_transcripts WHERE pair_key=? " +
            "ORDER BY CASE language_tag WHEN 'zh-CN' THEN 0 WHEN 'zh-Hans' THEN 1 WHEN 'en' THEN 2 WHEN 'ja' THEN 3 ELSE 4 END,language_tag",
        arrayOf(pairKey),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val conversationArray = JSONArray(cursor.getString(2))
                val conversations = buildList {
                    for (index in 0 until conversationArray.length()) {
                        val conversation = conversationArray.getJSONObject(index)
                        val sourceLines = conversation.getJSONArray("lines")
                        val lines = buildList {
                            for (lineIndex in 0 until sourceLines.length()) {
                                val line = sourceLines.getJSONObject(lineIndex)
                                val text = line.getString("t").trim()
                                val kind = line.nonNullString("kind") ?: "speech"
                                val speaker = line.optString("s", "")
                                val aid = line.nonNullString("aid")
                                if (text.isNotEmpty()) add(SupportDialogueLine(
                                    speaker = speaker,
                                    text = text,
                                    kind = kind,
                                    branchTag = line.nonNullString("branch_tag"),
                                    branchOption = line.nonNullString("branch_option"),
                                    branchPhase = line.nonNullString("branch_phase"),
                                    originalText = line.nonNullString("original_text"),
                                    sourceLineId = line.nonNullString("source_line_id"),
                                    sourceTextSha256 = line.nonNullString("source_text_sha256"),
                                    translationSha256 = line.nonNullString("translation_sha256"),
                                    speakerActorId = aid,
                                    isGenericSpeaker = kind == "speech" && speaker.isNotBlank() && aid == null && isKnownGenericSpeakerName(speaker),
                                ))
                            }
                        }
                        if (lines.isNotEmpty()) add(SupportRankConversation(
                            rank = conversation.getString("rank"),
                            lines = lines,
                            variantLabel = conversation.nonNullString("variant_label"),
                            sourceGroup = conversation.nonNullString("source_group"),
                        ))
                    }
                }
                if (conversations.isNotEmpty()) add(SupportDialogueTranscript(
                    languageTag = cursor.getString(0),
                    languageLabel = cursor.getString(1),
                    conversations = conversations,
                    sourceTitle = cursor.getString(3),
                    sourceUrl = cursor.getString(4),
                    sourceRevision = cursor.getString(5),
                    sourceSha256 = cursor.getString(6),
                    translation = translations[cursor.getString(0)],
                ))
            }
        }
    }
}
