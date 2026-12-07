package com.delightaddons.farmersdelight.registry

import com.delightaddons.farmersdelight.FarmersDelight
import com.delightaddons.farmersdelight.behavior.CabinetBehavior
import com.delightaddons.farmersdelight.behavior.CookingPotBehavior
import com.delightaddons.farmersdelight.behavior.CookingPotSupport
import com.delightaddons.farmersdelight.behavior.DelightBushBehavior
import com.delightaddons.farmersdelight.behavior.DelightColliders
import com.delightaddons.farmersdelight.behavior.DelightCropBehavior
import com.delightaddons.farmersdelight.behavior.FdProperties
import com.delightaddons.farmersdelight.behavior.FeastBlockBehavior
import com.delightaddons.farmersdelight.behavior.FloorSupportedBehavior
import com.delightaddons.farmersdelight.behavior.FullTatamiMatBehavior
import com.delightaddons.farmersdelight.behavior.OrganicCompostBehavior
import com.delightaddons.farmersdelight.behavior.RiceCropBehavior
import com.delightaddons.farmersdelight.behavior.RichSoilFarmlandBehavior
import com.delightaddons.farmersdelight.behavior.RopeBehavior
import com.delightaddons.farmersdelight.behavior.SkilletBehavior
import com.delightaddons.farmersdelight.behavior.SliceablePieBehavior
import com.delightaddons.farmersdelight.behavior.StoveBehavior
import com.delightaddons.farmersdelight.behavior.TatamiBlockBehavior
import com.delightaddons.farmersdelight.behavior.TatamiPart
import com.delightaddons.farmersdelight.behavior.WildRiceBehavior
import org.bukkit.Axis
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.FaceAttachable
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.ShapedBackingPool
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.world.block.behavior.BlockDrops
import xyz.xenondevs.nova.world.block.behavior.Bush
import xyz.xenondevs.nova.world.block.behavior.Carpet
import xyz.xenondevs.nova.world.block.behavior.Crop
import xyz.xenondevs.nova.world.block.behavior.DoublePlant
import xyz.xenondevs.nova.world.block.behavior.Fence
import xyz.xenondevs.nova.world.block.behavior.FenceGate
import xyz.xenondevs.nova.world.block.behavior.HangingSign
import xyz.xenondevs.nova.world.block.behavior.Sign
import xyz.xenondevs.nova.world.block.behavior.TileEntityInteractive
import xyz.xenondevs.nova.world.block.sound.SoundGroup
import xyz.xenondevs.nova.world.block.tileentity.SignTileEntity
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_3
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_4
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_7
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AXIS
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.IN_WALL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.OPEN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WEST

@Init(stage = InitStage.PRE_PACK)
object Blocks {

    private val MUSHROOM_SOIL_KEYS = setOf(
        "farmersdelight:rich_soil",
        "minecraft:mycelium", "minecraft:podzol", "minecraft:dirt", "minecraft:grass_block",
        "minecraft:coarse_dirt", "minecraft:rooted_dirt", "minecraft:moss_block",
        "minecraft:crimson_nylium", "minecraft:warped_nylium"
    )

    private fun ModelBuilder.rotateHorizontal(facing: BlockFace?): ModelBuilder = when (facing) {
        BlockFace.EAST -> rotateY(-90.0)
        BlockFace.SOUTH -> rotateY(180.0)
        BlockFace.WEST -> rotateY(90.0)
        else -> this
    }

    /** Matches FD blockstates where south=0, west=90 (y=-90), north=180, east=270 (y=90). */
    private fun ModelBuilder.rotateSouthBased(facing: BlockFace?): ModelBuilder = when (facing) {
        BlockFace.WEST -> rotateY(-90.0)
        BlockFace.NORTH -> rotateY(180.0)
        BlockFace.EAST -> rotateY(90.0)
        else -> this
    }

    private fun ModelBuilder.rotateCartesian(facing: BlockFace?): ModelBuilder = when (facing) {
        BlockFace.EAST -> rotateX(90.0).rotateY(-90.0)
        BlockFace.SOUTH -> rotateX(90.0).rotateY(180.0)
        BlockFace.WEST -> rotateX(90.0).rotateY(90.0)
        BlockFace.UP -> this
        BlockFace.DOWN -> rotateX(180.0)
        else -> rotateX(90.0)
    }

