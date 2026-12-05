package com.fireemblem.companion.maps

data class MapRect(
    val x: Double,
    val y: Double,
    val width: Double,
    val height: Double,
)

data class MapPointType(
    val id: String,
    val title: String,
    val colorHex: String,
    val iconAsset: String,
    val groupTitle: String,
    val sortOrder: Int,
)

data class MapRoadShape(
    val id: Int,
    val kind: String,
    val pathD: String,
    val requiredFame: Int,
    val linked: Boolean,
    val visible: Boolean,
    val displayDirection: Int,
    val reviewStatus: String,
    val reviewNote: String,
    val boundaryPlaces: List<String>,
    val discoveryAny: List<String>,
)

data class MapRoadCircle(
    val nodeId: Int,
    val x: Double,
    val y: Double,
    val radius: Double,
)

data class MapRoadRule(
    val edgeIndex: Int,
    val from: Int,
    val to: Int,
    val distance: Double,
    val requiredFame: Int,
    val directed: Boolean,
    val shapeId: Int,
    val discoveryAny: Set<String> = emptySet(),
)

data class MapFacetDefinition(
    val id: String,
    val label: String,
    val group: String,
)

object MapFacets {
    val ALL: List<MapFacetDefinition> = listOf(
        MapFacetDefinition("weapons", "武器店", "服务设施"),
        MapFacetDefinition("items", "道具店", "服务设施"),
        MapFacetDefinition("market", "市场", "服务设施"),
        MapFacetDefinition("forge", "锻造", "服务设施"),
        MapFacetDefinition("inn", "住宿", "服务设施"),
        MapFacetDefinition("station", "车站线路", "服务设施"),
        MapFacetDefinition("story", "剧情开图线索", "任务与解锁"),
        MapFacetDefinition("quest", "任务目的地", "任务与解锁"),
        MapFacetDefinition("restoration", "复兴委托", "任务与解锁"),
        MapFacetDefinition("gate", "通行条件", "任务与解锁"),
        MapFacetDefinition("arrival", "到达解锁", "任务与解锁"),
        MapFacetDefinition("exploreUnlock", "探索解锁", "任务与解锁"),
        MapFacetDefinition("dungeonUnlock", "迷宫踏破解锁", "任务与解锁"),
        MapFacetDefinition("rare", "稀有探索候选", "探索与动物"),
        MapFacetDefinition("first", "首次探索候选", "探索与动物"),
        MapFacetDefinition("conditional", "条件探索候选", "探索与动物"),
        MapFacetDefinition("animal", "动物", "探索与动物"),
        MapFacetDefinition("dungeonPools", "迷宫候选资料", "活动资料"),
        MapFacetDefinition("recruitment", "军团招募", "活动资料"),
        MapFacetDefinition("city", "原生城内图", "活动资料"),
        MapFacetDefinition("forces", "动态势力线索", "活动资料"),
    )

    val GROUPS: List<String> = listOf("服务设施", "任务与解锁", "探索与动物", "活动资料")
}

data class MapMaterialSummary(
    val id: String,
    val title: String,
    val category: String,
    val effect: String,
    val wikiEntryId: String?,
    val wikiImageAsset: String?,
    val pinIds: List<String>,
)

data class MapPointRichSummary(
    val point: MapPoint,
    val placeKey: String,
    val fameNeed: Int?,
    val hasCityMap: Boolean,
    val chestCount: Int?,
    val chestNote: String,
    val chestItems: List<String>,
    val supplementDescription: String,
    val primaryMaterials: List<String>,
    val primaryMaterialIcons: List<String>,
    val materialIds: List<String>,
    val facets: Set<String>,
    val questCount: Int,
    val explorationCount: Int,
    val dungeonCount: Int,
    val recruitmentCount: Int,
    val stationCount: Int,
)

data class MapExplorationCandidate(
    val groupId: String,
    val itemId: String,
    val itemName: String,
    val weight: Int,
    val isRare: Boolean,
    val isFirst: Boolean,
    val conditions: List<String>,
    val materialId: String?,
    val wikiEntryId: String?,
    val wikiImageAsset: String?,
)

