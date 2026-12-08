/*
 * Implemented for Nova 2.0 following vanilla MultifaceBlock / VineBlock / GlowLichenBlock semantics:
 * attaches to any combination of sturdy adjacent faces (4-horizontal or all 6 faces), supports
 * adding extra faces by placing the same block inside, optional bonemeal spreading with
 * BlockSpreadEvent, optional climbable tag, and waterlogging.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.MultifaceBlock as NmsMultifaceBlock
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
        val expectedItem = state.blockType.itemTypeOrNull
        // Match vanilla MultifaceBlock.canBeReplaced:
        // - Always replaceable when placing a different block item (so solid blocks replace lichen/barnacles cleanly)
        // - When holding the same multiface item, replaceable whenever any supported face is still vacant & sturdy
        if (expectedItem == null || heldItem.isEmpty || heldItem.itemType != expectedItem)
            return true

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

        val livingSource = ctx.resolve(BlockPlace.SOURCE_ENTITY) as? LivingEntity
        val eye = livingSource?.eyeLocation
        val lookDir = eye?.direction

        // When clicking on an existing multiface block (whose illegal glow_lichen[all=false] client
        // shape is a 1x1x1 cube), trace the player's eye ray to find the exact interior cube exit face
        // behind the cursor so aiming at any neighboring wall/floor/ceiling attaches directly to it!
        if (isMerging && eye != null && lookDir != null) {
            val exitFace = resolveRayExitFace(
                eye.x - block.x, eye.y - block.y, eye.z - block.z,
                lookDir.x, lookDir.y, lookDir.z
            )
            if (exitFace != null && exitFace in supportedFaces) {
                val prop = propertyForFace(exitFace)
                if (prop != null && base[prop] != true && isFaceSturdyForAttachment(block, exitFace)) {
                    base[prop] = true
                    return base
                }
            }
        }

        // Match vanilla MultifaceBlock.getStateForPlacement: fall back to nearest-looking directions
        val orderedFaces = orderFacesByLookDirection(supportedFaces, lookDir)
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
        if (heldItem.itemType != ItemType.BONE_MEAL)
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
        val nmsDirToNeighbour = CraftBlock.blockFaceToNotch(attachFace) ?: return false
        return NmsMultifaceBlock.canAttachTo(
            host.world.serverLevel,
            nmsDirToNeighbour,
            host.nmsPos,
            host.blockData.nmsBlockState
        )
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
         * Orders candidate attachment faces in vanilla `getNearestLookingDirections()` order (highest dot product first).
         */
        internal fun orderFacesByLookDirection(faces: List<BlockFace>, lookDir: Vector?): List<BlockFace> {
            if (lookDir == null) return faces
            return faces.sortedByDescending { face ->
                lookDir.x * face.modX + lookDir.y * face.modY + lookDir.z * face.modZ
            }
        }

        /**
         * Computes which face of the unit block cube `[0, 1]^3` a ray starting at block-local
         * `(ox, oy, oz)` with direction `(dx, dy, dz)` EXITS through.
         *
         * This allows aiming through a `glow_lichen[all=false]` 1x1x1 block outline directly at any
         * adjacent wall, floor, or ceiling to place a new multiface attachment on that exact face.
         */
        internal fun resolveRayExitFace(
            ox: Double, oy: Double, oz: Double,
            dx: Double, dy: Double, dz: Double
        ): BlockFace? {
            var tMin = 0.0
            var tMax = Double.POSITIVE_INFINITY
            var exitFace: BlockFace? = null

            fun slab(o: Double, d: Double, negFace: BlockFace, posFace: BlockFace): Boolean {
                if (kotlin.math.abs(d) < 1e-9) {
                    return o in 0.0..1.0
                }
                val t0 = (0.0 - o) / d
                val t1 = (1.0 - o) / d
                val near = minOf(t0, t1)
                val far = maxOf(t0, t1)
                val farFace = if (d > 0.0) posFace else negFace
                if (near > tMin) tMin = near
                if (far < tMax) {
                    tMax = far
                    exitFace = farFace
                }
                return tMin <= tMax + 1e-9
            }

            if (!slab(ox, dx, BlockFace.WEST, BlockFace.EAST)) return null
            if (!slab(oy, dy, BlockFace.DOWN, BlockFace.UP)) return null
            if (!slab(oz, dz, BlockFace.NORTH, BlockFace.SOUTH)) return null
            if (tMax < 0.0) return null
            return exitFace
        }

        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` using ONLY the
         * 2 illegal/unused states of `minecraft:glow_lichen` (all 6 faces `false`, `waterlogged=false/true`):
         * - Zero normal vanilla `glow_lichen` states (all 126 reachable states) are ever touched or corrupted
         * - Zero vanilla `resin_clump` states are touched
         * - Emits 0 light (`GlowLichenBlock.emission`: `hasAnyFace ? 7 : 0`), has zero collision, and supports waterlogging
         */
        fun collider(): BlockSelectorScope.() -> BlockData = illegalGlowLichenCollider()

        /**
         * Selects ONLY the 2 impossible all-faces-false states of `minecraft:glow_lichen` (`waterlogged=false/true`).
         */
        fun illegalGlowLichenCollider(): BlockSelectorScope.() -> BlockData = {
            val data = BlockTypeEntries.GLOW_LICHEN.get().createBlockData()
            if (data is MultipleFacing) {
                for (face in data.allowedFaces) {
                    data.setFace(face, false)
                }
            }
            if (data is Waterlogged) {
                data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
            }
            data
        }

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
