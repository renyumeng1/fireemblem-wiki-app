package com.fireemblem.companion.content

data class GamePackCategory(
    val id: String,
    val title: String,
    val description: String,
    val position: Int,
    val coverageStatus: String,
    val sourceCount: Int,
    val recordCount: Int,
    val iconAsset: String? = null,
)

data class GamePackSourceInfo(
    val sourceId: String,
    val sourceType: String,
    val title: String,
    val url: String?,
    val language: String?,
    val rightsStatus: String,
    val notes: String,
)

data class GamePackCatalog(
    val gameId: String,
    val contentVersion: String,
    val categories: List<GamePackCategory>,
    val sources: List<GamePackSourceInfo>,
)

data class GamePackEntrySummary(
    val id: String,
    val categoryId: String,
    val title: String,
    val titleJa: String?,
    val titleEn: String?,
    val subtitle: String,
    val verificationStatus: String,
    val imageAsset: String?,
)

data class GamePackFilterOption(
    val value: String,
    val label: String,
    val count: Int,
)

data class GamePackPageRequest(
    val categoryId: String? = null,
    val query: String = "",
    val filterGroup: String? = null,
    val offset: Int = 0,
    val limit: Int = PAGE_SIZE,
) {
    init {
        require(offset >= 0) { "Page offset must not be negative" }
        require(limit in 1..MAX_PAGE_SIZE) { "Page size invalid" }
    }

    companion object {
        const val PAGE_SIZE = 40
        const val MAX_PAGE_SIZE = 100
    }
}

data class GamePackPage(
    val entries: List<GamePackEntrySummary>,
    val totalMatches: Int,
    val offset: Int,
    val limit: Int,
) {
    val hasPrevious: Boolean get() = offset > 0
    val hasNext: Boolean get() = offset + entries.size < totalMatches
}

data class GamePackDetailField(
    val label: String,
    val value: String,
)

data class GamePackDetailSection(
    val title: String,
    val fields: List<GamePackDetailField>,
)

data class GamePackRelation(
    val targetId: String,
    val targetTitle: String,
    val targetCategoryId: String,
    val relationType: String,
    val evidence: String,
    val verificationStatus: String,
    val targetImageAsset: String? = null,
)

data class GamePackCitation(
    val sourceTitle: String,
    val url: String?,
    val locator: String,
    val rightsStatus: String,
)

data class GamePackImage(
    val assetPath: String,
    val roleLabel: String,
)

enum class SkillProficiency(val label: String) {
    STRENGTH("擅长"),
    WEAKNESS("弱项"),
    BUDDING("才能绽放"),
    NEUTRAL(""),
}

data class SkillMatrixItem(
    val name: String,
    val requirement: String,
    val targetEntryId: String? = null,
    val isUniversal: Boolean = false,
    val kind: String = "",
    val imageAsset: String? = null,
    val range: String? = null,
    val itemTag: String? = null,
    val rankTag: String? = null,
)

data class SkillMatrixTrack(
    val trackKey: String,
    val trackLabel: String,
    val initialRank: String = "—",
    val proficiency: SkillProficiency = SkillProficiency.NEUTRAL,
    val buddingSkillName: String? = null,
    val items: List<SkillMatrixItem> = emptyList(),
)

data class GamePackLinkedItem(
    val name: String,
    val targetEntryId: String? = null,
    val imageAsset: String? = null,
)

data class GamePackSocialPartner(
    val name: String,
    val targetEntryId: String?,
    val imageAsset: String? = null,
    val note: String = "",
    val supportEntryId: String? = null,
    val dialogueRanks: List<String> = emptyList(),
)

data class GamePackPreferenceItem(
    val name: String,
    val targetEntryId: String? = null,
    val liked: Boolean = true,
    val imageAsset: String? = null,
    val artworkId: String? = null,
)

