package com.fireemblem.companion.content

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

data class CharacterLayoutSectionSpec(
    val key: String,
    val label: String,
)

data class CharacterLayoutGroupSpec(
    val tabKey: String,
    val tabLabel: String,
    val cards: List<CharacterLayoutSectionSpec>,
)

data class CharacterLayoutOrderConfig(
    val tabOrder: List<String> = emptyList(),
    val sectionOrders: Map<String, List<String>> = emptyMap(),
) {
    val isCustomized: Boolean
        get() = tabOrder.isNotEmpty() || sectionOrders.values.any { it.isNotEmpty() }
}

object CharacterDetailLayoutDefaults {
    private val fortunesWeaveTabs = listOf(
        CharacterLayoutSectionSpec("all", "全部总览"),
        CharacterLayoutSectionSpec("overview", "基础与属性"),
        CharacterLayoutSectionSpec("skills", "可学技能"),
        CharacterLayoutSectionSpec("social", "好感与支援"),
        CharacterLayoutSectionSpec("stories", "逗鸟与结局"),
    )

    private val fortunesWeaveGroups = listOf(
        CharacterLayoutGroupSpec(
            tabKey = "overview",
            tabLabel = "基础与属性",
            cards = listOf(
                CharacterLayoutSectionSpec("growth", "成长率"),
                CharacterLayoutSectionSpec("starting", "初始能力"),
                CharacterLayoutSectionSpec("combat", "战斗数据"),
                CharacterLayoutSectionSpec("primary_fields", "基础资料与特性"),
                CharacterLayoutSectionSpec("recruitment", "加入与招募"),
                CharacterLayoutSectionSpec("cultivation", "养成与个人记录摘要"),
                CharacterLayoutSectionSpec("links", "相关资料"),
                CharacterLayoutSectionSpec("additional", "更多资料"),
            ),
        ),
        CharacterLayoutGroupSpec(
            tabKey = "social",
            tabLabel = "好感与支援",
            cards = listOf(
                CharacterLayoutSectionSpec("gifts", "礼物偏好"),
                CharacterLayoutSectionSpec("meals", "料理偏好"),
                CharacterLayoutSectionSpec("supports", "支援对象"),
            ),
        ),
        CharacterLayoutGroupSpec(
            tabKey = "stories",
            tabLabel = "逗鸟与结局",
            cards = listOf(
                CharacterLayoutSectionSpec("birds", "逗鸟问答"),
                CharacterLayoutSectionSpec("endings", "结局与后日谈"),
            ),
        ),
    )

    private val threeHousesTabs = listOf(
        CharacterLayoutSectionSpec("all", "全部总览"),
        CharacterLayoutSectionSpec("overview", "基础信息"),
        CharacterLayoutSectionSpec("skills", "可学技能"),
        CharacterLayoutSectionSpec("social", "好感与支援"),
        CharacterLayoutSectionSpec("academy", "教导与茶会"),
        CharacterLayoutSectionSpec("archive", "立绘与档案"),
    )

    private val threeHousesGroups = listOf(
        CharacterLayoutGroupSpec(
            tabKey = "overview",
            tabLabel = "基础信息",
            cards = listOf(
                CharacterLayoutSectionSpec("base_stats", "初始属性"),
                CharacterLayoutSectionSpec("growth_rates", "成长率"),
                CharacterLayoutSectionSpec("recruitment", "入队与可用路线"),
                CharacterLayoutSectionSpec("loadout", "入队配置与武装"),
            ),
        ),
        CharacterLayoutGroupSpec(
            tabKey = "social",
            tabLabel = "好感与支援",
            cards = listOf(
                CharacterLayoutSectionSpec("supports", "支援对象"),
                CharacterLayoutSectionSpec("gifts", "礼物偏好"),
                CharacterLayoutSectionSpec("meals", "食堂料理偏好"),
                CharacterLayoutSectionSpec("lost_items", "失物线索"),
            ),
        ),
        CharacterLayoutGroupSpec(
            tabKey = "academy",
            tabLabel = "教导与茶会",
            cards = listOf(
                CharacterLayoutSectionSpec("lecture_questions", "课堂教导问答"),
                CharacterLayoutSectionSpec("tea_party", "茶会攻略"),
                CharacterLayoutSectionSpec("advice_box", "烦恼信箱"),
            ),
        ),
        CharacterLayoutGroupSpec(
            tabKey = "archive",
            tabLabel = "立绘与档案",
            cards = listOf(
                CharacterLayoutSectionSpec("gallery", "角色立绘"),
                CharacterLayoutSectionSpec("relations", "关联条目"),
            ),
        ),
    )

