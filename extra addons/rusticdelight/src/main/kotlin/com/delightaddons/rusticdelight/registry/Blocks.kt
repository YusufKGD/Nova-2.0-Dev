package com.delightaddons.rusticdelight.registry

import com.delightaddons.rusticdelight.RusticDelight
import com.delightaddons.rusticdelight.behavior.DelightBushBehavior
import com.delightaddons.rusticdelight.behavior.DelightColliders
import com.delightaddons.rusticdelight.behavior.DelightCropBehavior
import com.delightaddons.rusticdelight.behavior.FeastBlockBehavior
import com.delightaddons.rusticdelight.behavior.FloorSupportedBehavior
import com.delightaddons.rusticdelight.behavior.PancakeStackBehavior
import com.delightaddons.rusticdelight.behavior.RdProperties
import com.delightaddons.rusticdelight.behavior.SliceablePieBehavior
import org.bukkit.block.BlockFace
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.ShapedBackingPool
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.world.block.behavior.BlockDrops
import xyz.xenondevs.nova.world.block.behavior.Bush
import xyz.xenondevs.nova.world.block.behavior.Crop
import xyz.xenondevs.nova.world.block.sound.SoundGroup
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_3
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_5
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_7
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.IntProperty

@Init(stage = InitStage.PRE_PACK)
object Blocks {

    private fun ModelBuilder.rotateHorizontal(facing: BlockFace?): ModelBuilder = when (facing) {
        BlockFace.EAST -> rotateY(-90.0)
        BlockFace.SOUTH -> rotateY(180.0)
        BlockFace.WEST -> rotateY(90.0)
        else -> this
    }