data class GamePackCharacterWikiData(
    val affiliation: String? = null,
    val startingClass: String? = null,
    val crest: String? = null,
    val personalSkillName: String? = null,
    val personalSkillDescription: String? = null,
    val personalSkillEntryId: String? = null,
    val personalSkillIconAsset: String? = null,
    val startingWeapons: List<String> = emptyList(),
    val startingWeaponItems: List<GamePackLinkedItem> = emptyList(),
    val joinCondition: String? = null,
    val routeAvailability: String? = null,
    val supportBonusNote: String? = null,
    val skillTracks: List<SkillMatrixTrack> = emptyList(),
    val supportPartners: List<GamePackSocialPartner> = emptyList(),
    val likedGifts: List<GamePackPreferenceItem> = emptyList(),
    val dislikedGifts: List<GamePackPreferenceItem> = emptyList(),
    val likedMeals: List<GamePackPreferenceItem> = emptyList(),
    val dislikedMeals: List<GamePackPreferenceItem> = emptyList(),
    val lectureQuestions: List<GamePackLectureQuestion> = emptyList(),
    val teaParty: GamePackTeaPartyGuide? = null,
    val adviceQuestions: List<GamePackAdviceQuestion> = emptyList(),
    val lostItems: List<GamePackLostItem> = emptyList(),
)

data class GamePackLectureReaction(
    val actor: String,
    val sentiment: String,
    val sentimentZh: String,
)

data class GamePackLectureOption(
    val text: String,
    val recommended: Boolean,
    val askerLikes: Boolean,
    val reactions: List<GamePackLectureReaction> = emptyList(),
)

data class GamePackLectureQuestion(
    val part: String,
    val companions: List<String> = emptyList(),
    val question: String,
    val options: List<GamePackLectureOption> = emptyList(),
)

data class GamePackTeaFinalComment(
    val commentZh: String,
    val commentEn: String = "",
    val validAnswers: List<String>,
    val variant: String? = null,
)

data class GamePackTeaPartyGuide(
    val characterName: String? = null,
    val affiliation: String? = null,
    val isDlcOrPatch: Boolean = false,
    val favoriteTeas: List<String> = emptyList(),
    val interestedTopics: List<String> = emptyList(),
    val blushLikedTopics: List<String> = emptyList(),
    val blushDislikedTopics: List<String> = emptyList(),
    val finalComments: List<GamePackTeaFinalComment> = emptyList(),
)

data class GamePackAdviceOption(
    val text: String,
    val isBest: Boolean,
)

data class GamePackAdviceQuestion(
    val part: String,
    val question: String,
    val options: List<GamePackAdviceOption> = emptyList(),
)

data class GamePackLostItem(
    val name: String,
    val clue: String,
)

data class SupportDialogueLine(
    val speaker: String,
    val text: String,
    val kind: String = "speech",
    val branchTag: String? = null,
    val branchOption: String? = null,
    val branchPhase: String? = null,
    val originalText: String? = null,
    val sourceLineId: String? = null,
    val sourceTextSha256: String? = null,
    val translationSha256: String? = null,
    val speakerActorId: String? = null,
    val speakerVariant: String = "",
    val isGenericSpeaker: Boolean = false,
)

data class SupportRankConversation(
    val rank: String,
    val lines: List<SupportDialogueLine>,
    val variantLabel: String? = null,
    val sourceGroup: String? = null,
)

data class SupportDialogueTranscript(
    val languageTag: String,
    val languageLabel: String,
    val conversations: List<SupportRankConversation>,
    val sourceTitle: String,
    val sourceUrl: String,
    val sourceRevision: String,
    val sourceSha256: String = "",
    val translation: SupportTranslationInfo? = null,
)

data class SupportTranslationInfo(
    val providerName: String,
    val providerUrl: String,
    val providerRevision: String,
    val sourceLanguageTag: String,
    val sourceSha256: String,
    val cacheSha256: String,
)

