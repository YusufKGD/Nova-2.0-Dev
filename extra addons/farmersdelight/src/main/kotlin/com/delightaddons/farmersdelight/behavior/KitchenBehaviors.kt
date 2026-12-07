package com.delightaddons.farmersdelight.behavior

import net.kyori.adventure.key.Key
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockSupport
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Autofiller
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.calculateYaw
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.behavior.BlockBehavior
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.BooleanProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.EAST
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_CARTESIAN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.NORTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.OPEN
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.SOUTH
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WEST
import xyz.xenondevs.nova.world.block.state.property.EnumProperty
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import kotlin.random.Random

enum class CookingPotSupport { NONE, TRAY, HANDLE }
enum class TatamiPart { FOOT, HEAD }

object FdProperties {
    val SKILLET_SUPPORT: BooleanProperty = BooleanProperty(Key.key("farmersdelight", "support"), false)
    val COOKING_POT_SUPPORT: EnumProperty<CookingPotSupport> = EnumProperty(
        Key.key("farmersdelight", "pot_support"),
        CookingPotSupport.NONE, CookingPotSupport.TRAY, CookingPotSupport.HANDLE,
        default = CookingPotSupport.NONE
    )
    val STOVE_LIT: BooleanProperty = BooleanProperty(Key.key("farmersdelight", "lit"), true)
    val TATAMI_PART: EnumProperty<TatamiPart> = EnumProperty(
        Key.key("farmersdelight", "part"),
        TatamiPart.FOOT, TatamiPart.HEAD,
        default = TatamiPart.FOOT
    )
    val TATAMI_PAIRED: BooleanProperty = BooleanProperty(Key.key("farmersdelight", "paired"), false)
    val TIED_TO_BELL: BooleanProperty = BooleanProperty(Key.key("farmersdelight", "tied_to_bell"), false)
    val RICE_SUPPORTING: BooleanProperty = BooleanProperty(Key.key("farmersdelight", "supporting"), false)
    val MOIST: BooleanProperty = BooleanProperty(Key.key("farmersdelight", "moist"), false)
    val COMPOST_STAGE: IntProperty = IntProperty(Key.key("farmersdelight", "composting"), 0..3, 0, Autofiller.from { 0 })
    val PIE_BITES: IntProperty = IntProperty(Key.key("farmersdelight", "bites"), 0..3, 0, Autofiller.from { 0 })
    val SERVINGS_4: IntProperty = IntProperty(Key.key("farmersdelight", "servings_4"), 0..4, 4, Autofiller.from { 4 })
    val SERVINGS_8: IntProperty = IntProperty(Key.key("farmersdelight", "servings_8"), 0..8, 8, Autofiller.from { 8 })
}

internal fun blockKey(data: BlockData): String =
    data.blockType.key().asString()

internal fun isCampfire(data: BlockData): Boolean =
    data.blockType == BlockType.CAMPFIRE || data.blockType == BlockType.SOUL_CAMPFIRE

internal fun isStove(data: BlockData): Boolean =
    blockKey(data) == "farmersdelight:stove"

internal fun hasSturdyFloor(block: Block): Boolean {
    val below = block.getRelative(BlockFace.DOWN)
    if (below.isEmpty || below.isLiquid) return false
    return below.blockData.isFaceSturdy(BlockFace.UP, BlockSupport.CENTER)
}

internal fun hasHandleSupportAbove(block: Block): Boolean {
    val above = block.getRelative(BlockFace.UP)
    if (above.isEmpty || above.isLiquid) return false
    val data = above.blockData
    val key = data.blockType.key()
    val path = key.value()
    if (key.asString() == "farmersdelight:rope" || key.asString() == "farmersdelight:rope_fence") return true
    if (path.endsWith("_fence") || path.endsWith("_wall") || path.endsWith("_chain") || path == "chain" || path.endsWith("_bars")) return true
    return data.isFaceSturdy(BlockFace.DOWN, BlockSupport.CENTER)
}

/**
 * Requires a sturdy supporting face beneath the block; breaks cleanly if support is removed.
 */
open class FloorSupportedBehavior : BlockBehavior {

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean =
        hasSturdyFloor(block)

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir == BlockFace.DOWN && !canSurvive(block, state)) {
            return BlockType.AIR.createBlockData()
        }
        return state
    }

}

/**
 * Skillet placement & support switching:
 * - Can ONLY be placed on top of a campfire, soul campfire, or Farmer's Delight stove.
 * - Shows `skillet_tray` (`support=true`) on campfires and `skillet` (`support=false`) on stoves.
 */
object SkilletBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, FdProperties.SKILLET_SUPPORT)

    private fun isValidSupport(data: BlockData): Boolean =
        isCampfire(data) || isStove(data)

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean =
        canSurvive(block, data)

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean =
        isValidSupport(block.getRelative(BlockFace.DOWN).blockData)

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val belowData = block.getRelative(BlockFace.DOWN).blockData
        return state.clone().apply {
            this[FdProperties.SKILLET_SUPPORT] = isCampfire(belowData)
        }
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir != BlockFace.DOWN) return state
        if (!isValidSupport(neighborState)) {
            return BlockType.AIR.createBlockData()
        }
        val tray = isCampfire(neighborState)
        if (state[FdProperties.SKILLET_SUPPORT] == tray) return state
        return state.clone().apply {
            this[FdProperties.SKILLET_SUPPORT] = tray
        }
    }

}

/**
 * Cooking Pot support switching:
 * - `TRAY` (`cooking_pot_tray`) when placed on a campfire / soul campfire.
 * - `HANDLE` (`cooking_pot_handle`) when hanging beneath a rope, chain, fence, or sturdy ceiling.
 * - `NONE` (`cooking_pot`) otherwise.
 */
object CookingPotBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, FdProperties.COOKING_POT_SUPPORT)

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val belowData = block.getRelative(BlockFace.DOWN).blockData
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        val support = when {
            isCampfire(belowData) -> CookingPotSupport.TRAY
            (clickedFace == BlockFace.DOWN || !hasSturdyFloor(block)) && hasHandleSupportAbove(block) -> CookingPotSupport.HANDLE
            else -> CookingPotSupport.NONE
        }
        return state.clone().apply {
            this[FdProperties.COOKING_POT_SUPPORT] = support
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor)
        if (dir != BlockFace.DOWN && dir != BlockFace.UP) return state
        val belowData = if (dir == BlockFace.DOWN) neighborState else block.getRelative(BlockFace.DOWN).blockData
        val current = state[FdProperties.COOKING_POT_SUPPORT] ?: CookingPotSupport.NONE
        val aboveSupports = hasHandleSupportAbove(block)
        val nextSupport = when {
            isCampfire(belowData) -> CookingPotSupport.TRAY
            aboveSupports && (current == CookingPotSupport.HANDLE || !hasSturdyFloor(block)) -> CookingPotSupport.HANDLE
            else -> CookingPotSupport.NONE
        }
        if (nextSupport == current) return state
        return state.clone().apply {
            this[FdProperties.COOKING_POT_SUPPORT] = nextSupport
        }
    }

}

/**
 * Stove ignition/extinguishing behavior (`lit=true` by default, light level 13).
 */
object StoveBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, FdProperties.STOVE_LIT)

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val lit = state[FdProperties.STOVE_LIT] ?: true
        val itemType = ctx[BlockInteract.HELD_ITEM_TYPE]
        val itemPath = itemType.key().value()
        val loc = block.location.add(0.5, 1.0, 0.5)
        val player = ctx[BlockInteract.SOURCE_PLAYER]

        if (lit) {
            if (itemPath.endsWith("_shovel")) {
                block.setBlockData(state.clone().apply { this[FdProperties.STOVE_LIT] = false }, true)
                block.world.playSound(loc, "minecraft:block.fire.extinguish", SoundCategory.BLOCKS, 0.8f, 1.0f)
                block.world.spawnParticle(Particle.SMOKE, loc, 8, 0.25, 0.1, 0.25, 0.02)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.Damage(1))
            }
            if (itemType == ItemType.WATER_BUCKET) {
                block.setBlockData(state.clone().apply { this[FdProperties.STOVE_LIT] = false }, true)
                block.world.playSound(loc, "minecraft:block.fire.extinguish", SoundCategory.BLOCKS, 0.8f, 1.0f)
                block.world.spawnParticle(Particle.SMOKE, loc, 10, 0.25, 0.1, 0.25, 0.02)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.ConvertOne(ItemType.BUCKET.createItemStack()))
            }
        } else {
            if (itemType == ItemType.FLINT_AND_STEEL) {
                block.setBlockData(state.clone().apply { this[FdProperties.STOVE_LIT] = true }, true)
                block.world.playSound(loc, "minecraft:item.flintandsteel.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.Damage(1))
            }
            if (itemType == ItemType.FIRE_CHARGE) {
                block.setBlockData(state.clone().apply { this[FdProperties.STOVE_LIT] = true }, true)
                block.world.playSound(loc, "minecraft:item.firecharge.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
                block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
        }

        return InteractionResult.Pass
    }

}

/**
 * Cabinet open/close toggle on right-click with barrel sounds.
 */
object CabinetBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, OPEN)

    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val nowOpen = state[OPEN] != true
        block.setBlockData(state.clone().apply { this[OPEN] = nowOpen }, true)
        val loc = block.location.add(0.5, 0.5, 0.5)
        val sound = if (nowOpen) "minecraft:block.barrel.open" else "minecraft:block.barrel.close"
        block.world.playSound(loc, sound, SoundCategory.BLOCKS, 0.5f, 0.9f + Random.nextFloat() * 0.1f)
        val event = if (nowOpen) GameEvent.CONTAINER_OPEN else GameEvent.CONTAINER_CLOSE
        block.world.sendGameEvent(ctx[BlockInteract.SOURCE_PLAYER], event, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }

}

