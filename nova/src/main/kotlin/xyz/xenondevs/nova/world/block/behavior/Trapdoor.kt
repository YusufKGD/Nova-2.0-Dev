/*
 * Ported and adapted from CraftEngine's TrapDoorBlockBehavior (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified and extended for Nova 2.0 with native NMS BlockState integration,
 * waterlogging, redstone event handling, pathfinding, and collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import org.bukkit.Axis
import org.bukkit.Bukkit
import org.bukkit.Fluid
import org.bukkit.GameEvent
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.TrapDoor as BukkitTrapDoor
import org.bukkit.entity.Player
import org.bukkit.event.block.BlockRedstoneEvent
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.logic.sound.SoundEngine
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.HALF
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.OPEN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Implements vanilla-accurate trapdoor placement, orientation, top/bottom half selection from
 * click face and click Y, hand toggling, redstone toggling with [BlockRedstoneEvent], waterlogging,
 * and pathfinding.
 *
 * Automatically adds [FACING_HORIZONTAL], [HALF], [OPEN], [POWERED], and [WATERLOGGED] state
 * properties, plus the `minecraft:trapdoors` tag.
 */
open class Trapdoor(
    private val canOpenWithHand: Boolean = true,
    private val openSound: Key = Key.key("minecraft", "block.wooden_trapdoor.open"),
    private val closeSound: Key = Key.key("minecraft", "block.wooden_trapdoor.close")
) : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(FACING_HORIZONTAL, HALF, OPEN, POWERED, WATERLOGGED)

    override val tags = provider { setOf(BlockTypeTags.TRAPDOORS) }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean = when (type) {
        PathComputationType.LAND, PathComputationType.AIR -> state[OPEN] == true
        PathComputationType.WATER -> state[WATERLOGGED] == true
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val clickedLocation = ctx.resolve(BlockPlace.CLICKED_LOCATION)
        val replacing = ctx.resolve(BlockPlace.REPLACING_CLICKED_BLOCK) == true
        val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: BlockFace.NORTH

        val [facing, half] = computePlacement(clickedFace, clickedLocation?.y, block.y, replacing, playerFacing)
        val powered = block.isBlockIndirectlyPowered
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER

        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[HALF] = half
            this[POWERED] = powered
            this[OPEN] = powered
            this[WATERLOGGED] = waterlogged
        }
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canOpenWithHand)
            return InteractionResult.Pass

        val nowOpen = state[OPEN] != true
        val newState = state.clone().apply {
            this[OPEN] = nowOpen
        }
        block.setBlockData(newState, true)
        emitToggleEffects(block, newState, nowOpen, ctx[BlockInteract.SOURCE_PLAYER])
        return InteractionResult.Success(swing = true)
    }

    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val hasSignal = block.isBlockIndirectlyPowered
        if (hasSignal == (state[POWERED] == true))
            return

        val oldPower = if (state[OPEN] == true) 15 else 0
        val newPower = block.blockPower
        val event = BlockRedstoneEvent(block, oldPower, newPower)
        Bukkit.getPluginManager().callEvent(event)
        val effectiveSignal = event.newCurrent > 0

        val changed = (state[OPEN] == true) != effectiveSignal
        val newState = state.clone().apply {
            this[POWERED] = effectiveSignal
            if (changed) {
                this[OPEN] = effectiveSignal
            }
        }
        block.setBlockData(newState, false)
        if (changed) {
            emitToggleEffects(block, newState, effectiveSignal, null)
        }
    }

    private fun emitToggleEffects(
        block: Block,
        state: NovaBlockState,
        open: Boolean,
        source: org.bukkit.entity.Entity?
    ) {
        val sound = if (open) openSound else closeSound
        val except = if (SoundEngine.shouldExcludeInteractingPlayer(state, open)) {
            (source as? Player)?.nmsEntity
        } else {
            null
        }
        block.world.serverLevel.playSound(
            except,
            block.nmsPos,
            SoundEvent.createVariableRangeEvent(Identifier.parse(sound.asString())),
            SoundSource.BLOCKS,
            1.0f,
            0.9f + Math.random().toFloat() * 0.1f
        )
        block.world.sendGameEvent(
            source,
            if (open) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE,
            Vector(block.x, block.y, block.z)
        )
    }

    companion object : Trapdoor() {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping this trapdoor's
         * `facing`, `half`, `open`, `powered`, and `waterlogged` properties onto the given vanilla
         * trapdoor [baseBlock] (defaulting to [BlockTypeEntries.IRON_TRAPDOOR]).
         *
         * When using [BlockTypeEntries.IRON_TRAPDOOR], `powered` is set to `!open` so Nova only uses
         * the 32 impossible states (`open != powered`) that survival vanilla iron trapdoors never enter,
         * leaving all vanilla iron trapdoors untouched while disabling client-side hand-open prediction.
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.IRON_TRAPDOOR): BlockSelectorScope.() -> BlockData =
            {
                val data = baseBlock.get().createBlockData() as BukkitTrapDoor
                val open = getPropertyValueOrNull(OPEN) ?: false
                data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
                data.half = getPropertyValueOrNull(HALF) ?: Bisected.Half.BOTTOM
                data.isOpen = open
                data.isPowered =
                    if (baseBlock == BlockTypeEntries.IRON_TRAPDOOR) !open else (getPropertyValueOrNull(POWERED)
                        ?: false)
                data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
                data
            }

        internal fun computePlacement(
            clickedFace: BlockFace?,
            clickedY: Double?,
            blockY: Int,
            replacingClickedBlock: Boolean,
            playerFacing: BlockFace
        ): Pair<BlockFace, Bisected.Half> {
            return if (!replacingClickedBlock && clickedFace != null && (clickedFace.axis == Axis.X || clickedFace.axis == Axis.Z)) {
                val half =
                    if (clickedY != null && (clickedY - blockY) > 0.5) Bisected.Half.TOP else Bisected.Half.BOTTOM
                clickedFace to half
            } else {
                val half = if (clickedFace == BlockFace.UP) Bisected.Half.BOTTOM else Bisected.Half.TOP
                playerFacing.oppositeFace to half
            }
        }

    }

}
