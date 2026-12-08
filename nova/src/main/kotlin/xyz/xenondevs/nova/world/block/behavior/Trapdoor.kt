/*
 * Implemented for Nova 2.0 following vanilla TrapDoorBlock semantics with click-aware half and
 * facing placement, hand and redstone toggling, waterlogging, SoundEngine-aware audio, and
 * impossible-state iron_trapdoor collider support.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.world.level.material.Fluids
import org.bukkit.Axis
import org.bukkit.Fluid
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.TrapDoor as BukkitTrapDoor
import org.bukkit.entity.Player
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
import xyz.xenondevs.nova.util.center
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
 * Implements vanilla-accurate trapdoor behavior:
 * - Orients facing and top/bottom half based on clicked face, vertical hit offset, and player look direction
 * - Toggles open/closed via right-click (when [canOpenWithHand] is `true`) and redstone signals
 * - Supports waterlogging (`FluidFlowMode.WATERLOG_OUT`) and schedules water ticks when toggled underwater
 * - Uses `minecraft:iron_trapdoor` impossible states (`powered = !open`) in [collider] by default
 *   to eliminate client-side hand-toggle prediction and state-stealing collisions
 * - Automatically adds [FACING_HORIZONTAL], [HALF], [OPEN], [POWERED], and [WATERLOGGED] plus `#minecraft:trapdoors`
 *
 * @param canOpenWithHand Whether players can toggle the trapdoor by right-clicking (`false` for iron-style trapdoors).
 * @param openSound Sound key played when opened.
 * @param closeSound Sound key played when closed.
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
        val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: BlockFace.NORTH
        val [facing, half] = computePlacement(
            clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE),
            clickedY = ctx.resolve(BlockPlace.CLICKED_LOCATION)?.y,
            blockY = block.y,
            replacing = ctx.resolve(BlockPlace.REPLACING_CLICKED_BLOCK) ?: false,
            playerFacing = playerFacing
        )
        val powered = block.isBlockIndirectlyPowered
        val inWater = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER

        return state.clone().apply {
            this[FACING_HORIZONTAL] = facing
            this[HALF] = half
            this[POWERED] = powered
            this[OPEN] = powered
            this[WATERLOGGED] = inWater
        }
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canOpenWithHand)
            return InteractionResult.Pass

        val newOpen = state[OPEN] != true
        val updated = state.clone().apply { this[OPEN] = newOpen }
        block.setBlockData(updated, false)

        if (updated[WATERLOGGED] == true) {
            block.world.serverLevel.scheduleTick(
                block.nmsPos,
                Fluids.WATER,
                Fluids.WATER.getTickDelay(block.world.serverLevel)
            )
        }

        val player = ctx[BlockInteract.SOURCE_PLAYER]
        playTrapdoorSound(block, updated, opened = newOpen, actor = player)
        val event = if (newOpen) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE
        block.world.sendGameEvent(player, event, Vector(block.x, block.y, block.z))

        return InteractionResult.Success(swing = true)
    }

    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val powered = block.isBlockIndirectlyPowered
        val wasPowered = state[POWERED] == true
        if (powered == wasPowered)
            return

        val wasOpen = state[OPEN] == true
        val updated = state.clone().apply {
            this[POWERED] = powered
            this[OPEN] = powered
        }
        block.setBlockData(updated, false)

        if (updated[WATERLOGGED] == true) {
            block.world.serverLevel.scheduleTick(
                block.nmsPos,
                Fluids.WATER,
                Fluids.WATER.getTickDelay(block.world.serverLevel)
            )
        }

        if (wasOpen != powered) {
            playTrapdoorSound(block, updated, opened = powered, actor = null)
            val event = if (powered) GameEvent.BLOCK_OPEN else GameEvent.BLOCK_CLOSE
            block.world.sendGameEvent(null, event, Vector(block.x, block.y, block.z))
        }
    }

    private fun playTrapdoorSound(block: Block, state: NovaBlockState, opened: Boolean, actor: Player?) {
        val soundKey = (if (opened) openSound else closeSound).asString()
        val pitch = 0.9f + (Math.random().toFloat() * 0.1f)
        val excludeActor = actor != null && SoundEngine.shouldExcludeInteractingPlayer(state, opened)
        val loc = block.center
        if (excludeActor) {
            for (viewer in block.world.players) {
                if (viewer != actor && viewer.location.distanceSquared(loc) <= 256.0) {
                    viewer.playSound(loc, soundKey, SoundCategory.BLOCKS, 1.0f, pitch)
                }
            }
        } else {
            block.world.playSound(loc, soundKey, SoundCategory.BLOCKS, 1.0f, pitch)
        }
    }

    companion object : Trapdoor() {

        /**
         * Creates a `stateSelector` for `NovaBlockBuilder.entityBacked` mapping trapdoor properties
         * onto [baseBlock] (defaulting to [BlockTypeEntries.IRON_TRAPDOOR]).
         *
         * When using [BlockTypeEntries.IRON_TRAPDOOR], sets `isPowered = !open` to map onto the
         * 32 impossible states never produced by survival vanilla iron trapdoors, preventing both
         * vanilla state collisions and client-side hand-toggle prediction.
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.IRON_TRAPDOOR): BlockSelectorScope.() -> BlockData =
            {
                val data = baseBlock.get().createBlockData() as BukkitTrapDoor
                val isOpen = getPropertyValueOrNull(OPEN) ?: false
                data.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
                data.half = getPropertyValueOrNull(HALF) ?: Bisected.Half.BOTTOM
                data.isOpen = isOpen
                data.isPowered = if (baseBlock == BlockTypeEntries.IRON_TRAPDOOR) {
                    !isOpen
                } else {
                    getPropertyValueOrNull(POWERED) ?: false
                }
                data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
                data
            }

        internal fun computePlacement(
            clickedFace: BlockFace?,
            clickedY: Double?,
            blockY: Int,
            replacing: Boolean,
            playerFacing: BlockFace
        ): Pair<BlockFace, Bisected.Half> {
            if (!replacing && clickedFace != null && clickedFace.axis != Axis.Y) {
                val half = if (clickedY != null && (clickedY - blockY) > 0.5) {
                    Bisected.Half.TOP
                } else {
                    Bisected.Half.BOTTOM
                }
                return clickedFace to half
            }

            val facing = playerFacing.oppositeFace
            val half = if (clickedFace == BlockFace.UP) Bisected.Half.BOTTOM else Bisected.Half.TOP
            return facing to half
        }

    }

}