/**
 * 2-block-long Full Tatami Mat (foot + head) with synchronized placement and breaking.
 */
object FullTatamiMatBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_HORIZONTAL, FdProperties.TATAMI_PART)

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val playerFacing = ctx.resolve(BlockPlace.SOURCE_DIRECTION)
            ?.calculateYaw()
            ?.let(BlockFaceUtils::toCartesianFace)
            ?: BlockFace.SOUTH
        return state.clone().apply {
            this[FACING_HORIZONTAL] = playerFacing
            this[FdProperties.TATAMI_PART] = TatamiPart.FOOT
        }
    }

    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        if (!hasSturdyFloor(block)) return false
        val facing = data[FACING_HORIZONTAL] ?: BlockFace.SOUTH
        val headBlock = block.getRelative(facing)
        if (!headBlock.isEmpty && !headBlock.blockData.isReplaceable) return false
        return hasSturdyFloor(headBlock)
    }

    override fun canSurvive(block: Block, state: NovaBlockState): Boolean =
        hasSturdyFloor(block)

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[FdProperties.TATAMI_PART] != TatamiPart.FOOT) return
        val facing = state[FACING_HORIZONTAL] ?: BlockFace.SOUTH
        val headState = state.clone().apply {
            this[FdProperties.TATAMI_PART] = TatamiPart.HEAD
        }
        block.getRelative(facing).setBlockData(headState, true)
    }

    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        val facing = state[FACING_HORIZONTAL] ?: return
        val part = state[FdProperties.TATAMI_PART] ?: return
        val otherDir = if (part == TatamiPart.FOOT) facing else facing.oppositeFace
        val other = block.getRelative(otherDir)
        val otherData = other.blockData as? NovaBlockState ?: return
        if (otherData.blockType == state.blockType && otherData[FdProperties.TATAMI_PART] != part) {
            other.setBlockData(BlockType.AIR.createBlockData(), false)
        }
    }

    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (dir == BlockFace.DOWN && !hasSturdyFloor(block)) {
            return BlockType.AIR.createBlockData()
        }
        val facing = state[FACING_HORIZONTAL] ?: return state
        val part = state[FdProperties.TATAMI_PART] ?: return state
        val expectedPartnerDir = if (part == TatamiPart.FOOT) facing else facing.oppositeFace
        if (dir == expectedPartnerDir) {
            val other = neighborState as? NovaBlockState
            if (other == null || other.blockType != state.blockType || other[FdProperties.TATAMI_PART] == part) {
                return BlockType.AIR.createBlockData()
            }
        }
        return state
    }

}

/**
 * Full Tatami Block pairing: pairs visually (`paired=true`) with an adjacent unpaired tatami block.
 */
object TatamiBlockBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(FACING_CARTESIAN, FdProperties.TATAMI_PAIRED)

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState {
        val clickedFace = ctx.resolve(BlockPlace.CLICKED_BLOCK_FACE)
        if (clickedFace != null) {
            val clickedBlock = block.getRelative(clickedFace.oppositeFace)
            val clickedNova = clickedBlock.blockData as? NovaBlockState
            if (clickedNova != null && clickedNova.blockType == state.blockType && clickedNova[FdProperties.TATAMI_PAIRED] == false) {
                return state.clone().apply {
                    this[FACING_CARTESIAN] = clickedFace.oppositeFace
                    this[FdProperties.TATAMI_PAIRED] = true
                }
            }
        }
        return state.clone().apply {
            this[FdProperties.TATAMI_PAIRED] = false
        }
    }

    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (state[FdProperties.TATAMI_PAIRED] != true) return
        val facing = state[FACING_CARTESIAN] ?: return
        val partner = block.getRelative(facing)
        val partnerData = partner.blockData as? NovaBlockState ?: return
        if (partnerData.blockType == state.blockType && partnerData[FdProperties.TATAMI_PAIRED] == false) {
            val updated = partnerData.clone().apply {
                this[FACING_CARTESIAN] = facing.oppositeFace
                this[FdProperties.TATAMI_PAIRED] = true
            }
            partner.setBlockData(updated, true)
        }
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        if (state[FdProperties.TATAMI_PAIRED] != true) return state
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (dir != state[FACING_CARTESIAN]) return state
        val partner = neighborState as? NovaBlockState
        if (partner == null || partner.blockType != state.blockType || partner[FdProperties.TATAMI_PAIRED] != true) {
            return state.clone().apply {
                this[FdProperties.TATAMI_PAIRED] = false
            }
        }
        return state
    }

}

/**
 * Rope connectivity (horizontal ties + bell tie above) and downward rope extension on right-click.
 */
object RopeBehavior : BlockBehavior {

    override val stateProperties: Set<BlockStateProperty<*>> =
        setOf(NORTH, EAST, SOUTH, WEST, FdProperties.TIED_TO_BELL)

    private fun connectsHorizontal(neighbor: Block, faceTowardsSelf: BlockFace): Boolean {
        val data = neighbor.blockData
        if (blockKey(data) == "farmersdelight:rope") return true
        return data.isFaceSturdy(faceTowardsSelf, BlockSupport.FULL)
    }

    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState = state.clone().apply {
        this[NORTH] = connectsHorizontal(block.getRelative(BlockFace.NORTH), BlockFace.SOUTH)
        this[EAST] = connectsHorizontal(block.getRelative(BlockFace.EAST), BlockFace.WEST)
        this[SOUTH] = connectsHorizontal(block.getRelative(BlockFace.SOUTH), BlockFace.NORTH)
        this[WEST] = connectsHorizontal(block.getRelative(BlockFace.WEST), BlockFace.EAST)
        this[FdProperties.TIED_TO_BELL] = block.getRelative(BlockFace.UP).blockData.blockType == BlockType.BELL
    }

    override fun updateShape(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): NovaBlockState {
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (dir == BlockFace.UP) {
            val bell = neighborState.blockType == BlockType.BELL
            if (state[FdProperties.TIED_TO_BELL] == bell) return state
            return state.clone().apply { this[FdProperties.TIED_TO_BELL] = bell }
        }
        val prop = when (dir) {
            BlockFace.NORTH -> NORTH
            BlockFace.EAST -> EAST
            BlockFace.SOUTH -> SOUTH
            BlockFace.WEST -> WEST
            else -> return state
        }
        val connected = blockKey(neighborState) == "farmersdelight:rope" ||
            neighborState.isFaceSturdy(dir.oppositeFace, BlockSupport.FULL)
        if (state[prop] == connected) return state
        return state.clone().apply { this[prop] = connected }
    }

    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldKey = ctx[BlockInteract.HELD_ITEM_TYPE].key().asString()
        if (heldKey != "farmersdelight:rope") return InteractionResult.Pass

        var cursor = block.getRelative(BlockFace.DOWN)
        var steps = 0
        while (steps < 256 && cursor.y >= block.world.minHeight) {
            val data = cursor.blockData
            if (blockKey(data) == "farmersdelight:rope") {
                cursor = cursor.getRelative(BlockFace.DOWN)
                steps++
                continue
            }
            if (cursor.isEmpty || data.isReplaceable) {
                val placed = state.clone().apply {
                    this[NORTH] = connectsHorizontal(cursor.getRelative(BlockFace.NORTH), BlockFace.SOUTH)
                    this[EAST] = connectsHorizontal(cursor.getRelative(BlockFace.EAST), BlockFace.WEST)
                    this[SOUTH] = connectsHorizontal(cursor.getRelative(BlockFace.SOUTH), BlockFace.NORTH)
                    this[WEST] = connectsHorizontal(cursor.getRelative(BlockFace.WEST), BlockFace.EAST)
                    this[FdProperties.TIED_TO_BELL] = false
                }
                cursor.setBlockData(placed, true)
                cursor.world.playSound(cursor.location.add(0.5, 0.5, 0.5), "minecraft:block.wool.place", SoundCategory.BLOCKS, 1.0f, 1.0f)
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
            break
        }
        return InteractionResult.Pass
    }

}
