# Offline support transcripts and Chinese translations

The Android repositories read the optional `support_transcripts` table. Engage
keys use the sorted exact character entry IDs joined with U+001F; the Fortune's
Weave Wiki stores its exact existing `support_pairs.pair_id` in `pair_key`.
`support_transcript_translations` adds machine-translation provenance without
changing older read-only pack compatibility.

## Original sources

- Engage base: `fetch_engage_supports_zh.py` pins FE17-DOC revision
  `99677e4cad22b636bee4af5a3052003bed17c443`. The snapshot has 208 source pairs,
  659 rank conversations and 15,017 spoken lines in original Simplified Chinese.
  Female Alear overrides are applied to the corresponding exact female ID.
- Engage DLC: `fetch_serenes_dlc_supports.py` checks every cached page hash in
  `engage-dlc-supports-manifest.json`; the 23 pages contain 74 rank conversations
  and 1,879 original English utterances. The shared Alear scripts map to both
  exact Alear IDs. This expands runtime counts without inventing another source
  conversation.
- Fortune's Weave: `fetch_fortunes_weave_supports.py` pins Unburger revision
  `994d45603c056ca8a9a883827f51092382e87f3c`. Only `text.jp` and
  `text.official_en` are acquired; `real_en` rewrites are excluded. The 239 banks
  resolve to 238 pairs and 506 actual rank conversations per original language.
  Choices and branch tags remain part of the source records.

`prepare_support_transcripts.py` resolves bank abbreviations through a unique
cross-bank constraint solution, then uses exact pinned Japanese person IDs and
Buddy Chinese names to join the existing Wiki roster. NPC/cameo voices do not
become the principal pair. Missing or ambiguous identity evidence fails
preparation.

## Chinese translation source

Original Simplified Chinese remains `zh-CN`. Additional translations are
separate `zh-Hans` rows labelled `中文译文`; original English/Japanese rows stay
available. Translated lines retain the exact original text, stable source line
ID, source-text SHA-256 and translated-text SHA-256. Pair, rank, version, choice,
branch and ordering metadata are preserved.

The final acquisition provider is local Tencent HY-MT1.5-1.8B Q8_0, pinned at
`265b2e615a7dc9b06c435dc878829ad99a512ba2`; model SHA-256:
`6789b06d0902f2f5312c0e1703d56ccbddfcfb6c653d22519b7c720f7db9a98e`.
The local runtime is llama.cpp `b12858`. Its provenance and downloaded file
hashes live under ignored `data/translation-tools/`. No model, server or network
access is needed to build or read the prepared app databases.

`translate_support_dialogues.py` uses original-rank context, protected verified
names/terms, temperature 0 and seed 42. Every multi-line response must preserve
the complete ordered marker set. An exact echoed format example and known
structural envelope tags can be removed; arbitrary unmarked prose is rejected.
An independently requested single-source fallback remains bound to that one
source line. Wrong names, empty bodies, untranslated English and mismatched
hashes do not become published rows.

The SQLite checkpoint binds source identity/text/context, source/target
language, provider revision and glossary digest. Successful batches commit
independently. Failed rows are reported in the adjacent `.failed.json`; an
incomplete corpus does not publish a Chinese extract.

`support_translation_terms.json` records exact terminology evidence. Explicit
provisional transliterations are identified as such. The separate
`support_translation_corrections.json` contains source-line IDs, source hashes,
Chinese corrections and AI source-comparison rationales. Those corrections are
applied deterministically after source validation and are included in the final
corpus digest. They do not turn machine translations into official game text.

## Prepared files and generation

Fortune's Weave's final record source is:

```text
data/games/fortunes-weave/sources/extracts/support-transcripts-prepared-zh.json
```

Pass it to the normalizer using `--chinese`. The normalizer first rebuilds the
original projection and checks its exact digest, identities and original
language rows against the translation input. The semantic Wiki builder then
validates each translated line against its original bank/group/key and text.

Engage's supplement is:

```text
data/games/engage/sources/extracts/engage-dlc-supports-zh.json
```

`attach_engage_support_transcripts` reads it during normal game-pack generation
and validates the exact page/rank/utterance identity and source hashes. A full
Chinese pack requires this file. Each prepared Chinese file has a same-stem
`.glossary.json` audit sidecar.

Both Android generation tasks track these prepared inputs. Runtime databases
and their SHA sidecars must be regenerated after an input change; do not edit
installed SQLite files or substitute a translation language label for a body.

## Verification

The parser/cache/overlay tests run without downloading translation models:

```powershell
py -3 -m unittest tools.game-data.tests.test_support_transcripts tools.game-data.tests.test_translate_support_dialogues -v
py -3 -m unittest discover -s tools/tencent-sheet/tests -p test_content_database.py
```

Full-pack acceptance also verifies all source-line identities/hashes, complete
Chinese coverage, translation metadata foreign keys, default Chinese selection,
source-language switching, readable choice/branch labels and actual device
screenshots.
