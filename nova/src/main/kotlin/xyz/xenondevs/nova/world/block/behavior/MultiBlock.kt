/*
 * Implemented for Nova 2.0 to support arbitrary 3D multi-block structures (e.g. 2x2x1, 3x2x2, L-shapes)
 * with optional horizontal rotation, headroom/protection validation, synchronized breaking and
 * break-overlay rendering, and optional interaction forwarding to the origin block.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.world.level.block.Blocks
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.integration.protection.ProtectionManager
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.novaBlock
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.block.state.property.IntProperty

/**
 * A 3D block offset relative to the origin (`0, 0, 0`) of a [MultiBlock] structure when facing [BlockFace.NORTH].
 *
 * Coordinate convention (matching Minecraft world axes for [BlockFace.NORTH]):
 * - `+x` = East (right when looking North)
 * - `+y` = Up
 * - `+z` = South (backward when looking North)
 */
data class PartOffset(val x: Int, val y: Int, val z: Int) {

    /**
     * Rotates this offset clockwise around the Y axis from [BlockFace.NORTH] to [facing],
     * matching [xyz.xenondevs.nova.resources.builder.layout.block.BlockModelSelectorScope.rotated].
     */
    fun rotate(facing: BlockFace): PartOffset = when (facing) {
        BlockFace.NORTH -> this
        BlockFace.EAST -> PartOffset(-z, y, x)
        BlockFace.SOUTH -> PartOffset(-x, y, -z)
        BlockFace.WEST -> PartOffset(z, y, -x)
        else -> this
    }

    companion object {

        /**
         * The origin offset `(0, 0, 0)` occupied by part index `0`.
         */
        val ORIGIN = PartOffset(0, 0, 0)

    }

}

/**
 * Supports arbitrary 3D multi-block structures occupying all block offsets in [parts].
 *
 * Each placed block stores its part index in [partProperty] (`0` is always [PartOffset.ORIGIN],
 * `1..<parts.size` are the sibling/filler cells). When [rotatable] is `true`, [FACING_HORIZONTAL]
 * is added automatically and all offsets are rotated clockwise around Y to match `defaultModel.rotated()`.
 *
 * Key features:
 * - Validates world height, replaceable space, loaded chunks, and [ProtectionManager] permissions on all cells
 * - Automatically places all sibling parts (`1..<parts.size`), setting `waterlogged` per-cell if present
 * - Synchronized breaking from any cell without duplicate drops, plus neighbor-change collapse
 * - Synchronized block-breaking animations via [getLinkedBlocks] (works seamlessly with both single-origin
 *   oversized 3D models using `emptyModel()` fillers and per-part models)
 * - Optional interaction & creative-pick forwarding from filler parts to the origin block
 *   (place [MultiBlock] before interactive behaviors such as [TileEntityInteractive] so filler clicks forward first)
 *
 * @param offsets All 3D offsets occupied by this structure relative to [PartOffset.ORIGIN] when facing North.
 *   [PartOffset.ORIGIN] is normalized to index `0` automatically. Must contain at least 2 distinct blocks.
 * @param rotatable Whether the footprint rotates with [FACING_HORIZONTAL].
 * @param partProperty Integer block state property storing each part's index (`0..<parts.size`).
 * @param forwardInteractionsToOrigin If `true`, right-clicking a non-origin part forwards `use`/`useItemOn`
 *   to the origin block's behaviors.
 * @param preserveWater If `true`, breaking underwater parts restores water instead of air (waterlogged
 *   parts always restore water regardless of this flag).
 */
