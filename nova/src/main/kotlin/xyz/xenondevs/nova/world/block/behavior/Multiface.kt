/*
 * Implemented for Nova 2.0 following vanilla MultifaceBlock / VineBlock / GlowLichenBlock semantics:
 * attaches to any combination of sturdy adjacent faces (4-horizontal or all 6 faces), supports
 * adding extra faces by placing the same block inside, optional bonemeal spreading with
 * BlockSpreadEvent, optional climbable tag, and waterlogging.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.SupportType
import org.bukkit.Bukkit
import org.bukkit.Fluid
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.MultipleFacing
import org.bukkit.block.data.Waterlogged
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.entity.LivingEntity
import org.bukkit.event.block.BlockSpreadEvent
import org.bukkit.inventory.ItemType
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
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.PathComputationType
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.itemTypeOrNull
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.BooleanProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOWN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.UP
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WEST
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.itemType
import kotlin.random.Random

/**
 * Implements multi-face wall/surface-clinging plants (Glow Lichen, Sculk Vein, Vines, Moss Veins):
 * - Attaches to one or more sturdy adjacent faces ([NORTH], [EAST], [SOUTH], [WEST], and optionally
 *   [UP] / [DOWN] when [allowVerticalFaces] is `true`)
 * - Clicking with the same block item inside an existing multiface block adds another sturdy face
 * - Automatically detaches faces whose supporting block is broken, breaking the block cleanly once
 *   zero faces remain
 * - Supports optional bone-meal spreading ([bonemealSpread]) and natural random-tick spreading
 *   ([randomSpreadChance] > 0) with [BlockSpreadEvent]
 * - Supports optional `minecraft:climbable` ([climbable]) and waterlogging ([waterloggable])
 */