    private fun fullCube(id: String, sound: SoundGroup = SoundGroup.WOOD, hardness: Double = 1.5) =
        RusticDelight.block(id) {
            behaviors(BlockDrops)
            breakable(hardness = hardness)
            sounds(sound)
            stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
                getModel("rusticdelight:block/$id")
            }
        }

    private fun cropBlock(id: String, ageProp: IntProperty, extraSoilKeys: Set<String> = emptySet()) =
        RusticDelight.block(id) {
            behaviors(DelightCropBehavior({ ageProp }, extraSoilKeys), BlockDrops)
            breakable(hardness = 0.0)
            sounds(SoundGroup.CROP)
            stateBacked(categorySelector = Crop.backingCategories(ageProperty = { ageProp })) {
                val age = getPropertyValueOrNull(ageProp) ?: 0
                getModel("rusticdelight:block/${id}_stage$age")
            }
        }

    private fun wildPlantBlock(id: String) =
        RusticDelight.block(id) {
            behaviors(DelightBushBehavior, BlockDrops)
            breakable(hardness = 0.0)
            sounds(SoundGroup.GRASS)
            entityBacked(stateSelector = Bush.collider(), eraseSelectedVanillaModels = true) {
                getModel("rusticdelight:block/$id")
            }
        }

    private fun pottedWildBlock(id: String) =
        RusticDelight.block(id) {
            behaviors(FloorSupportedBehavior(), BlockDrops)
            breakable(hardness = 0.5)
            sounds(SoundGroup.STONE)
            shapedBacked(ShapedBackingPool.POT) {
                getModel("rusticdelight:block/$id")
            }
        }

    private fun pancakeBlock(id: String, singleItemId: String) =
        RusticDelight.block(id) {
            behaviors(
                PancakeStackBehavior("rusticdelight:$singleItemId", "rusticdelight:$id"),
                BlockDrops
            )
            breakable(hardness = 0.5)
            sounds(SoundGroup.WOOL)
            entityBacked(
                stateSelector = {
                    when (getPropertyValueOrNull(RdProperties.PANCAKE_STACK) ?: 6) {
                        in 1..2 -> DelightColliders.lowPad3Px()
                        in 3..4 -> DelightColliders.mediumRound6Px()
                        in 5..7 -> DelightColliders.cake8Px()
                        else -> DelightColliders.tallNarrowPot()
                    }
                },
                eraseSelectedVanillaModels = true
            ) {
                val stack = (getPropertyValueOrNull(RdProperties.PANCAKE_STACK) ?: 6).coerceIn(1, 12)
                getModel("rusticdelight:block/${id}_stack_$stack").rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
            }
        }

    private fun cheesecakeBlock(id: String) =
        RusticDelight.block(id) {
            behaviors(SliceablePieBehavior, BlockDrops)
            breakable(hardness = 0.5)
            sounds(SoundGroup.WOOL)
            entityBacked(stateSelector = { DelightColliders.lowPad3Px() }, eraseSelectedVanillaModels = true) {
                val bites = getPropertyValueOrNull(RdProperties.PIE_BITES) ?: 0
                val modelName = if (bites == 0) "rusticdelight:block/$id" else "rusticdelight:block/${id}_slice$bites"
                getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
            }
        }

    private fun medleyFeastBlock(id: String) =
        RusticDelight.block(id) {
            behaviors(FeastBlockBehavior(RdProperties.SERVINGS_3), BlockDrops)
            breakable(hardness = 0.5)
            sounds(SoundGroup.WOOD)
            entityBacked(stateSelector = { DelightColliders.cake8Px() }, eraseSelectedVanillaModels = true) {
                val servings = getPropertyValueOrNull(RdProperties.SERVINGS_3) ?: 3
                val modelName = when (servings) {
                    0 -> "rusticdelight:block/${id}_leftovers"
                    1 -> "rusticdelight:block/${id}_stage2"
                    2 -> "rusticdelight:block/${id}_stage1"
                    else -> "rusticdelight:block/${id}_stage0"
                }
                getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
            }
        }

    // --- Full-Cube Storage Blocks & Crates ---
    val BELL_PEPPER_BLACK_BLOCK = fullCube("bell_pepper_black_block")
    val BELL_PEPPER_BLACK_CRATE = fullCube("bell_pepper_black_crate")
    val BELL_PEPPER_BLUE_BLOCK = fullCube("bell_pepper_blue_block")
    val BELL_PEPPER_BLUE_CRATE = fullCube("bell_pepper_blue_crate")
    val BELL_PEPPER_GREEN_BLOCK = fullCube("bell_pepper_green_block")
    val BELL_PEPPER_GREEN_CRATE = fullCube("bell_pepper_green_crate")
    val BELL_PEPPER_ORANGE_BLOCK = fullCube("bell_pepper_orange_block")
    val BELL_PEPPER_ORANGE_CRATE = fullCube("bell_pepper_orange_crate")
    val BELL_PEPPER_PINK_BLOCK = fullCube("bell_pepper_pink_block")
    val BELL_PEPPER_PINK_CRATE = fullCube("bell_pepper_pink_crate")
    val BELL_PEPPER_PURPLE_BLOCK = fullCube("bell_pepper_purple_block")
    val BELL_PEPPER_PURPLE_CRATE = fullCube("bell_pepper_purple_crate")
    val BELL_PEPPER_RED_BLOCK = fullCube("bell_pepper_red_block")
    val BELL_PEPPER_RED_CRATE = fullCube("bell_pepper_red_crate")
    val BELL_PEPPER_WHITE_BLOCK = fullCube("bell_pepper_white_block")
    val BELL_PEPPER_WHITE_CRATE = fullCube("bell_pepper_white_crate")
    val BELL_PEPPER_YELLOW_BLOCK = fullCube("bell_pepper_yellow_block")
    val BELL_PEPPER_YELLOW_CRATE = fullCube("bell_pepper_yellow_crate")
    val CALAMARI_CRATE = fullCube("calamari_crate")
    val COTTON_BOLL_CRATE = fullCube("cotton_boll_crate")

    // --- Seed & Bean Bags ---
    val BELL_PEPPER_SEEDS_BAG = fullCube("bell_pepper_seeds_bag", SoundGroup.WOOL, 0.8)
    val COFFEE_BEANS_BAG = fullCube("coffee_beans_bag", SoundGroup.WOOL, 0.8)
    val COTTON_SEEDS_BAG = fullCube("cotton_seeds_bag", SoundGroup.WOOL, 0.8)
    val DARK_BELL_PEPPER_SEEDS_BAG = fullCube("dark_bell_pepper_seeds_bag", SoundGroup.WOOL, 0.8)
    val PALE_BELL_PEPPER_SEEDS_BAG = fullCube("pale_bell_pepper_seeds_bag", SoundGroup.WOOL, 0.8)
    val ROASTED_COFFEE_BEANS_BAG = fullCube("roasted_coffee_beans_bag", SoundGroup.WOOL, 0.8)

    // --- Crops ---
    val BELL_PEPPERS = cropBlock("bell_peppers", AGE_7)
    val DARK_BELL_PEPPERS = cropBlock("dark_bell_peppers", AGE_7)
    val PALE_BELL_PEPPERS = cropBlock("pale_bell_peppers", AGE_7)
    val COFFEE = cropBlock(
        "coffee",
        AGE_5,
        extraSoilKeys = setOf(
            "minecraft:dirt", "minecraft:grass_block", "minecraft:podzol",
            "minecraft:coarse_dirt", "minecraft:rooted_dirt", "farmersdelight:rich_soil"
        )
    )
    val COTTON = cropBlock("cotton", AGE_3)

    // --- Wild Plants ---
    val WILD_BELL_PEPPERS = wildPlantBlock("wild_bell_peppers")
    val WILD_DARK_BELL_PEPPERS = wildPlantBlock("wild_dark_bell_peppers")
    val WILD_PALE_BELL_PEPPERS = wildPlantBlock("wild_pale_bell_peppers")
    val WILD_COFFEE = wildPlantBlock("wild_coffee")
    val WILD_COTTON = wildPlantBlock("wild_cotton")

    // --- Potted Wild Plants ---
    val POTTED_WILD_BELL_PEPPERS = pottedWildBlock("potted_wild_bell_peppers")
    val POTTED_WILD_DARK_BELL_PEPPERS = pottedWildBlock("potted_wild_dark_bell_peppers")
    val POTTED_WILD_PALE_BELL_PEPPERS = pottedWildBlock("potted_wild_pale_bell_peppers")
    val POTTED_WILD_COFFEE = pottedWildBlock("potted_wild_coffee")
    val POTTED_WILD_COTTON = pottedWildBlock("potted_wild_cotton")

    // --- Pancake Stacks (1..12) ---
    val PANCAKES = pancakeBlock("pancakes", "pancake")
    val CHERRY_BLOSSOM_PANCAKES = pancakeBlock("cherry_blossom_pancakes", "cherry_blossom_pancake")
    val CHOCOLATE_PANCAKES = pancakeBlock("chocolate_pancakes", "chocolate_pancake")
    val COFFEE_PANCAKES = pancakeBlock("coffee_pancakes", "coffee_pancake")
    val HONEY_PANCAKES = pancakeBlock("honey_pancakes", "honey_pancake")
    val PUMPKIN_PANCAKES = pancakeBlock("pumpkin_pancakes", "pumpkin_pancake")
    val VEGETABLE_PANCAKES = pancakeBlock("vegetable_pancakes", "vegetable_pancake")

    // --- Cheesecakes ---
    val CHERRY_BLOSSOM_CHEESECAKE = cheesecakeBlock("cherry_blossom_cheesecake")
    val COFFEE_CHEESECAKE = cheesecakeBlock("coffee_cheesecake")
    val SYRUP_CHEESECAKE = cheesecakeBlock("syrup_cheesecake")

    // --- Feasts ---
    val BELL_PEPPER_MEDLEY = medleyFeastBlock("bell_pepper_medley")
    val DARK_BELL_PEPPER_MEDLEY = medleyFeastBlock("dark_bell_pepper_medley")
    val PALE_BELL_PEPPER_MEDLEY = medleyFeastBlock("pale_bell_pepper_medley")

    val RICE_ROLL_ROYALE = RusticDelight.block("rice_roll_royale") {
        behaviors(FeastBlockBehavior(RdProperties.SERVINGS_8), BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.tallNarrowPot() }, eraseSelectedVanillaModels = true) {
            val servings = getPropertyValueOrNull(RdProperties.SERVINGS_8) ?: 8
            val modelName = if (servings <= 0) {
                "rusticdelight:block/rice_roll_royale_leftovers"
            } else {
                "rusticdelight:block/rice_roll_royale_stage${8 - servings}"
            }
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

}