    private fun fullCube(id: String, sound: SoundGroup = SoundGroup.WOOD, hardness: Double = 1.5) =
        FarmersDelight.block(id) {
            behaviors(BlockDrops)
            breakable(hardness = hardness)
            sounds(sound)
            stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
                getModel("farmersdelight:block/$id")
            }
        }

    private fun cabinetBlock(id: String) =
        FarmersDelight.block(id) {
            behaviors(CabinetBehavior, BlockDrops)
            breakable(hardness = 2.0)
            sounds(SoundGroup.WOOD)
            stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
                val isOpen = getPropertyValueOrNull(OPEN) == true
                val modelName = if (isOpen) "farmersdelight:block/${id}_open" else "farmersdelight:block/$id"
                getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
            }
        }

    private fun pieBlock(id: String, tall: Boolean = false) =
        FarmersDelight.block(id) {
            behaviors(SliceablePieBehavior, BlockDrops)
            breakable(hardness = 0.5)
            sounds(SoundGroup.WOOL)
            entityBacked(
                stateSelector = { if (tall) DelightColliders.mediumRound6Px() else DelightColliders.lowPad3Px() },
                eraseSelectedVanillaModels = true
            ) {
                val bites = getPropertyValueOrNull(FdProperties.PIE_BITES) ?: 0
                val modelName = if (bites == 0) "farmersdelight:block/$id" else "farmersdelight:block/${id}_slice$bites"
                getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
            }
        }

    private fun feast4Block(id: String, sound: SoundGroup = SoundGroup.WOOL) =
        FarmersDelight.block(id) {
            behaviors(FeastBlockBehavior(FdProperties.SERVINGS_4), BlockDrops)
            breakable(hardness = 0.5)
            sounds(sound)
            entityBacked(stateSelector = { DelightColliders.cake8Px() }, eraseSelectedVanillaModels = true) {
                val servings = getPropertyValueOrNull(FdProperties.SERVINGS_4) ?: 4
                val modelName = when (servings) {
                    0 -> "farmersdelight:block/${id}_leftovers"
                    1 -> "farmersdelight:block/${id}_stage3"
                    2 -> "farmersdelight:block/${id}_stage2"
                    3 -> "farmersdelight:block/${id}_stage1"
                    else -> "farmersdelight:block/${id}_stage0"
                }
                getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
            }
        }

    private fun wildPlantBlock(id: String, allowSand: Boolean = false) =
        FarmersDelight.block(id) {
            behaviors(DelightBushBehavior(allowSand = allowSand), BlockDrops)
            breakable(hardness = 0.0)
            sounds(SoundGroup.GRASS)
            entityBacked(stateSelector = Bush.collider(), eraseSelectedVanillaModels = true) {
                getModel("farmersdelight:block/$id")
            }
        }

    private fun mushroomColonyBlock(id: String) =
        FarmersDelight.block(id) {
            behaviors(
                DelightCropBehavior(
                    agePropertyProvider = { AGE_3 },
                    extraSoilKeys = MUSHROOM_SOIL_KEYS,
                    allowVanillaFarmland = false
                ),
                BlockDrops
            )
            breakable(hardness = 0.0)
            sounds(SoundGroup.GRASS)
            entityBacked(stateSelector = Bush.collider(), eraseSelectedVanillaModels = true) {
                val age = getPropertyValueOrNull(AGE_3) ?: 0
                getModel("farmersdelight:block/${id}_stage$age")
            }
        }

    // --- Kitchenware & Cooking Stations ---
    val SKILLET = FarmersDelight.block("skillet") {
        behaviors(SkilletBehavior, BlockDrops)
        breakable(hardness = 1.0)
        sounds(SoundGroup.METAL)
        entityBacked(stateSelector = { DelightColliders.lowPad3Px() }, eraseSelectedVanillaModels = true) {
            val tray = getPropertyValueOrNull(FdProperties.SKILLET_SUPPORT) == true
            val modelName = if (tray) "farmersdelight:block/skillet_tray" else "farmersdelight:block/skillet"
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val COOKING_POT = FarmersDelight.block("cooking_pot") {
        behaviors(CookingPotBehavior, BlockDrops)
        breakable(hardness = 1.5)
        sounds(SoundGroup.METAL)
        entityBacked(stateSelector = { DelightColliders.tallNarrowPot() }, eraseSelectedVanillaModels = true) {
            val modelName = when (getPropertyValueOrNull(FdProperties.COOKING_POT_SUPPORT)) {
                CookingPotSupport.TRAY -> "farmersdelight:block/cooking_pot_tray"
                CookingPotSupport.HANDLE -> "farmersdelight:block/cooking_pot_handle"
                else -> "farmersdelight:block/cooking_pot"
            }
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val STOVE = FarmersDelight.block("stove") {
        behaviors(StoveBehavior, BlockDrops)
        breakable(hardness = 2.5)
        sounds(SoundGroup.STONE)
        lightEmission { if (getPropertyValueOrNull(FdProperties.STOVE_LIT) == true) 13 else 0 }
        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
            val lit = getPropertyValueOrNull(FdProperties.STOVE_LIT) ?: true
            val modelName = if (lit) "farmersdelight:block/stove_on" else "farmersdelight:block/stove"
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val CUTTING_BOARD = FarmersDelight.block("cutting_board") {
        behaviors(FloorSupportedBehavior(), BlockDrops)
        stateProperties(FACING_HORIZONTAL)
        breakable(hardness = 0.8)
        sounds(SoundGroup.WOOD)
        entityBacked(stateSelector = { DelightColliders.flatOnePx() }, eraseSelectedVanillaModels = true) {
            getModel("farmersdelight:block/cutting_board").rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val WOODEN_BASKET = FarmersDelight.block("wooden_basket") {
        behaviors(BlockDrops)
        stateProperties(FACING_CARTESIAN)
        breakable(hardness = 1.5)
        sounds(SoundGroup.WOOD)
        entityBacked(stateSelector = { DelightColliders.barrier() }, eraseSelectedVanillaModels = false) {
            getModel("farmersdelight:block/wooden_basket").rotateCartesian(getPropertyValueOrNull(FACING_CARTESIAN))
        }
    }

    val BAMBOO_BASKET = FarmersDelight.block("bamboo_basket") {
        behaviors(BlockDrops)
        stateProperties(FACING_CARTESIAN)
        breakable(hardness = 1.5)
        sounds(SoundGroup.WOOD)
        entityBacked(stateSelector = { DelightColliders.barrier() }, eraseSelectedVanillaModels = false) {
            getModel("farmersdelight:block/bamboo_basket").rotateCartesian(getPropertyValueOrNull(FACING_CARTESIAN))
        }
    }

    // --- 11 Wood Cabinets ---
    val ACACIA_CABINET = cabinetBlock("acacia_cabinet")
    val BAMBOO_CABINET = cabinetBlock("bamboo_cabinet")
    val BIRCH_CABINET = cabinetBlock("birch_cabinet")
    val CHERRY_CABINET = cabinetBlock("cherry_cabinet")
    val CRIMSON_CABINET = cabinetBlock("crimson_cabinet")
    val DARK_OAK_CABINET = cabinetBlock("dark_oak_cabinet")
    val JUNGLE_CABINET = cabinetBlock("jungle_cabinet")
    val MANGROVE_CABINET = cabinetBlock("mangrove_cabinet")
    val OAK_CABINET = cabinetBlock("oak_cabinet")
    val SPRUCE_CABINET = cabinetBlock("spruce_cabinet")
    val WARPED_CABINET = cabinetBlock("warped_cabinet")

    // --- Tatami, Rugs, Safety Net, Ropes & Fences ---
    val FULL_TATAMI_MAT = FarmersDelight.block("full_tatami_mat") {
        behaviors(FullTatamiMatBehavior, BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.flatTwoPx() }, eraseSelectedVanillaModels = true) {
            val part = getPropertyValueOrNull(FdProperties.TATAMI_PART) ?: TatamiPart.FOOT
            val modelName = if (part == TatamiPart.HEAD) "farmersdelight:block/tatami_mat_head" else "farmersdelight:block/tatami_mat_foot"
            getModel(modelName).rotateSouthBased(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val HALF_TATAMI_MAT = FarmersDelight.block("half_tatami_mat") {
        behaviors(FloorSupportedBehavior(), BlockDrops)
        stateProperties(FACING_HORIZONTAL)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.flatTwoPx() }, eraseSelectedVanillaModels = true) {
            getModel("farmersdelight:block/tatami_mat_half").rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val TATAMI = FarmersDelight.block("tatami") {
        behaviors(TatamiBlockBehavior, BlockDrops)
        breakable(hardness = 0.8)
        sounds(SoundGroup.WOOL)
        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
            val facing = getPropertyValueOrNull(FACING_CARTESIAN) ?: BlockFace.UP
            val paired = getPropertyValueOrNull(FdProperties.TATAMI_PAIRED) == true
            val modelName = when {
                !paired -> "farmersdelight:block/tatami_half"
                facing == BlockFace.DOWN || facing == BlockFace.NORTH || facing == BlockFace.WEST -> "farmersdelight:block/tatami_even"
                else -> "farmersdelight:block/tatami_odd"
            }
            getModel(modelName).rotateCartesian(facing)
        }
    }

    val CANVAS_RUG = FarmersDelight.block("canvas_rug") {
        behaviors(Carpet, BlockDrops)
        breakable(hardness = 0.2)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.flatOnePx() }, eraseSelectedVanillaModels = true) {
            getModel("farmersdelight:block/canvas_rug")
        }
    }

    val SAFETY_NET = FarmersDelight.block("safety_net") {
        behaviors(BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.slabBottom8Px() }, eraseSelectedVanillaModels = true) {
            getModel("farmersdelight:block/safety_net")
        }
    }

    val ROPE = FarmersDelight.block("rope") {
        behaviors(RopeBehavior, BlockDrops)
        breakable(hardness = 0.3)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.climbableRope() }, eraseSelectedVanillaModels = true) {
            var model = getModel("farmersdelight:block/rope_post")
            if (getPropertyValueOrNull(FdProperties.TIED_TO_BELL) == true) {
                model = model.add(getModel("farmersdelight:block/rope_bell_tie"))
            }
            if (getPropertyValueOrNull(NORTH) == true) {
                model = model.add(getModel("farmersdelight:block/rope_side"))
            }
            if (getPropertyValueOrNull(EAST) == true) {
                model = model.add(getModel("farmersdelight:block/rope_side").rotateY(-90.0))
            }
            if (getPropertyValueOrNull(SOUTH) == true) {
                model = model.add(getModel("farmersdelight:block/rope_side_alt"))
            }
            if (getPropertyValueOrNull(WEST) == true) {
                model = model.add(getModel("farmersdelight:block/rope_side_alt").rotateY(-90.0))
            }
            model
        }
    }

    val ROPE_FENCE = FarmersDelight.block("rope_fence") {
        behaviors(Fence, BlockDrops)
        breakable(hardness = 1.5)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.FENCE) {
            var model = getModel("farmersdelight:block/rope_fence_post")
            if (getPropertyValueOrNull(NORTH) == true) {
                model = model.add(getModel("farmersdelight:block/rope_fence_side"))
            }
            if (getPropertyValueOrNull(EAST) == true) {
                model = model.add(getModel("farmersdelight:block/rope_fence_side").rotateY(-90.0))
            }
            if (getPropertyValueOrNull(SOUTH) == true) {
                model = model.add(getModel("farmersdelight:block/rope_fence_side_alt"))
            }
            if (getPropertyValueOrNull(WEST) == true) {
                model = model.add(getModel("farmersdelight:block/rope_fence_side_alt").rotateY(-90.0))
            }
            model
        }
    }

    val ROPE_FENCE_GATE = FarmersDelight.block("rope_fence_gate") {
        behaviors(FenceGate, BlockDrops)
        breakable(hardness = 1.5)
        sounds(SoundGroup.WOOD)
        shapedBacked(ShapedBackingPool.FENCE_GATE) {
            val isOpen = getPropertyValueOrNull(OPEN) == true
            val inWall = getPropertyValueOrNull(IN_WALL) == true
            val modelName = when {
                inWall && isOpen -> "farmersdelight:block/rope_fence_gate_wall_open"
                inWall -> "farmersdelight:block/rope_fence_gate_wall"
                isOpen -> "farmersdelight:block/rope_fence_gate_open"
                else -> "farmersdelight:block/rope_fence_gate"
            }
            getModel(modelName).rotateSouthBased(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    // --- Soils, Compost, Bales & Crates ---
    val RICH_SOIL = fullCube("rich_soil", SoundGroup.GRAVEL, 0.8)

    val RICH_SOIL_FARMLAND = FarmersDelight.block("rich_soil_farmland") {
        behaviors(RichSoilFarmlandBehavior, BlockDrops)
        breakable(hardness = 0.8)
        sounds(SoundGroup.GRAVEL)
        entityBacked(stateSelector = { DelightColliders.barrier() }, eraseSelectedVanillaModels = false) {
            val moist = getPropertyValueOrNull(FdProperties.MOIST) == true
            getModel(if (moist) "farmersdelight:block/rich_soil_farmland_moist" else "farmersdelight:block/rich_soil_farmland")
        }
    }

    val ORGANIC_COMPOST = FarmersDelight.block("organic_compost") {
        behaviors(OrganicCompostBehavior, BlockDrops)
        breakable(hardness = 0.8)
        sounds(SoundGroup.GRAVEL)
        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
            val stage = (getPropertyValueOrNull(FdProperties.COMPOST_STAGE) ?: 0).coerceIn(0, 3)
            getModel("farmersdelight:block/organic_compost_stage$stage")
        }
    }

    val STRAW_BALE = FarmersDelight.block("straw_bale") {
        behaviors(BlockDrops)
        stateProperties(AXIS)
        breakable(hardness = 0.8)
        sounds(SoundGroup.GRASS)
        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
            when (getPropertyValueOrNull(AXIS)) {
                Axis.X -> getModel("farmersdelight:block/straw_bale_horizontal").rotateX(90.0).rotateY(-90.0)
                Axis.Z -> getModel("farmersdelight:block/straw_bale_horizontal").rotateX(90.0)
                else -> getModel("farmersdelight:block/straw_bale")
            }
        }
    }

    val RICE_BALE = FarmersDelight.block("rice_bale") {
        behaviors(BlockDrops)
        stateProperties(FACING_CARTESIAN)
        breakable(hardness = 0.8)
        sounds(SoundGroup.GRASS)
        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
            getModel("farmersdelight:block/rice_bale").rotateCartesian(getPropertyValueOrNull(FACING_CARTESIAN))
        }
    }

    val RICE_BAG = fullCube("rice_bag", SoundGroup.WOOL, 0.8)
    val BEETROOT_CRATE = fullCube("beetroot_crate", SoundGroup.WOOD, 1.5)
    val CABBAGE_CRATE = fullCube("cabbage_crate", SoundGroup.WOOD, 1.5)
    val CARROT_CRATE = fullCube("carrot_crate", SoundGroup.WOOD, 1.5)
    val ONION_CRATE = fullCube("onion_crate", SoundGroup.WOOD, 1.5)
    val POTATO_CRATE = fullCube("potato_crate", SoundGroup.WOOD, 1.5)
    val TOMATO_CRATE = fullCube("tomato_crate", SoundGroup.WOOD, 1.5)

    // --- Crops & Mushroom Colonies ---
    val CABBAGES = FarmersDelight.block("cabbages") {
        behaviors(DelightCropBehavior({ AGE_7 }), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        stateBacked(categorySelector = Crop.backingCategories(ageProperty = { AGE_7 })) {
            val age = getPropertyValueOrNull(AGE_7) ?: 0
            getModel("farmersdelight:block/cabbages_stage$age")
        }
    }

    val ONIONS = FarmersDelight.block("onions") {
        behaviors(DelightCropBehavior({ AGE_7 }), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        stateBacked(categorySelector = Crop.backingCategories(ageProperty = { AGE_7 })) {
            val stage = when (getPropertyValueOrNull(AGE_7) ?: 0) {
                0, 1 -> 0
                2, 3 -> 1
                4, 5, 6 -> 2
                else -> 3
            }
            getModel("farmersdelight:block/onions_stage$stage")
        }
    }

    val BUDDING_TOMATOES = FarmersDelight.block("budding_tomatoes") {
        behaviors(DelightCropBehavior({ AGE_4 }), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        stateBacked(categorySelector = Crop.backingCategories(ageProperty = { AGE_4 })) {
            val stage = (getPropertyValueOrNull(AGE_4) ?: 0).coerceAtMost(3)
            getModel("farmersdelight:block/budding_tomatoes_stage$stage")
        }
    }

    val TOMATOES = FarmersDelight.block("tomatoes") {
        behaviors(DelightCropBehavior({ AGE_3 }), BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        stateBacked(categorySelector = Crop.backingCategories(ageProperty = { AGE_3 })) {
            val age = getPropertyValueOrNull(AGE_3) ?: 0
            getModel("farmersdelight:block/tomatoes_stage$age")
        }
    }

    val TOMATOES_ON_ROPE = FarmersDelight.block("tomatoes_on_rope") {
        behaviors(
            DelightCropBehavior(
                agePropertyProvider = { AGE_3 },
                extraSoilKeys = setOf(
                    "farmersdelight:rope",
                    "farmersdelight:budding_tomatoes",
                    "farmersdelight:tomatoes",
                    "farmersdelight:tomatoes_on_rope"
                )
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        entityBacked(stateSelector = { DelightColliders.climbableRope() }, eraseSelectedVanillaModels = true) {
            val age = getPropertyValueOrNull(AGE_3) ?: 0
            getModel("farmersdelight:block/tomatoes_on_rope_stage$age")
        }
    }

    val RICE = FarmersDelight.block("rice") {
        behaviors(RiceCropBehavior, BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        stateBacked(categorySelector = Crop.backingCategories(ageProperty = { AGE_3 })) {
            val age = getPropertyValueOrNull(AGE_3) ?: 0
            val supporting = getPropertyValueOrNull(FdProperties.RICE_SUPPORTING) == true
            val modelName = if (age >= 3 && supporting) "farmersdelight:block/rice_supporting" else "farmersdelight:block/rice_stage$age"
            getModel(modelName)
        }
    }

    val RICE_PANICLES = FarmersDelight.block("rice_panicles") {
        behaviors(
            DelightCropBehavior(
                agePropertyProvider = { AGE_3 },
                extraSoilKeys = setOf("farmersdelight:rice")
            ),
            BlockDrops
        )
        breakable(hardness = 0.0)
        sounds(SoundGroup.CROP)
        stateBacked(categorySelector = Crop.backingCategories(ageProperty = { AGE_3 })) {
            val age = getPropertyValueOrNull(AGE_3) ?: 0
            getModel("farmersdelight:block/rice_panicles_stage$age")
        }
    }

    val BROWN_MUSHROOM_COLONY = mushroomColonyBlock("brown_mushroom_colony")
    val RED_MUSHROOM_COLONY = mushroomColonyBlock("red_mushroom_colony")

    // --- Wild Plants ---
    val WILD_BEETROOTS = wildPlantBlock("wild_beetroots")
    val WILD_CABBAGES = wildPlantBlock("wild_cabbages", allowSand = true)
    val WILD_CARROTS = wildPlantBlock("wild_carrots")
    val WILD_ONIONS = wildPlantBlock("wild_onions")
    val WILD_POTATOES = wildPlantBlock("wild_potatoes")
    val WILD_TOMATOES = wildPlantBlock("wild_tomatoes", allowSand = true)
    val SANDY_SHRUB = wildPlantBlock("sandy_shrub", allowSand = true)

    val WILD_RICE = FarmersDelight.block("wild_rice") {
        behaviors(WildRiceBehavior, BlockDrops)
        breakable(hardness = 0.0)
        sounds(SoundGroup.GRASS)
        entityBacked(stateSelector = DoublePlant.collider(), eraseSelectedVanillaModels = true) {
            val half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            val modelName = if (half == Bisected.Half.TOP) "farmersdelight:block/wild_rice_top" else "farmersdelight:block/wild_rice_bottom"
            getModel(modelName)
        }
    }

    // --- Pies & Feasts ---
    val APPLE_PIE = pieBlock("apple_pie")
    val CHOCOLATE_PIE = pieBlock("chocolate_pie", tall = true)
    val PUMPKIN_PIE = pieBlock("pumpkin_pie")
    val SWEET_BERRY_CHEESECAKE = pieBlock("sweet_berry_cheesecake")

    val ROAST_CHICKEN_BLOCK = feast4Block("roast_chicken_block", SoundGroup.WOOL)
    val GLEAMING_SALAD_BLOCK = feast4Block("gleaming_salad_block", SoundGroup.WOOD)
    val HONEY_GLAZED_HAM_BLOCK = feast4Block("honey_glazed_ham_block", SoundGroup.WOOL)
    val SHEPHERDS_PIE_BLOCK = feast4Block("shepherds_pie_block", SoundGroup.WOOL)

    val STUFFED_PUMPKIN_BLOCK = FarmersDelight.block("stuffed_pumpkin_block") {
        behaviors(FeastBlockBehavior(FdProperties.SERVINGS_4, minBeforeBreak = 1), BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOD)
        entityBacked(stateSelector = { DelightColliders.tallNarrowPot() }, eraseSelectedVanillaModels = true) {
            val servings = getPropertyValueOrNull(FdProperties.SERVINGS_4) ?: 4
            val modelName = when (servings) {
                0, 1 -> "farmersdelight:block/stuffed_pumpkin_block_stage3"
                2 -> "farmersdelight:block/stuffed_pumpkin_block_stage2"
                3 -> "farmersdelight:block/stuffed_pumpkin_block_stage1"
                else -> "farmersdelight:block/stuffed_pumpkin_block_stage0"
            }
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val RICE_ROLL_MEDLEY_BLOCK = FarmersDelight.block("rice_roll_medley_block") {
        behaviors(FeastBlockBehavior(FdProperties.SERVINGS_8), BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.mediumRound6Px() }, eraseSelectedVanillaModels = true) {
            val servings = getPropertyValueOrNull(FdProperties.SERVINGS_8) ?: 8
            val modelName = if (servings <= 0) {
                "farmersdelight:block/rice_roll_medley_block_leftovers"
            } else {
                "farmersdelight:block/rice_roll_medley_block_stage${8 - servings}"
            }
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    // --- 34 Canvas Signs (17 Standing/Wall + 17 Hanging/Wall) ---
    // Backed by Nova's first-class Sign / HangingSign behaviors + SignTileEntity (native double-sided
    // sign editor GUI, honeycomb waxing, 16-color dyeing, glow ink, zero-tick reactive PacketTextDisplay).
    private fun canvasSignBlock(id: String, hanging: Boolean) =
        FarmersDelight.tileEntity(id, ::SignTileEntity) {
            tickrate(0)
            behaviors(if (hanging) HangingSign else Sign, TileEntityInteractive, BlockDrops)
            breakable(hardness = 1.0)
            sounds(if (hanging) SoundGroup.HANGING_SIGN else SoundGroup.WOOD)
            shapedBacked(if (hanging) ShapedBackingPool.HANGING_SIGN else ShapedBackingPool.SIGN) {
                val attachFace = getPropertyValueOrNull(ATTACH_FACE) ?: if (hanging) FaceAttachable.AttachedFace.CEILING else FaceAttachable.AttachedFace.FLOOR
                val facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
                val isWall = attachFace == FaceAttachable.AttachedFace.WALL
                val base = getModel(if (isWall) "farmersdelight:block/${id}_wall" else "farmersdelight:block/$id")
                val rotY = when {
                    // template_hanging_canvas_wall_sign has front facing WEST and top bar along N-S
                    hanging && isWall -> when (facing) {
                        BlockFace.SOUTH -> 90.0
                        BlockFace.EAST -> 180.0
                        BlockFace.NORTH -> -90.0
                        else -> 0.0
                    }
                    // template_canvas_wall_sign has front facing NORTH (mounted against SOUTH wall)
                    isWall -> when (facing) {
                        BlockFace.EAST -> -90.0
                        BlockFace.SOUTH -> 180.0
                        BlockFace.WEST -> 90.0
                        else -> 0.0
                    }
                    // template_canvas_sign & template_hanging_canvas_sign have front facing SOUTH
                    else -> when (facing) {
                        BlockFace.NORTH -> 180.0
                        BlockFace.EAST -> 90.0
                        BlockFace.WEST -> -90.0
                        else -> 0.0
                    }
                }
                if (rotY != 0.0) base.rotateY(rotY) else base
            }
        }

    val BLACK_CANVAS_SIGN = canvasSignBlock("black_canvas_sign", hanging = false)
    val BLACK_HANGING_CANVAS_SIGN = canvasSignBlock("black_hanging_canvas_sign", hanging = true)
    val BLUE_CANVAS_SIGN = canvasSignBlock("blue_canvas_sign", hanging = false)
    val BLUE_HANGING_CANVAS_SIGN = canvasSignBlock("blue_hanging_canvas_sign", hanging = true)
    val BROWN_CANVAS_SIGN = canvasSignBlock("brown_canvas_sign", hanging = false)
    val BROWN_HANGING_CANVAS_SIGN = canvasSignBlock("brown_hanging_canvas_sign", hanging = true)
    val CANVAS_SIGN = canvasSignBlock("canvas_sign", hanging = false)
    val CYAN_CANVAS_SIGN = canvasSignBlock("cyan_canvas_sign", hanging = false)
    val CYAN_HANGING_CANVAS_SIGN = canvasSignBlock("cyan_hanging_canvas_sign", hanging = true)
    val GRAY_CANVAS_SIGN = canvasSignBlock("gray_canvas_sign", hanging = false)
    val GRAY_HANGING_CANVAS_SIGN = canvasSignBlock("gray_hanging_canvas_sign", hanging = true)
    val GREEN_CANVAS_SIGN = canvasSignBlock("green_canvas_sign", hanging = false)
    val GREEN_HANGING_CANVAS_SIGN = canvasSignBlock("green_hanging_canvas_sign", hanging = true)
    val HANGING_CANVAS_SIGN = canvasSignBlock("hanging_canvas_sign", hanging = true)
    val LIGHT_BLUE_CANVAS_SIGN = canvasSignBlock("light_blue_canvas_sign", hanging = false)
    val LIGHT_BLUE_HANGING_CANVAS_SIGN = canvasSignBlock("light_blue_hanging_canvas_sign", hanging = true)
    val LIGHT_GRAY_CANVAS_SIGN = canvasSignBlock("light_gray_canvas_sign", hanging = false)
    val LIGHT_GRAY_HANGING_CANVAS_SIGN = canvasSignBlock("light_gray_hanging_canvas_sign", hanging = true)
    val LIME_CANVAS_SIGN = canvasSignBlock("lime_canvas_sign", hanging = false)
    val LIME_HANGING_CANVAS_SIGN = canvasSignBlock("lime_hanging_canvas_sign", hanging = true)
    val MAGENTA_CANVAS_SIGN = canvasSignBlock("magenta_canvas_sign", hanging = false)
    val MAGENTA_HANGING_CANVAS_SIGN = canvasSignBlock("magenta_hanging_canvas_sign", hanging = true)
    val ORANGE_CANVAS_SIGN = canvasSignBlock("orange_canvas_sign", hanging = false)
    val ORANGE_HANGING_CANVAS_SIGN = canvasSignBlock("orange_hanging_canvas_sign", hanging = true)
    val PINK_CANVAS_SIGN = canvasSignBlock("pink_canvas_sign", hanging = false)
    val PINK_HANGING_CANVAS_SIGN = canvasSignBlock("pink_hanging_canvas_sign", hanging = true)
    val PURPLE_CANVAS_SIGN = canvasSignBlock("purple_canvas_sign", hanging = false)
    val PURPLE_HANGING_CANVAS_SIGN = canvasSignBlock("purple_hanging_canvas_sign", hanging = true)
    val RED_CANVAS_SIGN = canvasSignBlock("red_canvas_sign", hanging = false)
    val RED_HANGING_CANVAS_SIGN = canvasSignBlock("red_hanging_canvas_sign", hanging = true)
    val WHITE_CANVAS_SIGN = canvasSignBlock("white_canvas_sign", hanging = false)
    val WHITE_HANGING_CANVAS_SIGN = canvasSignBlock("white_hanging_canvas_sign", hanging = true)
    val YELLOW_CANVAS_SIGN = canvasSignBlock("yellow_canvas_sign", hanging = false)
    val YELLOW_HANGING_CANVAS_SIGN = canvasSignBlock("yellow_hanging_canvas_sign", hanging = true)

}