open class Multiface(
    private val allowVerticalFaces: Boolean = true,
    private val climbable: Boolean = false,
    private val waterloggable: Boolean = true,
    private val bonemealSpread: Boolean = true,
    private val randomSpreadChance: Double = 0.0,
    private val fireSpreadEvent: Boolean = true
) : BlockBehavior {

    private val supportedFaces: List<BlockFace> =
        if (allowVerticalFaces) ALL_FACES else HORIZONTAL_FACES

    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(NORTH); add(EAST); add(SOUTH); add(WEST)
            if (allowVerticalFaces) {
                add(UP); add(DOWN)
            }
            if (waterloggable) add(WATERLOGGED)
        }

    override val tags = provider {
        if (climbable) setOf(BlockTypeTags.CLIMBABLE) else emptySet()
    }

    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { if (waterloggable) FluidFlowMode.WATERLOG_OUT else FluidFlowMode.BREAK }

    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        type == PathComputationType.AIR

    override fun canBeReplaced(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): Boolean {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val expectedItem = state.blockType.itemTypeOrNull ?: return false
        if (heldItem.isEmpty || heldItem.itemType != expectedItem)
            return false

        val clickedBlock = ctx[BlockInteract.BLOCK]
        val clickedFace = ctx[BlockInteract.CLICKED_BLOCK_FACE]
        if (clickedBlock != block && clickedFace != null) {
            // Player clicked an adjacent block face aiming into this multiface block: allow adding that face
            val attachFace = clickedFace.oppositeFace
            val prop = propertyForFace(attachFace) ?: return false
            if (attachFace !in supportedFaces)
                return false
            return state[prop] != true && isFaceSturdyForAttachment(block, attachFace)
        }

        // Player clicked directly on this multiface block (matching vanilla MultifaceBlock.canBeReplaced):
        // allow replacing in-place whenever any supported face is still vacant and has a sturdy neighbor.
        return supportedFaces.any { face ->
            val prop = propertyForFace(face)
            prop != null && state[prop] != true && isFaceSturdyForAttachment(block, face)
        }
    }

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        val existing = block.blockData as? NovaBlockState
        if (existing != null && existing.blockType == data.blockType) {
            // Must actually add at least one new sturdy face when merging into an existing multiface block
            return supportedFaces.any { face ->
                val prop = propertyForFace(face)
                prop != null && existing[prop] != true && data[prop] == true && isFaceSturdyForAttachment(block, face)
            }
        }
        return supportedFaces.any { face ->
            val prop = propertyForFace(face)
            prop != null && data[prop] == true && isFaceSturdyForAttachment(block, face)
        }
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val existing = block.blockData as? NovaBlockState
        val isMerging = existing != null && existing.blockType == state.blockType
        val base = if (isMerging) {
            existing.clone()
        } else {
            state.clone().apply {
                for (face in supportedFaces) {
                    propertyForFace(face)?.let { this[it] = false }
                }
                if (waterloggable) {
                    this[WATERLOGGED] = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
                }
            }
        }

        val replacingClicked = ctx.resolve(BlockPlace.REPLACING_CLICKED_BLOCK) == true
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)?.oppositeFace
        if (!replacingClicked && clickedFace != null && clickedFace in supportedFaces) {
            val prop = propertyForFace(clickedFace)
            if (prop != null && base[prop] != true && isFaceSturdyForAttachment(block, clickedFace)) {
                base[prop] = true
                return base
            }
        }

        // Match vanilla MultifaceBlock.getStateForPlacement: check candidate faces in nearest-looking order
        val lookDir = (ctx.resolve(BlockPlace.SOURCE_ENTITY) as? LivingEntity)?.eyeLocation?.direction
        val orderedFaces = if (lookDir != null) {
            supportedFaces.sortedByDescending { face ->
                lookDir.x * face.modX + lookDir.y * face.modY + lookDir.z * face.modZ
            }
        } else {
            supportedFaces
        }

        for (face in orderedFaces) {
            val prop = propertyForFace(face) ?: continue
            if (base[prop] != true && isFaceSturdyForAttachment(block, face)) {
                base[prop] = true
                return base
            }
        }
        return base
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean =
        supportedFaces.any { face ->
            val prop = propertyForFace(face)
            prop != null && state[prop] == true && isFaceSturdyForAttachment(block, face)
        }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val prop = propertyForFace(dir) ?: return state
        if (dir !in supportedFaces || state[prop] != true)
            return state
        if (isFaceSturdyForAttachment(block, dir))
            return state

        val updated = state.clone().apply { this[prop] = false }
        val hasAnyFace = supportedFaces.any { f -> propertyForFace(f)?.let { updated[it] == true } == true }
        if (!hasAnyFace) {
            BlockUtils.playBreakEffects(state, block, null)
            return if (waterloggable && state[WATERLOGGED] == true) BlockType.WATER.createBlockData() else BlockType.AIR.createBlockData()
        }
        return updated
    }

    override fun ticksRandomly(state: NovaBlockState): Boolean = randomSpreadChance > 0.0

    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        if (randomSpreadChance <= 0.0 || Random.nextDouble() >= randomSpreadChance)
            return
        trySpread(block, state)
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!bonemealSpread)
            return InteractionResult.Pass
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (heldItem.type.asItemType() != ItemType.BONE_MEAL)
            return InteractionResult.Pass
        if (!trySpread(block, state))
            return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.5, 0.5)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.35, 0.35, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }

    private fun trySpread(sourceBlock: Block, sourceState: NovaBlockState): Boolean {
        // 1. Try adding an unoccupied sturdy face inside the same block
        for (face in supportedFaces.shuffled()) {
            val prop = propertyForFace(face) ?: continue
            if (sourceState[prop] != true && isFaceSturdyForAttachment(sourceBlock, face)) {
                val targetState = sourceState.clone().apply { this[prop] = true }
                return commitSpread(sourceBlock, sourceBlock, targetState)
            }
        }
        // 2. Try spreading to an adjacent empty/water block onto any sturdy face
        for (moveDir in supportedFaces.shuffled()) {
            val targetBlock = sourceBlock.getRelative(moveDir)
            if (!targetBlock.isEmpty && !(waterloggable && WaterPlant.isFullWaterSource(targetBlock)))
                continue
            for (attachFace in supportedFaces.shuffled()) {
                val prop = propertyForFace(attachFace) ?: continue
                if (isFaceSturdyForAttachment(targetBlock, attachFace)) {
                    val fresh = sourceState.clone().apply {
                        for (f in supportedFaces) propertyForFace(f)?.let { this[it] = false }
                        this[prop] = true
                        if (waterloggable) {
                            this[WATERLOGGED] = targetBlock.world.getFluidData(
                                targetBlock.x,
                                targetBlock.y,
                                targetBlock.z
                            ).fluidType == Fluid.WATER
                        }
                    }
                    return commitSpread(sourceBlock, targetBlock, fresh)
                }
            }
        }
        return false
    }

    private fun commitSpread(sourceBlock: Block, targetBlock: Block, targetData: BlockData): Boolean {
        if (fireSpreadEvent) {
            val event = BlockSpreadEvent(targetBlock, sourceBlock, targetBlock.state.apply { blockData = targetData })
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return false
            targetBlock.setBlockData(event.newState.blockData, true)
        } else {
            targetBlock.setBlockData(targetData, true)
        }
        return true
    }

    private fun isFaceSturdyForAttachment(block: Block, attachFace: BlockFace): Boolean {
        val host = block.getRelative(attachFace)
        val nmsDir = CraftBlock.blockFaceToNotch(attachFace.oppositeFace) ?: return false
        return host.blockData.nmsBlockState.isFaceSturdy(host.world.serverLevel, host.nmsPos, nmsDir, SupportType.FULL)
    }

    companion object : Multiface() {

        private val HORIZONTAL_FACES = listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)
        private val ALL_FACES =
            listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN)

        fun propertyForFace(face: BlockFace): BooleanProperty? = when (face) {
            BlockFace.NORTH -> NORTH
            BlockFace.EAST -> EAST
            BlockFace.SOUTH -> SOUTH
            BlockFace.WEST -> WEST
            BlockFace.UP -> UP
            BlockFace.DOWN -> DOWN
            else -> null
        }

        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping all
         * active faces and `waterlogged` onto `minecraft:resin_clump` (a non-luminous 6-face
         * `MultifaceBlock` whose per-face 1px hitboxes let players click through an occupied block
         * space to attach additional faces on adjacent walls, matching vanilla `glow_lichen`).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = collider(BlockTypeEntries.RESIN_CLUMP)

        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping all
         * active faces and `waterlogged` onto [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            val data = baseBlock.get().createBlockData()
            if (data is MultipleFacing) {
                for (face in ALL_FACES) {
                    if (face in data.allowedFaces) {
                        val prop = propertyForFace(face)
                        data.setFace(face, prop != null && getPropertyValueOrNull(prop) == true)
                    }
                }
            }
            if (data is Waterlogged) {
                data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
            }
            data
        }

    }

}