data class GamePackEntryDetail(
    val summary: GamePackEntrySummary,
    val sections: List<GamePackDetailSection>,
    val relations: List<GamePackRelation>,
    val citations: List<GamePackCitation>,
    val isCommunityOpinion: Boolean = false,
    val images: List<GamePackImage> = emptyList(),
    val characterWiki: GamePackCharacterWikiData? = null,
    val supportConversations: List<SupportRankConversation> = emptyList(),
    val teaPartyGuide: GamePackTeaPartyGuide? = null,
    val emblemWiki: GamePackEmblemWikiData? = null,
    val bondRing: GamePackBondRingData? = null,
    val chapterGuide: GamePackChapterGuideData? = null,
    val mealGuide: GamePackMealData? = null,
    val engravingGuide: GamePackEngravingData? = null,
    val investmentGuide: GamePackInvestmentData? = null,
    val proficiencyGuide: GamePackProficiencyData? = null,
    val socialMatrix: GamePackSocialMatrixData? = null,
    val dlcLoadout: GamePackDlcLoadoutData? = null,
)

data class GamePackStyleBonus(
    val style: String,
    val effect: String,
)

data class GamePackEmblemAbility(
    val level: String,
    val kind: String = "",
    val name: String,
    val description: String,
    val sp: String? = null,
    val weaponEntryId: String? = null,
    val styleBonuses: List<GamePackStyleBonus> = emptyList(),
)

data class GamePackEmblemMilestone(
    val level: String,
    val kind: String,
    val name: String,
    val description: String,
)

data class GamePackEmblemEngravingSummary(
    val entryId: String,
    val name: String,
    val might: String,
    val hit: String,
    val crit: String,
    val avoid: String,
    val dodge: String,
    val weight: String,
)

data class GamePackEmblemParalogueLink(
    val entryId: String,
    val title: String,
    val code: String,
    val location: String,
)

data class GamePackEmblemRingLink(
    val entryId: String,
    val name: String,
    val skillName: String,
    val skillEffect: String,
    val imageAsset: String? = null,
)

data class GamePackEmblemWikiData(
    val name: String,
    val isDlc: Boolean = false,
    val originGame: String = "",
    val joinChapter: String = "",
    val joinCondition: String = "",
    val voiceActor: String = "",
    val bio: String = "",
    val maxBondStats: List<Pair<String, String>> = emptyList(),
    val engageAttack: GamePackEmblemAbility? = null,
    val engageSkills: List<GamePackEmblemAbility> = emptyList(),
    val engageWeapons: List<GamePackEmblemAbility> = emptyList(),
    val syncSkills: List<GamePackEmblemAbility> = emptyList(),
    val inheritedSkills: List<GamePackEmblemAbility> = emptyList(),
    val bondMilestones: List<GamePackEmblemMilestone> = emptyList(),
    val engraving: GamePackEmblemEngravingSummary? = null,
    val paralogue: GamePackEmblemParalogueLink? = null,
    val sRankRings: List<GamePackEmblemRingLink> = emptyList(),
)

data class GamePackBondRingRankVariant(
    val rank: String,
    val entryId: String,
    val statBonuses: List<Pair<String, String>> = emptyList(),
    val skillName: String? = null,
    val skillEffect: String? = null,
)

data class GamePackBondRingData(
    val name: String,
    val emblemName: String,
    val emblemEntryId: String? = null,
    val emblemImageAsset: String? = null,
    val rank: String,
    val statBonuses: List<Pair<String, String>> = emptyList(),
    val skillName: String? = null,
    val skillEffect: String? = null,
    val synthesisTip: String = "",
    val variants: List<GamePackBondRingRankVariant> = emptyList(),
)

data class GamePackChapterRewardItem(
    val source: String,
    val detail: String,
)

data class GamePackDlcGuestUnit(
    val name: String,
    val className: String,
    val personalSkill: String,
    val personalSkillDesc: String,
    val specialWeapons: List<Pair<String, String>> = emptyList(),
)

data class GamePackChapterGuideData(
    val kind: String,
    val group: String = "",
    val code: String = "",
    val location: String = "",
    val unlockCondition: String = "",
    val objective: String = "",
    val defeatCondition: String = "",
    val recommendedLevel: String = "",
    val relatedName: String = "",
    val relatedEntryId: String? = null,
    val relatedImageAsset: String? = null,
    val keyReward: String = "",
    val bosses: String = "",
    val newUnits: String = "",
    val newEmblems: String = "",
    val recoveredBracelets: List<String> = emptyList(),
    val guestUnits: List<GamePackDlcGuestUnit> = emptyList(),
    val rewards: List<GamePackChapterRewardItem> = emptyList(),
)

