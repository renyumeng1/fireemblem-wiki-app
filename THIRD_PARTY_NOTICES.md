# Third-Party Notices & Data Sources

This document lists the third-party repositories, community websites, models, and open-source libraries referenced or used by this personal non-commercial project. All copyrights, trademarks, game data, and artwork belong to their respective owners and contributors.

## Game Data & Algorithm References

### Fire Emblem: Fortune's Weave (《火焰纹章：万缕千丝》)
- **Community Online Spreadsheet (《火焰之纹章 万紫千红》在线数据表)**: https://docs.qq.com/sheet/DV0N0VUZLSXRmUWFq?tab=lnafol — characters, classes, crests, skills, combat arts, magic, weapons, accessories, items, paralogues, side quests, mounts, battalions, drinks, gifts, meals, timeline, and challenge book data.
- **fireemblem.top**: https://fireemblem.top/ (`/api/world-map`, `/topics/endings`, `/database/planting`, `/archive/supports`, `/archive/mechanics`, `/topics/growth-mechanics`, `/tools/growth-simulator`) — world map terrain/road network, endings, planting, supports, mechanics, and growth simulator references.
- **KeenGamer / RaiderKing**: https://www.keengamer.com/ & https://raiderking.com/ — Perfect Bird Time dialogue answers (as compiled and cross-checked in the community spreadsheet).
- **FE_Rigging_Buddy**: https://github.com/kskdmcph58-lgtm/FE_Rigging_Buddy (referenced revision `016f048b5c636035ac0b56b0c4b9d89a742fba4a`) — RNG seed recovery, growth forecast rule baseline, and character portrait index. Exact referenced files and SHA-256 digests are recorded in `core-domain/src/main/resources/buddy/sources-v1.json`.
- **Fire-Emblem-Fortune-Weave-Unburger**: https://github.com/rsc-pl/Fire-Emblem-Fortune-Weave-Unburger (revision `994d45603c056ca8a9a883827f51092382e87f3c`) — original Japanese and official English support-dialogue source banks plus dining/gift reaction banks (`translations/other/system-voice/Meal.json`, `translations/other/gift-reaction/GiftReaction.json`). Original-text acquisition reads `text.jp` and `text.official_en`; fan rewrite fields are excluded. Choice prompts and branch metadata are retained. Game text remains the property of its rights holders.
- **Chinese support & reaction-quote translations**: The `中文译文` conversations and 866 Fortune's Weave meal/gift reaction quotes are machine translations of the verified original English using Tencent's [HY-MT1.5-1.8B](https://huggingface.co/tencent/HY-MT1.5-1.8B-GGUF), pinned Q8_0 revision `265b2e615a7dc9b06c435dc878829ad99a512ba2`. Verified names and terms are preserved with a source-backed glossary; individual reviewed corrections bind to exact source-line IDs and source-text hashes. These translations are labelled separately from official game localization and retain their original text and provenance. The model is a development tool and is not bundled in the app.

### Fire Emblem: Three Houses (《火焰纹章：风花雪月》)
- **Fire Emblem Wiki**: https://fireemblemwiki.org/ (GNU Free Documentation License 1.3 unless page-specific notices state otherwise) — structured tables for characters, classes, skills, combat arts, magic, weapons, items, crests, battalions, chapters, supports, gifts, dining hall, tea party, and monastery activities.
- **Fire Emblem Wiki (Fandom)**: https://fireemblem.fandom.com/ — selected character portraits and icons.
- **Serenes Forest**: https://serenesforest.net/three-houses/ — cross-check reference for class growth rates and battalions.
- **Fedatamine**: https://houses.fedatamine.com/zh-cn/ — Simplified Chinese support dialogue, classroom lecture Q&A, advice box Q&A, lost items, tea party topics/final comments, and 507 dining hall / gift / lost-item reaction quotes.
- **Samurai Gamers**: https://samurai-gamers.com/fire-emblem-three-houses/ — 4th-round Tea Party valid reaction answers across all base and DLC characters (including Constance indoor/outdoor variants).
- **Moegirlpedia (萌娘百科)**: https://zh.moegirl.org.cn/火焰之纹章_风花雪月 (CC BY-NC-SA 4.0) — Simplified Chinese terminology reference.
- **Fire Emblem Wiki non-playable portraits & gift sprite**: https://fireemblemwiki.org/wiki/File:Is_fe16_gift.png (`Is_fe16_gift.png`, SHA-256 `9219accf3254a36eeaa5749797405da23376e4d9e38d25c9b701a2c6a5f4019c`, shared gift-category inventory sprite) plus pinned non-playable speaker portraits (URLs, SHA-1/SHA-256 hashes and dimensions recorded in `data/games/three-houses/sources/extracts/non-playable-portraits.json`). Bundled for personal use only.

### Fire Emblem Engage (《火焰纹章：Engage（结合）》)
- **Community Online Spreadsheet (《火焰之纹章 ENGAGE结合》在线数据表)** — structured character, class base/growth/cap, emblem, bond ring, skill, equipment, Somniel activity, and achievement data.
- **Fire Emblem Wiki**: https://fireemblemwiki.org/wiki/List_of_chapters_in_Fire_Emblem_Engage (GNU FDL 1.3) — chapter index tables, selected icons, and pinned DLC character portraits (`FEE_Rafal_portrait.png`, `FEE_Nel_portrait.png`, provenance recorded in `data/games/engage/sources/extracts/native-portrait-art.json`).
- **Fire Emblem Wiki original Engage skill sprites**: https://fireemblemwiki.org/w/index.php?title=List_of_skills_in_Fire_Emblem_Engage&oldid=792930 — 70 original personal/class skill images bound to exact skill entry IDs in `tools/game-data/engage-character-skill-icons.json`. Base-game Chinese/English names are cross-checked through the same `MSID` key in FE17-DOC revision `99677e4cad22b636bee4af5a3052003bed17c443`; DLC identities are checked against the pinned Wiki skill/owner row. Original-file URLs, hashes, dimensions and timestamps are retained in `data/games/engage/sources/extracts/native-skill-art.json`. Game artwork remains the property of its rights holders.
- **FE17-DOC**: https://github.com/laqieer/FE17-DOC (revision `99677e4cad22b636bee4af5a3052003bed17c443`) — extracted Simplified Chinese original-game support conversations for 208 pairs and 383 dining / cooking / gift reaction quotes, including source-language pair/rank text and source file hashes. This pinned snapshot does not include Fell Xenologue conversations.
- **Serenes Forest Engage support scripts**: https://serenesforest.net/engage/script/support-conversations/ — original English script pages for 23 Fell Xenologue support pairs (74 rank conversations, 1,879 utterances). Individual cached-page hashes are recorded in `data/games/engage/sources/extracts/engage-dlc-supports-manifest.json`.
- **Chinese DLC support translations**: The `中文译文` supplement translates those Serenes Forest English transcripts with the same pinned Tencent HY-MT model and hash-bound glossary/correction process described above. Existing FE17-DOC Simplified Chinese dialogue remains original game text; the translated DLC rows are explicitly identified as machine translations.
- **TriangleAttack Engage gift sprite**: https://fe17.triangleattack.com/items/pretty_pebble — original shared native inventory gift sprite (`gift.webp`, SHA-256 `3716b886807b9bc5d128ac71ac3b183438e9700ff51b6d65e9e889ead0f0b675`). Bundled for personal use; the game uses this shared gift-category sprite rather than a distinct portrait for every gift.

## On-Device OCR Models

- **RapidOCR / PaddleOCR PP-OCRv4 (Chinese Mobile ONNX)**: Downloaded on demand by the user at runtime (not bundled inside the APK) with SHA-256 verification from:
  - https://www.modelscope.cn/models/RapidAI/RapidOCR
  - https://huggingface.co/RapidAI/RapidOCR
  - https://hf-mirror.com/RapidAI/RapidOCR

## Open-Source Libraries & Frameworks

- **Jetpack Compose & AndroidX Material 3** (Apache 2.0)
- **AndroidX WorkManager** (Apache 2.0)
- **ONNX Runtime Android** — https://github.com/microsoft/onnxruntime (MIT)
- **OkHttp** — https://github.com/square/okhttp (Apache 2.0)
- **Anthropic Java SDK** — https://github.com/anthropics/anthropic-sdk-java (MIT)
- **Kotlinx Serialization & Kotlinx Coroutines** (Apache 2.0)

## Takedown / Removal Notice

If you are a rights holder, site owner, or contributor and believe any referenced data, link, or build asset should be removed, please open an issue on this repository and it will be addressed promptly.
