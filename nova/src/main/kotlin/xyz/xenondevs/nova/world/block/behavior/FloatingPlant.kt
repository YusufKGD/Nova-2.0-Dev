/*
 * Implemented for Nova 2.0 following vanilla WaterlilyBlock / OnLiquid semantics: plants that float
 * on water, ice, or lava surfaces (pair with PlaceOnLiquid item behavior for direct fluid-surface
 * placement).
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.material.Fluids
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.TrapDoor as BukkitTrapDoor
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType

/**
 * Implements floating-on-liquid plant behavior (like vanilla Lily Pads, water lotuses, or lava lotuses):
 * - Survives only above an allowed liquid source ([onWater], [onLava]) or [allowIce] ice blocks,
 *   with no liquid inside the plant block itself
 * - Optionally [stackable] so tall floating plants can stack on top of themselves
 * - Breaks cleanly when the liquid underneath is removed or drained
 * - Pair with `PlaceOnLiquid` item behavior on the block item so players can place it directly on
 *   liquid surfaces with a single right-click
 */
open class FloatingPlant(
    private val onWater: Boolean = true,
    private val onLava: Boolean = false,
    private val allowIce: Boolean = true,
    private val stackable: Boolean = false
) : BlockBehavior {

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.BREAK }

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val below = block.getRelative(BlockFace.DOWN)
        if (stackable && (below.blockData as? NovaBlockState)?.blockType == state.blockType)
            return true

        val level = block.world.serverLevel
        val fluidHere = level.getFluidState(block.nmsPos).type
        if (fluidHere != Fluids.EMPTY)
            return false

        val belowFluid = level.getFluidState(below.nmsPos).type
        val belowBlock = below.blockData.nmsBlockState
        return isValidLiquidSurface(
            belowIsWaterSource = belowFluid == Fluids.WATER,
            belowIsLavaSource = belowFluid == Fluids.LAVA,
            belowIsIce = belowBlock.`is`(Blocks.ICE),
            onWater = onWater,
            onLava = onLava,
            allowIce = allowIce
        )
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (direction == BlockFace.DOWN && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }

    companion object : FloatingPlant() {

        internal fun isValidLiquidSurface(
            belowIsWaterSource: Boolean,
            belowIsLavaSource: Boolean,
            belowIsIce: Boolean,
            onWater: Boolean,
            onLava: Boolean,
            allowIce: Boolean
        ): Boolean {
            if (onWater && (belowIsWaterSource || (allowIce && belowIsIce)))
                return true
            if (onLava && belowIsLavaSource)
                return true
            return false
        }

        /**
         * Creates a bootstrap-safe floating pad `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an impossible survival state (`iron_trapdoor[facing=north, half=bottom, open=false,
         * powered=true, waterlogged=false]`) so natural vanilla lily pads keep their biome tinting
         * and random rotations.
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            val data = BlockTypeEntries.IRON_TRAPDOOR.get().createBlockData() as BukkitTrapDoor
            data.facing = BlockFace.NORTH
            data.half = Bisected.Half.BOTTOM
            data.isOpen = false
            data.isPowered = true
            data.isWaterlogged = false
            data
        }

        /**
         * Creates a bootstrap-safe floating pad `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }

        /**
         * Returns the matching set of Bukkit [Fluid]s for `PlaceOnLiquid` item behavior.
         */
        fun fluidsFor(onWater: Boolean, onLava: Boolean): Set<Fluid> = buildSet {
            if (onWater) add(Fluid.WATER)
            if (onLava) add(Fluid.LAVA)
        }

    }

}
