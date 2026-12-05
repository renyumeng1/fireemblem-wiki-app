from __future__ import annotations

import argparse
from contextlib import closing
import hashlib
import json
import math
import os
from pathlib import Path
import re
import sqlite3
import tempfile
import unicodedata


APPLICATION_ID = 0x46454D50
SCHEMA_VERSION = 2

_ITEM_CATS = ("items", "weapons", "accessories", "mounts", "gifts", "drinks")
_LEGION_CATS = ("battalions",)
_QUEST_CATS = ("side-quests", "paralogues", "challenge-book")


def _norm_title(text: str | None) -> str:
    return re.sub(r"\s+", " ", unicodedata.normalize("NFC", text or "")).strip()


def _load_wiki_index(wiki_db: Path | None) -> tuple[dict[tuple[str, str], list[tuple[str, str | None]]], str | None]:
    if wiki_db is None or not wiki_db.is_file():
        return {}, None
    by_cat_title: dict[tuple[str, str], list[tuple[str, str | None]]] = {}
    version: str | None = None
    with closing(sqlite3.connect(f"{wiki_db.resolve().as_uri()}?mode=ro", uri=True)) as wcon:
        row = wcon.execute(
            "SELECT value FROM content_metadata WHERE key='content_version'"
        ).fetchone()
        if row:
            version = str(row[0])
        for entry_id, category_id, title, image_asset in wcon.execute(
            "SELECT id, category_id, title, image_asset FROM wiki_entries"
        ):
            key = (category_id, _norm_title(title))
            by_cat_title.setdefault(key, []).append((entry_id, image_asset))
    return by_cat_title, version


def _match_wiki(
    by_cat_title: dict[tuple[str, str], list[tuple[str, str | None]]],
    title: str | None,
    categories: tuple[str, ...],
) -> tuple[str | None, str | None]:
    normalized = _norm_title(title)
    if not normalized or not by_cat_title:
        return None, None
    matches: list[tuple[str, str | None]] = []
    for cat in categories:
        matches.extend(by_cat_title.get((cat, normalized), []))
    if len(matches) == 1:
        return matches[0]
    return None, None


def _safe_bundle_file(bundle: Path, rel_name: str) -> Path:
    rel = Path(rel_name)
    bundle_root = bundle.resolve()
    resolved = (bundle / rel).resolve()
    if (
        not rel_name
        or rel.is_absolute()
        or ".." in rel.parts
        or not resolved.is_relative_to(bundle_root)
        or not resolved.is_file()
    ):
        raise ValueError(f"地图来源文件校验失败：{rel_name}")
    return resolved


def _read_optional_json(bundle: Path, name: str) -> dict | None:
    target = bundle / name
    if not target.is_file():
        return None
    return json.loads(target.read_text(encoding="utf8"))


def _clean_item_name(raw: str) -> str:
    text = unicodedata.normalize("NFKC", raw or "").strip()
    text = re.sub(r"[（(][^）)]*[）)]", "", text)
    text = re.sub(r"\s*[×xX]\s*\d+\s*$", "", text)
    text = re.sub(r"^[・·•]\s*", "", text)
    return text.strip()