open class MultiBlock(
    offsets: List<PartOffset>,
    val rotatable: Boolean = true,
    val partProperty: IntProperty = defaultPartProperty(normalizeOffsets(offsets).size),
    val forwardInteractionsToOrigin: Boolean = true,
    private val preserveWater: Boolean = false
) : BlockBehavior {

    /**
     * Normalized list of unique 3D offsets occupied by this multiblock, with [PartOffset.ORIGIN] at index `0`.
     */
    val parts: List<PartOffset> = normalizeOffsets(offsets)

    init {
        val values = partProperty.values
        require(parts.indices.all { it in values }) {
            "MultiBlock partProperty must contain all indices 0..${parts.lastIndex} (got $values)"
        }
    }

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = if (rotatable) setOf(FACING_HORIZONTAL, partProperty) else setOf(partProperty)

    /**
     * Returns `true` if [state] represents the origin cell (`part == 0`) of this multiblock.
     */
    fun isOrigin(state: NovaBlockState): Boolean =
        state[partProperty] == 0

    /**
     * Returns `true` if the proto block state in [scope] represents the origin cell (`part == 0`).
     */
    fun isOrigin(scope: BlockSelectorScope): Boolean =
        scope.getPropertyValueOrNull(partProperty) == 0

    /**
     * Resolves the origin block (`part == 0`) for a multiblock cell at [block] in [state],
     * or `null` if [state] does not have a valid part index or the origin is outside world bounds / unloaded.
     */
    fun getOriginBlock(block: Block, state: NovaBlockState): Block? {
        val partIndex = state[partProperty] ?: return null
        val partOffset = parts.getOrNull(partIndex) ?: return null
        val facing = resolveFacing(state)
        val rotated = partOffset.rotate(facing)
        val originX = block.x - rotated.x
        val originY = block.y - rotated.y
        val originZ = block.z - rotated.z
        val world = block.world
        if (originY < world.minHeight || originY >= world.maxHeight)
            return null
        if (!world.isChunkLoaded(originX shr 4, originZ shr 4))
            return null
        return world.getBlockAt(originX, originY, originZ)
    }

    /**
     * Returns all currently intact, loaded blocks belonging to the multiblock structure containing [block] in [state].
     */
    fun getPartBlocks(block: Block, state: NovaBlockState): List<Block> {
        val origin = getOriginBlock(block, state) ?: return emptyList()
        val facing = resolveFacing(state)
        val linked = ArrayList<Block>(parts.size)
        forEachIntactPart(origin, state.blockType, facing) { target, _ -> linked += target }
        return linked
    }

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        val facing = resolveFacing(data)
        val world = block.world
        val blockItem = ctx[BlockPlace.BLOCK_ITEM_STACK] ?: ItemStack.empty()
        val sourceTileEntity = ctx[BlockPlace.SOURCE_TILE_ENTITY]
        val responsiblePlayer = ctx[BlockPlace.RESPONSIBLE_PLAYER]

        for (index in 1 until parts.size) {
            val rotated = parts[index].rotate(facing)
            val targetX = block.x + rotated.x
            val targetY = block.y + rotated.y
            val targetZ = block.z + rotated.z
            if (targetY < world.minHeight || targetY >= world.maxHeight)
                return false
            if (!world.isChunkLoaded(targetX shr 4, targetZ shr 4))
                return false

            val target = world.getBlockAt(targetX, targetY, targetZ)
            if (!target.isEmpty && !target.blockData.isReplaceable)
                return false

            val permitted = when {
                sourceTileEntity != null -> ProtectionManager.canPlace(sourceTileEntity, blockItem, target)
                responsiblePlayer != null -> ProtectionManager.canPlace(responsiblePlayer, blockItem, target)
                else -> true
            }
            if (!permitted)
                return false
        }
        return true
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState = state.clone().apply {
        this[partProperty] = 0
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val partIndex = state[partProperty] ?: return false
        return partIndex == 0 || resolveValidOrigin(block, state) != null
    }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (!isOrigin(state))
            return
        val facing = resolveFacing(state)
        val hasWaterlogged = state[WATERLOGGED] != null
        for (index in 1 until parts.size) {
            val rotated = parts[index].rotate(facing)
            val target = block.getRelative(rotated.x, rotated.y, rotated.z)
            val partState = state.clone().apply {
                this[partProperty] = index
                if (hasWaterlogged) {
                    this[WATERLOGGED] = target.world.getFluidData(target.x, target.y, target.z).fluidType == Fluid.WATER
                }
            }
            target.setBlockData(partState, true)
        }
    }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        val origin = getOriginBlock(block, state) ?: return
        val facing = resolveFacing(state)
        val level = origin.world.serverLevel
        forEachIntactPart(origin, state.blockType, facing) { target, targetState ->
            if (target.x == block.x && target.y == block.y && target.z == block.z)
                return@forEachIntactPart
            val replacement = if (shouldRestoreWater(target, targetState)) {
                Blocks.WATER.defaultBlockState()
            } else {
                Blocks.AIR.defaultBlockState()
            }
            level.setBlock(target.nmsPos, replacement, 35)
        }
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val partIndex = state[partProperty] ?: return state
        val partOffset = parts.getOrNull(partIndex) ?: return state
        val facing = resolveFacing(state)
        val myRotated = partOffset.rotate(facing)
        val originX = block.x - myRotated.x
        val originY = block.y - myRotated.y
        val originZ = block.z - myRotated.z
        val neighborRelative = PartOffset(neighbor.x - originX, neighbor.y - originY, neighbor.z - originZ)

        val siblingIndex = findPartIndexForRotatedOffset(neighborRelative, facing)
        if (siblingIndex == -1 || siblingIndex == partIndex)
            return state

        val siblingState = neighborState as? NovaBlockState
        if (siblingState == null || !matchesPart(siblingState, state.blockType, siblingIndex, facing)) {
            return if (shouldRestoreWater(block, state)) {
                BlockType.WATER.createBlockData()
            } else {
                BlockType.AIR.createBlockData()
            }
        }
        return state
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!forwardInteractionsToOrigin || isOrigin(state))
            return InteractionResult.Pass
        val [origin, originState] = resolveValidOrigin(block, state) ?: return InteractionResult.Pass
        val originBlock = originState.blockType.novaBlock ?: return InteractionResult.Pass
        val forwardedCtx = forwardInteractContext(origin, originState, ctx)
        for (behavior in originBlock.behaviors) {
            if (behavior === this) continue
            val result = behavior.useItemOn(origin, originState, forwardedCtx)
            if (result !is InteractionResult.Pass)
                return result
        }
        return InteractionResult.Pass
    }

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!forwardInteractionsToOrigin || isOrigin(state))
            return InteractionResult.Pass
        val [origin, originState] = resolveValidOrigin(block, state) ?: return InteractionResult.Pass
        val originBlock = originState.blockType.novaBlock ?: return InteractionResult.Pass
        val forwardedCtx = forwardInteractContext(origin, originState, ctx)
        for (behavior in originBlock.behaviors) {
            if (behavior === this) continue
            val result = behavior.use(origin, originState, forwardedCtx)
            if (result !is InteractionResult.Pass)
                return result
        }
        return InteractionResult.Pass
    }

    override fun pickBlockCreative(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): ItemStack? {
        if (isOrigin(state))
            return null
        val [origin, originState] = resolveValidOrigin(block, state) ?: return null
        val originBlock = originState.blockType.novaBlock ?: return null
        val forwardedCtx = forwardInteractContext(origin, originState, ctx)
        return originBlock.behaviors.firstNotNullOfOrNull { behavior ->
            if (behavior === this) null else behavior.pickBlockCreative(origin, originState, forwardedCtx)
        }
    }

    override fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> =
        getPartBlocks(block, state)

    private fun resolveFacing(state: NovaBlockState): BlockFace =
        if (rotatable) state[FACING_HORIZONTAL] ?: BlockFace.NORTH else BlockFace.NORTH

    private fun matchesPart(
        candidate: NovaBlockState,
        expectedType: BlockType,
        expectedIndex: Int,
        expectedFacing: BlockFace
    ): Boolean {
        if (candidate.blockType != expectedType)
            return false
        if (candidate[partProperty] != expectedIndex)
            return false
        if (rotatable && (candidate[FACING_HORIZONTAL] ?: BlockFace.NORTH) != expectedFacing)
            return false
        return true
    }

    private fun resolveValidOrigin(block: Block, state: NovaBlockState): Pair<Block, NovaBlockState>? {
        val origin = getOriginBlock(block, state) ?: return null
        val originState = origin.blockData as? NovaBlockState ?: return null
        val facing = resolveFacing(state)
        if (!matchesPart(originState, state.blockType, 0, facing))
            return null
        return origin to originState
    }

    private fun findPartIndexForRotatedOffset(rotatedOffset: PartOffset, facing: BlockFace): Int {
        for (index in parts.indices) {
            if (parts[index].rotate(facing) == rotatedOffset)
                return index
        }
        return -1
    }

    private inline fun forEachIntactPart(
        origin: Block,
        expectedType: BlockType,
        facing: BlockFace,
        action: (Block, NovaBlockState) -> Unit
    ) {
        val world = origin.world
        for (index in parts.indices) {
            val rotated = parts[index].rotate(facing)
            val targetX = origin.x + rotated.x
            val targetY = origin.y + rotated.y
            val targetZ = origin.z + rotated.z
            if (targetY < world.minHeight || targetY >= world.maxHeight)
                continue
            if (!world.isChunkLoaded(targetX shr 4, targetZ shr 4))
                continue
            val target = world.getBlockAt(targetX, targetY, targetZ)
            val targetState = target.blockData as? NovaBlockState ?: continue
            if (matchesPart(targetState, expectedType, index, facing)) {
                action(target, targetState)
            }
        }
    }

    private fun shouldRestoreWater(block: Block, state: NovaBlockState): Boolean {
        return state[WATERLOGGED] == true ||
                (preserveWater && block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER)
    }

    private fun forwardInteractContext(
        origin: Block,
        originState: NovaBlockState,
        ctx: Context<BlockInteract>
    ): Context<BlockInteract> = Context.intention(BlockInteract)
        .param(BlockInteract.BLOCK, origin)
        .param(BlockInteract.BLOCK_STATE, originState)
        .param(BlockInteract.SOURCE_ENTITY, ctx[BlockInteract.SOURCE_ENTITY])
        .param(BlockInteract.SOURCE_TILE_ENTITY, ctx[BlockInteract.SOURCE_TILE_ENTITY])
        .param(BlockInteract.HELD_ITEM_STACK, ctx[BlockInteract.HELD_ITEM_STACK])
        .param(BlockInteract.HELD_HAND, ctx[BlockInteract.HELD_HAND])
        .param(BlockInteract.CLICKED_BLOCK_FACE, ctx[BlockInteract.CLICKED_BLOCK_FACE])
        .param(BlockInteract.CLICKED_LOCATION, ctx[BlockInteract.CLICKED_LOCATION])
        .param(BlockInteract.INCLUDE_DATA, ctx[BlockInteract.INCLUDE_DATA])
        .build()

    companion object {

        private val DEFAULT_PART_PROPERTY_KEY = Key.key("nova", "multiblock_part")

        internal fun defaultPartProperty(partCount: Int): IntProperty =
            IntProperty(DEFAULT_PART_PROPERTY_KEY, 0 until partCount)

        internal fun normalizeOffsets(offsets: List<PartOffset>): List<PartOffset> {
            val unique = LinkedHashSet<PartOffset>(offsets.size + 1)
            unique += PartOffset.ORIGIN
            unique.addAll(offsets)
            require(unique.size >= 2) {
                "MultiBlock must occupy at least 2 distinct blocks (got ${unique.size})"
            }
            return unique.toList()
        }

        /**
         * Creates a rectangular box [MultiBlock] of dimensions [width] (X) x [height] (Y) x [depth] (Z).
         *
         * By default the box extends from `0..<width`, `0..<height`, `0..<depth` relative to [PartOffset.ORIGIN]
         * when facing North. Set [centerX] or [centerZ] to `true` to center the footprint horizontally around the origin.
         */
        fun box(
            width: Int,
            height: Int,
            depth: Int,
            centerX: Boolean = false,
            centerZ: Boolean = false,
            rotatable: Boolean = true,
            forwardInteractionsToOrigin: Boolean = true,
            preserveWater: Boolean = false,
            partProperty: IntProperty? = null
        ): MultiBlock {
            require(width >= 1) { "MultiBlock width must be >= 1 (got $width)" }
            require(height >= 1) { "MultiBlock height must be >= 1 (got $height)" }
            require(depth >= 1) { "MultiBlock depth must be >= 1 (got $depth)" }
            require(width * height * depth >= 2) {
                "MultiBlock box must occupy at least 2 blocks (got ${width}x${height}x${depth})"
            }

            val startX = if (centerX) -(width / 2) else 0
            val startZ = if (centerZ) -(depth / 2) else 0
            val offsets = ArrayList<PartOffset>(width * height * depth)
            for (y in 0 until height) {
                for (z in startZ until startZ + depth) {
                    for (x in startX until startX + width) {
                        offsets += PartOffset(x, y, z)
                    }
                }
            }
            val normalized = normalizeOffsets(offsets)
            return MultiBlock(
                offsets = normalized,
                rotatable = rotatable,
                partProperty = partProperty ?: defaultPartProperty(normalized.size),
                forwardInteractionsToOrigin = forwardInteractionsToOrigin,
                preserveWater = preserveWater
            )
        }

        /**
         * Creates a [MultiBlock] occupying [PartOffset.ORIGIN] plus all provided [offsets] (when facing North).
         */
        fun of(
            vararg offsets: PartOffset,
            rotatable: Boolean = true,
            forwardInteractionsToOrigin: Boolean = true,
            preserveWater: Boolean = false,
            partProperty: IntProperty? = null
        ): MultiBlock {
            val normalized = normalizeOffsets(offsets.asList())
            return MultiBlock(
                offsets = normalized,
                rotatable = rotatable,
                partProperty = partProperty ?: defaultPartProperty(normalized.size),
                forwardInteractionsToOrigin = forwardInteractionsToOrigin,
                preserveWater = preserveWater
            )
        }

    }

}

/**
 * Returns `true` if the proto block state in this selector scope is the origin cell (`part == 0`) of [multiBlock].
 */
fun BlockSelectorScope.isOrigin(multiBlock: MultiBlock): Boolean =
    multiBlock.isOrigin(this)
