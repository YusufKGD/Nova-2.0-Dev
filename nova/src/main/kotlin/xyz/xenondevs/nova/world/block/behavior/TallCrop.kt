/*
 * Implemented for Nova 2.0 to support authentic 2-block-tall multi-stage mod crops (such as
 * Flora's Green Grapes and Brazilian Delight's Coffee & Guarana crops) that grow from 1 block
 * into 2-block-tall fruiting plants with synchronized growth, bonemeal, right-click harvesting,
 * and duplicate-free breaking.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.Blocks
import org.bukkit.Axis
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.BlockData
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockFaceUtils
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.axis
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_7
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DOUBLE_BLOCK_HALF
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.behavior.Fertilizing
import xyz.xenondevs.nova.world.item.itemType
import xyz.xenondevs.nova.world.item.novaItem
import kotlin.random.Random

/**
 * Multi-stage 2-block-tall crop behavior:
 * - Starts as a 1-block-tall `BOTTOM` crop for ages `< splitAtAge` (or 2-block-tall immediately if `splitAtAge == 0`)
 * - Automatically spawns the `TOP` block directly above once growing to `age >= splitAtAge` (requires air above)
 * - Keeps `BOTTOM` and `TOP` ages synchronized during both natural random-tick growth and bone meal fertilization
 * - Supports right-click harvesting from either half when mature (`age >= harvestMinAge`), resetting both halves to [replantAge]
 * - Breaking either half cleanly removes the paired half with zero duplicate drops
 */