    private val engageTabs = listOf(
        CharacterLayoutSectionSpec("all", "全部总览"),
        CharacterLayoutSectionSpec("overview", "基础信息"),
        CharacterLayoutSectionSpec("skills", "技能与资质"),
        CharacterLayoutSectionSpec("social", "好感与支援"),
        CharacterLayoutSectionSpec("archive", "立绘与档案"),
    )

    private val engageGroups = listOf(
        CharacterLayoutGroupSpec(
            tabKey = "overview",
            tabLabel = "基础信息",
            cards = listOf(
                CharacterLayoutSectionSpec("base_stats", "初始属性"),
                CharacterLayoutSectionSpec("growth_rates", "成长率"),
                CharacterLayoutSectionSpec("caps", "能力上限修正"),
                CharacterLayoutSectionSpec("recruitment", "入队与可用路线"),
                CharacterLayoutSectionSpec("loadout", "入队配置与武装"),
            ),
        ),
        CharacterLayoutGroupSpec(
            tabKey = "social",
            tabLabel = "好感与支援",
            cards = listOf(
                CharacterLayoutSectionSpec("supports", "支援对象"),
                CharacterLayoutSectionSpec("gifts", "礼物偏好"),
                CharacterLayoutSectionSpec("meals", "食堂料理偏好"),
            ),
        ),
        CharacterLayoutGroupSpec(
            tabKey = "archive",
            tabLabel = "立绘与档案",
            cards = listOf(
                CharacterLayoutSectionSpec("gallery", "角色立绘"),
                CharacterLayoutSectionSpec("relations", "关联条目"),
            ),
        ),
    )

    fun tabsForGame(gameId: String): List<CharacterLayoutSectionSpec> = when (gameId) {
        CompanionGame.THREE_HOUSES.id -> threeHousesTabs
        CompanionGame.ENGAGE.id -> engageTabs
        else -> fortunesWeaveTabs
    }

    fun groupsForGame(gameId: String): List<CharacterLayoutGroupSpec> = when (gameId) {
        CompanionGame.THREE_HOUSES.id -> threeHousesGroups
        CompanionGame.ENGAGE.id -> engageGroups
        else -> fortunesWeaveGroups
    }
}

object CharacterDetailLayoutEngine {
    fun changedSectionGroups(
        gameId: String,
        previous: CharacterLayoutOrderConfig,
        next: CharacterLayoutOrderConfig,
    ): List<String> = CharacterDetailLayoutDefaults.groupsForGame(gameId).filter { group ->
        val keys = group.cards.map { it.key }
        resolveSectionKeys(group.tabKey, keys, previous) != resolveSectionKeys(group.tabKey, keys, next)
    }.map { it.tabKey }

    fun resolveTabs(
        availableTabs: List<Pair<String, String>>,
        config: CharacterLayoutOrderConfig,
    ): List<Pair<String, String>> {
        if (config.tabOrder.isEmpty() || availableTabs.size <= 1) return availableTabs
        val byKey = availableTabs.associateBy { it.first }
        val ordered = LinkedHashMap<String, Pair<String, String>>()
        config.tabOrder.forEach { key ->
            byKey[key]?.let { ordered[key] = it }
        }
        availableTabs.forEach { pair ->
            if (pair.first !in ordered) ordered[pair.first] = pair
        }
        return ordered.values.toList()
    }