data class MapFacilityValue(
    val text: String,
    val isMaterial: Boolean = false,
    val nativeId: String? = null,
    val placeId: String? = null,
)

data class MapFacilityRow(
    val label: String,
    val values: List<MapFacilityValue>,
)

data class MapFacilityEntry(
    val kind: String,
    val title: String,
    val rows: List<MapFacilityRow>,
    val note: String,
)

data class MapDungeonPoolItem(
    val dungeonConfig: String,
    val poolIndex: Int,
    val itemId: String,
    val itemName: String,
    val count: Int,
    val weight: Int,
    val conditions: List<String>,
    val wikiEntryId: String?,
    val wikiImageAsset: String?,
)

data class MapChestRecord(
    val chestId: String,
    val items: List<String>,
    val itemIds: List<String>,
    val conditions: List<String>,
)

data class MapRecruitmentRecord(
    val stage: Int,
    val legionId: String,
    val legionName: String,
    val grade: String,
    val suppressedBy: List<String>,
    val wikiEntryId: String?,
)

data class MapForceRecord(
    val id: String,
    val scope: String,
    val name: String,
    val questId: String?,
    val startPlace: String,
    val path: List<String>,
    val morning: List<String>,
    val night: List<String>,
)

data class MapCommandRecord(
    val id: String,
    val name: String,
    val titleZh: String,
    val characterId: String,
    val turns: Int,
    val types: List<Int>,
    val fame: List<Int>,
    val quantities: List<Int>,
    val salvationQuantity: Int,
)

data class MapUnlockLink(
    val fromPlace: String,
    val displayName: String,
    val kind: String,
    val linkedPointId: String?,
)

data class MapQuestRecord(
    val id: String,
    val name: String,
    val description: String,
    val goal: String,
    val chapter: String?,
    val routeValue: Int,
    val startPart: Int,
    val endPart: Int,
    val fame: Int,
    val rewards: List<String>,
    val gold: Int,
    val renown: Int,
    val wikiEntryId: String?,
    val places: List<String>,
)

data class MapStoryOpeningRecord(
    val id: String,
    val chapter: String?,
    val timeline: String,
    val kind: String,
    val places: List<String>,
    val names: List<String>,
    val isRange: Boolean,
    val conditionCount: Int,
    val sectionFlagCount: Int,
)

data class MapPlaceRule(
    val placeKey: String,
    val displayName: String,
    val kaiQuest: String?,
    val kaiForbidden: Boolean,
    val forbidden: Boolean,
    val flags: List<String>,
    val gateFlags: List<String>,
    val gateFlagGroups: List<List<String>>,
    val forceFlag: String?,
    val unlocks: List<MapUnlockLink>,
)

data class MapStationRecord(
    val id: String,
    val fromPlace: String,
    val toPlace: String,
    val fromPointId: String?,
    val toPointId: String?,
    val fromTitle: String?,
    val toTitle: String?,
    val via: List<String>,
    val fare: Int,
    val cycle: Int,
    val kaiForbidden: Boolean,
    val flags: List<String>,
    val questId: String?,
)

data class MapCityPoint(
    val id: Int,
    val name: String,
    val locator: String,
    val x: Double,
    val y: Double,
    val worldX: Double,
    val worldY: Double,
    val worldZ: Double,
)

data class MapCityData(
    val imageAsset: String,
    val width: Double,
    val height: Double,
    val points: List<MapCityPoint>,
)

data class MapWikiLinkEntry(
    val wikiEntryId: String,
    val chapter: String,
    val pointId: String,
    val relationKind: String,
    val detail: String,
)

data class MapPointDetail(
    val summary: MapPointRichSummary,
    val materials: List<MapMaterialSummary>,
    val explorationItems: List<MapExplorationCandidate>,
    val facilities: List<MapFacilityEntry>,
    val dungeonItems: List<MapDungeonPoolItem>,
    val chests: List<MapChestRecord>,
    val recruitment: List<MapRecruitmentRecord>,
    val forces: List<MapForceRecord>,
    val quests: List<MapQuestRecord>,
    val storyOpenings: List<MapStoryOpeningRecord>,
    val stations: List<MapStationRecord>,
    val rule: MapPlaceRule?,
    val wikiLinks: List<MapWikiLinkEntry>,
)

