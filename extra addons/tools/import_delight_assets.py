import json, re, shutil, struct, zipfile, zlib
from pathlib import Path
from typing import Any

ROOT = Path(r"C:\Users\tersl\IdeaProjects\DelightAddons")
MC_JAR = Path(r"C:\Users\tersl\.gradle\caches\fabric-loom\minecraftMaven\net\minecraft\minecraft-merged-deobf\26.3\minecraft-merged-deobf-26.3.jar")

MODS = [
    {
        "ns": "farmersdelight", "addon_name": "FarmersDelight", "version": "2.5.8",
        "package": "com.delightaddons.farmersdelight",
        "description": "Farmer's Delight models, blocks, and items ported to Nova 2.0.",
        "authors": ["vectorwing", "DelightAddons"],
        "jar": Path(r"C:\Users\tersl\Downloads\FarmersDelight-1.20.1-2.5.8+refabricated.jar"),
        "depends_on_fd": False, "skip_models": {"farmersdelight:item/skillet_cooking"},
    },
    {
        "ns": "rusticdelight", "addon_name": "RusticDelight", "version": "1.7.0",
        "package": "com.delightaddons.rusticdelight",
        "description": "Rustic Delight models, blocks, and items ported to Nova 2.0.",
        "authors": ["PhantomMatrix", "DelightAddons"],
        "jar": Path(r"C:\Users\tersl\Downloads\rusticdelight-fabric-26.3-1.7.0.jar"),
        "depends_on_fd": True, "skip_models": set(),
    },
    {
        "ns": "brewinandchewin", "addon_name": "BrewinAndChewin", "version": "4.5.0",
        "package": "com.delightaddons.brewinandchewin",
        "description": "Brewin' and Chewin' models, blocks, and items ported to Nova 2.0.",
        "authors": ["umpaz", "DelightAddons"],
        "jar": Path(r"C:\Users\tersl\Downloads\BrewinAndChewin-fabric-4.5.0+1.21.1.jar"),
        "depends_on_fd": True, "skip_models": {"brewinandchewin:item/beer_tankard"},
    },
]

def normalize_id(ref: str, default_ns: str = "minecraft") -> str:
    return ref if ":" in ref else f"{default_ns}:{ref}"

def to_const_name(name: str) -> str:
    s = re.sub(r"[^a-zA-Z0-9]+", "_", name).strip("_").upper()
    return ("_" + s) if (s and s[0].isdigit()) else s

def to_title_case(name: str) -> str:
    return " ".join(w.capitalize() for w in name.split("_") if w)

def png_is_fully_opaque(data: bytes) -> bool:
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        return False
    pos, color_type, width, height, bit_depth, has_trns = 8, None, 0, 0, 0, False
    idat = bytearray()
    while pos < len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        ctype = data[pos + 4:pos + 8]
        chunk = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if ctype == b"IHDR":
            width, height, bit_depth, color_type, _, _, interlace = struct.unpack(">IIBBBBB", chunk)
            if interlace != 0: return False
        elif ctype == b"tRNS": has_trns = True
        elif ctype == b"IDAT": idat.extend(chunk)
        elif ctype == b"IEND": break
    if color_type is None: return False
    if color_type in (0, 2, 3): return not has_trns
    if bit_depth != 8: return False
    bpp = 2 if color_type == 4 else 4
    raw = zlib.decompress(bytes(idat))
    stride, prev, idx = width * bpp, bytearray(width * bpp), 0
    for _ in range(height):
        filt = raw[idx]; idx += 1
        row = bytearray(raw[idx:idx + stride]); idx += stride
        if filt == 1:
            for i in range(bpp, stride): row[i] = (row[i] + row[i - bpp]) & 0xFF
        elif filt == 2:
            for i in range(stride): row[i] = (row[i] + prev[i]) & 0xFF
        elif filt == 3:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                row[i] = (row[i] + ((a + prev[i]) >> 1)) & 0xFF
        elif filt == 4:
            for i in range(stride):
                a = row[i - bpp] if i >= bpp else 0
                b, c = prev[i], (prev[i - bpp] if i >= bpp else 0)
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if (pa <= pb and pa <= pc) else (b if pb <= pc else c)
                row[i] = (row[i] + pr) & 0xFF
        elif filt != 0: return False
        for i in range(bpp - 1, stride, bpp):
            if row[i] < 255: return False
        prev = row
    return True

