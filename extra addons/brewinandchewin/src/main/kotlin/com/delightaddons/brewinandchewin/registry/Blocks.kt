package com.delightaddons.brewinandchewin.registry

import com.delightaddons.brewinandchewin.BrewinAndChewin
import com.delightaddons.brewinandchewin.behavior.BcProperties
import com.delightaddons.brewinandchewin.behavior.DecreasingServingsBehavior
import com.delightaddons.brewinandchewin.behavior.DelightColliders
import com.delightaddons.brewinandchewin.behavior.FloorSupportedBehavior
import com.delightaddons.brewinandchewin.behavior.IncreasingBitesBehavior
import com.delightaddons.brewinandchewin.behavior.KegBehavior
import com.delightaddons.brewinandchewin.behavior.UnripeCheeseWheelBehavior
import org.bukkit.block.BlockFace
import xyz.xenondevs.nova.initialize.Init
import xyz.xenondevs.nova.initialize.InitStage
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.model.ModelBuilder
import xyz.xenondevs.nova.world.block.behavior.BlockDrops
import xyz.xenondevs.nova.world.block.sound.SoundGroup
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_1
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL

@Init(stage = InitStage.PRE_PACK)
object Blocks {

    private fun ModelBuilder.rotateHorizontal(facing: BlockFace?): ModelBuilder = when (facing) {
        BlockFace.EAST -> rotateY(-90.0)
        BlockFace.SOUTH -> rotateY(180.0)
        BlockFace.WEST -> rotateY(90.0)
        else -> this
    }

    val COASTER = BrewinAndChewin.block("coaster") {
        behaviors(FloorSupportedBehavior(), BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOD)
        entityBacked(stateSelector = { DelightColliders.flatOnePx() }, eraseSelectedVanillaModels = true) {
            getModel("brewinandchewin:block/coaster")
        }
    }

    val FIERY_FONDUE_POT = BrewinAndChewin.block("fiery_fondue_pot") {
        behaviors(
            DecreasingServingsBehavior(
                property = BcProperties.FONDUE_LEVEL,
                minValue = 1,
                withHorizontalFacing = true,
                sound = "minecraft:item.bucket.fill"
            ),
            BlockDrops
        )
        breakable(hardness = 1.5)
        sounds(SoundGroup.METAL)
        entityBacked(stateSelector = { DelightColliders.tallNarrowPot() }, eraseSelectedVanillaModels = true) {
            val modelName = when (getPropertyValueOrNull(BcProperties.FONDUE_LEVEL) ?: 3) {
                1 -> "brewinandchewin:block/fiery_fondue_pot_level1"
                2 -> "brewinandchewin:block/fiery_fondue_pot_level2"
                else -> "brewinandchewin:block/fiery_fondue_pot_filled"
            }
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val FLAXEN_CHEESE_WHEEL = BrewinAndChewin.block("flaxen_cheese_wheel") {
        behaviors(
            DecreasingServingsBehavior(
                property = BcProperties.CHEESE_SERVINGS,
                minValue = 0,
                withHorizontalFacing = false
            ),
            BlockDrops
        )
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.mediumRound6Px() }, eraseSelectedVanillaModels = true) {
            val modelName = when (getPropertyValueOrNull(BcProperties.CHEESE_SERVINGS) ?: 3) {
                0 -> "brewinandchewin:block/flaxen_cheese_wheel3"
                1 -> "brewinandchewin:block/flaxen_cheese_wheel2"
                2 -> "brewinandchewin:block/flaxen_cheese_wheel1"
                else -> "brewinandchewin:block/flaxen_cheese_wheel"
            }
            getModel(modelName)
        }
    }

