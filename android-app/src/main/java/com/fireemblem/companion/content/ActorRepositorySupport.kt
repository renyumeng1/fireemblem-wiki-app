package com.fireemblem.companion.content

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import org.json.JSONArray

private val GENERIC_SPEAKER_NAMES: Set<String> = setOf(
    // Fortune's Weave generics/animals
    "路人1", "路人2", "路人3", "モブ女1", "モブ女2", "アトラスベア",
    // Three Houses generics/animals
    "赛罗司骑士", "城里的孩子", "修道士", "教团兵", "千金小姐",
    "帝国兵", "王国兵", "商人", "士兵", "旅行者", "骑士",
    "城镇女孩", "无赖", "猫", "王国将领", "路过的人", "恶棍",
    "学生", "阿加尔塔兵", "杀手", "店主", "落单的魔兽",
)

internal fun isKnownGenericSpeakerName(name: String): Boolean {
    val clean = name.trim()
    return clean in GENERIC_SPEAKER_NAMES ||
        clean.startsWith("モブ") ||
        clean.startsWith("路人")
}

internal fun SQLiteDatabase.hasDbTable(name: String): Boolean = rawQuery(
    "SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1",
    arrayOf(name),
).use { it.moveToFirst() }

internal fun readAssetDimensionsFromApk(context: Context, fullAssetPath: String): Pair<Int, Int> {
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.applicationContext.assets.open(fullAssetPath).use { input ->
            BitmapFactory.decodeStream(input, null, opts)
        }
        opts.outWidth.coerceAtLeast(0) to opts.outHeight.coerceAtLeast(0)
    }.getOrDefault(0 to 0)
}

internal fun readActorQuotesFromDb(
    database: SQLiteDatabase,
    gameId: String,
    whereClause: String,
    whereArgs: Array<String>,
): List<CharacterReactionQuote> {
    if (!database.hasDbTable("actor_quotes")) return emptyList()
    return database.rawQuery(
        "SELECT quote_id,entry_id,actor_name,partner_entry_id,partner_name,kind,reaction_key," +
            "label,language_tag,lines_json,source_title,source_url,source_revision " +
            "FROM actor_quotes WHERE $whereClause ORDER BY position, quote_id",
        whereArgs,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                val kind = ReactionQuoteKind.fromKey(cursor.getString(5)) ?: continue
                val linesArr = runCatching { JSONArray(cursor.getString(9)) }.getOrNull() ?: continue
                val lines = buildList {
                    for (i in 0 until linesArr.length()) {
                        val o = linesArr.optJSONObject(i) ?: continue
                        val t = o.optString("t", "").trim()
                        if (t.isEmpty()) continue
                        val spk = o.optString("s", "").trim()
                        val aid = o.optString("aid", "").takeIf { it.isNotBlank() && it != "null" }
                        add(ReactionQuoteLine(
                            speakerName = spk,
                            text = t,
                            speakerActorId = aid,
                            isGenericSpeaker = spk.isNotBlank() && aid == null && isKnownGenericSpeakerName(spk),
                        ))
                    }
                }
                if (lines.isNotEmpty()) {
                    add(CharacterReactionQuote(
                        quoteId = cursor.getString(0),
                        gameId = gameId,
                        kind = kind,
                        reactionKey = cursor.getString(6),
                        label = cursor.getString(7),
                        actorName = cursor.getString(2),
                        actorEntryId = if (cursor.isNull(1)) null else cursor.getString(1),
                        partnerName = if (cursor.isNull(4)) null else cursor.getString(4),
                        partnerActorId = if (cursor.isNull(3)) null else cursor.getString(3),
                        languageTag = cursor.getString(8),
                        lines = lines,
                        sourceTitle = cursor.getString(10),
                        sourceUrl = cursor.getString(11),
                        sourceRevision = cursor.getString(12),
                    ))
                }
            }
        }
    }
}

internal fun buildActorPresentation(
    ref: ActorRef,
    fullAssetPath: String?,
    widthPx: Int,
    heightPx: Int,
    targetEntryId: String? = ref.canonicalId,
): ActorPresentation {
    if (ref.isGenericNpc || (fullAssetPath == null && isKnownGenericSpeakerName(ref.displayName))) {
        return ActorPresentation(
            ref = ref.copy(isGenericNpc = true),
            fullAssetPath = null,
            widthPx = 0,
            heightPx = 0,
            status = ActorArtResolutionStatus.GENERIC_NPC,
            targetEntryId = null,
        )
    }
    if (fullAssetPath.isNullOrBlank()) {
        return ActorPresentation(
            ref = ref,
            fullAssetPath = null,
            widthPx = 0,
            heightPx = 0,
            status = ActorArtResolutionStatus.NO_SOURCE_ART,
            targetEntryId = targetEntryId,
        )
    }
    val minSide = minOf(widthPx, heightPx)
    val status = if (widthPx > 0 && heightPx > 0 && minSide < ActorPresentation.LOW_RES_THRESHOLD_PX) {
        ActorArtResolutionStatus.LOW_RESOLUTION
    } else {
        ActorArtResolutionStatus.RESOLVED
    }
    return ActorPresentation(
        ref = ref,
        fullAssetPath = fullAssetPath,
        widthPx = widthPx,
        heightPx = heightPx,
        status = status,
        targetEntryId = targetEntryId,
    )
}
