/*
 * Implemented for Nova 2.0 following vanilla AmethystCluster / Cocoa / WallTorch directional
 * attachment semantics across 6 cartesian or 4 horizontal faces with host filtering and optional
 * waterlogging.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.TagKey
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.SupportType
import org.bukkit.Fluid
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.block.CraftBlock
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BackingBlockConfig
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED

/**
 * Attaches a directional block to a sturdy host block face (either all 6 cartesian faces like
 * Amethyst Clusters / Coral Fans, or 4 horizontal walls like Cocoa / Wall Torches).
 *
 * The `facing` property points **outward** from the host block (matching vanilla `AmethystClusterBlock`
 * and `WallTorchBlock`).
 *
 * @param sixDirections If `true`, uses [FACING_CARTESIAN] (6 faces); if `false`, uses [FACING_HORIZONTAL] (4 wall faces).
 * @param waterloggable Whether this block supports [WATERLOGGED] (`FluidFlowMode.WATERLOG_OUT`).
 * @param requireSturdyFace Whether the host block face must be full-sturdy (defaults to `true`).
 * @param allowedHostTags Optional whitelist/blacklist of NMS block tags for the supporting host block.
 * @param allowedHostBlocks Optional whitelist/blacklist of [BlockType]s for the supporting host block.
 * @param blacklistMode If `true`, inverts [allowedHostTags] and [allowedHostBlocks] into a blacklist.
 */
open class DirectionalAttached(
    private val sixDirections: Boolean = true,
    private val waterloggable: Boolean = false,
    private val requireSturdyFace: Boolean = true,
    private val allowedHostTags: Set<TagKey<NmsBlock>> = emptySet(),
    private val allowedHostBlocks: Set<RegistryEntry.Paper<BlockType>> = emptySet(),
    private val blacklistMode: Boolean = false
) : BlockBehavior {

    val facingProperty: BlockStateProperty<BlockFace>
        get() = if (sixDirections) FACING_CARTESIAN else FACING_HORIZONTAL

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(facingProperty)
            if (waterloggable) add(WATERLOGGED)
        }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { if (waterloggable) FluidFlowMode.WATERLOG_OUT else FluidFlowMode.BREAK }

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val candidates = buildList {
            val clicked = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
            if (clicked != null && isAllowedDirection(clicked)) add(clicked)
            for (face in allowedFaces()) {
                if (face != clicked) add(face)
            }
        }
        val chosen = candidates.firstOrNull { face -> isValidHost(block.getRelative(face.oppositeFace), face) }
            ?: candidates.first()
        return state.clone().apply {
            this[facingProperty] = chosen
            if (waterloggable) {
                this[WATERLOGGED] = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
            }
        }
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val facing = state[facingProperty] ?: return false
        return isValidHost(block.getRelative(facing.oppositeFace), facing)
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val facing = state[facingProperty] ?: return state
        if (dir == facing.oppositeFace && !isValidHost(neighbor, facing)) {
            BlockUtils.playBreakEffects(state, block, null)
            return if (waterloggable && state[WATERLOGGED] == true) BlockType.WATER.createBlockData() else BlockType.AIR.createBlockData()
        }
        return state
    }

    private fun isAllowedDirection(face: BlockFace): Boolean =
        face in allowedFaces()

    private fun allowedFaces(): List<BlockFace> =
        if (sixDirections) ALL_FACES else HORIZONTAL_FACES

    private fun isValidHost(host: Block, outwardFace: BlockFace): Boolean {
        val nmsState = host.blockData.nmsBlockState
        if (nmsState.isAir)
            return false
        if (requireSturdyFace) {
            val nmsDir = CraftBlock.blockFaceToNotch(outwardFace) ?: return false
            if (!nmsState.isFaceSturdy(host.world.serverLevel, host.nmsPos, nmsDir, SupportType.FULL))
                return false
        }
        if (allowedHostTags.isEmpty() && allowedHostBlocks.isEmpty())
            return true
        val matched = allowedHostTags.any { nmsState.`is`(it) } ||
                allowedHostBlocks.any { nmsState.`is`(it.get().nmsBlock) }
        return if (blacklistMode) !matched else matched
    }

    companion object : DirectionalAttached() {

        private val HORIZONTAL_FACES = listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)
        private val ALL_FACES =
            listOf(BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)

        /**
         * Creates a bootstrap-safe 6-way directional `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using the configured directional rod backing block
         * (`resource_pack.generation.backing_blocks.directional_rod`, defaulting to
         * `minecraft:waxed_weathered_lightning_rod`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            applyDirectionalProperties(BackingBlockConfig.directionalRod())
        }

        /**
         * Creates a bootstrap-safe directional `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            applyDirectionalProperties(baseBlock.get().createBlockData())
        }

        /**
         * Creates a zero-worldgen, 6-direction waterloggable crystal bud/cluster collider that never
         * touches vanilla amethyst buds or clusters:
         * - Floor (`UP`): [floorBlock] (with optional [candleCount] for `Candle` blocks, `lit=false`)
         * - Walls (`N/E/S/W`): `dead_brain_coral_wall_fan` (zero worldgen, wall-attached, waterloggable)
         * - Ceiling (`DOWN`): `waxed_weathered_lightning_rod[facing=down, powered=true]` (zero worldgen,
         *   impossible `powered=true` state so normal waxed lightning rods are never affected)
         */
        fun progressiveBudCollider(
            floorBlock: RegistryEntry.Paper<BlockType>,
            candleCount: Int? = null
        ): BlockSelectorScope.() -> BlockData = {
            val facing = getPropertyValueOrNull(FACING_CARTESIAN)
                ?: getPropertyValueOrNull(FACING_HORIZONTAL)
                ?: BlockFace.UP
            val waterlogged = getPropertyValueOrNull(WATERLOGGED) == true
            val data = when (facing) {
                BlockFace.UP -> floorBlock.get().createBlockData().also { d ->
                    if (candleCount != null && d is org.bukkit.block.data.type.Candle) {
                        d.candles = candleCount.coerceIn(1, d.maximumCandles)
                        d.isLit = false
                    }
                }

                BlockFace.DOWN -> BlockTypeEntries.WAXED_WEATHERED_LIGHTNING_ROD.get().createBlockData().also { d ->
                    if (d is org.bukkit.block.data.Directional) d.facing = BlockFace.DOWN
                    if (d is org.bukkit.block.data.Powerable) d.isPowered = true
                }

                else -> BlockTypeEntries.DEAD_BRAIN_CORAL_WALL_FAN.get().createBlockData().also { d ->
                    if (d is org.bukkit.block.data.Directional && facing in d.faces) d.facing = facing
                }
            }
            if (data is org.bukkit.block.data.Waterlogged) {
                data.isWaterlogged = waterlogged
            }
            data
        }

        private fun BlockSelectorScope.applyDirectionalProperties(data: BlockData): BlockData {
            if (data is org.bukkit.block.data.Directional) {
                val f = getPropertyValueOrNull(FACING_CARTESIAN) ?: getPropertyValueOrNull(FACING_HORIZONTAL)
                ?: BlockFace.UP
                if (f in data.faces) data.facing = f
            }
            if (data is org.bukkit.block.data.Powerable) {
                data.isPowered = false
            }
            if (data is org.bukkit.block.data.Waterlogged) {
                data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
            }
            return data
        }

    }

}