data class GamePackMealPrefixEffect(
    val grade: String,
    val prefix: String,
    val allEffect: String? = null,
    val conditionEffect: String? = null,
    val entryId: String? = null,
)

data class GamePackMealChefLink(
    val name: String,
    val entryId: String,
    val imageAsset: String? = null,
)

data class GamePackMealData(
    val mode: String,
    val name: String = "",
    val characterEntryId: String? = null,
    val characterImageAsset: String? = null,
    val veryGoodDish: String = "",
    val goodDish: String = "",
    val experiencedDishes: List<String> = emptyList(),
    val challengingDish: String = "",
    val prefixes: List<GamePackMealPrefixEffect> = emptyList(),
    val likedDishes: List<String> = emptyList(),
    val dislikedDishes: List<String> = emptyList(),
    val grade: String = "",
    val prefix: String = "",
    val allEffect: String? = null,
    val conditionEffect: String? = null,
    val chefs: List<GamePackMealChefLink> = emptyList(),
)

data class GamePackEngravingData(
    val name: String,
    val emblemName: String,
    val emblemEntryId: String? = null,
    val emblemImageAsset: String? = null,
    val might: String = "0",
    val hit: String = "0",
    val crit: String = "0",
    val avoid: String = "0",
    val dodge: String = "0",
    val weight: String = "0",
)

data class GamePackInvestmentTier(
    val level: String,
    val cost: String,
    val totalCost: String,
    val rewards: String? = null,
    val exploration: String? = null,
    val encounters: String? = null,
)

data class GamePackInvestmentData(
    val nation: String,
    val overview: String = "",
    val maxTotalGold: String = "",
    val tiers: List<GamePackInvestmentTier> = emptyList(),
)

data class GamePackProficiencyMentor(
    val emblemName: String,
    val emblemEntryId: String? = null,
    val emblemImageAsset: String? = null,
    val bondLevel: String,
    val chapters: String,
)

data class GamePackProficiencyData(
    val title: String,
    val iconAsset: String? = null,
    val mentors: List<GamePackProficiencyMentor> = emptyList(),
)

data class GamePackSocialMatrixData(
    val kind: String,
    val characterName: String,
    val characterEntryId: String? = null,
    val likedItems: List<String> = emptyList(),
    val dislikedItems: List<String> = emptyList(),
    val supportTiers: List<Pair<String, String>> = emptyList(),
    val partners: List<GamePackSocialPartner> = emptyList(),
)

data class GamePackDlcLoadoutData(
    val characterName: String,
    val characterEntryId: String? = null,
    val characterImageAsset: String? = null,
    val joinChapter: String = "",
    val className: String = "",
    val weaponRanks: String = "",
    val personalSkill: String = "",
    val classSkill: String = "",
    val items: List<String> = emptyList(),
    val stats: List<Pair<String, String>> = emptyList(),
    val detailNote: String = "",
)

interface GamePackRepository : AutoCloseable {
    val catalog: GamePackCatalog
    val statBenchmarks: GameStatBenchmarks
    fun filterOptions(categoryId: String): List<GamePackFilterOption> = emptyList()
    fun page(request: GamePackPageRequest): GamePackPage
    fun entry(id: String): GamePackEntryDetail?
    fun highlightEntries(categoryId: String, limit: Int = 8): List<GamePackEntrySummary>
    fun suggest(query: String, categoryId: String? = null, limit: Int = 8): List<FuzzySuggestion> = emptyList()
    fun supportTiersForCharacter(characterName: String, characterEntryId: String? = null): List<Pair<String, String>> = emptyList()
    fun supportDialogueForCharacters(firstCharacterEntryId: String, secondCharacterEntryId: String): List<SupportDialogueTranscript> = emptyList()
    fun resolveActors(refs: Collection<ActorRef>): Map<String, ActorPresentation> = emptyMap()
    fun reactionQuotesForCharacter(characterId: String): List<CharacterReactionQuote> = emptyList()
    fun reactionQuotesForPair(firstCharacterId: String, secondCharacterId: String): List<CharacterReactionQuote> = emptyList()
}
