package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.state.properties.SideChainPart
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.TrapDoor
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.novaTileEntity
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SIDE_CHAIN_PART
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.block.tileentity.ShelfTileEntity

/**
 * Full MC 26.3 vanilla-parity Shelf behavior (`ShelfBlock` / `SideChainPartBlock`):
 * - Faces toward the placing player (`FACING_HORIZONTAL`), supports waterlogging (`WATERLOGGED`),
 *   redstone powering (`POWERED`), and automatic side-chaining up to 3 powered shelves (`SIDE_CHAIN_PART`).
 * - Emits vanilla bitmask redstone comparator signal (`0..7`) from the back face.
 * - Pair with [ShelfTileEntity] (`tickrate(0)`, `behaviors(Shelf, TileEntityInteractive, BlockDrops)`,
 *   `shapedBacked(ShapedBackingPool.SHELF)`).
 */
open class Shelf(
    val maxChainLength: Int = 3,
    val waterloggable: Boolean = true
) : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = if (waterloggable) {
            setOf(FACING_HORIZONTAL, POWERED, SIDE_CHAIN_PART, WATERLOGGED)
        } else {
            setOf(FACING_HORIZONTAL, POWERED, SIDE_CHAIN_PART)
        }
    
    override val tags = provider(setOf(BlockTypeTags.WOODEN_SHELVES))
    
    override val defaultFluidFlowMode: (BlockSelectorScope.() -> FluidFlowMode)?
        get() = if (waterloggable) ({ FluidFlowMode.WATERLOG_OUT }) else null
    
    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: BlockFace.NORTH
        val towardPlayer = playerFacing.oppositeFace
        val powered = block.isBlockIndirectlyPowered
        val waterlogged = waterloggable && block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        
        return state.clone().apply {
            this[FACING_HORIZONTAL] = towardPlayer
            this[POWERED] = powered
            this[SIDE_CHAIN_PART] = SideChainPart.UNCONNECTED
            if (waterloggable) this[WATERLOGGED] = waterlogged
        }
    }
    
    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[POWERED] == true) {
            recomputeChainAround(block, state[FACING_HORIZONTAL] ?: BlockFace.NORTH, maxChainLength)
        }
    }
    
    override fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) {
        val facing = state[FACING_HORIZONTAL] ?: return
        recomputeChainAround(block, facing, maxChainLength)
    }
    
    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        val wasPowered = state[POWERED] == true
        val isPowered = block.isBlockIndirectlyPowered
        if (wasPowered != isPowered) {
            val facing = state[FACING_HORIZONTAL] ?: BlockFace.NORTH
            val updated = state.clone().apply {
                this[POWERED] = isPowered
                if (!isPowered) this[SIDE_CHAIN_PART] = SideChainPart.UNCONNECTED
            }
            block.setBlockData(updated, true)
            recomputeChainAround(block, facing, maxChainLength)
        }
    }
    
    override fun hasAnalogOutputSignal(state: NovaBlockState): Boolean = true
    
    override fun getAnalogOutputSignal(block: Block, state: NovaBlockState, direction: BlockFace): Int {
        val facing = state[FACING_HORIZONTAL] ?: return 0
        if (direction != facing.oppositeFace)
            return 0
        val te = block.novaTileEntity as? ShelfTileEntity ?: return 0
        return te.computeComparatorSignal()
    }
    
    companion object : Shelf() {
        
        /**
         * Returns the horizontal direction pointing to the viewer's LEFT when looking at the front face of a shelf facing [facing].
         */
        internal fun viewerLeft(facing: BlockFace): BlockFace = when (facing) {
            BlockFace.NORTH -> BlockFace.EAST
            BlockFace.EAST -> BlockFace.SOUTH
            BlockFace.SOUTH -> BlockFace.WEST
            BlockFace.WEST -> BlockFace.NORTH
            else -> BlockFace.EAST
        }
        
        /**
         * Returns the horizontal direction pointing to the viewer's RIGHT when looking at the front face of a shelf facing [facing].
         */
        internal fun viewerRight(facing: BlockFace): BlockFace = viewerLeft(facing).oppositeFace
        
        /**
         * Resolves which shelf slot (`0` = left, `1` = center, `2` = right from viewer perspective) was clicked
         * given horizontal click offset `(dx, dz)` from block center `(x + 0.5, z + 0.5)`.
         */
        internal fun resolveClickedSlot(facing: BlockFace, dx: Double, dz: Double): Int {
            val right = viewerRight(facing)
            val u = dx * right.modX + dz * right.modZ
            return when {
                u < -1.0 / 6.0 -> 0
                u > 1.0 / 6.0 -> 2
                else -> 1
            }
        }
        
        /**
         * Collects all powered shelves belonging to the same contiguous horizontal chain (ordered left-to-right
         * from viewer perspective, up to [maxChainLength] shelves) containing [block].
         */
        fun collectPoweredChain(block: Block, facing: BlockFace, maxChainLength: Int = 3): List<Block> {
            val state = block.blockData as? NovaBlockState ?: return emptyList()
            if (!isPoweredShelfWithFacing(state, facing))
                return emptyList()
            
            val leftDir = viewerLeft(facing)
            val rightDir = leftDir.oppositeFace
            
            // Walk to leftmost connected powered shelf
            var leftmost = block
            var steps = 0
            while (steps < maxChainLength * 2) {
                val next = leftmost.getRelative(leftDir)
                val nextState = next.blockData as? NovaBlockState ?: break
                if (!isPoweredShelfWithFacing(nextState, facing)) break
                leftmost = next
                steps++
            }
            
            // Collect contiguous run going right
            val run = ArrayList<Block>()
            var curr = leftmost
            while (run.size < maxChainLength * 4) {
                val currState = curr.blockData as? NovaBlockState ?: break
                if (!isPoweredShelfWithFacing(currState, facing)) break
                run.add(curr)
                curr = curr.getRelative(rightDir)
            }
            
            // Partition contiguous run into chunks of size maxChainLength (matching vanilla SideChainPartBlock)
            val idx = run.indexOf(block)
            if (idx < 0) return listOf(block)
            val chunkStart = (idx / maxChainLength) * maxChainLength
            val chunkEnd = minOf(chunkStart + maxChainLength, run.size)
            return run.subList(chunkStart, chunkEnd)
        }
        
        internal fun recomputeChainAround(origin: Block, facing: BlockFace, maxChainLength: Int) {
            val leftDir = viewerLeft(facing)
            val rightDir = leftDir.oppositeFace
            val visited = HashSet<Block>()
            
            val seeds = listOf(origin, origin.getRelative(leftDir), origin.getRelative(rightDir))
            for (seed in seeds) {
                if (seed in visited) continue
                val seedState = seed.blockData as? NovaBlockState ?: continue
                if (!isPoweredShelfWithFacing(seedState, facing)) continue
                
                // Find leftmost of contiguous powered shelf run
                var leftmost = seed
                var guard = 0
                while (guard++ < 32) {
                    val prev = leftmost.getRelative(leftDir)
                    val prevState = prev.blockData as? NovaBlockState ?: break
                    if (!isPoweredShelfWithFacing(prevState, facing)) break
                    leftmost = prev
                }
                
                val run = ArrayList<Block>()
                var curr = leftmost
                while (run.size < 32) {
                    val currState = curr.blockData as? NovaBlockState ?: break
                    if (!isPoweredShelfWithFacing(currState, facing)) break
                    run.add(curr)
                    visited.add(curr)
                    curr = curr.getRelative(rightDir)
                }
                
                // Assign SideChainPart in chunks of maxChainLength
                var offset = 0
                while (offset < run.size) {
                    val end = minOf(offset + maxChainLength, run.size)
                    val chunk = run.subList(offset, end)
                    for (i in chunk.indices) {
                        val b = chunk[i]
                        val part = when {
                            chunk.size == 1 -> SideChainPart.UNCONNECTED
                            i == 0 -> SideChainPart.LEFT
                            i == chunk.lastIndex -> SideChainPart.RIGHT
                            else -> SideChainPart.CENTER
                        }
                        val st = b.blockData as? NovaBlockState ?: continue
                        if (st[SIDE_CHAIN_PART] != part) {
                            b.setBlockData(st.clone().apply { this[SIDE_CHAIN_PART] = part }, false)
                        }
                    }
                    offset = end
                }
            }
        }
        
        private fun isPoweredShelfWithFacing(state: NovaBlockState, facing: BlockFace): Boolean =
            state[POWERED] == true && state[SIDE_CHAIN_PART] != null && state[FACING_HORIZONTAL] == facing
        
        /**
         * Creates a bootstrap-safe zero-worldgen collider for shelves (`iron_trapdoor[open=true, powered=false]`,
         * solid wall-mounted plate matching shelf orientation & waterlogging without client toggle prediction).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            val trapdoor = BlockTypeEntries.IRON_TRAPDOOR.get().createBlockData() as TrapDoor
            trapdoor.facing = getPropertyValueOrNull(FACING_HORIZONTAL) ?: BlockFace.NORTH
            trapdoor.isOpen = true
            trapdoor.isPowered = false
            trapdoor.half = Bisected.Half.BOTTOM
            trapdoor.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
            trapdoor
        }
        
    }
    
}
