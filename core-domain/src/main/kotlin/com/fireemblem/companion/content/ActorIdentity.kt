package com.fireemblem.companion.content

/**
 * Canonical cross-game actor identity used for head-biased portraits, Stage reading busts,
 * dialogue turn attribution, and size-aware bitmap caching without variant collisions.
 */
data class ActorRef(
    val gameId: String,
    val canonicalId: String? = null,
    val variant: String = "",
    val displayName: String,
    val isGenericNpc: Boolean = false,
) {
    val stableCacheKey: String
        get() = "$gameId:${canonicalId ?: displayName}:$variant"
}

enum class ActorArtResolutionStatus {
    RESOLVED,
    LOW_RESOLUTION,
    NO_SOURCE_ART,
    DECODE_UNAVAILABLE,
    GENERIC_NPC,
}

data class ActorPresentation(
    val ref: ActorRef,
    val fullAssetPath: String?,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val status: ActorArtResolutionStatus,
    val targetEntryId: String? = ref.canonicalId,
) {
    val minSidePx: Int
        get() = minOf(widthPx, heightPx)

    val isLowRes: Boolean
        get() = fullAssetPath != null && (widthPx <= 0 || heightPx <= 0 || minSidePx < LOW_RES_THRESHOLD_PX)

    val isStageHighResEligible: Boolean
        get() = status == ActorArtResolutionStatus.RESOLVED && !isLowRes

    companion object {
        const val LOW_RES_THRESHOLD_PX = 200
    }
}

enum class ReactionQuoteKind(val key: String, val label: String) {
    DINING("dining", "共餐反应"),
    DINING_PAIR("dining_pair", "伙伴共餐对话"),
    COOKING("cooking", "烹饪台词"),
    GIFT("gift", "赠礼反应"),
    LOST_ITEM("lost_item", "失物反应"),
    ;

    companion object {
        fun fromKey(key: String): ReactionQuoteKind? = entries.firstOrNull { it.key == key }
    }
}

data class ReactionQuoteLine(
    val speakerName: String,
    val text: String,
    val speakerActorId: String? = null,
    val isGenericSpeaker: Boolean = false,
)

data class CharacterReactionQuote(
    val quoteId: String,
    val gameId: String,
    val kind: ReactionQuoteKind,
    val reactionKey: String,
    val label: String,
    val actorName: String,
    val actorEntryId: String?,
    val partnerName: String? = null,
    val partnerActorId: String? = null,
    val languageTag: String,
    val lines: List<ReactionQuoteLine>,
    val sourceTitle: String,
    val sourceUrl: String,
    val sourceRevision: String,
)
