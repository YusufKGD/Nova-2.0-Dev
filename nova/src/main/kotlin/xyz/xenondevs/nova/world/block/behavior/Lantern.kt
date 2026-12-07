/*
 * Implemented for Nova 2.0 following vanilla LanternBlock semantics with floor/ceiling center
 * support checks, hanging state selection, waterlogging, and bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.core.Direction
import net.minecraft.world.level.block.Block as NmsBlock
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Lantern as BukkitLantern
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HANGING
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate floor or ceiling-hanging lantern behavior:
 * - Automatically hangs from the ceiling when placed against the underside of a block (`HANGING = true`)
 *   or sits on the floor (`HANGING = false`), falling back to whichever support is valid
 * - Verifies center support (`Block.canSupportCenter`) on placement and breaks to air if support is removed
 * - Supports waterlogging (`FluidFlowMode.WATERLOG_OUT`)
 * - Automatically adds [HANGING] and [WATERLOGGED] state properties
 */
open class Lantern : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(HANGING, WATERLOGGED)

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean = false

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val hanging = state[HANGING] == true
        val supportDir = if (hanging) BlockFace.UP else BlockFace.DOWN
        val supportBlock = block.getRelative(supportDir)
        val nmsSupportFace = if (hanging) Direction.DOWN else Direction.UP
        return NmsBlock.canSupportCenter(block.world.serverLevel, supportBlock.nmsPos, nmsSupportFace)
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER

        val preferHanging = clickedFace == BlockFace.DOWN
        val preferred = state.clone().apply {
            this[HANGING] = preferHanging
            this[WATERLOGGED] = waterlogged
        }
        if (canSurvive(block, preferred))
            return preferred

        val fallback = state.clone().apply {
            this[HANGING] = !preferHanging
            this[WATERLOGGED] = waterlogged
        }
        return if (canSurvive(block, fallback)) fallback else preferred
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val supportDir = if (state[HANGING] == true) BlockFace.UP else BlockFace.DOWN
        if (direction == supportDir && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }

    companion object : Lantern() {

        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping
         * `hanging` and `waterlogged` onto the configured lantern backing block
         * (`resource_pack.generation.backing_blocks.lantern`, defaulting to
         * `minecraft:waxed_weathered_copper_lantern`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyLanternProperties(BackingBlockConfig.lantern())
        }

        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping
         * `hanging` and `waterlogged` onto an explicit vanilla lantern [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyLanternProperties(baseBlock.get().createBlockData() as BukkitLantern)
        }

        private fun BlockSelectorScope.applyLanternProperties(data: BukkitLantern): BukkitLantern {
            data.isHanging = getPropertyValueOrNull(HANGING) ?: false
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
            return data
        }

    }

}
