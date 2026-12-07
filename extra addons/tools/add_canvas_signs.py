import json
import re
import zipfile
from pathlib import Path

ROOT = Path(r"C:\Users\tersl\IdeaProjects\DelightAddons")
FD_JAR = Path(r"C:\Users\tersl\Downloads\FarmersDelight-1.20.1-2.5.8+refabricated.jar")
FD_ASSETS = ROOT / "farmersdelight" / "src" / "main" / "resources" / "assets"
FD_REG = ROOT / "farmersdelight" / "src" / "main" / "kotlin" / "com" / "delightaddons" / "farmersdelight" / "registry"

COLORS = [
    None, "white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
    "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black",
]

TEMPLATE_STANDING = {
    "parent": "minecraft:block/block",
    "textures": {"particle": "#sign"},
    "elements": [
        {
            "from": [7.333, 0, 7.333],
            "to": [8.667, 9.333, 8.667],
            "faces": {
                "north": {"uv": [0.5, 8.0, 1.0, 15.0], "texture": "#sign"},
                "east":  {"uv": [1.0, 8.0, 1.5, 15.0], "texture": "#sign"},
                "south": {"uv": [1.5, 8.0, 2.0, 15.0], "texture": "#sign"},
                "west":  {"uv": [0.0, 8.0, 0.5, 15.0], "texture": "#sign"},
                "up":    {"uv": [0.5, 7.0, 1.0, 8.0],  "texture": "#sign"},
                "down":  {"uv": [1.0, 7.0, 1.5, 8.0],  "texture": "#sign"},
            },
        },
        {
            "from": [0, 9.333, 7.333],
            "to": [16, 17.333, 8.667],
            "faces": {
                "north": {"uv": [0.5, 1.0, 6.5, 7.0],  "texture": "#sign"},
                "east":  {"uv": [6.5, 1.0, 7.0, 7.0],  "texture": "#sign"},
                "south": {"uv": [7.0, 1.0, 13.0, 7.0], "texture": "#sign"},
                "west":  {"uv": [0.0, 1.0, 0.5, 7.0],  "texture": "#sign"},
                "up":    {"uv": [0.5, 0.0, 6.5, 1.0],  "texture": "#sign"},
                "down":  {"uv": [6.5, 0.0, 12.5, 1.0], "texture": "#sign"},
            },
        },
    ],
}

TEMPLATE_WALL = {
    "parent": "minecraft:block/block",
    "textures": {"particle": "#sign"},
    "elements": [
        {
            "from": [0, 4.333, 14.667],
            "to": [16, 12.333, 16.0],
            "faces": {
                "north": {"uv": [0.5, 1.0, 6.5, 7.0],  "texture": "#sign"},
                "east":  {"uv": [6.5, 1.0, 7.0, 7.0],  "texture": "#sign"},
                "south": {"uv": [7.0, 1.0, 13.0, 7.0], "texture": "#sign"},
                "west":  {"uv": [0.0, 1.0, 0.5, 7.0],  "texture": "#sign"},
                "up":    {"uv": [0.5, 0.0, 6.5, 1.0],  "texture": "#sign"},
                "down":  {"uv": [6.5, 0.0, 12.5, 1.0], "texture": "#sign"},
            },
        }
    ],
}

