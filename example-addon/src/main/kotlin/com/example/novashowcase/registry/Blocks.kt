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
import xyz.xenondevs.nova.resources.builder.model.Model
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.behavior.AttachedStem
import xyz.xenondevs.nova.world.block.behavior.BerryBush
import xyz.xenondevs.nova.world.block.behavior.BlockDrops
import xyz.xenondevs.nova.world.block.behavior.Bouncy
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
import xyz.xenondevs.nova.world.block.behavior.Pillar
import xyz.xenondevs.nova.world.block.behavior.PressurePlate
import xyz.xenondevs.nova.world.block.behavior.RedstoneLamp
import xyz.xenondevs.nova.world.block.behavior.Sapling
import xyz.xenondevs.nova.world.block.behavior.Sittable
import xyz.xenondevs.nova.world.block.behavior.Slab
import xyz.xenondevs.nova.world.block.behavior.Sofa
import xyz.xenondevs.nova.world.block.behavior.SofaShape
import xyz.xenondevs.nova.world.block.behavior.Stackable
import xyz.xenondevs.nova.world.block.behavior.Stairs
import xyz.xenondevs.nova.world.block.behavior.Stem
import xyz.xenondevs.nova.world.block.behavior.Strippable
import xyz.xenondevs.nova.world.block.behavior.Toggleable
import xyz.xenondevs.nova.world.block.behavior.Trapdoor
import xyz.xenondevs.nova.world.block.behavior.VerticalCrop
import xyz.xenondevs.nova.world.block.behavior.Wall
import xyz.xenondevs.nova.world.block.behavior.WaterPlant
import xyz.xenondevs.nova.world.block.sound.SoundGroup
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_2
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_3
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_7
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.BERRIES
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DISTANCE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOOR_HINGE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOWN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HANGING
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
    private const val DEEPSLATE_TOPAZ_TEX = "novashowcase:block/deepslate_topaz_ore"
    private val STACK_COUNT_3 = IntProperty(Key.key("novashowcase", "count"), 1..3)
    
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
    
    val PALM_STAIRS = NovaShowcase.block("palm_stairs") {
        behaviors(Stairs, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = Stairs.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createStairsModel("block/palm_planks")
        }
    }
    
    val PALM_SLAB = NovaShowcase.block("palm_slab") {
        behaviors(Slab, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        hybridBacked(
            useStateBacked = Slab.isDouble,
            category = BackingStateCategory.NOTE_BLOCK,
            stateSelector = Slab.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createSlabModel("block/palm_planks")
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
    
    val PALM_FENCE_GATE = NovaShowcase.block("palm_fence_gate") {
        behaviors(FenceGate, BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        flammable(5, 20, ignitedByLava = true)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = FenceGate.collider(),
            eraseSelectedVanillaModels = true
        ) {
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
    
    val PALM_DOOR = NovaShowcase.block("palm_door") {
        behaviors(Door, BlockDrops)
        breakable(hardness = 3.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = Door.collider(),
            eraseSelectedVanillaModels = true
        ) {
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
    
    val PALM_TRAPDOOR = NovaShowcase.block("palm_trapdoor") {
        behaviors(Trapdoor, BlockDrops)
        breakable(hardness = 3.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(3.0f)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = Trapdoor.collider(),
            eraseSelectedVanillaModels = true
        ) {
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
    
    val DEEPSLATE_TOPAZ_WALL = NovaShowcase.block("deepslate_topaz_wall") {
        behaviors(Wall, BlockDrops)
        breakable(
            hardness = 3.5,
            toolCategories = setOf(VanillaToolCategories.PICKAXE),
            toolTier = VanillaToolTiers.WOOD,
            requiresToolForDrops = true
        )
        explosionResistance(6.0f)
        sounds(SoundGroup.DEEPSLATE)
        entityBacked(
            stateSelector = Wall.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val parts = ArrayList<ModelBuilder>()
            
            if (getPropertyValueOrNull(UP) != false) {
                parts += ModelBuilder(
                    Model(
                        parent = ResourcePath(ResourceType.Model, "minecraft", "block/template_wall_post"),
                        textures = mapOf("wall" to Model.Texture(DEEPSLATE_TOPAZ_TEX))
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
                        textures = mapOf("wall" to Model.Texture(DEEPSLATE_TOPAZ_TEX))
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
                    textures = mapOf("wall" to Model.Texture(DEEPSLATE_TOPAZ_TEX))
                )
            )
            for (i in 1..<parts.size) {
                first.add(parts[i])
            }
            first
        }
    }
    
    // =========================================================================
    // FULL PALM TREE LIFECYCLE (Leaves + Custom Tree Sapling)
    // =========================================================================
    
    val PALM_LEAVES: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> = NovaShowcase.block("palm_leaves") {
        behaviors(Leaves.withLazyDrops(saplingProvider = { Items.PALM_SAPLING }, saplingChance = 0.08))
        breakable(hardness = 0.2, toolCategories = setOf(VanillaToolCategories.HOE, VanillaToolCategories.SHEARS))
        explosionResistance(0.2f)
        flammable(30, 60, ignitedByLava = true)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = Leaves.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCubeModel("block/palm_leaves")
        }
    }
    
    val PALM_SAPLING: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> = NovaShowcase.block("palm_sapling") {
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
                // Palm crown fronds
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
        entityBacked(
            stateSelector = Sapling.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/palm_sapling")
        }
    }
    
    // =========================================================================
    // SHORT, TALL, UNDERWATER, FLOATING, NEAR-LIQUID & GROWING PLANTS
    // =========================================================================
    
    // 1. Short Ground Plant (Bush)
    val FAIRY_FLOWER = NovaShowcase.block("fairy_flower") {
        behaviors(Bush, BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(6)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = Bush.collider(),
            eraseSelectedVanillaModels = true
        ) {
            getModel("novashowcase:block/fairy_flower_1")
        }
    }
    
    // 2. Tall 2-Block Ground Plant (DoublePlant with bonemeal clone)
    val TALL_FAIRY_FLOWER = NovaShowcase.block("tall_fairy_flower") {
        behaviors(DoublePlant(bonemealClone = true), BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(8)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = DoublePlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            createCrossModel(if (half == Bisected.Half.TOP) "block/fairy_flower_4" else "block/fairy_flower_2")
        }
    }
    
    // 3. Tall Underwater Plant (DoubleWaterPlant - Tall Seagrass)
    val TALL_MARSH_SEAGRASS = NovaShowcase.block("tall_marsh_seagrass") {
        behaviors(DoubleWaterPlant, BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.WET_GRASS)
        entityBacked(
            stateSelector = DoubleWaterPlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/reed")
        }
    }
    
    // 4. Short Underwater Plant (WaterPlant - Seagrass, bonemeal upgrades to TALL_MARSH_SEAGRASS)
    val MARSH_SEAGRASS = NovaShowcase.block("marsh_seagrass") {
        behaviors(WaterPlant(bonemealGrowInto = TALL_MARSH_SEAGRASS), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.WET_GRASS)
        entityBacked(
            stateSelector = WaterPlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/reed")
        }
    }
    
    // 5. Floating Plants (Water Surface & Lava Surface - paired with PlaceOnLiquid items)
    val WATER_LOTUS = NovaShowcase.block("water_lotus") {
        behaviors(FloatingPlant(onWater = true, onLava = false), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.LILY_PAD)
        entityBacked(
            stateSelector = FloatingPlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/fairy_flower_3")
        }
    }
    
    val MAGMA_LOTUS = NovaShowcase.block("magma_lotus") {
        behaviors(FloatingPlant(onWater = false, onLava = true, allowIce = false), BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(10)
        sounds(SoundGroup.NETHER_SPROUTS)
        entityBacked(
            stateSelector = FloatingPlant.collider(),
            eraseSelectedVanillaModels = true
        ) {
            getModel("novashowcase:block/magma_plant_stage_2")
        }
    }
    
    // 6. Near-Liquid Block-by-Block Vertical Growing Plants (Water Reed & Lava Flame Cane)
    val MARSH_REED = NovaShowcase.block("marsh_reed") {
        behaviors(
            NearLiquid(onWater = true, onLava = false, stackable = true),
            VerticalCrop(maxHeight = 4, bonemealGrow = true),
            BlockDrops
        )
        breakable(hardness = 0.0)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = VerticalCrop.collider(),
            eraseSelectedVanillaModels = true
        ) {
            getModel("novashowcase:block/reed")
        }
    }
    
    val FLAME_CANE = NovaShowcase.block("flame_cane") {
        behaviors(
            NearLiquid(
                onWater = false,
                onLava = true,
                allowIce = false,
                stackable = true,
                allowedSoilTags = setOf(BlockTags.BASE_STONE_NETHER, BlockTags.SAND, BlockTags.DIRT)
            ),
            VerticalCrop(maxHeight = 4, bonemealGrow = true, contactDamage = 1.0),
            BlockDrops
        )
        breakable(hardness = 0.0)
        lightEmission(7)
        sounds(SoundGroup.NETHER_SPROUTS)
        entityBacked(
            stateSelector = VerticalCrop.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/flame_cane_1")
        }
    }
    
    // 7. Underwater Growing Kelp (Head + Body growing UP in water)
    val GLOW_KELP: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> = NovaShowcase.block("glow_kelp") {
        behaviors(
            GrowingPlantHead(
                bodyBlockProvider = { GLOW_KELP_PLANT },
                direction = BlockFace.UP,
                underwaterOnly = true,
                maxHeight = 12,
                bonemealMode = GrowingPlantHead.BonemealMode.GROW_STEM
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        lightEmission(8)
        sounds(SoundGroup.WET_GRASS)
        entityBacked(
            stateSelector = GrowingPlantHead.collider(BlockTypeEntries.KELP),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/reed")
        }
    }
    
    val GLOW_KELP_PLANT = NovaShowcase.block("glow_kelp_plant") {
        behaviors(
            GrowingPlantBody(
                headBlockProvider = { GLOW_KELP },
                direction = BlockFace.UP,
                underwaterOnly = true,
                bonemealMode = GrowingPlantHead.BonemealMode.GROW_STEM
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        lightEmission(6)
        sounds(SoundGroup.WET_GRASS)
        entityBacked(
            stateSelector = GrowingPlantBody.collider(BlockTypeEntries.KELP_PLANT),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/reed")
        }
    }
    
    // 8. Hanging Glow Vine (Head + Body growing DOWN with harvestable berries)
    val GLOW_VINE: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> = NovaShowcase.block("glow_vine") {
        behaviors(
            GrowingPlantHead(
                bodyBlockProvider = { GLOW_VINE_PLANT },
                direction = BlockFace.DOWN,
                underwaterOnly = false,
                climbable = true,
                hasBerries = true,
                harvestBerries = { _, _ -> listOf(Items.MAGMA_FRUIT.get().createItemStack()) }
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        lightEmission { if (getPropertyValueOrNull(BERRIES) == true) 14 else 0 }
        sounds(SoundGroup.CAVE_VINES)
        entityBacked(
            stateSelector = GrowingPlantHead.collider(BlockTypeEntries.CAVE_VINES),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel(if (getPropertyValueOrNull(BERRIES) == true) "block/flame_cane_2" else "block/flame_cane_1")
        }
    }
    
    val GLOW_VINE_PLANT = NovaShowcase.block("glow_vine_plant") {
        behaviors(
            GrowingPlantBody(
                headBlockProvider = { GLOW_VINE },
                direction = BlockFace.DOWN,
                underwaterOnly = false,
                climbable = true,
                hasBerries = true,
                harvestBerries = { _, _ -> listOf(Items.MAGMA_FRUIT.get().createItemStack()) }
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        lightEmission { if (getPropertyValueOrNull(BERRIES) == true) 14 else 0 }
        sounds(SoundGroup.CAVE_VINES)
        entityBacked(
            stateSelector = GrowingPlantBody.collider(BlockTypeEntries.CAVE_VINES_PLANT),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel(if (getPropertyValueOrNull(BERRIES) == true) "block/flame_cane_2" else "block/flame_cane_1")
        }
    }
    
    // 9. Stem + Attached Stem + Fruit (Hami Melon)
    val HAMI_MELON = NovaShowcase.block("hami_melon") {
        behaviors(BlockDrops)
        breakable(hardness = 1.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(1.0f)
        sounds(SoundGroup.WOOD)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/cube_bottom_top"),
                    textures = mapOf(
                        "top" to Model.Texture("novashowcase:block/hami_melon_top"),
                        "bottom" to Model.Texture("novashowcase:block/hami_melon_bottom"),
                        "side" to Model.Texture("novashowcase:block/hami_melon")
                    )
                )
            )
        }
    }
    
    val HAMI_MELON_STEM: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> = NovaShowcase.block("hami_melon_stem") {
        behaviors(
            Stem(
                fruitBlockProvider = { HAMI_MELON },
                attachedStemBlockProvider = { ATTACHED_HAMI_MELON_STEM },
                agePropertyProvider = { AGE_7 }
            )
        )
        breakable(hardness = 0.0)
        sounds(SoundGroup.HARD_CROP)
        entityBacked(
            stateSelector = Stem.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val age = getPropertyValueOrNull(AGE_7) ?: 0
            val tex = when {
                age <= 2 -> "block/ender_pearl_flower_stage_0"
                age <= 5 -> "block/ender_pearl_flower_stage_1"
                else -> "block/ender_pearl_flower_stage_2"
            }
            createCrossModel(tex)
        }
    }
    
    val ATTACHED_HAMI_MELON_STEM = NovaShowcase.block("attached_hami_melon_stem") {
        behaviors(
            AttachedStem(
                fruitBlockProvider = { HAMI_MELON },
                stemBlockProvider = { HAMI_MELON_STEM }
            )
        )
        breakable(hardness = 0.0)
        sounds(SoundGroup.HARD_CROP)
        entityBacked(
            stateSelector = AttachedStem.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/ender_pearl_flower_stage_2")
        }
    }
    
    // 10. Multi-stage Crop (Ender Pearl Flower)
    val ENDER_PEARL_FLOWER = NovaShowcase.block("ender_pearl_flower") {
        behaviors(Crop(agePropertyProvider = { AGE_2 }, bonemealGrowthRange = 1..1))
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        entityBacked(
            stateSelector = Crop.collider(ageProperty = { AGE_2 }),
            eraseSelectedVanillaModels = true
        ) {
            val age = getPropertyValueOrNull(AGE_2) ?: 0
            createCropModel("block/ender_pearl_flower_stage_$age")
        }
    }
    
    // 11. Re-harvestable Berry Bush with Entity Slowdown & Damage (Magma Bush)
    val MAGMA_BUSH: xyz.xenondevs.nova.registry.RegistryEntry.Paper<org.bukkit.block.BlockType> = NovaShowcase.block("magma_bush") {
        behaviors(
            BerryBush(
                agePropertyProvider = { AGE_3 },
                harvestMinAge = 2,
                replantAge = 1,
                damageAmount = 1.0
            ) { _, state ->
                val count = if ((state[AGE_3] ?: 0) >= 3) 2 else 1
                listOf(Items.MAGMA_FRUIT.get().createItemStack(count))
            }
        )
        breakable(hardness = 0.0)
        lightEmission { (getPropertyValueOrNull(AGE_3) ?: 0) * 3 }
        sounds(SoundGroup.SWEET_BERRY_BUSH)
        entityBacked(
            stateSelector = BerryBush.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val age = getPropertyValueOrNull(AGE_3) ?: 0
            getModel("novashowcase:block/magma_plant_stage_$age")
        }
    }
    
    // 12. Multi-Face Spreading/Climbing Plant (Fairy Moss)
    val FAIRY_MOSS = NovaShowcase.block("fairy_moss") {
        behaviors(
            Multiface(allowVerticalFaces = true, climbable = true, waterloggable = true, bonemealSpread = true),
            BlockDrops
        )
        breakable(hardness = 0.2)
        lightEmission(7)
        sounds(SoundGroup.GLOW_LICHEN)
        entityBacked(
            stateSelector = Multiface.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/fairy_flower_3")
        }
    }
    
    // 13. Ceiling-Hanging Stackable Plant (Hanging Flame Moss)
    val HANGING_FLAME_MOSS = NovaShowcase.block("hanging_flame_moss") {
        behaviors(Hanging(stackable = true, maxStackHeight = 3), BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(5)
        sounds(SoundGroup.HANGING_ROOTS)
        entityBacked(
            stateSelector = Hanging.collider(),
            eraseSelectedVanillaModels = true
        ) {
            createCrossModel("block/flame_cane_2")
        }
    }
    
    // =========================================================================
    // STACKABLE, SOLIDIFIABLE, BOUNCY, TOGGLEABLE, DIRECTIONAL & REAL SEATING
    // =========================================================================
    
    // 14. Stackable Ground Blocks (1..3 Pebbles & 1..3 Wild Mushrooms)
    val GROUND_PEBBLE = NovaShowcase.block("ground_pebble") {
        behaviors(Stackable(countPropertyProvider = { STACK_COUNT_3 }), BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.STONE)
        entityBacked(
            stateSelector = Stackable.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val count = (getPropertyValueOrNull(STACK_COUNT_3) ?: 1).coerceIn(1, 3)
            getModel("novashowcase:block/pebble_$count")
        }
    }
    
    val WILD_MUSHROOM = NovaShowcase.block("wild_mushroom") {
        behaviors(Stackable(countPropertyProvider = { STACK_COUNT_3 }), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.GRASS)
        entityBacked(
            stateSelector = Stackable.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val modelName = when (getPropertyValueOrNull(STACK_COUNT_3) ?: 1) {
                1 -> "novashowcase:block/small_mushroom"
                2 -> "novashowcase:block/medium_mushroom"
                else -> "novashowcase:block/large_mushroom"
            }
            getModel(modelName)
        }
    }
    
    // 15. Falling + Liquid-Solidifiable Block (Gunpowder -> Solid Gunpowder on Water)
    val SOLID_GUNPOWDER_BLOCK = NovaShowcase.block("solid_gunpowder_block") {
        behaviors(BlockDrops, Bouncy(bounceStrength = 0.9, fallDamageMultiplier = 0.0))
        breakable(hardness = 1.8, toolCategories = setOf(VanillaToolCategories.PICKAXE))
        explosionResistance(1.8f)
        sounds(SoundGroup.STONE)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createCubeModel("block/solid_gunpowder_block")
        }
    }
    
    val GUNPOWDER_BLOCK = NovaShowcase.block("gunpowder_block") {
        behaviors(Gravity(), LiquidSolidifiable(SOLID_GUNPOWDER_BLOCK), BlockDrops)
        breakable(hardness = 0.5, toolCategories = setOf(VanillaToolCategories.SHOVEL))
        explosionResistance(0.5f)
        sounds(SoundGroup.SAND)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            createCubeModel("block/gunpowder_block")
        }
    }
    
    // 16. Toggleable Lights, Redstone Coil & Directional Torch
    val TABLE_LAMP = NovaShowcase.block("table_lamp") {
        behaviors(Toggleable, BlockDrops)
        breakable(hardness = 0.8)
        lightEmission { if (getPropertyValueOrNull(LIT) == true) 15 else 0 }
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = { BlockTypeEntries.BARRIER.get().createBlockData() }
        ) {
            val lit = getPropertyValueOrNull(LIT) == true
            getModel(if (lit) "novashowcase:block/table_lamp_on" else "novashowcase:block/table_lamp")
        }
    }
    
    val CHINESE_LANTERN = NovaShowcase.block("chinese_lantern") {
        behaviors(Lantern, Toggleable, BlockDrops)
        breakable(hardness = 1.0)
        lightEmission { if (getPropertyValueOrNull(LIT) == true) 15 else 6 }
        sounds(SoundGroup.LANTERN)
        entityBacked(
            stateSelector = Lantern.collider(),
            eraseSelectedVanillaModels = true
        ) {
            ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/cube_bottom_top"),
                    textures = mapOf(
                        "top" to Model.Texture("novashowcase:block/chinese_lantern_top"),
                        "bottom" to Model.Texture("novashowcase:block/chinese_lantern_top"),
                        "side" to Model.Texture("novashowcase:block/chinese_lantern")
                    )
                )
            )
        }
    }
    
    val COPPER_COIL = NovaShowcase.block("copper_coil") {
        behaviors(RedstoneLamp, BlockDrops)
        breakable(hardness = 3.0, toolCategories = setOf(VanillaToolCategories.PICKAXE))
        lightEmission { if (getPropertyValueOrNull(LIT) == true) 15 else 0 }
        sounds(SoundGroup.COPPER)
        stateBacked(BackingStateCategory.NOTE_BLOCK) {
            val lit = getPropertyValueOrNull(LIT) == true
            val topTex = if (lit) "novashowcase:block/copper_coil_on" else "novashowcase:block/copper_coil"
            val sideTex = if (lit) "novashowcase:block/copper_coil_on_side" else "novashowcase:block/copper_coil_side"
            ModelBuilder(
                Model(
                    parent = ResourcePath(ResourceType.Model, "minecraft", "block/cube_bottom_top"),
                    textures = mapOf(
                        "top" to Model.Texture(topTex),
                        "bottom" to Model.Texture(topTex),
                        "side" to Model.Texture(sideTex)
                    )
                )
            )
        }
    }
    
    val AMETHYST_TORCH = NovaShowcase.block("amethyst_torch") {
        behaviors(DirectionalAttached(sixDirections = true), BlockDrops)
        breakable(hardness = 0.0)
        lightEmission(14)
        sounds(SoundGroup.AMETHYST_CLUSTER)
        entityBacked(
            stateSelector = DirectionalAttached.collider(),
            eraseSelectedVanillaModels = true
        ) {
            val model = createCrossModel("block/amethyst_torch")
            when (getPropertyValueOrNull(FACING_CARTESIAN) ?: BlockFace.UP) {
                BlockFace.DOWN -> model.rotateX(180.0, uvLock = false)
                BlockFace.NORTH -> model.rotateX(90.0, uvLock = false)
                BlockFace.SOUTH -> { model.rotateX(90.0, uvLock = false); model.rotateY(180.0, uvLock = false) }
                BlockFace.EAST -> { model.rotateX(90.0, uvLock = false); model.rotateY(270.0, uvLock = false) }
                BlockFace.WEST -> { model.rotateX(90.0, uvLock = false); model.rotateY(90.0, uvLock = false) }
                else -> Unit
            }
            model
        }
    }
    
    // 17. Real Block-Based Sittable Chair & Auto-Corner Modular Sofa (Real mineable NovaBlocks!)
    val WOODEN_CHAIR = NovaShowcase.block("wooden_chair") {
        stateProperties(FACING_HORIZONTAL)
        behaviors(Sittable(seatHeight = 0.5), BlockDrops)
        breakable(hardness = 2.0, toolCategories = setOf(VanillaToolCategories.AXE))
        explosionResistance(2.0f)
        sounds(SoundGroup.WOOD)
        entityBacked(
            stateSelector = { BlockTypeEntries.WAXED_WEATHERED_CUT_COPPER_SLAB.get().createBlockData() },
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