class AssetUniverse:
    def __init__(self):
        self.models: dict[str, dict[str, Any]] = {}
        self.textures: dict[str, bytes] = {}
        self.opaque_cache: dict[str, bool] = {}

    def load_jar(self, jar_path: Path, namespaces: set[str] | None = None):
        with zipfile.ZipFile(jar_path, "r") as zf:
            for name in zf.namelist():
                if not name.startswith("assets/"): continue
                parts = name.split("/")
                if len(parts) < 4: continue
                ns, kind, rel = parts[1], parts[2], "/".join(parts[3:])
                if namespaces is not None and ns not in namespaces: continue
                if kind == "models" and rel.endswith(".json"):
                    try: self.models[f"{ns}:{rel[:-5]}"] = json.loads(zf.read(name).decode("utf-8"))
                    except Exception: pass
                elif kind == "textures" and rel.endswith(".png"):
                    self.textures[f"{ns}:{rel[:-4]}"] = zf.read(name)

    def resolve_model(self, model_id: str):
        chain, textures, elements, cur, visited = [], {}, None, normalize_id(model_id), set()
        while cur and cur not in visited:
            visited.add(cur); chain.append(cur)
            m = self.models.get(cur)
            if not m: break
            if elements is None and "elements" in m: elements = m["elements"]
            for k, v in m.get("textures", {}).items():
                if k not in textures:
                    textures[k] = v.get("sprite", "") if isinstance(v, dict) else (v if isinstance(v, str) else "")
            parent = m.get("parent")
            cur = normalize_id(parent) if parent else None
        resolved = {}
        for k in list(textures):
            val, seen = textures[k], set()
            while val.startswith("#") and val[1:] in textures and val not in seen:
                seen.add(val); val = textures[val[1:]]
            if not val.startswith("#") and val: resolved[k] = normalize_id(val)
        return elements, resolved, chain

    def is_texture_opaque(self, tex_id: str) -> bool:
        if tex_id not in self.opaque_cache:
            data = self.textures.get(tex_id)
            self.opaque_cache[tex_id] = png_is_fully_opaque(data) if data else False
        return self.opaque_cache[tex_id]

    def model_geometry_info(self, model_id: str) -> dict[str, Any]:
        elements, textures, chain = self.resolve_model(model_id)
        if not elements: return {"has_elements": False, "chain": chain}
        min_x = min(min(e["from"][0], e["to"][0]) for e in elements)
        min_y = min(min(e["from"][1], e["to"][1]) for e in elements)
        min_z = min(min(e["from"][2], e["to"][2]) for e in elements)
        max_x = max(max(e["from"][0], e["to"][0]) for e in elements)
        max_y = max(max(e["from"][1], e["to"][1]) for e in elements)
        max_z = max(max(e["from"][2], e["to"][2]) for e in elements)
        is_full_cube_geom = (
            any(e["from"] == [0, 0, 0] and e["to"] == [16, 16, 16] and "rotation" not in e for e in elements)
            and all(min(e["from"]) >= 0 and max(e["to"]) <= 16 for e in elements)
        )
        used = set()
        for e in elements:
            for f in e.get("faces", {}).values():
                tref = f.get("texture", "")
                if tref.startswith("#"):
                    if tref[1:] in textures: used.add(textures[tref[1:]])
                elif tref: used.add(normalize_id(tref))
        all_opaque = bool(used) and all(self.is_texture_opaque(t) for t in used)
        plant_parents = {"minecraft:block/cross", "minecraft:block/tinted_cross", "minecraft:block/crop", "farmersdelight:block/crop_cross"}
        is_flat_plant = any(p in plant_parents for p in chain)
        if not is_flat_plant:
            all_planes = all(
                abs(e["to"][0] - e["from"][0]) <= 0.1 or abs(e["to"][1] - e["from"][1]) <= 0.1 or abs(e["to"][2] - e["from"][2]) <= 0.1
                for e in elements
            )
            if all_planes and max_y > 2.0: is_flat_plant = True
        return {
            "has_elements": True, "min": (min_x, min_y, min_z), "max": (max_x, max_y, max_z),
            "is_full_cube_geom": is_full_cube_geom, "all_opaque": all_opaque, "is_flat_plant": is_flat_plant,
            "chain": chain, "used_textures": used,
        }

