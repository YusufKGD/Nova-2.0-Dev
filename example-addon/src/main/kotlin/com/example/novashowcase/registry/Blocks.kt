package com.example.novashowcase.registry

import com.example.novashowcase.NovaShowcase
import net.kyori.adventure.key.Key
import net.minecraft.tags.BlockTags
import org.bukkit.TreeType
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Door as BukkitDoor
import org.bukkit.block.data.type.Wall as BukkitWall
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.ShapedBackingPool
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.behavior.BerryBush
import xyz.xenondevs.nova.world.block.behavior.BlockDrops
import xyz.xenondevs.nova.world.block.behavior.Bouncy
import xyz.xenondevs.nova.world.block.behavior.Budding
import xyz.xenondevs.nova.world.block.behavior.Bush
import xyz.xenondevs.nova.world.block.behavior.Button
import xyz.xenondevs.nova.world.block.behavior.Crop
import xyz.xenondevs.nova.world.block.behavior.DirectionalAttached
import xyz.xenondevs.nova.world.block.behavior.Door
import xyz.xenondevs.nova.world.block.behavior.DoublePlant
import xyz.xenondevs.nova.world.block.behavior.DoubleWaterPlant
import xyz.xenondevs.nova.world.block.behavior.ExperienceDrops
import xyz.xenondevs.nova.world.block.behavior.Fence
import xyz.xenondevs.nova.world.block.behavior.FenceGate
import xyz.xenondevs.nova.world.block.behavior.FloatingPlant
import xyz.xenondevs.nova.world.block.behavior.Gravity
import xyz.xenondevs.nova.world.block.behavior.GrowingPlantBody
import xyz.xenondevs.nova.world.block.behavior.GrowingPlantHead
import xyz.xenondevs.nova.world.block.behavior.Hanging
import xyz.xenondevs.nova.world.block.behavior.Lantern
import xyz.xenondevs.nova.world.block.behavior.Leaves
import xyz.xenondevs.nova.world.block.behavior.LiquidSolidifiable
import xyz.xenondevs.nova.world.block.behavior.Multiface
import xyz.xenondevs.nova.world.block.behavior.NearLiquid
import xyz.xenondevs.nova.world.block.behavior.Pane
import xyz.xenondevs.nova.world.block.behavior.Pillar
import xyz.xenondevs.nova.world.block.behavior.PressurePlate
import xyz.xenondevs.nova.world.block.behavior.RedstoneLamp
import xyz.xenondevs.nova.world.block.behavior.Sapling
import xyz.xenondevs.nova.world.block.behavior.Sittable
import xyz.xenondevs.nova.world.block.behavior.Slab
import xyz.xenondevs.nova.world.block.behavior.Sofa
import xyz.xenondevs.nova.world.block.behavior.SofaShape
import xyz.xenondevs.nova.world.block.behavior.SpreadingSoil
import xyz.xenondevs.nova.world.block.behavior.Stackable
import xyz.xenondevs.nova.world.block.behavior.Stairs
import xyz.xenondevs.nova.world.block.behavior.Strippable
import xyz.xenondevs.nova.world.block.behavior.Trapdoor
import xyz.xenondevs.nova.world.block.behavior.VerticalCrop
import xyz.xenondevs.nova.world.block.behavior.Wall
import xyz.xenondevs.nova.world.block.behavior.WaterPlant
import xyz.xenondevs.nova.world.block.sound.SoundGroup
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_3
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_4
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.BERRIES
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DISTANCE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOOR_HINGE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.IN_WALL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.LIT
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.OPEN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.PERSISTENT
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.UP
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WALL_WEST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WEST
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.tool.VanillaToolCategories
import xyz.xenondevs.nova.world.item.tool.VanillaToolTiers

@Init(stage = InitStage.PRE_PACK)
object Blocks {

    private const val PALM_PLANKS_TEX = "novashowcase:block/palm_planks"
    private const val BLACK_SANDSTONE_TEX = "novashowcase:block/black_sandstone"
    private val STACK_COUNT_3 = IntProperty(Key.key("novashowcase", "count"), 1..3)

    // =========================================================================
    // PALM WOOD SET (Biomes O' Plenty textures — Real-First Backing States!)
    // =========================================================================

    val PALM_PLANKS = NovaShowcase.block("palm_planks") {
        behaviors(BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createCubeModel("block/palm_planks")
        }
    }

    val STRIPPED_PALM_LOG = NovaShowcase.block("stripped_palm_log") {
        behaviors(Pillar, BlockDrops)
        tags(BlockTypeTags.LOGS)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(2.0f)
        flammable(5, 5, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createPillarModel(end = "block/stripped_palm_log_top", side = "block/stripped_palm_log")
        }
    }