TEMPLATE_HANGING = {
    "parent": "minecraft:block/block",
    "textures": {"particle": "#sign"},
    "elements": [
        {
            "from": [1, 0, 7],
            "to": [15, 10, 9],
            "faces": {
                "north": {"uv": [0.5, 7.0, 4.0, 12.0], "texture": "#sign"},
                "east":  {"uv": [4.0, 7.0, 4.5, 12.0], "texture": "#sign"},
                "south": {"uv": [4.5, 7.0, 8.0, 12.0], "texture": "#sign"},
                "west":  {"uv": [0.0, 7.0, 0.5, 12.0], "texture": "#sign"},
                "up":    {"uv": [0.5, 6.0, 4.0, 7.0],  "texture": "#sign"},
                "down":  {"uv": [4.0, 6.0, 7.5, 7.0],  "texture": "#sign"},
            },
        },
        # Left chain (crossed planes at x=3, z=8)
        {
            "from": [1.5, 10, 8], "to": [4.5, 16, 8],
            "rotation": {"origin": [3, 13, 8], "axis": "y", "angle": 45},
            "faces": {
                "north": {"uv": [0.0, 3.0, 0.75, 6.0], "texture": "#sign"},
                "south": {"uv": [0.0, 3.0, 0.75, 6.0], "texture": "#sign"},
            },
        },
        {
            "from": [1.5, 10, 8], "to": [4.5, 16, 8],
            "rotation": {"origin": [3, 13, 8], "axis": "y", "angle": -45},
            "faces": {
                "north": {"uv": [1.5, 3.0, 2.25, 6.0], "texture": "#sign"},
                "south": {"uv": [1.5, 3.0, 2.25, 6.0], "texture": "#sign"},
            },
        },
        # Right chain (crossed planes at x=13, z=8)
        {
            "from": [11.5, 10, 8], "to": [14.5, 16, 8],
            "rotation": {"origin": [13, 13, 8], "axis": "y", "angle": 45},
            "faces": {
                "north": {"uv": [0.0, 3.0, 0.75, 6.0], "texture": "#sign"},
                "south": {"uv": [0.0, 3.0, 0.75, 6.0], "texture": "#sign"},
            },
        },
        {
            "from": [11.5, 10, 8], "to": [14.5, 16, 8],
            "rotation": {"origin": [13, 13, 8], "axis": "y", "angle": -45},
            "faces": {
                "north": {"uv": [1.5, 3.0, 2.25, 6.0], "texture": "#sign"},
                "south": {"uv": [1.5, 3.0, 2.25, 6.0], "texture": "#sign"},
            },
        },
    ],
}

TEMPLATE_HANGING_WALL = {
    "parent": "minecraft:block/block",
    "textures": {"particle": "#sign"},
    "elements": [
        # Top wooden bar poking out from +Z wall
        {
            "from": [6, 14, 0],
            "to": [10, 16, 16],
            "faces": {
                "west":  {"uv": [1.0, 2.0, 5.0, 3.0],  "texture": "#sign"},
                "east":  {"uv": [6.0, 2.0, 10.0, 3.0], "texture": "#sign"},
                "north": {"uv": [0.0, 2.0, 1.0, 3.0],  "texture": "#sign"},
                "south": {"uv": [5.0, 2.0, 6.0, 3.0],  "texture": "#sign"},
                "up":    {"uv": [1.0, 0.0, 5.0, 2.0],  "rotation": 90, "texture": "#sign"},
                "down":  {"uv": [5.0, 0.0, 9.0, 2.0],  "rotation": 90, "texture": "#sign"},
            },
        },
        # Hanging board perpendicular to wall
        {
            "from": [7, 0, 1],
            "to": [9, 10, 15],
            "faces": {
                "west":  {"uv": [0.5, 7.0, 4.0, 12.0], "texture": "#sign"},
                "east":  {"uv": [4.5, 7.0, 8.0, 12.0], "texture": "#sign"},
                "north": {"uv": [0.0, 7.0, 0.5, 12.0], "texture": "#sign"},
                "south": {"uv": [4.0, 7.0, 4.5, 12.0], "texture": "#sign"},
                "up":    {"uv": [0.5, 6.0, 4.0, 7.0],  "rotation": 90, "texture": "#sign"},
                "down":  {"uv": [4.0, 6.0, 7.5, 7.0],  "rotation": 90, "texture": "#sign"},
            },
        },
        # Front chain (x=8, z=3, y=10..14)
        {
            "from": [6.5, 10, 3], "to": [9.5, 14, 3],
            "rotation": {"origin": [8, 12, 3], "axis": "y", "angle": 45},
            "faces": {
                "north": {"uv": [0.0, 4.0, 0.75, 6.0], "texture": "#sign"},
                "south": {"uv": [0.0, 4.0, 0.75, 6.0], "texture": "#sign"},
            },
        },
        {
            "from": [6.5, 10, 3], "to": [9.5, 14, 3],
            "rotation": {"origin": [8, 12, 3], "axis": "y", "angle": -45},
            "faces": {
                "north": {"uv": [1.5, 4.0, 2.25, 6.0], "texture": "#sign"},
                "south": {"uv": [1.5, 4.0, 2.25, 6.0], "texture": "#sign"},
            },
        },
        # Back chain (x=8, z=13, y=10..14)
        {
            "from": [6.5, 10, 13], "to": [9.5, 14, 13],
            "rotation": {"origin": [8, 12, 13], "axis": "y", "angle": 45},
            "faces": {
                "north": {"uv": [0.0, 4.0, 0.75, 6.0], "texture": "#sign"},
                "south": {"uv": [0.0, 4.0, 0.75, 6.0], "texture": "#sign"},
            },
        },
        {
            "from": [6.5, 10, 13], "to": [9.5, 14, 13],
            "rotation": {"origin": [8, 12, 13], "axis": "y", "angle": -45},
            "faces": {
                "north": {"uv": [1.5, 4.0, 2.25, 6.0], "texture": "#sign"},
                "south": {"uv": [1.5, 4.0, 2.25, 6.0], "texture": "#sign"},
            },
        },
    ],
}