def parse_variant_props(key: str) -> dict[str, str]:
    if not key: return {}
    return {p.split("=", 1)[0].strip(): p.split("=", 1)[1].strip() for p in key.split(",") if "=" in p}

def first_variant(val: Any) -> dict[str, Any]:
    return val[0] if isinstance(val, list) else val

def score_other_props(props: dict[str, str]) -> tuple:
    score = 0
    for k, v in props.items():
        if k in ("facing", "axis"): continue
        if k == "servings": score += int(v) * 10 if v.isdigit() else 0
        elif k == "bites": score -= int(v) * 10 if v.isdigit() else 0
        elif k in ("age", "stage"): score += int(v) * 10 if v.isdigit() else 0
        elif k == "lit" and v == "true": score += 20
        elif k == "open" and v == "false": score += 15
        elif k == "support" and v == "none": score += 20
        elif k == "vertical" and v == "false": score += 15
        elif k == "half" and v == "lower": score += 10
        elif k == "part" and v == "head": score += 10
        elif k == "waterlogged" and v == "false": score += 15
        elif k == "moisture" and v == "7": score += 10
        elif k == "size" and v == "1": score += 10
        elif k == "invisible" and v == "false": score += 20
        elif k in ("ropelogged", "supporting") and v == "false": score += 10
    return (score, sorted(props.items()))