    val PALM_LOG = NovaShowcase.block("palm_log") {
        behaviors(Pillar, Strippable(STRIPPED_PALM_LOG), BlockDrops)
        tags(BlockTypeTags.LOGS)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(2.0f)
        flammable(5, 5, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createPillarModel(end = "block/palm_log_top", side = "block/palm_log")
        }
    }

    // Real-first Stairs: claims real cut_copper_stairs (masked to waxed), zero entities!
    val PALM_STAIRS = NovaShowcase.block("palm_stairs") {
        behaviors(Stairs, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.STAIRS) {
            createStairsModel("block/palm_planks")
        }
    }

    // Double slabs use real NOTE_BLOCK states; single slabs use shared petrified_oak_slab.
    val PALM_SLAB = NovaShowcase.block("palm_slab") {
        behaviors(Slab, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.SLAB) {
            createSlabModel("block/palm_planks")
        }
    }

    // Uses configured fence gate backing block (default crimson_fence_gate[powered=false]).
    val PALM_FENCE_GATE = NovaShowcase.block("palm_fence_gate") {
        behaviors(FenceGate, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.FENCE_GATE) {
            val facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            val open = getPropertyValueOrNull(OPEN) == true
            val inWall = getPropertyValueOrNull(IN_WALL) == true
            val parent = when {
                inWall && open -> "block/template_fence_gate_wall_open"
                inWall -> "block/template_fence_gate_wall"
                open -> "block/template_fence_gate_open"
                else -> "block/template_fence_gate"
            }
            val model = ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", parent),
                    textures = mapOf("texture" to Model.Texture(PALM_PLANKS_TEX))
                )
            )
            val rotY = when (facing) {
                BlockFace.SOUTH -> 0.0
                BlockFace.WEST -> 270.0
                BlockFace.NORTH -> 180.0
                BlockFace.EAST -> 90.0
                else -> 0.0
            }
            if (rotY != 0.0) model.rotateY(rotY, uvLock = true)
            model
        }
    }

    // Real-first Door: claims real iron_door[powered=true], zero entities, zero flicker!
    val PALM_DOOR = NovaShowcase.block("palm_door") {
        behaviors(Door, BlockDrops)
        breakable(hardness = 3.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.DOOR) {
            val facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.EAST
            val half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            val hinge = getPropertyValueOrNull(DOOR_HINGE) ?: BukkitDoor.Hinge.LEFT
            val open = getPropertyValueOrNull(OPEN) == true

            val halfKey = if (half == Bisected.Half.TOP) "top" else "bottom"
            val hingeKey = if (hinge == BukkitDoor.Hinge.RIGHT) "right" else "left"
            val openSuffix = if (open) "_open" else ""
            val parent = "block/door_${halfKey}_${hingeKey}${openSuffix}"

            val baseMcY = when (facing) {
                BlockFace.EAST -> 0
                BlockFace.SOUTH -> 90
                BlockFace.WEST -> 180
                BlockFace.NORTH -> 270
                else -> 0
            }
            val openOffset = when {
                !open -> 0
                hinge == BukkitDoor.Hinge.LEFT -> 90
                else -> 270
            }
            val mcY = (baseMcY + openOffset) % 360

            val model = ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", parent),
                    textures = mapOf(
                        "bottom" to Model.Texture("novashowcase:block/palm_door_bottom"),
                        "top" to Model.Texture("novashowcase:block/palm_door_top")
                    )
                )
            )
            if (mcY != 0) model.rotateY(-mcY.toDouble(), uvLock = false)
            model
        }
    }

    // Uses impossible iron_trapdoor states (powered == !open), zero vanilla iron trapdoors affected!
    val PALM_TRAPDOOR = NovaShowcase.block("palm_trapdoor") {
        behaviors(Trapdoor, BlockDrops)
        breakable(hardness = 3.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.TRAPDOOR) {
            val facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            val half = getPropertyValueOrNull(HALF) ?: Bisected.Half.BOTTOM
            val open = getPropertyValueOrNull(OPEN) == true
            val parent = when {
                open -> "block/template_orientable_trapdoor_open"
                half == Bisected.Half.TOP -> "block/template_orientable_trapdoor_top"
                else -> "block/template_orientable_trapdoor_bottom"
            }
            val model = ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", parent),
                    textures = mapOf("texture" to Model.Texture("novashowcase:block/palm_trapdoor"))
                )
            )
            val rotY = when (facing) {
                BlockFace.NORTH -> 0.0
                BlockFace.EAST -> 270.0
                BlockFace.SOUTH -> 180.0
                BlockFace.WEST -> 90.0
                else -> 0.0
            }
            if (rotY != 0.0) model.rotateY(rotY, uvLock = false)
            model
        }
    }

    val PALM_FENCE = NovaShowcase.block("palm_fence") {
        behaviors(Fence, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = Fence.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val builder = ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/fence_post"),
                    textures = mapOf("texture" to Model.Texture(PALM_PLANKS_TEX))
                )
            )

            fun addSide(rotY: Double) {
                val side = ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "novashowcase", "block/fence_side"),
                        textures = mapOf("texture" to Model.Texture(PALM_PLANKS_TEX))
                    )
                )
                if (rotY != 0.0) side.rotateY(rotY, uvLock = true)
                builder.add(side)
            }

            if (getPropertyValueOrNull(NORTH) == true) addSide(0.0)
            if (getPropertyValueOrNull(EAST) == true) addSide(270.0)
            if (getPropertyValueOrNull(SOUTH) == true) addSide(180.0)
            if (getPropertyValueOrNull(WEST) == true) addSide(90.0)
            builder
        }
    }

    val PALM_BUTTON = NovaShowcase.block("palm_button") {
        behaviors(Button, BlockDrops)
        breakable(hardness = 0.5, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(0.5f)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = Button.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val attachFace = getPropertyValueOrNull(ATTACH_FACE) ?: FaceAttachable.AttachedFace.WALL
            val facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            val powered = getPropertyValueOrNull(POWERED) == true
            val parent = if (powered) "block/button_pressed" else "block/button"

            val model = ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", parent),
                    textures = mapOf("texture" to Model.Texture(PALM_PLANKS_TEX))
                )
            )
            val xRot = when (attachFace) {
                FaceAttachable.AttachedFace.FLOOR -> 0.0
                FaceAttachable.AttachedFace.WALL -> 90.0
                FaceAttachable.AttachedFace.CEILING -> 180.0
            }
            val effectiveFacing = if (attachFace == FaceAttachable.AttachedFace.CEILING) facing.oppositeFace else facing
            val rotY = when (effectiveFacing) {
                BlockFace.NORTH -> 0.0
                BlockFace.EAST -> 270.0
                BlockFace.SOUTH -> 180.0
                BlockFace.WEST -> 90.0
                else -> 0.0
            }
            if (xRot != 0.0) model.rotateX(xRot, uvLock = true)
            if (rotY != 0.0) model.rotateY(rotY, uvLock = true)
            model
        }
    }

    val PALM_PRESSURE_PLATE = NovaShowcase.block("palm_pressure_plate") {
        behaviors(PressurePlate, BlockDrops)
        breakable(hardness = 0.5, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(0.5f)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = PressurePlate.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val powered = getPropertyValueOrNull(POWERED) == true
            val parent = if (powered) "block/pressure_plate_down" else "block/pressure_plate_up"
            ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", parent),
                    textures = mapOf("texture" to Model.Texture(PALM_PLANKS_TEX))
                )
            )
        }
    }

    // Real Leaves backing state (Nova native BackingStateCategory.LEAVES — zero entities!)
    val PALM_LEAVES: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> =
        NovaShowcase.block("palm_leaves") {
            behaviors(Leaves.withLazyDrops(saplingProvider = { Items.PALM_SAPLING }, saplingChance = 0.08))
            breakable(hardness = 0.2, toolCategories = setOf(VanillaToolCategories.HOE, VanillaToolCategories.SHEARS))
            explosionResistance(0.2f)
            flammable(30, 60, ignitedByLava = true)
            sounds(SoundGroup.GRASS)
            stateBacked(BackingStateCategory.LEAVES) {
                createLeavesModel("block/palm_leaves")
            }
        }

    // Real Sapling backing state (stage=1 -> overflows to pitcher_crop[half=upper, age=4])
    val PALM_SAPLING: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> =
        NovaShowcase.block("palm_sapling") {
            behaviors(
                Sapling.ofCustomTree(eventTreeType = TreeType.JUNGLE) {
                    val trunkHeight = random.nextInt(5, 8)
                    for (y in 1..trunkHeight) {
                        if (!canReplace(0, y, 0)) return@ofCustomTree false
                    }
                    val logData = PALM_LOG.get().createBlockData()
                    val leafBase = (PALM_LEAVES.get().createBlockData() as NovaBlockState).clone().apply {
                        this[PERSISTENT] = false
                        this[DISTANCE] = 1
                    }
                    val leafOuter = leafBase.clone().apply { this[DISTANCE] = 2 }
                    for (y in 0 until trunkHeight) {
                        set(0, y, 0, logData, onlyIfReplaceable = (y > 0))
                    }
                    set(0, trunkHeight, 0, leafBase)
                    for (dx in -1..1) {
                        for (dz in -1..1) {
                            if (dx != 0 || dz != 0) {
                                set(dx, trunkHeight, dz, leafBase)
                            }
                        }
                    }
                    for ([dx, dz] in listOf(2 to 0, -2 to 0, 0 to 2, 0 to -2)) {
                        set(dx, trunkHeight, dz, leafOuter)
                        set(dx, trunkHeight - 1, dz, leafOuter)
                    }
                    true
                },
                BlockDrops
            )
            breakable(hardness = 0.0)
            sounds(SoundGroup.GRASS)
            stateBacked(BackingStateCategory.SAPLING) {
                createCrossModel("block/palm_sapling")
            }
        }

    // =========================================================================
    // ORES, STONE, GRAVITY, CRYSTALS, PANES, LANTERN & SPREADING SOIL
    // =========================================================================

    val TOPAZ_ORE = NovaShowcase.block("topaz_ore") {
        behaviors(BlockDrops, ExperienceDrops(3..7))
        breakable(
            hardness = 3.0,
            toolCategories = setOf(VanillaToolCategories.PICKAXE),
            toolTier = VanillaToolTiers.IRON,
            requiresToolForDrops = true
        )
        explosionResistance(3.0f)
        sounds(SoundGroup.STONE)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createCubeModel("block/topaz_ore")
        }
    }

    val DEEPSLATE_TOPAZ_ORE = NovaShowcase.block("deepslate_topaz_ore") {
        behaviors(BlockDrops, ExperienceDrops(3..7))
        breakable(
            hardness = 4.5,
            toolCategories = setOf(VanillaToolCategories.PICKAXE),
            toolTier = VanillaToolTiers.IRON,
            requiresToolForDrops = true
        )
        explosionResistance(3.0f)
        sounds(SoundGroup.DEEPSLATE)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createCubeModel("block/deepslate_topaz_ore")
        }
    }

    val BLACK_SANDSTONE = NovaShowcase.block("black_sandstone") {
        behaviors(BlockDrops, Bouncy(bounceStrength = 0.85, fallDamageMultiplier = 0.0))
        breakable(hardness = 1.2, toolCategories = setOf(VanillaToolCategories.PICKAXE))
        explosionResistance(1.2f)
        sounds(SoundGroup.STONE)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/cube_bottom_top"),
                    textures = mapOf(
                        "top" to Model.Texture("novashowcase:block/black_sandstone_top"),
                        "bottom" to Model.Texture("novashowcase:block/black_sandstone_bottom"),
                        "side" to Model.Texture(BLACK_SANDSTONE_TEX)
                    )
                )
            )
        }
    }

    val BLACK_SAND = NovaShowcase.block("black_sand") {
        behaviors(Gravity(), LiquidSolidifiable(BLACK_SANDSTONE), BlockDrops)
        breakable(hardness = 0.5, toolCategories = setOf(VanillaToolCategories.SHOVEL))
        explosionResistance(0.5f)
        sounds(SoundGroup.SAND)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createCubeModel("block/black_sand")
        }
    }

    val BLACK_SANDSTONE_WALL = NovaShowcase.block("black_sandstone_wall") {
        behaviors(Wall, BlockDrops)
        breakable(
            hardness = 1.5,
            toolCategories = setOf(VanillaToolCategories.PICKAXE),
            toolTier = VanillaToolTiers.WOOD,
            requiresToolForDrops = true
        )
        explosionResistance(6.0f)
        sounds(SoundGroup.STONE)
        entityBacked(
            stateSelector = Wall.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val parts = ArrayList<ModelBuilder>()

            if (getPropertyValueOrNull(UP) != false) {
                parts += ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "block/template_wall_post"),
                        textures = mapOf("wall" to Model.Texture(BLACK_SANDSTONE_TEX))
                    )
                )
            }

            fun addSide(height: BukkitWall.Height?, rotY: Double) {
                val parent = when (height) {
                    BukkitWall.Height.LOW -> "block/template_wall_side"
                    BukkitWall.Height.TALL -> "block/template_wall_side_tall"
                    else -> return
                }
                val part = ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", parent),
                        textures = mapOf("wall" to Model.Texture(BLACK_SANDSTONE_TEX))
                    )
                )
                if (rotY != 0.0) part.rotateY(rotY, uvLock = true)
                parts += part
            }

            addSide(getPropertyValueOrNull(WALL_NORTH), 0.0)
            addSide(getPropertyValueOrNull(WALL_EAST), 270.0)
            addSide(getPropertyValueOrNull(WALL_SOUTH), 180.0)
            addSide(getPropertyValueOrNull(WALL_WEST), 90.0)

            val first = parts.firstOrNull() ?: ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/template_wall_post"),
                    textures = mapOf("wall" to Model.Texture(BLACK_SANDSTONE_TEX))
                )
            )
            for (i in 1..<parts.size) {
                first.add(parts[i])
            }
            first
        }
    }

    // Real-first 6-direction cluster: claims real lightning_rod[powered=false], zero entities!
    val ROSE_QUARTZ_CLUSTER = NovaShowcase.block("rose_quartz_cluster") {
        behaviors(DirectionalAttached(sixDirections = true), BlockDrops)
        breakable(hardness = 1.5, toolCategories = setOf(VanillaToolCategories.PICKAXE))
        lightEmission(7)
        sounds(SoundGroup.AMETHYST_CLUSTER)
        shapedBacked(ShapedBackingPool.DIRECTIONAL_ROD) {
            val model = createCrossModel("block/rose_quartz_cluster")
            when (getPropertyValueOrNull(FACING_CARTESIAN) ?: BlockFace.UP) {
                BlockFace.DOWN -> model.rotateX(180.0, uvLock = false)
                BlockFace.NORTH -> model.rotateX(90.0, uvLock = false)
                BlockFace.SOUTH -> {
                    model.rotateX(90.0, uvLock = false); model.rotateY(180.0, uvLock = false)
                }

                BlockFace.EAST -> {
                    model.rotateX(90.0, uvLock = false); model.rotateY(270.0, uvLock = false)
                }

                BlockFace.WEST -> {
                    model.rotateX(90.0, uvLock = false); model.rotateY(90.0, uvLock = false)
                }

                else -> Unit
            }
            model
        }
    }

    // Budding crystal block that grows ROSE_QUARTZ_CLUSTER on all 6 faces
    val ROSE_QUARTZ_BLOCK = NovaShowcase.block("rose_quartz_block") {
        behaviors(Budding(stages = listOf(ROSE_QUARTZ_CLUSTER)), BlockDrops)
        breakable(hardness = 1.5, toolCategories = setOf(VanillaToolCategories.PICKAXE))
        explosionResistance(1.5f)
        sounds(SoundGroup.AMETHYST)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createCubeModel("block/rose_quartz_block")
        }
    }

    // Real-first Pane: claims real copper_bars (masked to waxed), zero entities!
    val REDWOOD_PANE = NovaShowcase.block("redwood_pane") {
        behaviors(Pane, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(2.0f)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.PANE) {
            val tex = "novashowcase:block/redwood_planks"
            val builder = ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/template_glass_pane_post"),
                    textures = mapOf("pane" to Model.Texture(tex), "edge" to Model.Texture(tex))
                )
            )

            fun addSide(rotY: Double) {
                val side = ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "block/template_glass_pane_side"),
                        textures = mapOf("pane" to Model.Texture(tex), "edge" to Model.Texture(tex))
                    )
                )
                if (rotY != 0.0) side.rotateY(rotY, uvLock = true)
                builder.add(side)
            }
            if (getPropertyValueOrNull(NORTH) == true) addSide(0.0)
            if (getPropertyValueOrNull(EAST) == true) addSide(270.0)
            if (getPropertyValueOrNull(SOUTH) == true) addSide(180.0)
            if (getPropertyValueOrNull(WEST) == true) addSide(90.0)
            builder
        }
    }

    // Real-first Lantern: claims real copper_lantern (masked to waxed), zero entities!
    val GLOWING_LANTERN = NovaShowcase.block("glowing_lantern") {
        behaviors(Lantern, BlockDrops)
        breakable(hardness = 1.5, toolCategories = setOf(VanillaToolCategories.PICKAXE))
        lightEmission(15)
        sounds(SoundGroup.LANTERN)
        shapedBacked(ShapedBackingPool.LANTERN) {
            createCrossModel("block/blackstone_bulb")
        }
    }

    // Redstone-activated glowing sphalerite lamp (real NOTE_BLOCK)
    val SPHALERITE_LAMP = NovaShowcase.block("sphalerite_lamp") {
        behaviors(RedstoneLamp, BlockDrops)
        breakable(hardness = 3.0, toolCategories = setOf(VanillaToolCategories.PICKAXE))
        lightEmission { if (getPropertyValueOrNull(LIT) == true) 15 else 0 }
        sounds(SoundGroup.STONE)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            val lit = getPropertyValueOrNull(LIT) == true
            createCubeModel(if (lit) "block/potent_sphalerite" else "block/sphalerite")
        }
    }

    // Spreading grass soil (real NOTE_BLOCK)
    val ORIGIN_GRASS = NovaShowcase.block("origin_grass") {
        behaviors(SpreadingSoil(baseBlock = BlockTypeEntries.DIRT), BlockDrops)
        breakable(hardness = 0.6, toolCategories = setOf(VanillaToolCategories.SHOVEL))
        sounds(SoundGroup.GRASS)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/cube_bottom_top"),
                    textures = mapOf(
                        "top" to Model.Texture("novashowcase:block/origin_grass_block_top"),
                        "bottom" to Model.Texture("minecraft:block/dirt"),
                        "side" to Model.Texture("novashowcase:block/origin_grass_block_side")
                    )
                )
            )
        }
    }

    // =========================================================================
    // ALL PLANT TYPES — SHARED PLANT SOLUTIONS & REAL-FIRST BACKING STATES
    // =========================================================================

    // 1. Short Flowers (Bush) -> shared torchflower_crop[age=1] collider
    val GLOWFLOWER = NovaShowcase.block("glowflower") {
        behaviors(Bush, BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(8)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = Bush.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/glowflower")
        }
    }

    val ORANGE_COSMOS = NovaShowcase.block("orange_cosmos") {
        behaviors(Bush, BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = Bush.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/orange_cosmos")
        }
    }

    // 2. Tall 2-Block Flowers (DoublePlant with bonemeal clone) -> shared torchflower_crop[age=1]
    val BLUE_HYDRANGEA = NovaShowcase.block("blue_hydrangea") {
        behaviors(DoublePlant(bonemealClone = true), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = DoublePlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            createCrossModel(if (half == Bisected.Half.TOP) "block/blue_hydrangea_top" else "block/blue_hydrangea_bottom")
        }
    }

    val ICY_IRIS = NovaShowcase.block("icy_iris") {
        behaviors(DoublePlant(bonemealClone = true), BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(7)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = DoublePlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            createCrossModel(if (half == Bisected.Half.TOP) "block/icy_iris_top" else "block/icy_iris_bottom")
        }
    }

    // 3. Growable Crop (Flora Pineapple) -> TRIPWIRE_ATTACHED (young) + TRIPWIRE_UNATTACHED (grown), zero entities!
    val PINEAPPLE_CROP = NovaShowcase.block("pineapple_crop") {
        behaviors(Crop(agePropertyProvider = { AGE_4 }, bonemealGrowthRange = 1..2))
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        stateBacked(categorySelector = Crop.backingCategories(ageProperty = { AGE_4 })) {
            val stage = ((getPropertyValueOrNull(AGE_4) ?: 0) + 1).coerceIn(1, 5)
            if (stage <= 3) {
                createCrossModel("block/pineapple_plant_stage$stage")
            } else {
                getModel("novashowcase:block/pineapple_plant_stage$stage")
            }
        }
    }

    // 4. Re-harvestable Berry Bush (Flora Strawberry) -> TRIPWIRE_ATTACHED (stage 0) + TRIPWIRE_UNATTACHED (stages 1..3), zero entities!
    val STRAWBERRY_BUSH: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> =
        NovaShowcase.block("strawberry_bush") {
            behaviors(
                BerryBush(
                    agePropertyProvider = { AGE_3 },
                    harvestMinAge = 2,
                    replantAge = 1,
                    damageAmount = 0.5
                ) { _, state ->
                    val count = if ((state[AGE_3] ?: 0) >= 3) 3 else 1
                    listOf(Items.STRAWBERRY.get().createItemStack(count))
                }
            )
            breakable(hardness = 0.0)
            sounds(SoundGroup.SWEET_BERRY_BUSH)
            stateBacked(categorySelector = BerryBush.backingCategories()) {
                val age = (getPropertyValueOrNull(AGE_3) ?: 0).coerceIn(0, 3)
                createCrossModel("block/strawberry_bush_stage$age")
            }
        }

    // 5. Simple Underwater Plants (WaterPlant & DoubleWaterPlant) -> real KELP (age=1..25 masked to age=0), zero entities!
    val TALL_WATERGRASS = NovaShowcase.block("tall_watergrass") {
        behaviors(DoubleWaterPlant, BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.WET_GRASS)
        stateBacked(BackingStateCategory.KELP) {
            val half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            createCrossModel(if (half == Bisected.Half.TOP) "block/watergrass_top" else "block/watergrass_bottom")
        }
    }

    val WATERGRASS = NovaShowcase.block("watergrass") {
        behaviors(WaterPlant(bonemealGrowInto = TALL_WATERGRASS), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.WET_GRASS)
        stateBacked(BackingStateCategory.KELP) {
            createCrossModel("block/watergrass_bottom")
        }
    }

    // 6. Floating Plants (Water Surface & Lava Surface)
    val WATERLILY = NovaShowcase.block("waterlily") {
        behaviors(FloatingPlant(onWater = true, onLava = false), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.LILY_PAD)
        entityBacked(
            stateSelector = FloatingPlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/waterlily_outer")
        }
    }

    val BURNING_LOTUS = NovaShowcase.block("burning_lotus") {
        behaviors(FloatingPlant(onWater = false, onLava = true, allowIce = false), BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(10)
        sounds(SoundGroup.NETHER_SPROUTS)
        entityBacked(
            stateSelector = FloatingPlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/burning_blossom")
        }
    }

    // 7. Near-Liquid Sugar Cane & Cactus Vertical Crops -> real SUGAR_CANE / CACTUS (overflow to pitcher_crop top)
    val CATTAIL_REED = NovaShowcase.block("cattail_reed") {
        behaviors(
            NearLiquid(onWater = true, onLava = false, stackable = true),
            VerticalCrop(maxHeight = 4, bonemealGrow = true),
            BlockDrops
        )
        breakable(hardness = 0.0)
        sounds(SoundGroup.GRASS)
        stateBacked(BackingStateCategory.SUGAR_CANE) {
            createCrossModel("block/cattail_top")
        }
    }

    val TINY_DESERT_CACTUS = NovaShowcase.block("tiny_desert_cactus") {
        behaviors(
            NearLiquid(
                onWater = false,
                onLava = true,
                allowIce = false,
                stackable = true,
                allowedSoilTags = setOf(BlockTags.SAND, BlockTags.BASE_STONE_NETHER, BlockTags.SUBSTRATE_OVERWORLD)
            ),
            VerticalCrop(maxHeight = 3, bonemealGrow = true, contactDamage = 1.0),
            BlockDrops
        )
        breakable(hardness = 0.4)
        sounds(SoundGroup.WOOL)
        stateBacked(BackingStateCategory.CACTUS) {
            createCrossModel("block/tiny_cactus")
        }
    }

    // 8. Underwater Growing Kelp (Head + Body) -> real KELP[age=1..25], zero entities!
    val SEA_OATS_KELP: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> =
        NovaShowcase.block("sea_oats_kelp") {
            behaviors(
                GrowingPlantHead(
                    bodyBlockProvider = { SEA_OATS_KELP_PLANT },
                    direction = BlockFace.UP,
                    underwaterOnly = true,
                    maxHeight = 12,
                    bonemealMode = GrowingPlantHead.BonemealMode.GROW_STEM
                ),
                BlockDrops
            )
            breakable(hardness = 0.0)
            sounds(SoundGroup.WET_GRASS)
            stateBacked(BackingStateCategory.KELP) {
                createCrossModel("block/sea_oats_top")
            }
        }

    val SEA_OATS_KELP_PLANT = NovaShowcase.block("sea_oats_kelp_plant") {
        behaviors(
            GrowingPlantBody(
                headBlockProvider = { SEA_OATS_KELP },
                direction = BlockFace.UP,
                underwaterOnly = true,
                bonemealMode = GrowingPlantHead.BonemealMode.GROW_STEM
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        sounds(SoundGroup.WET_GRASS)
        stateBacked(BackingStateCategory.KELP) {
            createCrossModel("block/sea_oats_bottom")
        }
    }

    // 9. Hanging Glow Vine (Biomes O' Plenty Lumaloop) -> real CAVE_VINES[age=1..24], zero entities!
    val LUMALOOP_VINE: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> =
        NovaShowcase.block("lumaloop_vine") {
            behaviors(
                GrowingPlantHead(
                    bodyBlockProvider = { LUMALOOP_VINE_PLANT },
                    direction = BlockFace.DOWN,
                    underwaterOnly = false,
                    climbable = true,
                    hasBerries = true,
                    harvestBerries = { _, _ -> listOf(Items.STRAWBERRY.get().createItemStack()) }
                ),
                BlockDrops
            )
            breakable(hardness = 0.0)
            lightEmission { if (getPropertyValueOrNull(BERRIES) == true) 14 else 0 }
            sounds(SoundGroup.CAVE_VINES)
            stateBacked(BackingStateCategory.CAVE_VINES) {
                createCrossModel(if (getPropertyValueOrNull(BERRIES) == true) "block/lumaloop_lit" else "block/lumaloop")
            }
        }

    val LUMALOOP_VINE_PLANT = NovaShowcase.block("lumaloop_vine_plant") {
        behaviors(
            GrowingPlantBody(
                headBlockProvider = { LUMALOOP_VINE },
                direction = BlockFace.DOWN,
                underwaterOnly = false,
                climbable = true,
                hasBerries = true,
                harvestBerries = { _, _ -> listOf(Items.STRAWBERRY.get().createItemStack()) }
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        lightEmission { if (getPropertyValueOrNull(BERRIES) == true) 14 else 0 }
        sounds(SoundGroup.CAVE_VINES)
        stateBacked(BackingStateCategory.CAVE_VINES) {
            createCrossModel(if (getPropertyValueOrNull(BERRIES) == true) "block/lumaloop_plant_lit" else "block/lumaloop_plant")
        }
    }

    // 10. Ceiling-Hanging Stackable Moss (Biomes O' Plenty Spanish Moss) -> real WEEPING_VINES[age=1..25], zero entities!
    val SPANISH_MOSS = NovaShowcase.block("spanish_moss") {
        behaviors(Hanging(stackable = true, maxStackHeight = 3), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.HANGING_ROOTS)
        stateBacked(BackingStateCategory.WEEPING_VINES) {
            createCrossModel("block/spanish_moss")
        }
    }

    // 11. Multi-Face Spreading Plant (Biomes O' Plenty Barnacles)
    val BARNACLES = NovaShowcase.block("barnacles") {
        behaviors(
            Multiface(allowVerticalFaces = true, climbable = true, waterloggable = true, bonemealSpread = true),
            BlockDrops
        )
        breakable(hardness = 0.2)
        sounds(SoundGroup.GLOW_LICHEN)
        entityBacked(
            stateSelector = Multiface.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/barnacles")
        }
    }

    // 12. Stackable Ground Clover Patch (Biomes O' Plenty Clover) -> real TRIPWIRE_ATTACHED, zero entities!
    val CLOVER_PATCH = NovaShowcase.block("clover_patch") {
        behaviors(Stackable(countPropertyProvider = { STACK_COUNT_3 }), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.GRASS)
        stateBacked(BackingStateCategory.TRIPWIRE_ATTACHED) {
            createCrossModel("block/clover")
        }
    }

    // =========================================================================
    // REAL MINEABLE BLOCK-BASED SEATING (No chair/sofa in mod packs -> fallback 3D models)
    // =========================================================================

    val WOODEN_CHAIR = NovaShowcase.block("wooden_chair") {
        stateProperties(FACING_HORIZONTAL)
        behaviors(Sittable(seatHeight = 0.5), BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(2.0f)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = { BlockTypeEntries.PETRIFIED_OAK_SLAB.get().createBlockData() },
            eraseSelectedVanillaModels = true
        ) {
            val model = getModel("novashowcase:block/wooden_chair")
            val rotY = when (getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH) {
                BlockFace.NORTH -> 0.0
                BlockFace.EAST -> 270.0
                BlockFace.SOUTH -> 180.0
                BlockFace.WEST -> 90.0
                else -> 0.0
            }
            if (rotY != 0.0) model.rotateY(rotY, uvLock = false)
            model
        }
    }

    val COZY_SOFA = NovaShowcase.block("cozy_sofa") {
        behaviors(Sofa, Sittable(seatHeight = 0.55), BlockDrops)
        breakable(hardness = 1.5, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(1.5f)
        sounds(SoundGroup.WOOL)
        entityBacked(
            stateSelector = Sofa.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val shape = getPropertyValueOrNull(Sofa.SHAPE) ?: SofaShape.STRAIGHT
            val model = getModel(
                if (shape == SofaShape.STRAIGHT) "novashowcase:block/sofa" else "novashowcase:block/sofa_inner"
            )
            val baseRot = when (getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH) {
                BlockFace.NORTH -> 0.0
                BlockFace.EAST -> 270.0
                BlockFace.SOUTH -> 180.0
                BlockFace.WEST -> 90.0
                else -> 0.0
            }
            val extra = if (shape == SofaShape.INNER_LEFT) 90.0 else 0.0
            val rotY = (baseRot + extra) % 360.0
            if (rotY != 0.0) model.rotateY(rotY, uvLock = false)
            model
        }
    }

}
