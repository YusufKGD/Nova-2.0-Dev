/*
 * Implemented for Nova 2.0 following vanilla DoublePlantBlock semantics with 2-block placement
 * validation, automatic upper-half placement, synchronized breaking without duplicate drops,
 * and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.Blocks
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.itemTypeOrNull
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.behavior.Fertilizing
import xyz.xenondevs.nova.world.item.novaItem

/**
 * Implements vanilla-accurate two-block-tall plant/flower behavior (`DoublePlantBlock`):
 * - Checks world height and air/replaceable headroom above before placement
 * - Automatically places the upper half (`DOUBLE_BLOCK_HALF = TOP`) on placement
 * - Validates soil beneath the lower half and matching lower half beneath the upper half
 * - Cleans up the lower half without duplicate drops when the upper half is broken
 * - Optional [bonemealClone] mode matching vanilla 2-block flowers (sunflower, lilac, rose bush, peony)
 * - Automatically adds [DOUBLE_BLOCK_HALF]
 */
open class DoublePlant(
    allowedSoilTags: Set<TagKey<NmsBlock>> = setOf(BlockTags.SUPPORTS_VEGETATION),
    allowedSoilBlocks: Set<RegistryEntry.Paper<BlockType>> = setOf(BlockTypeEntries.FARMLAND),
    requireFarmland: Boolean = false,
    private val bonemealClone: Boolean = false,
    private val waterloggable: Boolean = false
) : Bush(
    allowedSoilTags = allowedSoilTags,
    allowedSoilBlocks = allowedSoilBlocks,
    requireFarmland = requireFarmland
) {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = if (waterloggable) setOf(DOUBLE_BLOCK_HALF, WATERLOGGED) else setOf(DOUBLE_BLOCK_HALF)

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = {
            if (waterloggable && getPropertyValueOrNull(DOUBLE_BLOCK_HALF) != Bisected.Half.TOP) {
                FluidFlowMode.WATERLOG_OUT
            } else {
                FluidFlowMode.BREAK
            }
        }

    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean =
        waterloggable && state[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        if (block.y >= block.world.maxHeight - 1)
            return false
        if (waterloggable && block.isLiquid && !WaterPlant.isFullWaterSource(block))
            return false
        val above = block.getRelative(BlockFace.UP)
        if ((!above.isEmpty && !above.blockData.isReplaceable) || (waterloggable && above.isLiquid))
            return false
        return super.canPlace(block, data, ctx)
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        if (state[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
            val below = block.getRelative(BlockFace.DOWN).blockData as? NovaBlockState ?: return false
            return below.blockType == state.blockType && below[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM
        }
        return super.canSurvive(block, state)
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        return state.clone().apply {
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM
            if (waterloggable) {
                this[WATERLOGGED] = WaterPlant.isFullWaterSource(block)
            }
        }
    }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[DOUBLE_BLOCK_HALF] != Bisected.Half.BOTTOM)
            return
        val upper = state.clone().apply {
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP
            if (waterloggable) {
                this[WATERLOGGED] = false
            }
        }
        block.getRelative(BlockFace.UP).setBlockData(upper, true)
    }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        val half = state[DOUBLE_BLOCK_HALF] ?: return
        val partner = block.getRelative(if (half == Bisected.Half.TOP) BlockFace.DOWN else BlockFace.UP)
        val partnerData = partner.blockData as? NovaBlockState
        if (partnerData != null && partnerData.blockType == state.blockType && partnerData[DOUBLE_BLOCK_HALF] != half) {
            val replacement = if (waterloggable && partnerData[WATERLOGGED] == true) {
                Blocks.WATER.defaultBlockState()
            } else {
                Blocks.AIR.defaultBlockState()
            }
            block.world.serverLevel.setBlock(partner.nmsPos, replacement, 35)
        }
    }

    override fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> {
        val half = state[DOUBLE_BLOCK_HALF] ?: return emptyList()
        val other = block.getRelative(if (half == Bisected.Half.BOTTOM) BlockFace.UP else BlockFace.DOWN)
        val otherState = other.blockData as? NovaBlockState
        return if (otherState != null && otherState.blockType == state.blockType && otherState[DOUBLE_BLOCK_HALF] != half) {
            listOf(block, other)
        } else {
            listOf(block)
        }
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!bonemealClone)
            return InteractionResult.Pass
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val isBonemeal = heldItem.type.asItemType() == ItemType.BONE_MEAL ||
            heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == false
        if (!isBonemeal)
            return InteractionResult.Pass
        val drop = state.blockType.itemTypeOrNull?.createItemStack() ?: return InteractionResult.Pass
        val loc = block.location.add(0.5, 0.5, 0.5)
        block.world.dropItemNaturally(loc, drop)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.35, 0.35, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        block.world.sendGameEvent(
            ctx[BlockInteract.SOURCE_PLAYER],
            GameEvent.BLOCK_CHANGE,
            Vector(block.x, block.y, block.z)
        )
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val half = state[DOUBLE_BLOCK_HALF] ?: return state
        if (direction.axis == Axis.Y && (half == Bisected.Half.BOTTOM) == (direction == BlockFace.UP)) {
            val other = neighborState as? NovaBlockState
            if (other == null || other.blockType != state.blockType || other[DOUBLE_BLOCK_HALF] == half) {
                if (half == Bisected.Half.TOP) {
                    // Bottom half was removed (and already handled drops): silently clear top half without duplicate drops
                    block.world.serverLevel.setBlock(block.nmsPos, Blocks.AIR.defaultBlockState(), 35)
                    return state
                }
                return if (waterloggable && state[WATERLOGGED] == true) {
                    BlockType.WATER.createBlockData()
                } else {
                    BlockType.AIR.createBlockData()
                }
            }
        }
        if (half == Bisected.Half.BOTTOM && direction == BlockFace.DOWN && !isValidSoilData(neighborState)) {
            val above = block.getRelative(BlockFace.UP)
            val aboveData = above.blockData as? NovaBlockState
            if (aboveData != null && aboveData.blockType == state.blockType && aboveData[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
                block.world.serverLevel.setBlock(above.nmsPos, Blocks.AIR.defaultBlockState(), 35)
            }
            BlockUtils.playBreakEffects(state, block, null)
            return if (waterloggable && state[WATERLOGGED] == true) {
                BlockType.WATER.createBlockData()
            } else {
                BlockType.AIR.createBlockData()
            }
        }
        return state
    }

    companion object : DoublePlant() {

        /**
         * Creates a bootstrap-safe non-solid tall-plant `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the shared `pitcher_crop[half=upper, age=4]` collider (`10x15x10`, centered, zero XZ jitter).
         *
         * Prefer `stateBacked(BackingStateCategory.SUGAR_CANE)` first for zero-entity `12x16x12` tall plants.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.pitcherCropTop()
        }

        /**
         * Creates a bootstrap-safe waterloggable tall-plant `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using `dead_tube_coral[waterlogged=false|true]` (`12x15x12` hitbox, zero natural worldgen).
         */
        fun waterloggableCollider(): BlockSelectorScope.() -> BlockData = {
            SharedPlantColliders.deadCoral(getPropertyValueOrNull(WATERLOGGED) == true)
        }

        /**
         * Creates a per-state `categorySelector` for waterloggable 2-block shoreline plants (like Cattails):
         * routes `WATERLOGGED = true` states to real [BackingStateCategory.KELP] states (zero air pockets,
         * fallback `dead_tube_coral[waterlogged=true]`) and dry states to real [BackingStateCategory.SUGAR_CANE]
         * states (`12x16x12` tall hitbox, fallback `pitcher_crop[half=upper, age=4]`).
         */
        fun waterloggableBackingCategories(): BlockSelectorScope.() -> List<BackingStateCategory> = {
            if (getPropertyValueOrNull(WATERLOGGED) == true) {
                listOf(BackingStateCategory.KELP)
            } else {
                listOf(BackingStateCategory.SUGAR_CANE)
            }
        }

        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }

    }

}