def extract_block_spec(ns: str, block_id: str, bs_json: dict[str, Any], universe: AssetUniverse) -> dict[str, Any] | None:
    if "variants" in bs_json:
        entries = []
        for k, v in bs_json["variants"].items():
            props, spec = parse_variant_props(k), first_variant(v)
            model_id = normalize_id(spec["model"], ns)
            geom = universe.model_geometry_info(model_id)
            if geom["has_elements"]: entries.append((props, spec, model_id, geom))
        if not entries: return None
        all_keys = {k for props, _, _, _ in entries for k in props}
        rot_kind = None
        if "facing" in all_keys:
            fvals = {p.get("facing") for p, _, _, _ in entries if "facing" in p}
            if {"up", "down", "north", "south", "east", "west"}.issubset(fvals): rot_kind = "FACING_CARTESIAN"
            elif {"north", "south", "east", "west"}.issubset(fvals): rot_kind = "FACING_HORIZONTAL"
        elif "axis" in all_keys:
            avals = {p.get("axis") for p, _, _, _ in entries if "axis" in p}
            if {"x", "y", "z"}.issubset(avals): rot_kind = "AXIS"
        groups: dict[tuple, list] = {}
        for item in entries:
            other = tuple(sorted((k, v) for k, v in item[0].items() if k not in ("facing", "axis")))
            groups.setdefault(other, []).append(item)
        expected = {"FACING_CARTESIAN": 6, "FACING_HORIZONTAL": 4, "AXIS": 3}.get(rot_kind, 1)
        valid = [(o, it) for o, it in groups.items() if len(it) >= expected] or list(groups.items())
        _, best_items = max(valid, key=lambda kv: score_other_props(dict(kv[0])))
        rot_map = {}
        if rot_kind in ("FACING_HORIZONTAL", "FACING_CARTESIAN"):
            for props, spec, model_id, geom in best_items:
                if "facing" in props:
                    rot_map[props["facing"]] = {"model": model_id, "x": int(spec.get("x", 0)), "y": int(spec.get("y", 0)), "uvlock": bool(spec.get("uvlock", False)), "geom": geom}
        elif rot_kind == "AXIS":
            for props, spec, model_id, geom in best_items:
                if "axis" in props:
                    rot_map[props["axis"]] = {"model": model_id, "x": int(spec.get("x", 0)), "y": int(spec.get("y", 0)), "uvlock": bool(spec.get("uvlock", False)), "geom": geom}
        else:
            props, spec, model_id, geom = best_items[0]
            rot_map["default"] = {"model": model_id, "x": int(spec.get("x", 0)), "y": int(spec.get("y", 0)), "uvlock": bool(spec.get("uvlock", False)), "geom": geom}
        canonical_key = next((k for k in ("north", "y", "default") if k in rot_map), next(iter(rot_map)))
        geom = rot_map[canonical_key]["geom"]
    elif "multipart" in bs_json:
        chosen = None
        for prefer_uncond in (True, False):
            for part in bs_json["multipart"]:
                if prefer_uncond and "when" in part: continue
                spec = first_variant(part["apply"])
                model_id = normalize_id(spec["model"], ns)
                g = universe.model_geometry_info(model_id)
                if g["has_elements"]:
                    chosen = (spec, model_id, g); break
            if chosen: break
        if not chosen: return None
        spec, model_id, geom = chosen
        rot_kind = None
        rot_map = {"default": {"model": model_id, "x": int(spec.get("x", 0)), "y": int(spec.get("y", 0)), "uvlock": bool(spec.get("uvlock", False)), "geom": geom}}
    else:
        return None

    all_opaque_cube = all(v["geom"]["is_full_cube_geom"] and v["geom"]["all_opaque"] for v in rot_map.values())
    max_y = geom["max"][1]
    is_plant_name = (
        block_id.startswith("wild_") or block_id.endswith("_crop") or block_id.endswith("_colony")
        or block_id in {"cabbages", "onions", "tomatoes", "budding_tomatoes", "rice", "rice_panicles", "sandy_shrub", "coffee", "cotton", "bell_peppers"}
    )
    is_hanging = block_id in {"rope", "rope_fence", "rope_fence_gate", "tomatoes_on_rope"} or block_id.startswith("potted_")
    if all_opaque_cube and not is_plant_name and not is_hanging: backing = "OPAQUE_CUBE"
    elif geom["is_flat_plant"] and not is_hanging and not block_id.endswith("_net"): backing = "FLAT_PLANT"
    elif is_hanging: backing = "ENTITY_PLANT"
    elif max_y >= 12.0: backing = "ENTITY_BARRIER"
    elif max_y > 4.5: backing = "ENTITY_SLAB"
    else: backing = "ENTITY_PAD"

    if backing == "FLAT_PLANT" or "crop" in block_id or "wild_" in block_id or "shrub" in block_id: sound = "SoundGroup.GRASS"
    elif any(w in block_id for w in ("stove", "pot", "skillet", "fondue", "potted_")): sound = "SoundGroup.STONE"
    elif any(w in block_id for w in ("bag", "bale", "tatami", "rug", "net", "rope", "pie", "cake", "pizza", "quiche", "cheese", "feast", "roast", "turkey", "ham", "shepherds", "rice_roll", "pancakes", "waffles", "cookie", "tart")): sound = "SoundGroup.WOOL"
    elif any(w in block_id for w in ("soil", "compost")): sound = "SoundGroup.GRAVEL"
    elif "ice_" in block_id: sound = "SoundGroup.GLASS"
    else: sound = "SoundGroup.WOOD"

    return {
        "id": block_id, "const": to_const_name(block_id), "rot_kind": rot_kind, "rot_map": rot_map,
        "backing": backing, "sound": sound, "hardness": 0.0 if backing in ("FLAT_PLANT", "ENTITY_PLANT") else 1.0, "max_y": max_y,
    }

def format_model_expr(entry: dict[str, Any]) -> str:
    expr = f'getModel("{entry["model"]}")'
    x, y, uv = entry["x"] % 360, entry["y"] % 360, entry["uvlock"]
    if x != 0: expr += f".rotateX({float(x)}, uvLock = true)" if uv else f".rotateX({float(x)})"
    if y != 0:
        ny = (-y) % 360
        ys = "-90.0" if ny == 270 else ("90.0" if ny == 90 else ("180.0" if ny == 180 else f"{float(-y)}"))
        expr += f".rotateY({ys}, uvLock = true)" if uv else f".rotateY({ys})"
    return expr