sealed interface SvgPathCommand {
    data class MoveTo(val x: Float, val y: Float) : SvgPathCommand
    data class LineTo(val x: Float, val y: Float) : SvgPathCommand
    data class CubicTo(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x3: Float, val y3: Float) : SvgPathCommand
    data class QuadTo(val x1: Float, val y1: Float, val x2: Float, val y2: Float) : SvgPathCommand
    data object Close : SvgPathCommand
}

object SvgPathParser {
    private val TOKEN_REGEX = Regex("[A-Za-z]|[-+]?(?:\\d*\\.\\d+|\\d+)(?:[eE][-+]?\\d+)?")

    fun parse(pathData: String): List<SvgPathCommand> {
        if (pathData.isBlank()) return emptyList()
        val tokens = TOKEN_REGEX.findAll(pathData).map { it.value }.toList()
        val commands = mutableListOf<SvgPathCommand>()
        var index = 0
        var currentCmd = '\u0000'
        var curX = 0f
        var curY = 0f
        var startX = 0f
        var startY = 0f

        fun hasNumber(): Boolean = index < tokens.size && !(tokens[index].length == 1 && tokens[index][0].isLetter())
        fun nextFloat(): Float {
            require(index < tokens.size) { "SVG路径数字不足：$pathData" }
            return tokens[index++].toFloat()
        }

        while (index < tokens.size) {
            val token = tokens[index]
            if (token.length == 1 && token[0].isLetter()) {
                currentCmd = token[0]
                index++
                if (currentCmd == 'Z' || currentCmd == 'z') {
                    commands.add(SvgPathCommand.Close)
                    curX = startX
                    curY = startY
                    continue
                }
            }
            if (!hasNumber()) continue
            when (currentCmd) {
                'M', 'm' -> {
                    val isRel = currentCmd == 'm'
                    var first = true
                    while (hasNumber()) {
                        val x = nextFloat() + if (isRel) curX else 0f
                        val y = nextFloat() + if (isRel) curY else 0f
                        curX = x
                        curY = y
                        if (first) {
                            startX = x
                            startY = y
                            commands.add(SvgPathCommand.MoveTo(x, y))
                            first = false
                            currentCmd = if (isRel) 'l' else 'L'
                        } else {
                            commands.add(SvgPathCommand.LineTo(x, y))
                        }
                    }
                }
                'L', 'l' -> {
                    val isRel = currentCmd == 'l'
                    while (hasNumber()) {
                        val x = nextFloat() + if (isRel) curX else 0f
                        val y = nextFloat() + if (isRel) curY else 0f
                        curX = x
                        curY = y
                        commands.add(SvgPathCommand.LineTo(x, y))
                    }
                }
                'C', 'c' -> {
                    val isRel = currentCmd == 'c'
                    while (hasNumber()) {
                        val bx = if (isRel) curX else 0f
                        val by = if (isRel) curY else 0f
                        val x1 = nextFloat() + bx
                        val y1 = nextFloat() + by
                        val x2 = nextFloat() + bx
                        val y2 = nextFloat() + by
                        val x3 = nextFloat() + bx
                        val y3 = nextFloat() + by
                        curX = x3
                        curY = y3
                        commands.add(SvgPathCommand.CubicTo(x1, y1, x2, y2, x3, y3))
                    }
                }
                'Q', 'q' -> {
                    val isRel = currentCmd == 'q'
                    while (hasNumber()) {
                        val bx = if (isRel) curX else 0f
                        val by = if (isRel) curY else 0f
                        val x1 = nextFloat() + bx
                        val y1 = nextFloat() + by
                        val x2 = nextFloat() + bx
                        val y2 = nextFloat() + by
                        curX = x2
                        curY = y2
                        commands.add(SvgPathCommand.QuadTo(x1, y1, x2, y2))
                    }
                }
                else -> {
                    // Skip unrecognized numbers gracefully instead of crashing rendering.
                    if (hasNumber()) index++
                }
            }
        }
        return commands
    }
}