    val HEATING_CASK = BrewinAndChewin.block("heating_cask") {
        behaviors(BlockDrops)
        stateProperties(FACING_HORIZONTAL)
        breakable(hardness = 2.0)
        sounds(SoundGroup.WOOD)
        lightEmission(5)
        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
            getModel("brewinandchewin:block/heating_cask").rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val ICE_CRATE = BrewinAndChewin.block("ice_crate") {
        behaviors(BlockDrops)
        breakable(hardness = 1.5)
        sounds(SoundGroup.GLASS)
        stateBacked(BackingStateCategory.NOTE_BLOCK, BackingStateCategory.MUSHROOM_BLOCK) {
            getModel("brewinandchewin:block/ice_crate")
        }
    }

    val KEG = BrewinAndChewin.block("keg") {
        behaviors(KegBehavior, BlockDrops)
        breakable(hardness = 2.0)
        sounds(SoundGroup.WOOD)
        entityBacked(stateSelector = { DelightColliders.tallNarrowPot() }, eraseSelectedVanillaModels = true) {
            val vertical = getPropertyValueOrNull(BcProperties.KEG_VERTICAL) == true
            val modelName = if (vertical) "brewinandchewin:block/vertical_keg" else "brewinandchewin:block/keg"
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val PIZZA = BrewinAndChewin.block("pizza") {
        behaviors(
            DecreasingServingsBehavior(
                property = BcProperties.PIZZA_SERVINGS,
                minValue = 0,
                withHorizontalFacing = false
            ),
            BlockDrops
        )
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.flatTwoPx() }, eraseSelectedVanillaModels = true) {
            val modelName = when (getPropertyValueOrNull(BcProperties.PIZZA_SERVINGS) ?: 3) {
                0 -> "brewinandchewin:block/pizza_slice3"
                1 -> "brewinandchewin:block/pizza_slice2"
                2 -> "brewinandchewin:block/pizza_slice1"
                else -> "brewinandchewin:block/pizza"
            }
            getModel(modelName)
        }
    }

    val QUICHE = BrewinAndChewin.block("quiche") {
        behaviors(IncreasingBitesBehavior(BcProperties.QUICHE_BITES), BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.lowPad3Px() }, eraseSelectedVanillaModels = true) {
            val bites = getPropertyValueOrNull(BcProperties.QUICHE_BITES) ?: 0
            val modelName = if (bites == 0) "brewinandchewin:block/quiche" else "brewinandchewin:block/quiche_slice$bites"
            getModel(modelName).rotateHorizontal(getPropertyValueOrNull(FACING_HORIZONTAL))
        }
    }

    val SCARLET_CHEESE_WHEEL = BrewinAndChewin.block("scarlet_cheese_wheel") {
        behaviors(
            DecreasingServingsBehavior(
                property = BcProperties.CHEESE_SERVINGS,
                minValue = 0,
                withHorizontalFacing = false
            ),
            BlockDrops
        )
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.mediumRound6Px() }, eraseSelectedVanillaModels = true) {
            val modelName = when (getPropertyValueOrNull(BcProperties.CHEESE_SERVINGS) ?: 3) {
                0 -> "brewinandchewin:block/scarlet_cheese_wheel3"
                1 -> "brewinandchewin:block/scarlet_cheese_wheel2"
                2 -> "brewinandchewin:block/scarlet_cheese_wheel1"
                else -> "brewinandchewin:block/scarlet_cheese_wheel"
            }
            getModel(modelName)
        }
    }

    val UNRIPE_FLAXEN_CHEESE_WHEEL = BrewinAndChewin.block("unripe_flaxen_cheese_wheel") {
        behaviors(UnripeCheeseWheelBehavior, BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.mediumRound6Px() }, eraseSelectedVanillaModels = true) {
            val age = getPropertyValueOrNull(AGE_1) ?: 0
            val modelName = if (age == 0) "brewinandchewin:block/unripe_flaxen_cheese_wheel" else "brewinandchewin:block/semiripe_flaxen_cheese_wheel"
            getModel(modelName)
        }
    }

    val UNRIPE_SCARLET_CHEESE_WHEEL = BrewinAndChewin.block("unripe_scarlet_cheese_wheel") {
        behaviors(UnripeCheeseWheelBehavior, BlockDrops)
        breakable(hardness = 0.5)
        sounds(SoundGroup.WOOL)
        entityBacked(stateSelector = { DelightColliders.mediumRound6Px() }, eraseSelectedVanillaModels = true) {
            val age = getPropertyValueOrNull(AGE_1) ?: 0
            val modelName = if (age == 0) "brewinandchewin:block/unripe_scarlet_cheese_wheel" else "brewinandchewin:block/semiripe_scarlet_cheese_wheel"
            getModel(modelName)
        }
    }

}