    fun resolveOverviewModuleOrder(
        availableModules: List<String>,
        config: CharacterLayoutOrderConfig,
    ): List<String> {
        if (config.tabOrder.isEmpty() || availableModules.size <= 1) return availableModules
        val availableSet = availableModules.toSet()
        val ordered = LinkedHashSet<String>()
        config.tabOrder.forEach { key ->
            if (key != "all" && key in availableSet) ordered.add(key)
        }
        availableModules.forEach { key -> ordered.add(key) }
        return ordered.toList()
    }

    fun resolveSectionKeys(
        tabKey: String,
        availableKeys: List<String>,
        config: CharacterLayoutOrderConfig,
    ): List<String> {
        val saved = config.sectionOrders[tabKey].orEmpty()
        if (saved.isEmpty() || availableKeys.size <= 1) return availableKeys
        val availableSet = availableKeys.toSet()
        val ordered = LinkedHashSet<String>()
        saved.forEach { key ->
            if (key in availableSet) ordered.add(key)
        }
        availableKeys.forEach { key -> ordered.add(key) }
        return ordered.toList()
    }

    fun <T> resolveOrderedItems(
        tabKey: String,
        availableItems: List<Pair<String, T>>,
        config: CharacterLayoutOrderConfig,
    ): List<Pair<String, T>> {
        val orderedKeys = resolveSectionKeys(tabKey, availableItems.map { it.first }, config)
        val byKey = availableItems.associateBy { it.first }
        return orderedKeys.mapNotNull { byKey[it] }
    }

    fun moveKey(keys: List<String>, index: Int, delta: Int): List<String> {
        if (index !in keys.indices) return keys
        val target = (index + delta).coerceIn(0, keys.lastIndex)
        if (target == index) return keys
        val mutable = keys.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(target, moved)
        return mutable
    }

    fun moveKeyToTop(keys: List<String>, index: Int): List<String> {
        if (index !in keys.indices || index == 0) return keys
        val mutable = keys.toMutableList()
        val moved = mutable.removeAt(index)
        mutable.add(0, moved)
        return mutable
    }

    fun encodeJson(config: CharacterLayoutOrderConfig): String {
        val root = buildJsonObject {
            put("tabOrder", JsonArray(config.tabOrder.map(::JsonPrimitive)))
            put(
                "sectionOrders",
                buildJsonObject {
                    config.sectionOrders.forEach { (section, keys) ->
                        put(section, JsonArray(keys.map(::JsonPrimitive)))
                    }
                },
            )
        }
        return root.toString()
    }

    fun decodeJson(raw: String?): CharacterLayoutOrderConfig {
        if (raw.isNullOrBlank()) return CharacterLayoutOrderConfig()
        return runCatching {
            val obj = Json.parseToJsonElement(raw).jsonObject
            val tabOrder = obj["tabOrder"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.content.trim().takeIf(String::isNotEmpty) }
                ?.distinct()
                .orEmpty()
            val sectionOrders = buildMap<String, List<String>> {
                val secObj = obj["sectionOrders"] as? JsonObject ?: return@buildMap
                secObj.forEach { (key, value) ->
                    val list = runCatching {
                        value.jsonArray.mapNotNull {
                            it.jsonPrimitive.content.trim().takeIf(String::isNotEmpty)
                        }.distinct()
                    }.getOrNull().orEmpty()
                    if (key.isNotBlank() && list.isNotEmpty()) {
                        put(key, list)
                    }
                }
            }
            CharacterLayoutOrderConfig(tabOrder = tabOrder, sectionOrders = sectionOrders)
        }.getOrDefault(CharacterLayoutOrderConfig())
    }
}