def main():
    # 1. Copy entity sign textures into textures/block/signs/ so blocks atlas stitches them automatically
    tex_out_root = FD_ASSETS / "textures" / "block" / "signs"
    tex_out_root.mkdir(parents=True, exist_ok=True)
    copied = 0
    with zipfile.ZipFile(FD_JAR, "r") as zf:
        prefix = "assets/farmersdelight/textures/entity/signs/"
        for name in sorted(zf.namelist()):
            if name.startswith(prefix) and name.endswith(".png"):
                rel = name[len(prefix):]
                out = tex_out_root / rel
                out.parent.mkdir(parents=True, exist_ok=True)
                out.write_bytes(zf.read(name))
                copied += 1
    print(f"Copied {copied} canvas sign textures to textures/block/signs/")

    # 2. Write 4 template models + 68 child block models (34 signs x 2 attachments)
    mdl_root = FD_ASSETS / "models" / "block"
    for fname, data in [
        ("template_canvas_sign.json", TEMPLATE_STANDING),
        ("template_canvas_wall_sign.json", TEMPLATE_WALL),
        ("template_hanging_canvas_sign.json", TEMPLATE_HANGING),
        ("template_hanging_canvas_wall_sign.json", TEMPLATE_HANGING_WALL),
    ]:
        (mdl_root / fname).write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")

    sign_entries = []  # (block_id, const, is_hanging, primary_model, wall_model)
    for color in COLORS:
        prefix_id = f"{color}_" if color else ""
        tex_suffix = f"_{color}" if color else ""

        # Standing / Wall sign
        sid = f"{prefix_id}canvas_sign"
        s_tex = f"farmersdelight:block/signs/canvas{tex_suffix}"
        (mdl_root / f"{sid}.json").write_text(
            json.dumps({"parent": "farmersdelight:block/template_canvas_sign", "textures": {"sign": s_tex}}, indent=2) + "\n",
            encoding="utf-8",
        )
        (mdl_root / f"{sid}_wall.json").write_text(
            json.dumps({"parent": "farmersdelight:block/template_canvas_wall_sign", "textures": {"sign": s_tex}}, indent=2) + "\n",
            encoding="utf-8",
        )
        sign_entries.append((sid, sid.upper(), False, f"farmersdelight:block/{sid}", f"farmersdelight:block/{sid}_wall"))

        # Hanging / Wall-Hanging sign
        hid = f"{prefix_id}hanging_canvas_sign"
        h_tex = f"farmersdelight:block/signs/hanging/canvas{tex_suffix}"
        (mdl_root / f"{hid}.json").write_text(
            json.dumps({"parent": "farmersdelight:block/template_hanging_canvas_sign", "textures": {"sign": h_tex}}, indent=2) + "\n",
            encoding="utf-8",
        )
        (mdl_root / f"{hid}_wall.json").write_text(
            json.dumps({"parent": "farmersdelight:block/template_hanging_canvas_wall_sign", "textures": {"sign": h_tex}}, indent=2) + "\n",
            encoding="utf-8",
        )
        sign_entries.append((hid, hid.upper(), True, f"farmersdelight:block/{hid}", f"farmersdelight:block/{hid}_wall"))

    sign_entries.sort(key=lambda x: x[0])

    # 3. Ensure lang/en_us.json has block.farmersdelight.<sign_id> for every sign
    lang_path = FD_ASSETS / "lang" / "en_us.json"
    lang = json.loads(lang_path.read_text(encoding="utf-8"))
    for sid, _, _, _, _ in sign_entries:
        bk = f"block.farmersdelight.{sid}"
        if bk not in lang:
            lang[bk] = lang.get(f"item.farmersdelight.{sid}", " ".join(w.capitalize() for w in sid.split("_")))
    lang_path.write_text(json.dumps(lang, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

    # 4. Patch FarmersDelight Blocks.kt to add FaceAttached + helper + all 34 sign blocks
    blocks_kt = FD_REG / "Blocks.kt"
    btxt = blocks_kt.read_text(encoding="utf-8")
    if "import org.bukkit.block.data.FaceAttachable" not in btxt:
        btxt = btxt.replace(
            "import org.bukkit.block.data.Bisected\n",
            "import org.bukkit.block.data.Bisected\nimport org.bukkit.block.data.FaceAttachable\n",
        )
    if "import xyz.xenondevs.nova.world.block.behavior.FaceAttached" not in btxt:
        btxt = btxt.replace(
            "import xyz.xenondevs.nova.world.block.behavior.BlockDrops\n",
            "import xyz.xenondevs.nova.world.block.behavior.BlockDrops\nimport xyz.xenondevs.nova.world.block.behavior.FaceAttached\n",
        )
    if "DefaultBlockStateProperties.ATTACH_FACE" not in btxt:
        btxt = btxt.replace(
            "import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AXIS\n",
            "import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE\nimport xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AXIS\n",
        )

    # Remove any previous sign section if re-run
    marker = "    // --- Canvas Signs (Standing, Wall & Hanging) ---\n"
    if marker in btxt:
        btxt = btxt[:btxt.index(marker)] + "}\n"

    sign_block_lines = [
        marker.rstrip("\n"),
        "    private fun canvasSignBlock(id: String, primaryModel: String, wallModel: String) =",
        "        FarmersDelight.block(id) {",
        "            behaviors(FaceAttached, BlockDrops)",
        "            breakable(hardness = 1.0)",
        "            sounds(SoundGroup.WOOD)",
        "            entityBacked(stateSelector = { plantCollider() }, eraseSelectedVanillaModels = true) {",
        "                val attachFace = getPropertyValueOrNull(ATTACH_FACE) ?: FaceAttachable.AttachedFace.FLOOR",
        "                val facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH",
        "                val isWall = attachFace == FaceAttachable.AttachedFace.WALL",
        "                val base = getModel(if (isWall) wallModel else primaryModel)",
        "                val rotY = if (isWall) {",
        "                    when (facing) {",
        "                        BlockFace.EAST -> -90.0",
        "                        BlockFace.SOUTH -> 180.0",
        "                        BlockFace.WEST -> 90.0",
        "                        else -> 0.0",
        "                    }",
        "                } else {",
        "                    when (facing) {",
        "                        BlockFace.NORTH -> 180.0",
        "                        BlockFace.EAST -> 90.0",
        "                        BlockFace.WEST -> -90.0",
        "                        else -> 0.0",
        "                    }",
        "                }",
        "                if (rotY != 0.0) base.rotateY(rotY) else base",
        "            }",
        "        }",
        "",
    ]
    for sid, const, _, p_mdl, w_mdl in sign_entries:
        sign_block_lines.append(f'    val {const} = canvasSignBlock("{sid}", "{p_mdl}", "{w_mdl}")')
    sign_block_lines += ["", "}", ""]

    btxt = btxt.rstrip()
    assert btxt.endswith("}")
    btxt = btxt[:-1] + "\n" + "\n".join(sign_block_lines)
    blocks_kt.write_text(btxt, encoding="utf-8")

    # 5. Patch FarmersDelight Items.kt so all 34 sign items bind to Blocks.<SIGN_CONST>
    items_kt = FD_REG / "Items.kt"
    itxt = items_kt.read_text(encoding="utf-8")
    replaced = 0
    for sid, const, _, _, _ in sign_entries:
        old = f'val {const} = FarmersDelight.item("{sid}") {{'
        new = f'val {const} = FarmersDelight.item(Blocks.{const}) {{'
        if old in itxt:
            itxt = itxt.replace(old, new, 1)
            replaced += 1
    items_kt.write_text(itxt, encoding="utf-8")
    print(f"Registered {len(sign_entries)} canvas sign blocks and linked {replaced} sign items!")


if __name__ == "__main__":
    main()
