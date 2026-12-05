package com.fireemblem.companion.maps

import com.fireemblem.companion.personal.PersonalSnapshot
import java.util.UUID
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class MapPointBookmark(
    val profileId: String,
    val pointId: String,
    val pointTitle: String,
    val starred: Boolean,
    val note: String,
) {
    init {
        require(profileId.isNotBlank() && pointId.isNotBlank()) { "地图标记内容不完整" }
    }

    fun payload(): JsonObject = buildJsonObject {
        put("recordType", "map-bookmark")
        put("version", 1)
        put("profileId", profileId)
        put("pointId", pointId)
        put("pointTitle", pointTitle)
        put("starred", starred)
        put("note", note)
    }

    companion object {
        const val KIND = "bookmark"

        fun entityId(profileId: String, pointId: String): String {
            require(profileId.isNotBlank() && pointId.isNotBlank())
            return UUID.nameUUIDFromBytes("map-bookmark\u0000$profileId\u0000$pointId".toByteArray(Charsets.UTF_8)).toString()
        }

        fun decode(payload: JsonObject): MapPointBookmark? {
            if (payload["recordType"]?.jsonPrimitive?.content != "map-bookmark") return null
            val profileId = payload["profileId"]?.jsonPrimitive?.content ?: return null
            val pointId = payload["pointId"]?.jsonPrimitive?.content ?: return null
            val title = payload["pointTitle"]?.jsonPrimitive?.content.orEmpty()
            val starred = payload["starred"]?.jsonPrimitive?.booleanOrNull ?: false
            val note = payload["note"]?.jsonPrimitive?.content.orEmpty()
            return MapPointBookmark(profileId, pointId, title, starred, note)
        }

        fun readAll(snapshot: PersonalSnapshot, profileId: String): Map<String, MapPointBookmark> {
            val result = linkedMapOf<String, MapPointBookmark>()
            snapshot.heads().values.forEach { heads ->
                val head = heads.singleOrNull() ?: return@forEach
                if (head.deleted || head.kind != KIND) return@forEach
                val item = decode(head.payload) ?: return@forEach
                if (item.profileId == profileId) {
                    result[item.pointId] = item
                }
            }
            return result
        }
    }
}

data class MapChapterJourneyRecord(
    val profileId: String,
    val chapterId: String,
    val fame: Int = 99,
    val confirmedDiscoveries: Set<String> = emptySet(),
    val passageOverrides: Set<String> = emptySet(),
    val completedQuestIds: Set<String> = emptySet(),
    val confirmedStationIds: Set<String> = emptySet(),
) {
    init {
        require(profileId.isNotBlank() && chapterId.isNotBlank() && fame >= 0) { "篇章行程状态不完整" }
    }

    fun toJourneyState(visitedPointIds: Set<String>): MapJourneyState = MapJourneyState(
        chapterId = chapterId,
        fame = fame,
        visitedPointIds = visitedPointIds,
        confirmedDiscoveries = confirmedDiscoveries,
        passageOverrides = passageOverrides,
        completedQuestIds = completedQuestIds,
        confirmedStationIds = confirmedStationIds,
    )

    fun payload(): JsonObject = buildJsonObject {
        put("recordType", "map-journey")
        put("version", 1)
        put("profileId", profileId)
        put("chapterId", chapterId)
        put("fame", fame)
        put("discoveries", JsonArray(confirmedDiscoveries.sorted().map(::JsonPrimitive)))
        put("passages", JsonArray(passageOverrides.sorted().map(::JsonPrimitive)))
        put("quests", JsonArray(completedQuestIds.sorted().map(::JsonPrimitive)))
        put("stations", JsonArray(confirmedStationIds.sorted().map(::JsonPrimitive)))
    }

    companion object {
        const val KIND = "progress"

        fun entityId(profileId: String, chapterId: String): String {
            require(profileId.isNotBlank() && chapterId.isNotBlank())
            return UUID.nameUUIDFromBytes("map-journey\u0000$profileId\u0000$chapterId".toByteArray(Charsets.UTF_8)).toString()
        }

        fun decode(payload: JsonObject): MapChapterJourneyRecord? {
            if (payload["recordType"]?.jsonPrimitive?.content != "map-journey") return null
            val profileId = payload["profileId"]?.jsonPrimitive?.content ?: return null
            val chapterId = payload["chapterId"]?.jsonPrimitive?.content ?: return null
            val fame = payload["fame"]?.jsonPrimitive?.intOrNull ?: 99
            fun strSet(key: String): Set<String> =
                payload[key]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.takeIf(String::isNotBlank) }?.toSet().orEmpty()
            return MapChapterJourneyRecord(
                profileId = profileId,
                chapterId = chapterId,
                fame = fame.coerceAtLeast(0),
                confirmedDiscoveries = strSet("discoveries"),
                passageOverrides = strSet("passages"),
                completedQuestIds = strSet("quests"),
                confirmedStationIds = strSet("stations"),
            )
        }

        fun read(snapshot: PersonalSnapshot, profileId: String, chapterId: String): MapChapterJourneyRecord {
            val head = snapshot.heads()[entityId(profileId, chapterId)]?.singleOrNull()
                ?.takeIf { !it.deleted && it.kind == KIND }
                ?: return MapChapterJourneyRecord(profileId, chapterId)
            return decode(head.payload)?.takeIf { it.profileId == profileId && it.chapterId == chapterId }
                ?: MapChapterJourneyRecord(profileId, chapterId)
        }
    }
}

data class SavedMapRouteRecord(
    val entityId: String,
    val profileId: String,
    val chapterId: String,
    val title: String,
    val startId: String,
    val endId: String?,
    val materialIds: List<String> = emptyList(),
    val summary: String = "",
    val stationIds: List<String> = emptyList(),
) {
    fun payload(): JsonObject = buildJsonObject {
        put("recordType", "map-route")
        put("version", 2)
        put("profileId", profileId)
        put("chapter", chapterId)
        put("name", title)
        put("startId", startId)
        put("endId", endId ?: "")
        put("materialIds", JsonArray(materialIds.map(::JsonPrimitive)))
        put("summary", summary)
        put("stationIds", JsonArray(stationIds.map(::JsonPrimitive)))
    }

    companion object {
        const val KIND = "map-route"

        fun readAll(snapshot: PersonalSnapshot, profileId: String): List<SavedMapRouteRecord> {
            return snapshot.heads().values.mapNotNull { heads ->
                val head = heads.singleOrNull() ?: return@mapNotNull null
                if (head.deleted || head.kind != KIND) return@mapNotNull null
                val p = head.payload
                if (p["profileId"]?.jsonPrimitive?.content != profileId) return@mapNotNull null
                val chapter = p["chapter"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val name = p["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val startId = p["startId"]?.jsonPrimitive?.content ?: ""
                val endId = p["endId"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                val mats = p["materialIds"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.takeIf(String::isNotBlank) }.orEmpty()
                val summary = p["summary"]?.jsonPrimitive?.content.orEmpty()
                val stations = p["stationIds"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content.takeIf(String::isNotBlank) }.orEmpty()
                SavedMapRouteRecord(head.entityId, profileId, chapter, name, startId, endId, mats, summary, stations)
            }.sortedBy(SavedMapRouteRecord::title)
        }
    }
}