def write_gradle_files():
    (ROOT / "gradle.properties").write_text("org.gradle.jvmargs=-Xmx4g\norg.gradle.parallel=true\norg.gradle.configuration-cache=true\n", encoding="utf-8")
    (ROOT / ".gitignore").write_text(".gradle/\n.idea/\nbuild/\n*/build/\n*.iml\n", encoding="utf-8")
    (ROOT / "settings.gradle.kts").write_text(
        'pluginManagement {\n    repositories {\n        mavenLocal()\n        mavenCentral()\n        gradlePluginPortal()\n        maven("https://repo.xenondevs.xyz/releases/")\n        maven("https://repo.papermc.io/repository/maven-public/")\n    }\n}\n\n'
        'dependencyResolutionManagement {\n    repositories {\n        mavenLocal()\n        mavenCentral()\n        maven("https://repo.xenondevs.xyz/releases/")\n        maven("https://repo.papermc.io/repository/maven-public/")\n    }\n    versionCatalogs {\n        create("novaLibs") {\n            from("xyz.xenondevs.nova:catalog:0.25.0-alpha.10")\n        }\n    }\n}\n\n'
        'rootProject.name = "DelightAddons"\n\ninclude("farmersdelight", "rusticdelight", "brewinandchewin")\n',
        encoding="utf-8",
    )
    for mod in MODS:
        sub = ROOT / mod["ns"]; sub.mkdir(parents=True, exist_ok=True)
        dep_import = "import xyz.xenondevs.novagradle.task.PluginDependency\n\n" if mod["depends_on_fd"] else ""
        dep_block = '    dependency("FarmersDelight", load = PluginDependency.Load.BEFORE, required = true, joinClasspath = false)\n' if mod["depends_on_fd"] else ""
        authors = ", ".join(f'"{a}"' for a in mod["authors"])
        (sub / "build.gradle.kts").write_text(
            f'{dep_import}plugins {{\n    alias(novaLibs.plugins.kotlin)\n    alias(novaLibs.plugins.nova)\n}}\n\n'
            f'group = "{mod["package"]}"\nversion = "{mod["version"]}"\n\nrepositories {{\n    mavenLocal()\n    mavenCentral()\n    maven("https://repo.xenondevs.xyz/releases/")\n    maven("https://repo.papermc.io/repository/maven-public/")\n}}\n\n'
            f'kotlin {{\n    jvmToolchain(25)\n    compilerOptions {{\n        freeCompilerArgs.addAll(\n            "-Xname-based-destructuring=complete"\n        )\n    }}\n}}\n\n'
            f'dependencies {{\n    implementation(novaLibs.nova)\n}}\n\n'
            f'addon {{\n    name.set("{mod["addon_name"]}")\n    version.set(project.version.toString())\n    main.set("{mod["package"]}.{mod["addon_name"]}")\n    description.set("{mod["description"]}")\n    authors.set(listOf({authors}))\n{dep_block}}}\n\n'
            f'tasks.named("assemble") {{\n    dependsOn("addonJar")\n}}\n',
            encoding="utf-8",
        )