def build_map_database(source: Path, output: Path, wiki_db: Path | None = None) -> dict:
    if output.resolve().is_relative_to(source.resolve()):
        raise ValueError("地图数据库不能写入来源目录")
    bundle = source / "downloaded-bundle"
    manifest = json.loads((bundle / "manifest.json").read_text(encoding="utf8"))
    for asset in manifest["assets"]:
        name = asset["file"]
        resolved = _safe_bundle_file(bundle, name)
        if hashlib.sha256(resolved.read_bytes()).hexdigest() != asset["sha256"]:
            raise ValueError(f"地图来源文件校验失败：{name}")

    payload = (source / "live-world-map.json").read_bytes()
    evidence = json.loads((source / "live-world-map.source.json").read_text(encoding="utf8"))
    if hashlib.sha256(payload).hexdigest() != evidence["sha256"]:
        raise ValueError("地图点位来源校验失败")
    data = json.loads(payload)
    img_meta = data["img"]
    width, height = img_meta["W"], img_meta["H"]
    rect = img_meta.get("rect", [0.0, 0.0, float(width), float(height)])
    if (
        not isinstance(width, (int, float))
        or not isinstance(height, (int, float))
        or not math.isfinite(width)
        or not math.isfinite(height)
        or width <= 0
        or height <= 0
        or len(data["maps"]) != 5
        or len(rect) != 4
    ):
        raise ValueError("地图尺寸或篇章数量不正确")
    chapter_slugs = [chapter.get("slug") for chapter in data["maps"]]
    if len(set(chapter_slugs)) != 5 or set(chapter_slugs) != set(manifest["chapterSlugs"]):
        raise ValueError("地图篇章与路网清单不一致")

    # Prefer cloud terrain when present in bundle (aligned identically to watermarked terrain).
    cloud_terrain = bundle / "world-terrain-clouds-20261030.webp"
    legacy_terrain = bundle / "world-terrain-watermarked-4608-20261029.webp"
    terrain_file = cloud_terrain if cloud_terrain.is_file() else legacy_terrain
    if not terrain_file.is_file():
        raise ValueError("地图底图文件缺失")
    terrain_sha256 = hashlib.sha256(terrain_file.read_bytes()).hexdigest()

    supplements = _read_optional_json(bundle, "point-supplements.json") or {"places": {}, "pins": {}}
    rules = _read_optional_json(bundle, "map-rules.json") or {"pins": {}, "places": {}, "quests": [], "milestones": []}
    activities = _read_optional_json(bundle, "map-activities.json") or {}
    story_openings = _read_optional_json(bundle, "story-openings.json") or {"events": []}
    wiki_index, wiki_version = _load_wiki_index(wiki_db)

    if output.exists():
        with closing(sqlite3.connect(f"{output.resolve().as_uri()}?mode=ro", uri=True)) as previous:
            if previous.execute("PRAGMA application_id").fetchone()[0] != APPLICATION_ID:
                raise ValueError("拒绝替换非地图数据库")
    output.parent.mkdir(parents=True, exist_ok=True)
    handle, name = tempfile.mkstemp(prefix=".map-", suffix=".db", dir=output.parent)
    os.close(handle)
    temporary = Path(name)
    gaps: list[str] = []
    unmatched_materials: list[str] = []
    try:
        with closing(sqlite3.connect(temporary)) as database:
            database.execute("PRAGMA foreign_keys=ON")
            database.executescript("""
CREATE TABLE metadata(key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE chapters(
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    native_id TEXT NOT NULL,
    start_node INTEGER NOT NULL,
    start_name TEXT NOT NULL,
    cell_px REAL NOT NULL,
    cells_per_turn REAL NOT NULL,
    hours_per_turn REAL NOT NULL
);
CREATE TABLE point_types(
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    color TEXT NOT NULL,
    icon TEXT NOT NULL DEFAULT '',
    group_title TEXT NOT NULL DEFAULT '',
    sort_order INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE nodes(
    chapter TEXT NOT NULL REFERENCES chapters(id),
    id INTEGER NOT NULL,
    x REAL NOT NULL,
    y REAL NOT NULL,
    PRIMARY KEY(chapter, id)
);
CREATE TABLE road_shapes(
    chapter TEXT NOT NULL REFERENCES chapters(id),
    id INTEGER NOT NULL,
    kind TEXT NOT NULL,
    path_d TEXT NOT NULL,
    required_fame INTEGER NOT NULL,
    linked INTEGER NOT NULL,
    visible INTEGER NOT NULL,
    display_direction INTEGER NOT NULL,
    review_status TEXT NOT NULL,
    review_note TEXT NOT NULL,
    boundary_places_json TEXT NOT NULL,
    discovery_any_json TEXT NOT NULL,
    PRIMARY KEY(chapter, id)
);
CREATE TABLE road_circles(
    chapter TEXT NOT NULL REFERENCES chapters(id),
    node_id INTEGER NOT NULL,
    x REAL NOT NULL,
    y REAL NOT NULL,
    r REAL NOT NULL,
    PRIMARY KEY(chapter, node_id)
);
CREATE TABLE edges(
    chapter TEXT NOT NULL REFERENCES chapters(id),
    id INTEGER NOT NULL,
    start_node INTEGER NOT NULL,
    end_node INTEGER NOT NULL,
    distance REAL NOT NULL CHECK(distance>=0),
    need INTEGER NOT NULL,
    directed INTEGER NOT NULL,
    shape_id INTEGER NOT NULL DEFAULT -1,
    PRIMARY KEY(chapter, id),
    FOREIGN KEY(chapter, start_node) REFERENCES nodes(chapter, id),
    FOREIGN KEY(chapter, end_node) REFERENCES nodes(chapter, id)
);
CREATE TABLE edge_discoveries(
    chapter TEXT NOT NULL,
    edge_id INTEGER NOT NULL,
    place TEXT NOT NULL,
    FOREIGN KEY(chapter, edge_id) REFERENCES edges(chapter, id)
);
CREATE TABLE points(
    id TEXT PRIMARY KEY,
    chapter TEXT NOT NULL REFERENCES chapters(id),
    title TEXT NOT NULL,
    native_name TEXT NOT NULL,
    place_key TEXT NOT NULL,
    type TEXT NOT NULL REFERENCES point_types(id),
    description TEXT NOT NULL,
    supplement_description TEXT NOT NULL,
    quests TEXT NOT NULL,
    x REAL NOT NULL,
    y REAL NOT NULL,
    node INTEGER,
    fame_need INTEGER,
    field_id TEXT NOT NULL DEFAULT '',
    has_city_map INTEGER NOT NULL DEFAULT 0,
    chest_items_json TEXT NOT NULL DEFAULT '[]',
    chest_count INTEGER,
    chest_note TEXT NOT NULL DEFAULT '',
    FOREIGN KEY(chapter, node) REFERENCES nodes(chapter, id)
);
CREATE INDEX points_chapter ON points(chapter, type, title);
CREATE INDEX points_place_key ON points(place_key);
CREATE TABLE materials(
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    category TEXT NOT NULL,
    effect TEXT NOT NULL,
    wiki_entry_id TEXT,
    wiki_image_asset TEXT
);
CREATE TABLE point_materials(
    point_id TEXT NOT NULL REFERENCES points(id),
    material_id TEXT NOT NULL REFERENCES materials(id),
    PRIMARY KEY(point_id, material_id)
);
CREATE TABLE place_exploration_items(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    place_key TEXT NOT NULL,
    group_id TEXT NOT NULL,
    item_id TEXT NOT NULL,
    item_name TEXT NOT NULL,
    weight INTEGER NOT NULL,
    is_rare INTEGER NOT NULL,
    is_first INTEGER NOT NULL,
    conditions_json TEXT NOT NULL,
    material_id TEXT,
    wiki_entry_id TEXT,
    wiki_image_asset TEXT
);
CREATE INDEX idx_place_exploration ON place_exploration_items(place_key);
CREATE TABLE place_facilities(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    place_key TEXT NOT NULL,
    kind TEXT NOT NULL,
    title TEXT NOT NULL,
    rows_json TEXT NOT NULL,
    note TEXT NOT NULL
);
CREATE INDEX idx_place_facilities ON place_facilities(place_key, kind);
CREATE TABLE place_dungeons(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    place_key TEXT NOT NULL,
    dungeon_config TEXT NOT NULL,
    pool_index INTEGER NOT NULL,
    item_id TEXT NOT NULL,
    item_name TEXT NOT NULL,
    count INTEGER NOT NULL,
    weight INTEGER NOT NULL,
    conditions_json TEXT NOT NULL,
    wiki_entry_id TEXT,
    wiki_image_asset TEXT
);
CREATE INDEX idx_place_dungeons ON place_dungeons(place_key);
CREATE TABLE place_chests(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    place_key TEXT NOT NULL,
    chest_id TEXT NOT NULL,
    items_json TEXT NOT NULL,
    item_ids_json TEXT NOT NULL,
    conditions_json TEXT NOT NULL
);
CREATE INDEX idx_place_chests ON place_chests(place_key);
CREATE TABLE place_recruitment(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    place_key TEXT NOT NULL,
    stage INTEGER NOT NULL,
    legion_id TEXT NOT NULL,
    legion_name TEXT NOT NULL,
    grade TEXT NOT NULL,
    suppressed_by_json TEXT NOT NULL,
    wiki_entry_id TEXT
);
CREATE INDEX idx_place_recruitment ON place_recruitment(place_key, stage);
CREATE TABLE place_forces(
    id TEXT NOT NULL,
    scope TEXT NOT NULL,
    name TEXT NOT NULL,
    quest_id TEXT,
    start_place TEXT NOT NULL,
    path_json TEXT NOT NULL,
    morning_json TEXT NOT NULL,
    night_json TEXT NOT NULL,
    PRIMARY KEY(id, start_place)
);
CREATE TABLE place_commands(
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    title_zh TEXT NOT NULL,
    character_id TEXT NOT NULL,
    turns INTEGER NOT NULL,
    types_json TEXT NOT NULL,
    fame_json TEXT NOT NULL,
    quantities_json TEXT NOT NULL,
    salvation_quantity INTEGER NOT NULL
);
CREATE TABLE place_rules(
    place_key TEXT PRIMARY KEY,
    display_name TEXT NOT NULL,
    kai_quest TEXT,
    kai_forbidden INTEGER NOT NULL,
    forbidden INTEGER NOT NULL,
    flags_json TEXT NOT NULL,
    gate_flags_json TEXT NOT NULL,
    gate_flag_groups_json TEXT NOT NULL,
    force_flag TEXT
);
CREATE TABLE place_unlocks(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    place_key TEXT NOT NULL,
    from_place TEXT NOT NULL,
    display_name TEXT NOT NULL,
    kind TEXT NOT NULL
);
CREATE INDEX idx_place_unlocks ON place_unlocks(place_key);
CREATE TABLE quests(
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT NOT NULL,
    goal TEXT NOT NULL,
    chapter TEXT,
    route_value INTEGER NOT NULL,
    excluded_routes_json TEXT NOT NULL,
    start_part INTEGER NOT NULL,
    end_part INTEGER NOT NULL,
    start_chapter INTEGER NOT NULL,
    end_chapter INTEGER NOT NULL,
    places_json TEXT NOT NULL,
    fame INTEGER NOT NULL,
    prerequisites_json TEXT NOT NULL,
    flags_json TEXT NOT NULL,
    items_json TEXT NOT NULL,
    choices_json TEXT NOT NULL,
    quantity INTEGER NOT NULL,
    rewards_json TEXT NOT NULL,
    gold INTEGER NOT NULL,
    renown INTEGER NOT NULL,
    wiki_entry_id TEXT
);
CREATE TABLE story_openings(
    id TEXT PRIMARY KEY,
    chapter TEXT,
    timeline TEXT NOT NULL,
    kind TEXT NOT NULL,
    places_json TEXT NOT NULL,
    names_json TEXT NOT NULL,
    is_range INTEGER NOT NULL,
    anchor_chapter INTEGER,
    condition_count INTEGER NOT NULL,
    section_flag_count INTEGER NOT NULL
);
CREATE TABLE stations(
    id TEXT PRIMARY KEY,
    from_place TEXT NOT NULL,
    to_place TEXT NOT NULL,
    via_json TEXT NOT NULL,
    fare INTEGER NOT NULL,
    cycle INTEGER NOT NULL,
    kai_forbidden INTEGER NOT NULL,
    flags_json TEXT NOT NULL,
    quest_id TEXT
);
CREATE TABLE city_points(
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name TEXT NOT NULL,
    locator TEXT NOT NULL,
    x REAL NOT NULL,
    y REAL NOT NULL,
    world_x REAL NOT NULL,
    world_y REAL NOT NULL,
    world_z REAL NOT NULL
);
CREATE TABLE wiki_link_index(
    wiki_entry_id TEXT NOT NULL,
    chapter TEXT NOT NULL,
    point_id TEXT NOT NULL,
    relation_kind TEXT NOT NULL,
    detail TEXT NOT NULL,
    PRIMARY KEY(wiki_entry_id, point_id, relation_kind)
);
CREATE INDEX idx_wiki_link_entry ON wiki_link_index(wiki_entry_id);
""")
            with database:
                type_to_group: dict[str, str] = {}
                for grp in data.get("groups", []):
                    grp_zh = grp.get("zh", "")
                    for t_id in grp.get("types", []):
                        type_to_group[t_id] = grp_zh

                for idx, item in enumerate(data["types"]):
                    raw_icon = item.get("icon", "")
                    icon_rel = ""
                    if raw_icon:
                        icon_name = Path(raw_icon).name
                        if (bundle / icon_name).is_file():
                            icon_rel = f"icons/{icon_name}"
                    database.execute(
                        "INSERT INTO point_types VALUES(?,?,?,?,?,?)",
                        (item["jp"], item["zh"], item["c"], icon_rel, type_to_group.get(item["jp"], "其他"), idx),
                    )

                fields_map: dict[str, str] = activities.get("fields", {})
                dungeon_links: dict[str, dict] = activities.get("dungeonLinks", {})
                dungeons_map: dict[str, dict] = activities.get("dungeons", {})
                chests_map: dict[str, list] = activities.get("chests", {})

                mat_by_title: dict[str, str] = {}
                for material in data["mats"]:
                    mat_id = material["jp"]
                    mat_zh = material["zh"]
                    mat_by_title[_norm_title(mat_zh)] = mat_id
                    mat_by_title[_norm_title(mat_id)] = mat_id
                    w_id, w_img = _match_wiki(wiki_index, mat_zh, _ITEM_CATS)
                    if wiki_index and w_id is None:
                        unmatched_materials.append(mat_zh)
                    database.execute(
                        "INSERT INTO materials VALUES(?,?,?,?,?,?)",
                        (mat_id, mat_zh, material.get("cat", ""), material.get("eff", ""), w_id, w_img),
                    )

                wiki_links_to_insert: dict[tuple[str, str, str], tuple[str, str, str, str, str]] = {}

                def record_wiki_link(w_id: str | None, ch: str, pid: str, kind: str, detail: str) -> None:
                    if w_id:
                        key = (w_id, pid, kind)
                        if key not in wiki_links_to_insert:
                            wiki_links_to_insert[key] = (w_id, ch, pid, kind, detail)

                points_by_place: dict[str, list[tuple[str, str]]] = {}

                for chapter in data["maps"]:
                    slug = chapter["slug"]
                    if slug not in manifest["chapterSlugs"]:
                        raise ValueError("不支持的地图篇章")
                    if chapter["file"] != "/wiki/world-map/world-terrain-watermarked-4608-20261029.webp":
                        raise ValueError("地图底图已变化，必须重新验证坐标")
                    route = json.loads((bundle / f"{slug}-native-routing.json").read_text(encoding="utf8"))
                    if route["chapter"] != slug or route["coordinateSpace"] != "image" or len(route["edges"]) != len(route["edgeRules"]):
                        raise ValueError("地图路网身份或规则数量不符")
                    if not route["nodes"] or route["start"] not in range(len(route["nodes"])):
                        raise ValueError("地图起点超出路网节点")
                    travel_values = (route["cellpx"], route["cellsPerTurn"], route["hoursPerTurn"])
                    if any(not isinstance(value, (int, float)) or not math.isfinite(value) or value <= 0 for value in travel_values):
                        raise ValueError("地图行程参数无效")

                    centers = (_read_optional_json(bundle, f"{slug}-native-centers.json") or {}).get("pins", {})
                    fame_access = (_read_optional_json(bundle, f"{slug}-fame-access.json") or {}) if slug != "salvation" else {}
                    fame_pins = fame_access.get("pins", {})
                    fame_jp = fame_access.get("japanese", {})

                    database.execute(
                        "INSERT INTO chapters VALUES(?,?,?,?,?,?,?,?)",
                        (
                            slug,
                            chapter["zh"],
                            chapter.get("id", slug),
                            route["start"],
                            route.get("startName", ""),
                            route["cellpx"],
                            route["cellsPerTurn"],
                            route["hoursPerTurn"],
                        ),
                    )
                    for index, (x, y) in enumerate(route["nodes"]):
                        if not math.isfinite(x) or not math.isfinite(y) or not 0 <= x <= width or not 0 <= y <= height:
                            raise ValueError("路网坐标超出底图")
                        database.execute("INSERT INTO nodes VALUES(?,?,?,?)", (slug, index, x, y))

                    shapes = route.get("shapes", [])
                    native_segs = route.get("native", {}).get("segments", [])
                    for s_idx, shp in enumerate(shapes):
                        if shp.get("kind") != "path" or not shp.get("d"):
                            continue
                        seg_meta = native_segs[s_idx] if s_idx < len(native_segs) else {}
                        rev = seg_meta.get("review") or {}
                        req_fame = shp.get("need")
                        req_fame = 0 if req_fame is None else int(req_fame)
                        raw_dir = seg_meta.get("displayDirection")
                        if raw_dir is None:
                            raw_dir = seg_meta.get("direction") or 0
                        database.execute(
                            "INSERT INTO road_shapes VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
                            (
                                slug,
                                s_idx,
                                shp.get("kind", "path"),
                                shp["d"],
                                req_fame,
                                int(bool(seg_meta.get("linked", True))),
                                int(bool(seg_meta.get("visible", True))),
                                int(raw_dir or 0),
                                str(rev.get("status", "")),
                                str(rev.get("note", "")),
                                json.dumps(seg_meta.get("boundaryPlaces") or [], ensure_ascii=False),
                                json.dumps(rev.get("discoveryAny") or [], ensure_ascii=False),
                            ),
                        )

                    for c_idx, circ in enumerate(route.get("circles", [])):
                        cx, cy, cr = circ.get("x"), circ.get("y"), circ.get("r", 8)
                        if cx is None or cy is None:
                            continue
                        database.execute("INSERT INTO road_circles VALUES(?,?,?,?,?)", (slug, c_idx, float(cx), float(cy), float(cr)))

                    for index, ((start, end, distance), rule) in enumerate(zip(route["edges"], route["edgeRules"])):
                        if not isinstance(distance, (int, float)) or not math.isfinite(distance) or distance < 0:
                            raise ValueError("无效道路长度")
                        required_fame = rule.get("need")
                        required_fame = 0 if required_fame is None else required_fame
                        if not isinstance(required_fame, int) or isinstance(required_fame, bool) or required_fame < 0:
                            raise ValueError("道路名声要求无效")
                        shape_id = rule.get("shape", -1)
                        database.execute(
                            "INSERT INTO edges VALUES(?,?,?,?,?,?,?,?)",
                            (slug, index, start, end, distance, required_fame, int(rule.get("directed", False)), int(-1 if shape_id is None else shape_id)),
                        )
                        for discovery in rule.get("discoveryAny", []):
                            if not isinstance(discovery, str) or not discovery.strip():
                                raise ValueError("道路探索条件无效")
                            database.execute("INSERT INTO edge_discoveries VALUES(?,?,?)", (slug, index, discovery))

                    for point in chapter["pins"]:
                        pk = point["k"]
                        c_entry = centers.get(pk)
                        x = float(c_entry["x"]) if c_entry and "x" in c_entry else float(point["x"])
                        y = float(c_entry["y"]) if c_entry and "y" in c_entry else float(point["y"])
                        if not math.isfinite(x) or not math.isfinite(y) or not 0 <= x <= width or not 0 <= y <= height:
                            raise ValueError("地点坐标超出底图")
                        node = route["pin2node"].get(pk)
                        if node is None:
                            gaps.append(pk)
                        place_key = rules["pins"].get(pk) or supplements["pins"].get(pk) or point.get("j", "")
                        supp_place = supplements["places"].get(place_key, {}) if place_key else {}
                        supp_desc = supp_place.get("description", "")
                        fame_need = fame_pins.get(pk)
                        if fame_need is None and point.get("j"):
                            fame_need = fame_jp.get(point.get("j"))
                        field_id = fields_map.get(place_key, "")
                        has_city = 1 if field_id == "Hub_000" else 0
                        bx_list = point.get("bx") or []
                        bn_val = point.get("bn")
                        bo_val = point.get("bo") or ""
                        database.execute(
                            "INSERT INTO points VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                            (
                                pk,
                                slug,
                                point["n"],
                                point.get("j", ""),
                                place_key,
                                point["t"],
                                point.get("d", ""),
                                supp_desc,
                                point.get("rt", ""),
                                x,
                                y,
                                node,
                                None if fame_need is None else int(fame_need),
                                field_id,
                                has_city,
                                json.dumps(bx_list, ensure_ascii=False),
                                None if bn_val is None else int(bn_val),
                                str(bo_val),
                            ),
                        )
                        if place_key:
                            points_by_place.setdefault(place_key, []).append((slug, pk))

                for material in data["mats"]:
                    mat_id = material["jp"]
                    mat_zh = material["zh"]
                    w_id, _ = _match_wiki(wiki_index, mat_zh, _ITEM_CATS)
                    for pin in set(material["at"]):
                        row = database.execute("SELECT chapter FROM points WHERE id=?", (pin,)).fetchone()
                        if row:
                            database.execute("INSERT INTO point_materials VALUES(?,?)", (pin, mat_id))
                            record_wiki_link(w_id, row[0], pin, "material", f"可采集：{mat_zh}")

                # Point supplements: exploration items & facilities
                for place_key, pdata in supplements.get("places", {}).items():
                    for grp in pdata.get("groups", []):
                        gid = grp.get("id", "")
                        for entry in grp.get("entries", []):
                            ename = entry.get("name", "")
                            eid = entry.get("id", "")
                            mat_id = mat_by_title.get(_norm_title(ename)) or mat_by_title.get(_norm_title(eid))
                            w_id, w_img = _match_wiki(wiki_index, ename, _ITEM_CATS)
                            database.execute(
                                "INSERT INTO place_exploration_items(place_key,group_id,item_id,item_name,weight,is_rare,is_first,conditions_json,material_id,wiki_entry_id,wiki_image_asset) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                                (
                                    place_key,
                                    gid,
                                    eid,
                                    ename,
                                    int(entry.get("weight", 0)),
                                    int(bool(entry.get("rare", False))),
                                    int(bool(entry.get("first", False))),
                                    json.dumps(entry.get("conditions") or grp.get("conditions") or [], ensure_ascii=False),
                                    mat_id,
                                    w_id,
                                    w_img,
                                ),
                            )
                            for ch, pid in points_by_place.get(place_key, []):
                                record_wiki_link(w_id, ch, pid, "exploration", f"探索候选：{ename}")
                    for kind, items_list in (pdata.get("extras") or {}).items():
                        for rec in items_list:
                            database.execute(
                                "INSERT INTO place_facilities(place_key,kind,title,rows_json,note) VALUES(?,?,?,?,?)",
                                (
                                    place_key,
                                    kind,
                                    rec.get("title", ""),
                                    json.dumps(rec.get("rows") or [], ensure_ascii=False),
                                    rec.get("note", ""),
                                ),
                            )

                # Dungeon loot pools & fixed chests mapped per place_key
                all_place_keys = set(points_by_place.keys()) | set(fields_map.keys()) | set(dungeon_links.keys())
                for place_key in sorted(all_place_keys):
                    cfg_id = (dungeon_links.get(place_key) or {}).get("config") or fields_map.get(place_key, "")
                    if cfg_id and cfg_id in dungeons_map:
                        dng = dungeons_map[cfg_id]
                        conds_json = json.dumps(dng.get("conditions") or [], ensure_ascii=False)
                        for p_idx, pool in enumerate(dng.get("pools", [])):
                            for item in pool:
                                iid = item.get("id", "")
                                iname = item.get("name", "")
                                if iid == "Null":
                                    continue
                                w_id, w_img = _match_wiki(wiki_index, iname, _ITEM_CATS)
                                database.execute(
                                    "INSERT INTO place_dungeons(place_key,dungeon_config,pool_index,item_id,item_name,count,weight,conditions_json,wiki_entry_id,wiki_image_asset) VALUES(?,?,?,?,?,?,?,?,?,?)",
                                    (
                                        place_key,
                                        cfg_id,
                                        p_idx,
                                        iid,
                                        iname,
                                        int(item.get("count", 1)),
                                        int(item.get("weight", 0)),
                                        conds_json,
                                        w_id,
                                        w_img,
                                    ),
                                )
                                for ch, pid in points_by_place.get(place_key, []):
                                    record_wiki_link(w_id, ch, pid, "dungeon", f"迷宫掉落：{iname}")
                    if cfg_id and cfg_id in chests_map:
                        for chest in chests_map[cfg_id]:
                            c_items = chest.get("items") or []
                            c_ids = chest.get("itemIds") or []
                            database.execute(
                                "INSERT INTO place_chests(place_key,chest_id,items_json,item_ids_json,conditions_json) VALUES(?,?,?,?,?)",
                                (
                                    place_key,
                                    chest.get("id", ""),
                                    json.dumps(c_items, ensure_ascii=False),
                                    json.dumps(c_ids, ensure_ascii=False),
                                    json.dumps(chest.get("conditions") or [], ensure_ascii=False),
                                ),
                            )
                            for c_item in c_items:
                                w_id, _ = _match_wiki(wiki_index, _clean_item_name(c_item), _ITEM_CATS)
                                for ch, pid in points_by_place.get(place_key, []):
                                    record_wiki_link(w_id, ch, pid, "chest", f"迷宫宝箱：{c_item}")

                # Recruitment
                for place_key, stages in (activities.get("recruitment") or {}).items():
                    for st in stages:
                        stage_num = int(st.get("stage", 0))
                        legion_ids = st.get("legionIds") or []
                        legions = st.get("legions") or []
                        effects = st.get("effects") or []
                        for idx_l, lname in enumerate(legions):
                            lid = legion_ids[idx_l] if idx_l < len(legion_ids) else lname
                            m_grade = re.search(r"([A-E])$", lid)
                            grade = m_grade.group(1) if m_grade else "—"
                            supp_list = effects[idx_l] if idx_l < len(effects) else []
                            w_id, _ = _match_wiki(wiki_index, lname, _LEGION_CATS)
                            database.execute(
                                "INSERT INTO place_recruitment(place_key,stage,legion_id,legion_name,grade,suppressed_by_json,wiki_entry_id) VALUES(?,?,?,?,?,?,?)",
                                (place_key, stage_num, lid, lname, grade, json.dumps(supp_list, ensure_ascii=False), w_id),
                            )
                            for ch, pid in points_by_place.get(place_key, []):
                                record_wiki_link(w_id, ch, pid, "recruitment", f"第{stage_num}档招募：{lname}")

                # Forces
                for force in activities.get("forces") or []:
                    if not force.get("start"):
                        continue
                    database.execute(
                        "INSERT OR IGNORE INTO place_forces VALUES(?,?,?,?,?,?,?,?)",
                        (
                            force.get("id", ""),
                            force.get("scope", ""),
                            force.get("name", ""),
                            force.get("quest"),
                            force["start"],
                            json.dumps(force.get("path") or [], ensure_ascii=False),
                            json.dumps(force.get("morning") or [], ensure_ascii=False),
                            json.dumps(force.get("night") or [], ensure_ascii=False),
                        ),
                    )

                # Production commands
                cmd_zh = {
                    "おびき寄せる": "引诱",
                    "刃鳴り": "刃鸣",
                    "兵士募集": "招募士兵",
                    "派兵_探索": "派兵探索",
                    "派兵_ダンジョン": "派兵迷宫",
                    "派兵_砦": "派兵要塞",
                    "興行": "巡演",
                }
                for cmd in activities.get("production") or []:
                    cname = cmd.get("name", "")
                    database.execute(
                        "INSERT INTO place_commands VALUES(?,?,?,?,?,?,?,?,?)",
                        (
                            cmd.get("id", cname),
                            cname,
                            cmd_zh.get(cname, cname),
                            cmd.get("character", ""),
                            int(cmd.get("turns", 0)),
                            json.dumps(cmd.get("types") or [], ensure_ascii=False),
                            json.dumps(cmd.get("fame") or [], ensure_ascii=False),
                            json.dumps(cmd.get("quantities") or [], ensure_ascii=False),
                            int(cmd.get("salvationQuantity", 0)),
                        ),
                    )

                # Stations
                for st in activities.get("stations") or []:
                    database.execute(
                        "INSERT INTO stations VALUES(?,?,?,?,?,?,?,?,?)",
                        (
                            st.get("id", ""),
                            st.get("from", ""),
                            st.get("to", ""),
                            json.dumps(st.get("via") or [], ensure_ascii=False),
                            int(st.get("fare", 0)),
                            int(st.get("cycle", 0)),
                            int(bool(st.get("kaiForbidden", False))),
                            json.dumps(st.get("flags") or [], ensure_ascii=False),
                            st.get("quest"),
                        ),
                    )

                # Rules, unlocks, quests, story openings
                for place_key, rinfo in (rules.get("places") or {}).items():
                    database.execute(
                        "INSERT INTO place_rules VALUES(?,?,?,?,?,?,?,?,?)",
                        (
                            place_key,
                            rinfo.get("name", place_key),
                            rinfo.get("kaiQuest"),
                            int(bool(rinfo.get("kaiForbidden", False))),
                            int(bool(rinfo.get("forbidden", False))),
                            json.dumps(rinfo.get("flags") or [], ensure_ascii=False),
                            json.dumps(rinfo.get("gateFlags") or [], ensure_ascii=False),
                            json.dumps(rinfo.get("gateFlagGroups") or [], ensure_ascii=False),
                            rinfo.get("forceFlag"),
                        ),
                    )
                    for u in rinfo.get("unlocks") or []:
                        database.execute(
                            "INSERT INTO place_unlocks(place_key,from_place,display_name,kind) VALUES(?,?,?,?)",
                            (place_key, u.get("from", ""), u.get("name", ""), u.get("kind", "")),
                        )

                for q in rules.get("quests") or []:
                    qname = q.get("name", "")
                    w_id, _ = _match_wiki(wiki_index, qname, _QUEST_CATS)
                    database.execute(
                        "INSERT INTO quests VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        (
                            q.get("id", ""),
                            qname,
                            q.get("description", ""),
                            q.get("goal", ""),
                            q.get("chapter"),
                            int(q.get("routeValue", 0)),
                            json.dumps(q.get("excludedRoutes") or [], ensure_ascii=False),
                            int(q.get("startPart") or 0),
                            int(q.get("endPart") or 0),
                            int(q.get("startChapter") or 0),
                            int(q.get("endChapter") or 0),
                            json.dumps(q.get("places") or [], ensure_ascii=False),
                            int(q.get("fame") or 0),
                            json.dumps(q.get("prerequisites") or [], ensure_ascii=False),
                            json.dumps(q.get("flags") or [], ensure_ascii=False),
                            json.dumps(q.get("items") or [], ensure_ascii=False),
                            json.dumps(q.get("choices") or [], ensure_ascii=False),
                            int(q.get("quantity") or 0),
                            json.dumps(q.get("rewards") or [], ensure_ascii=False),
                            int(q.get("gold") or 0),
                            int(q.get("renown") or 0),
                            w_id,
                        ),
                    )
                    for pkey in q.get("places") or []:
                        for ch, pid in points_by_place.get(pkey, []):
                            record_wiki_link(w_id, ch, pid, "quest", f"相关任务：{qname}")

                for ev in story_openings.get("events") or []:
                    anchor = ev.get("anchor") or {}
                    database.execute(
                        "INSERT INTO story_openings VALUES(?,?,?,?,?,?,?,?,?,?)",
                        (
                            ev.get("id", ""),
                            ev.get("chapter"),
                            ev.get("timeline", ""),
                            ev.get("kind", ""),
                            json.dumps(ev.get("places") or [], ensure_ascii=False),
                            json.dumps(ev.get("names") or [], ensure_ascii=False),
                            int(bool(ev.get("range", False))),
                            anchor.get("chapter"),
                            len(ev.get("conditions") or []),
                            len(ev.get("sectionFlags") or []),
                        ),
                    )

                city = activities.get("city") or {}
                for cp in city.get("points") or []:
                    wcoords = cp.get("world") or [0.0, 0.0, 0.0]
                    database.execute(
                        "INSERT INTO city_points(name,locator,x,y,world_x,world_y,world_z) VALUES(?,?,?,?,?,?,?)",
                        (
                            cp.get("name", ""),
                            cp.get("locator", ""),
                            float(cp.get("x", 0.0)),
                            float(cp.get("y", 0.0)),
                            float(wcoords[0]) if len(wcoords) > 0 else 0.0,
                            float(wcoords[1]) if len(wcoords) > 1 else 0.0,
                            float(wcoords[2]) if len(wcoords) > 2 else 0.0,
                        ),
                    )

                # Also match pin raw bx chest items to wiki_link_index
                for chapter in data["maps"]:
                    slug = chapter["slug"]
                    for point in chapter["pins"]:
                        for bx_item in point.get("bx") or []:
                            cleaned = _clean_item_name(bx_item)
                            w_id, _ = _match_wiki(wiki_index, cleaned, _ITEM_CATS)
                            record_wiki_link(w_id, slug, point["k"], "chest", f"宝箱：{bx_item}")

                database.executemany(
                    "INSERT INTO wiki_link_index VALUES(?,?,?,?,?)",
                    sorted(wiki_links_to_insert.values()),
                )

                meta_rows = [
                    ("width", str(width)),
                    ("height", str(height)),
                    ("rect_x", str(rect[0])),
                    ("rect_y", str(rect[1])),
                    ("rect_w", str(rect[2])),
                    ("rect_h", str(rect[3])),
                    ("source_sha256", evidence["sha256"]),
                    ("source_url", evidence["url"]),
                    ("terrain_sha256", terrain_sha256),
                    ("city_width", str(city.get("width", 4096))),
                    ("city_height", str(city.get("height", 4096))),
                    ("city_image", "interiors/capital.webp" if (bundle / "interiors" / "capital.webp").is_file() else ""),
                ]
                if wiki_version:
                    meta_rows.append(("wiki_content_version", wiki_version))
                database.executemany("INSERT INTO metadata VALUES(?,?)", meta_rows)
                database.execute(f"PRAGMA application_id={APPLICATION_ID}")
                database.execute(f"PRAGMA user_version={SCHEMA_VERSION}")

            if database.execute("PRAGMA foreign_key_check").fetchall() or database.execute("PRAGMA quick_check").fetchone() != ("ok",):
                raise ValueError("地图数据库完整性检查失败")
            counts = {
                table: database.execute(f"SELECT COUNT(*) FROM {table}").fetchone()[0]
                for table in [
                    "chapters",
                    "points",
                    "nodes",
                    "edges",
                    "road_shapes",
                    "materials",
                    "place_exploration_items",
                    "place_dungeons",
                    "place_chests",
                    "place_recruitment",
                    "quests",
                    "stations",
                    "city_points",
                    "wiki_link_index",
                ]
            }
        os.replace(temporary, output)
    finally:
        temporary.unlink(missing_ok=True)
    output.with_suffix(".sha256").write_text(hashlib.sha256(output.read_bytes()).hexdigest() + "\n", encoding="ascii")
    report = {
        "schema_version": SCHEMA_VERSION,
        "counts": counts,
        "unrouted_points": gaps,
        "unmatched_materials": sorted(unmatched_materials),
        "source_sha256": evidence["sha256"],
    }
    output.with_suffix(".report.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf8")
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="将公开地图点位与路网转换为离线SQLite")
    parser.add_argument("--source", type=Path, default=Path("data/fireemblem-top/world-map"))
    parser.add_argument("--output", type=Path, default=Path("data/derived/world-map/maps.db"))
    parser.add_argument("--wiki-db", type=Path, default=None)
    args = parser.parse_args()
    print(json.dumps(build_map_database(args.source, args.output, args.wiki_db), ensure_ascii=False))