open class TallCrop(
    private val agePropertyProvider: () -> IntProperty = { AGE_7 },
    private val splitAtAge: Int = 4,
    private val minLightLevel: Int = 9,
    private val growthSpeedMultiplier: Double = 1.0,
    private val bonemealGrowthRange: IntRange = 1..2,
    requireFarmland: Boolean = true,
    private val harvestMinAge: Int? = null,
    private val replantAge: Int = splitAtAge,
    private val fireGrowEvent: Boolean = true,
    private val harvestSound: String = "minecraft:block.sweet_berry_bush.pick_berries",
    private val harvestOnRightClick: ((block: Block, state: NovaBlockState) -> List<ItemStack>)? = null
) : Bush(requireFarmland = requireFarmland) {
    
    val ageProperty: IntProperty by lazy(agePropertyProvider)
    val maxAge: Int by lazy { ageProperty.values.max() }
    private val effectiveHarvestMinAge: Int get() = harvestMinAge ?: maxAge
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(ageProperty, DOUBLE_BLOCK_HALF)
    
    override val tags = provider { setOf(BlockTypeTags.CROPS) }
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        if (splitAtAge <= 0) {
            if (block.y >= block.world.maxHeight - 1) return false
            val above = block.getRelative(BlockFace.UP)
            if (!above.isEmpty && !above.blockData.isReplaceable) return false
        }
        return super.canPlace(block, data, ctx)
    }
    
    override fun chooseBlockState(
        block: Block,
        state: NovaBlockState,
        ctx: ContextParamResolver<BlockPlace>
    ): NovaBlockState = state.clone().apply {
        this[ageProperty] = 0
        this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM
    }
    
    override fun handlePlace(block: Block, state: NovaBlockState, ctx: Context<BlockPlace>) {
        if (splitAtAge <= 0 && state[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM) {
            val upper = state.clone().apply {
                this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP
            }
            block.getRelative(BlockFace.UP).setBlockData(upper, true)
        }
    }
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        if (state[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
            val below = block.getRelative(BlockFace.DOWN).blockData as? NovaBlockState ?: return false
            return below.blockType == state.blockType && below[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM
        }
        return super.canSurvive(block, state)
    }
    
    override fun ticksRandomly(state: NovaBlockState): Boolean =
        state[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM && (state[ageProperty] ?: 0) < maxAge
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        if (state[DOUBLE_BLOCK_HALF] != Bisected.Half.BOTTOM)
            return
        val currentAge = state[ageProperty] ?: return
        if (currentAge >= maxAge)
            return
        if (block.lightLevel < minLightLevel)
            return
        
        val speed = Crop.computeVanillaGrowthSpeed(block, state.blockType) * growthSpeedMultiplier
        if (speed <= 0.0)
            return
        
        val bound = (25.0 / speed).toInt().coerceAtLeast(1)
        if (Random.nextInt(bound) == 0) {
            setAgeSynced(block, state, (currentAge + 1).coerceAtMost(maxAge))
        }
    }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val isBonemeal = heldItem.itemType == ItemType.BONE_MEAL ||
            heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == false
        if (!isBonemeal)
            return InteractionResult.Pass
        
        val bottomBlock = resolveBottomBlock(block, state) ?: return InteractionResult.Pass
        val bottomState = bottomBlock.blockData as? NovaBlockState ?: return InteractionResult.Pass
        val currentAge = bottomState[ageProperty] ?: return InteractionResult.Pass
        if (currentAge >= maxAge)
            return InteractionResult.Pass
        
        val bonus = Random.nextInt(bonemealGrowthRange.first, bonemealGrowthRange.last + 1)
        val newAge = (currentAge + bonus).coerceAtMost(maxAge)
        if (!setAgeSynced(bottomBlock, bottomState, newAge))
            return InteractionResult.Pass
        
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.5, 0.5)
        block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.35, 0.35, 0.0)
        block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val harvest = harvestOnRightClick ?: return InteractionResult.Pass
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == true)
            return InteractionResult.Pass
        
        val bottomBlock = resolveBottomBlock(block, state) ?: return InteractionResult.Pass
        val bottomState = bottomBlock.blockData as? NovaBlockState ?: return InteractionResult.Pass
        val currentAge = bottomState[ageProperty] ?: return InteractionResult.Pass
        if (currentAge < effectiveHarvestMinAge)
            return InteractionResult.Pass
        
        val drops = harvest(bottomBlock, bottomState)
        if (drops.isEmpty())
            return InteractionResult.Pass
        
        val targetAge = replantAge.coerceIn(0, maxAge)
        applyAgeDirect(bottomBlock, bottomState, targetAge)
        
        val dropLoc = block.location.add(0.5, 0.5, 0.5)
        drops.forEach { block.world.dropItemNaturally(dropLoc, it) }
        block.world.playSound(dropLoc, harvestSound, SoundCategory.BLOCKS, 1.0f, 0.8f + Random.nextFloat() * 0.4f)
        block.world.sendGameEvent(ctx[BlockInteract.SOURCE_PLAYER], GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }
    
    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        val half = state[DOUBLE_BLOCK_HALF] ?: return
        val partner = block.getRelative(if (half == Bisected.Half.TOP) BlockFace.DOWN else BlockFace.UP)
        val partnerData = partner.blockData as? NovaBlockState
        if (partnerData != null && partnerData.blockType == state.blockType && partnerData[DOUBLE_BLOCK_HALF] != half) {
            block.world.serverLevel.setBlock(partner.nmsPos, Blocks.AIR.defaultBlockState(), 35)
        }
    }
    
    override fun getLinkedBlocks(block: Block, state: NovaBlockState): List<Block> {
        val half = state[DOUBLE_BLOCK_HALF] ?: return emptyList()
        val other = block.getRelative(if (half == Bisected.Half.BOTTOM) BlockFace.UP else BlockFace.DOWN)
        val otherState = other.blockData as? NovaBlockState
        return if (otherState != null && otherState.blockType == state.blockType && otherState[DOUBLE_BLOCK_HALF] != half) {
            listOf(block, other)
        } else {
            listOf(block)
        }
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        val direction = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        val half = state[DOUBLE_BLOCK_HALF] ?: return state
        val age = state[ageProperty] ?: 0
        if (half == Bisected.Half.TOP && direction == BlockFace.DOWN) {
            val below = neighborState as? NovaBlockState
            if (below == null || below.blockType != state.blockType || below[DOUBLE_BLOCK_HALF] != Bisected.Half.BOTTOM) {
                block.world.serverLevel.setBlock(block.nmsPos, Blocks.AIR.defaultBlockState(), 35)
                return state
            }
        }
        if (half == Bisected.Half.BOTTOM && direction == BlockFace.UP && age >= splitAtAge) {
            val above = neighborState as? NovaBlockState
            if (above == null || above.blockType != state.blockType || above[DOUBLE_BLOCK_HALF] != Bisected.Half.TOP) {
                return BlockType.AIR.createBlockData()
            }
        }
        if (half == Bisected.Half.BOTTOM && direction == BlockFace.DOWN && !isValidSoilData(neighborState)) {
            val above = block.getRelative(BlockFace.UP)
            val aboveData = above.blockData as? NovaBlockState
            if (aboveData != null && aboveData.blockType == state.blockType && aboveData[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
                block.world.serverLevel.setBlock(above.nmsPos, Blocks.AIR.defaultBlockState(), 35)
            }
            BlockUtils.playBreakEffects(state, block, null)
            return BlockType.AIR.createBlockData()
        }
        return state
    }
    
    /**
     * Resolves the bottom block of this 2-block-tall crop from either its `BOTTOM` or `TOP` half.
     */
    fun resolveBottomBlock(block: Block, state: NovaBlockState): Block? {
        if (state[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM)
            return block
        val below = block.getRelative(BlockFace.DOWN)
        val belowState = below.blockData as? NovaBlockState ?: return null
        return if (belowState.blockType == state.blockType && belowState[DOUBLE_BLOCK_HALF] == Bisected.Half.BOTTOM) below else null
    }
    
    /**
     * Sets the crop's growth age from either its `BOTTOM` or `TOP` half, synchronizing both halves
     * and cleanly spawning or removing the paired `TOP` block across the [splitAtAge] threshold.
     */
    fun setAge(block: Block, state: NovaBlockState, targetAge: Int): Boolean {
        val bottomBlock = resolveBottomBlock(block, state) ?: return false
        val bottomState = bottomBlock.blockData as? NovaBlockState ?: return false
        val clamped = targetAge.coerceIn(0, maxAge)
        if (clamped >= splitAtAge) {
            if (bottomBlock.y >= bottomBlock.world.maxHeight - 1) return false
            val above = bottomBlock.getRelative(BlockFace.UP)
            val aboveNova = above.blockData as? NovaBlockState
            val alreadyHasTop = aboveNova != null && aboveNova.blockType == bottomState.blockType && aboveNova[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP
            if (!alreadyHasTop && !above.isEmpty && !above.blockData.isReplaceable)
                return false
        }
        applyAgeDirect(bottomBlock, bottomState, clamped)
        return true
    }
    
    /**
     * Reverses growth by 1 stage (or clears both halves cleanly at age `0`) from either the `BOTTOM`
     * or `TOP` half, keeping both halves synchronized (e.g. for Withered Bone Meal).
     */
    fun wither(block: Block, state: NovaBlockState): Boolean {
        val bottomBlock = resolveBottomBlock(block, state) ?: return false
        val bottomState = bottomBlock.blockData as? NovaBlockState ?: return false
        val currentAge = bottomState[ageProperty] ?: 0
        if (currentAge > 0) {
            applyAgeDirect(bottomBlock, bottomState, currentAge - 1)
        } else {
            val above = bottomBlock.getRelative(BlockFace.UP)
            val aboveNova = above.blockData as? NovaBlockState
            if (aboveNova != null && aboveNova.blockType == bottomState.blockType && aboveNova[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
                bottomBlock.world.serverLevel.setBlock(above.nmsPos, Blocks.AIR.defaultBlockState(), 35)
            }
            bottomBlock.setBlockData(BlockType.AIR.createBlockData(), true)
        }
        return true
    }
    
    private fun setAgeSynced(bottomBlock: Block, bottomState: NovaBlockState, targetAge: Int): Boolean {
        val needsTop = targetAge >= splitAtAge
        val above = bottomBlock.getRelative(BlockFace.UP)
        if (needsTop) {
            if (bottomBlock.y >= bottomBlock.world.maxHeight - 1) return false
            val aboveNova = above.blockData as? NovaBlockState
            val alreadyHasTop = aboveNova != null && aboveNova.blockType == bottomState.blockType && aboveNova[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP
            if (!alreadyHasTop && !above.isEmpty && !above.blockData.isReplaceable)
                return false
        }
        
        val nextBottom = bottomState.clone().apply {
            this[ageProperty] = targetAge
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM
        }
        if (fireGrowEvent) {
            val newState = bottomBlock.state.apply { blockData = nextBottom }
            val event = BlockGrowEvent(bottomBlock, newState)
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled) return false
            bottomBlock.setBlockData(event.newState.blockData, false)
        } else {
            bottomBlock.setBlockData(nextBottom, false)
        }
        
        if (needsTop) {
            val nextTop = bottomState.clone().apply {
                this[ageProperty] = targetAge
                this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP
            }
            above.setBlockData(nextTop, false)
        } else {
            val aboveNova = above.blockData as? NovaBlockState
            if (aboveNova != null && aboveNova.blockType == bottomState.blockType && aboveNova[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
                bottomBlock.world.serverLevel.setBlock(above.nmsPos, Blocks.AIR.defaultBlockState(), 35)
            }
        }
        return true
    }
    
    private fun applyAgeDirect(bottomBlock: Block, bottomState: NovaBlockState, targetAge: Int) {
        val nextBottom = bottomState.clone().apply {
            this[ageProperty] = targetAge
            this[DOUBLE_BLOCK_HALF] = Bisected.Half.BOTTOM
        }
        bottomBlock.setBlockData(nextBottom, false)
        
        val above = bottomBlock.getRelative(BlockFace.UP)
        if (targetAge >= splitAtAge) {
            val nextTop = bottomState.clone().apply {
                this[ageProperty] = targetAge
                this[DOUBLE_BLOCK_HALF] = Bisected.Half.TOP
            }
            above.setBlockData(nextTop, false)
        } else {
            val aboveNova = above.blockData as? NovaBlockState
            if (aboveNova != null && aboveNova.blockType == bottomState.blockType && aboveNova[DOUBLE_BLOCK_HALF] == Bisected.Half.TOP) {
                bottomBlock.world.serverLevel.setBlock(above.nmsPos, Blocks.AIR.defaultBlockState(), 35)
            }
        }
    }
    
    companion object {
        
        /**
         * Creates a per-state `categorySelector` assigning young lower stages to
         * [BackingStateCategory.TRIPWIRE_ATTACHED] and tall/upper stages to
         * [BackingStateCategory.TRIPWIRE_UNATTACHED].
         */
        fun backingCategories(
            ageProperty: () -> IntProperty = { AGE_7 },
            attachedMaxAge: Int = 2
        ): BlockSelectorScope.() -> List<BackingStateCategory> = {
            val prop = ageProperty()
            val half = getPropertyValueOrNull(DOUBLE_BLOCK_HALF) ?: Bisected.Half.BOTTOM
            val age = getPropertyValueOrNull(prop) ?: 0
            if (half == Bisected.Half.BOTTOM && age <= attachedMaxAge) {
                listOf(BackingStateCategory.TRIPWIRE_ATTACHED, BackingStateCategory.TRIPWIRE_UNATTACHED)
            } else {
                listOf(BackingStateCategory.TRIPWIRE_UNATTACHED, BackingStateCategory.TRIPWIRE_ATTACHED)
            }
        }
        
    }
    
}