def process_mod(mod: dict[str, Any], universe: AssetUniverse):
    ns, addon_name, pkg, jar_path, skip_models = mod["ns"], mod["addon_name"], mod["package"], mod["jar"], mod["skip_models"]
    sub = ROOT / ns
    res_assets = sub / "src" / "main" / "resources" / "assets"
    kt_dir = sub / "src" / "main" / "kotlin" / Path(*pkg.split("."))
    reg_dir = kt_dir / "registry"
    if res_assets.exists(): shutil.rmtree(res_assets)
    if kt_dir.exists(): shutil.rmtree(kt_dir)
    res_assets.mkdir(parents=True, exist_ok=True); reg_dir.mkdir(parents=True, exist_ok=True)

    copied_models = copied_textures = 0
    blockstates, item_models, item_defs_26_3, lang_data = {}, set(), {}, {}
    with zipfile.ZipFile(jar_path, "r") as zf:
        prefix = f"assets/{ns}/"
        for name in sorted(zf.namelist()):
            if not name.startswith(prefix) or name.endswith("/"): continue
            rel = name[len(prefix):]
            if rel.startswith("textures/") and (rel.endswith(".png") or rel.endswith(".png.mcmeta")):
                out = res_assets / rel; out.parent.mkdir(parents=True, exist_ok=True); out.write_bytes(zf.read(name))
                if rel.endswith(".png"): copied_textures += 1
            elif rel.startswith("models/") and rel.endswith(".json"):
                mkey = f"{ns}:{rel[len('models/'):-5]}"
                if mkey in skip_models: continue
                out = res_assets / rel; out.parent.mkdir(parents=True, exist_ok=True); out.write_bytes(zf.read(name))
                copied_models += 1
                if rel.startswith("models/item/") and "/" not in rel[len("models/item/"):-5]:
                    item_models.add(rel[len("models/item/"):-5])
            elif rel.startswith("blockstates/") and rel.endswith(".json"):
                blockstates[rel[len("blockstates/"):-5]] = json.loads(zf.read(name).decode("utf-8"))
            elif rel.startswith("items/") and rel.endswith(".json") and "/" not in rel[len("items/"):-5]:
                idef = json.loads(zf.read(name).decode("utf-8"))
                m_obj = idef.get("model", {})
                if isinstance(m_obj, dict) and m_obj.get("type") == "minecraft:model" and "model" in m_obj:
                    item_defs_26_3[rel[len("items/"):-5]] = normalize_id(m_obj["model"], ns)
            elif rel == "lang/en_us.json":
                lang_data = json.loads(zf.read(name).decode("utf-8"))

    blocks, skipped_blocks = [], []
    for bs_id in sorted(blockstates):
        spec = extract_block_spec(ns, bs_id, blockstates[bs_id], universe)
        (blocks if spec else skipped_blocks).append(spec if spec else bs_id)
    block_by_id = {b["id"]: b for b in blocks}

    all_item_ids = item_models | set(item_defs_26_3)
    block_items = []
    for b in blocks:
        bid = b["id"]
        mref = f"{ns}:item/{bid}" if bid in item_models else item_defs_26_3.get(bid)
        block_items.append({"id": bid, "const": b["const"], "model_ref": mref})

    standalone_items = []
    for iid in sorted(all_item_ids - set(block_by_id)):
        mref = f"{ns}:item/{iid}" if iid in item_models else item_defs_26_3.get(iid)
        if not mref or mref in skip_models: continue
        standalone_items.append({"id": iid, "const": to_const_name(iid), "model_ref": mref})

    for b in blocks:
        k = f"block.{ns}.{b['id']}"
        if k not in lang_data: lang_data[k] = lang_data.get(f"item.{ns}.{b['id']}", to_title_case(b["id"]))
    for it in standalone_items:
        k = f"item.{ns}.{it['id']}"
        if k not in lang_data: lang_data[k] = lang_data.get(f"block.{ns}.{it['id']}", to_title_case(it["id"]))
    lang_out = res_assets / "lang" / "en_us.json"; lang_out.parent.mkdir(parents=True, exist_ok=True)
    lang_out.write_text(json.dumps(lang_data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    (kt_dir / f"{addon_name}.kt").write_text(f"package {pkg}\n\nimport xyz.xenondevs.nova.addon.Addon\n\nobject {addon_name} : Addon()\n", encoding="utf-8")

    uses = {
        "axis": any(b["rot_kind"] == "AXIS" for b in blocks),
        "fh": any(b["rot_kind"] == "FACING_HORIZONTAL" for b in blocks),
        "fc": any(b["rot_kind"] == "FACING_CARTESIAN" for b in blocks),
        "opaque": any(b["backing"] == "OPAQUE_CUBE" for b in blocks),
        "plant": any(b["backing"] == "FLAT_PLANT" for b in blocks),
        "barrier": any(b["backing"] == "ENTITY_BARRIER" for b in blocks),
        "slab": any(b["backing"] == "ENTITY_SLAB" for b in blocks),
        "pad": any(b["backing"] == "ENTITY_PAD" for b in blocks),
        "eplant": any(b["backing"] == "ENTITY_PLANT" for b in blocks),
    }
    imports = [f"import {pkg}.{addon_name}"]
    if uses["axis"]: imports.append("import org.bukkit.Axis")
    if uses["fh"] or uses["fc"] or uses["pad"]: imports.append("import org.bukkit.block.BlockFace")
    if uses["pad"]: imports.append("import org.bukkit.block.data.Bisected")
    if uses["barrier"] or uses["slab"] or uses["pad"] or uses["eplant"]: imports.append("import org.bukkit.block.data.BlockData")
    if uses["slab"]: imports += ["import org.bukkit.block.data.Waterlogged", "import org.bukkit.block.data.type.Slab"]
    if uses["pad"]: imports.append("import org.bukkit.block.data.type.TrapDoor")
    imports += ["import xyz.xenondevs.nova.initialize.Init", "import xyz.xenondevs.nova.initialize.InitStage"]
    if uses["barrier"] or uses["slab"] or uses["pad"]: imports.append("import xyz.xenondevs.nova.registry.entries.BlockTypeEntries")
    if uses["opaque"] or uses["plant"]: imports.append("import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory")
    if uses["eplant"]: imports.append("import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders")
    imports += ["import xyz.xenondevs.nova.world.block.behavior.BlockDrops", "import xyz.xenondevs.nova.world.block.sound.SoundGroup"]
    if uses["axis"]: imports.append("import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AXIS")
    if uses["fc"]: imports.append("import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN")
    if uses["fh"]: imports.append("import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL")

    lines = [f"package {pkg}.registry", "", *imports, "", "@Init(stage = InitStage.PRE_PACK)", "object Blocks {", ""]
    if uses["barrier"]:
        lines += ["    private fun barrierCollider(): BlockData =", "        BlockTypeEntries.BARRIER.get().createBlockData()", ""]
    if uses["slab"]:
        lines += [
            "    private fun slabCollider(): BlockData =",
            "        BlockTypeEntries.PETRIFIED_OAK_SLAB.get().createBlockData().apply {",
            "            (this as Slab).type = Slab.Type.BOTTOM",
            "            (this as Waterlogged).isWaterlogged = false",
            "        }", "",
        ]
    if uses["pad"]:
        lines += [
            "    private fun flatPadCollider(): BlockData =",
            "        BlockTypeEntries.IRON_TRAPDOOR.get().createBlockData().apply {",
            "            (this as TrapDoor).apply {",
            "                facing = BlockFace.NORTH",
            "                half = Bisected.Half.BOTTOM",
            "                isOpen = false",
            "                isPowered = true",
            "                isWaterlogged = false",
            "            }",
            "        }", "",
        ]
    if uses["eplant"]:
        lines += ["    private fun plantCollider(): BlockData =", "        SharedPlantColliders.torchflowerCropGrown()", ""]

    hdr_map = {
        "OPAQUE_CUBE": "        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {",
        "FLAT_PLANT": "        stateBacked(BackingStateCategory.TRIPWIRE_ATTACHED, BackingStateCategory.TRIPWIRE_UNATTACHED) {",
        "ENTITY_BARRIER": "        entityBacked(stateSelector = { barrierCollider() }, eraseSelectedVanillaModels = false) {",
        "ENTITY_SLAB": "        entityBacked(stateSelector = { slabCollider() }, eraseSelectedVanillaModels = true) {",
        "ENTITY_PAD": "        entityBacked(stateSelector = { flatPadCollider() }, eraseSelectedVanillaModels = true) {",
        "ENTITY_PLANT": "        entityBacked(stateSelector = { plantCollider() }, eraseSelectedVanillaModels = true) {",
    }
    for b in blocks:
        lines.append(f'    val {b["const"]} = {addon_name}.block("{b["id"]}") {{')
        lines.append("        behaviors(BlockDrops)")
        if b["rot_kind"]: lines.append(f'        stateProperties({b["rot_kind"]})')
        lines.append(f'        breakable(hardness = {b["hardness"]})')
        lines.append(f'        sounds({b["sound"]})')
        lines.append(hdr_map[b["backing"]])
        rmap = b["rot_map"]
        if b["rot_kind"] == "FACING_HORIZONTAL":
            lines.append("            when (getPropertyValueOrNull(FACING_HORIZONTAL)) {")
            for fk, en in [("east", "BlockFace.EAST"), ("south", "BlockFace.SOUTH"), ("west", "BlockFace.WEST")]:
                if fk in rmap: lines.append(f"                {en} -> {format_model_expr(rmap[fk])}")
            lines.append(f"                else -> {format_model_expr(rmap.get('north', next(iter(rmap.values()))))}")
            lines.append("            }")
        elif b["rot_kind"] == "FACING_CARTESIAN":
            lines.append("            when (getPropertyValueOrNull(FACING_CARTESIAN)) {")
            for fk, en in [("east", "BlockFace.EAST"), ("south", "BlockFace.SOUTH"), ("west", "BlockFace.WEST"), ("up", "BlockFace.UP"), ("down", "BlockFace.DOWN")]:
                if fk in rmap: lines.append(f"                {en} -> {format_model_expr(rmap[fk])}")
            lines.append(f"                else -> {format_model_expr(rmap.get('north', next(iter(rmap.values()))))}")
            lines.append("            }")
        elif b["rot_kind"] == "AXIS":
            lines.append("            when (getPropertyValueOrNull(AXIS)) {")
            for ak, en in [("x", "Axis.X"), ("z", "Axis.Z")]:
                if ak in rmap: lines.append(f"                {en} -> {format_model_expr(rmap[ak])}")
            lines.append(f"                else -> {format_model_expr(rmap.get('y', next(iter(rmap.values()))))}")
            lines.append("            }")
        else:
            lines.append(f"            {format_model_expr(rmap['default'])}")
        lines += ["        }", "    }", ""]
    lines += ["}", ""]
    (reg_dir / "Blocks.kt").write_text("\n".join(lines), encoding="utf-8")

    ilines = [
        f"package {pkg}.registry", "", f"import {pkg}.{addon_name}",
        "import xyz.xenondevs.nova.initialize.Init", "import xyz.xenondevs.nova.initialize.InitStage", "",
        "@Init(stage = InitStage.PRE_PACK)", "object Items {", "", "    // --- Block Items ---",
    ]
    for bi in block_items:
        if bi["model_ref"] is None:
            ilines.append(f'    val {bi["const"]} = {addon_name}.registerItem(Blocks.{bi["const"]})')
        else:
            ilines.append(f'    val {bi["const"]} = {addon_name}.item(Blocks.{bi["const"]}) {{')
            ilines.append(f'        modelDefinition {{ model = buildModel {{ getModel("{bi["model_ref"]}") }} }}')
            ilines.append("    }")
    ilines += ["", "    // --- Standalone Items ---"]
    for si in standalone_items:
        ilines.append(f'    val {si["const"]} = {addon_name}.item("{si["id"]}") {{')
        ilines.append(f'        modelDefinition {{ model = buildModel {{ getModel("{si["model_ref"]}") }} }}')
        ilines.append("    }")
    ilines += ["", "}", ""]
    (reg_dir / "Items.kt").write_text("\n".join(ilines), encoding="utf-8")

    bcounts = {}
    for b in blocks: bcounts[b["backing"]] = bcounts.get(b["backing"], 0) + 1
    print(f"\n=== {addon_name} ({ns}) ===")
    print(f"  Blocks: {len(blocks)} (skipped BER/fluid: {len(skipped_blocks)})")
    print(f"  Backing: {bcounts}")
    print(f"  Items: {len(block_items) + len(standalone_items)} ({len(block_items)} block items + {len(standalone_items)} standalone)")
    print(f"  Extracted: {copied_models} models, {copied_textures} textures")
    for b in blocks:
        print(f"    [{b['backing']:14s}] [{(b['rot_kind'] or 'STATIC'):17s}] {b['id']} (maxY={b['max_y']:.1f})")

def main():
    write_gradle_files()
    u = AssetUniverse()
    u.load_jar(MC_JAR, {"minecraft"})
    for m in MODS: u.load_jar(m["jar"], {m["ns"]})
    print(f"Loaded {len(u.models)} models and {len(u.textures)} textures into AssetUniverse.")
    for m in MODS: process_mod(m, u)

if __name__ == "__main__":
    main()
