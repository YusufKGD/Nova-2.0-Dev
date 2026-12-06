/*
 * Implemented for Nova 2.0 following vanilla GrowingPlantHeadBlock / GrowingPlantBodyBlock
 * semantics (Kelp, Cave Vines / Glow Berries, Weeping Vines, Twisting Vines) with bidirectional
 * UP/DOWN growth, underwater-only mode, head/body conversion, berry harvesting, bonemeal, and
 * BlockGrowEvent support.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.SupportType
import net.minecraft.world.level.material.Fluids
import org.bukkit.Bukkit
import org.bukkit.Fluid
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.craftbukkit.block.CraftBlock
import org.bukkit.event.block.BlockGrowEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.resources.builder.layout.block.SharedPlantColliders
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
import xyz.xenondevs.nova.world.block.novaBlock
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_25
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.BERRIES
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.ItemAction
import kotlin.random.Random

/**
 * Growing tip behavior (`GrowingPlantHeadBlock`) for Kelp, Cave Vines, Weeping Vines, and
 * Twisting Vines.
 *
 * Pair with [GrowingPlantBody] on the corresponding [bodyBlock]. When this head grows forward in
 * [direction], it converts itself into [bodyBlock] and places a new head at the tip.
 *
 * @param bodyBlock Bootstrap-safe reference to the paired body block.
 * @param direction Growth direction: [BlockFace.UP] (kelp, twisting vines) or [BlockFace.DOWN] (weeping vines, cave vines).
 * @param agePropertyProvider Lazy supplier for the age property (defaults to [AGE_25], `0..25`).
 * @param growthChance Probability per random tick to grow one block forward (vanilla kelp: `0.14`, cave/nether vines: `0.10`).
 * @param maxHeight Maximum total stem length (`-1` = limited only by `maxAge`).
 * @param underwaterOnly When `true` (Kelp), requires full water source to place/grow and reports [Fluid.WATER].
 * @param climbable Whether to add `minecraft:climbable` (true for cave/weeping/twisting vines, false for kelp).
 * @param hasBerries Whether segments have the [BERRIES] property (like Glow Berries on Cave Vines).
 * @param berryChanceOnGrow Probability that a newly grown head starts with `berries = true` (vanilla cave vines: `0.11`).
 * @param bonemealMode Controls what bone meal does (`GROW_STEM`, `GROW_BERRIES`, or `NONE`).
 * @param bonemealGrowRange Number of segments added when bonemealing in `GROW_STEM` mode.
 * @param harvestBerries Optional handler returning dropped [ItemStack]s when right-clicking a `berries = true` segment.
 * @param harvestSound Sound played on berry harvest.
 * @param fireGrowEvent Whether to fire [BlockGrowEvent] before growing.
 */
open class GrowingPlantHead(
    private val bodyBlockProvider: () -> RegistryEntry.Paper<BlockType>,
    val direction: BlockFace = BlockFace.DOWN,
    private val agePropertyProvider: () -> IntProperty = { AGE_25 },
    private val growthChance: Double = 0.11,
    private val maxHeight: Int = -1,
    val underwaterOnly: Boolean = false,
    private val climbable: Boolean = !underwaterOnly,
    val hasBerries: Boolean = false,
    private val berryChanceOnGrow: Double = 0.11,
    val bonemealMode: BonemealMode = if (hasBerries) BonemealMode.GROW_BERRIES else BonemealMode.GROW_STEM,
    private val bonemealGrowRange: IntRange = 1..1,
    private val harvestBerries: ((block: Block, state: NovaBlockState) -> List<ItemStack>)? = null,
    private val harvestSound: Key = Key.key("minecraft", "block.cave_vines.pick_berries"),
    private val fireGrowEvent: Boolean = true
) : BlockBehavior {
    
    constructor(
        bodyBlock: RegistryEntry.Paper<BlockType>,
        direction: BlockFace = BlockFace.DOWN,
        agePropertyProvider: () -> IntProperty = { AGE_25 },
        growthChance: Double = 0.11,
        maxHeight: Int = -1,
        underwaterOnly: Boolean = false,
        climbable: Boolean = !underwaterOnly,
        hasBerries: Boolean = false,
        berryChanceOnGrow: Double = 0.11,
        bonemealMode: BonemealMode = if (hasBerries) BonemealMode.GROW_BERRIES else BonemealMode.GROW_STEM,
        bonemealGrowRange: IntRange = 1..1,
        harvestBerries: ((block: Block, state: NovaBlockState) -> List<ItemStack>)? = null,
        harvestSound: Key = Key.key("minecraft", "block.cave_vines.pick_berries"),
        fireGrowEvent: Boolean = true
    ) : this(
        bodyBlockProvider = { bodyBlock },
        direction = direction,
        agePropertyProvider = agePropertyProvider,
        growthChance = growthChance,
        maxHeight = maxHeight,
        underwaterOnly = underwaterOnly,
        climbable = climbable,
        hasBerries = hasBerries,
        berryChanceOnGrow = berryChanceOnGrow,
        bonemealMode = bonemealMode,
        bonemealGrowRange = bonemealGrowRange,
        harvestBerries = harvestBerries,
        harvestSound = harvestSound,
        fireGrowEvent = fireGrowEvent
    )
    
    val bodyBlock: RegistryEntry.Paper<BlockType> by lazy(bodyBlockProvider)
    
    enum class BonemealMode { GROW_STEM, GROW_BERRIES, NONE }
    
    init {
        require(direction == BlockFace.UP || direction == BlockFace.DOWN) {
            "GrowingPlantHead direction must be UP or DOWN (got $direction)"
        }
    }
    
    val ageProperty: IntProperty by lazy(agePropertyProvider)
    val maxAge: Int by lazy { ageProperty.values.max() }
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(ageProperty)
            if (hasBerries) add(BERRIES)
        }
    
    override val tags = provider {
        if (climbable) setOf(BlockTypeTags.CLIMBABLE) else emptySet()
    }
    
    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { if (underwaterOnly) FluidFlowMode.BLOCK else FluidFlowMode.BREAK }
    
    override fun getFixedFluid(state: NovaBlockState): Fluid? =
        if (underwaterOnly) Fluid.WATER else null
    
    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean = !underwaterOnly
    
    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        if (underwaterOnly) type == PathComputationType.WATER else type == PathComputationType.AIR
    
    override suspend fun canPlace(block: Block, data: NovaBlockState, ctx: Context<BlockPlace>): Boolean {
        if (underwaterOnly && !WaterPlant.isFullWaterSource(block))
            return false
        return canSurvive(block, data)
    }
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val anchor = block.getRelative(direction.oppositeFace)
        return isValidAnchor(anchor, state.blockType)
    }
    
    override fun ticksRandomly(state: NovaBlockState): Boolean =
        (state[ageProperty] ?: 0) < maxAge
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        val age = state[ageProperty] ?: 0
        if (age >= maxAge)
            return
        if (Random.nextDouble() >= growthChance)
            return
        if (maxHeight > 0 && measureLength(block, bodyBlock.get()) >= maxHeight)
            return
        
        val nextPos = block.getRelative(direction)
        if (!canGrowInto(nextPos))
            return
        
        val nextHead = state.clone().apply {
            this[ageProperty] = (age + 1).coerceAtMost(maxAge)
            if (hasBerries) {
                this[BERRIES] = Random.nextDouble() < berryChanceOnGrow
            }
        }
        if (!tryPlaceBlock(nextPos, nextHead))
            return
        
        val body = createBodyState(state[BERRIES] == true)
        if (body != null) {
            block.setBlockData(body, false)
        }
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        if (underwaterOnly) {
            val level = block.world.serverLevel
            level.scheduleTick(block.nmsPos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        }
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (dir == direction.oppositeFace && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return emptyReplacement()
        }
        if (dir == direction) {
            val neighborNova = neighborState as? NovaBlockState
            if (neighborNova != null && (neighborNova.blockType == state.blockType || neighborNova.blockType == bodyBlock.get())) {
                createBodyState(state[BERRIES] == true)?.let { return it }
            }
        }
        return state
    }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (heldItem.type.asItemType() != ItemType.BONE_MEAL)
            return InteractionResult.Pass
        return applyBonemeal(block, state, ctx[BlockInteract.SOURCE_PLAYER])
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        return tryHarvestBerries(block, state, ctx, hasBerries, harvestBerries, harvestSound)
    }
    
    internal fun applyBonemeal(block: Block, state: NovaBlockState, player: org.bukkit.entity.Player?): InteractionResult {
        when (bonemealMode) {
            BonemealMode.NONE -> return InteractionResult.Pass
            BonemealMode.GROW_BERRIES -> {
                if (!hasBerries || state[BERRIES] == true)
                    return InteractionResult.Pass
                val updated = state.clone().apply { this[BERRIES] = true }
                if (!tryPlaceBlock(block, updated))
                    return InteractionResult.Pass
                emitBonemealEffects(block, player)
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
            BonemealMode.GROW_STEM -> {
                val count = Random.nextInt(bonemealGrowRange.first, bonemealGrowRange.last + 1).coerceAtLeast(1)
                var cursor = block
                var cursorState = state
                var currentLen = if (maxHeight > 0) measureLength(block, bodyBlock.get()) else 0
                var grown = false
                repeat(count) {
                    if (maxHeight > 0 && currentLen >= maxHeight)
                        return@repeat
                    val nextBlock = cursor.getRelative(direction)
                    if (!canGrowInto(nextBlock))
                        return@repeat
                    val nextAge = ((cursorState[ageProperty] ?: 0) + 1).coerceAtMost(maxAge)
                    val nextHead = cursorState.clone().apply {
                        this[ageProperty] = nextAge
                        if (hasBerries) this[BERRIES] = Random.nextDouble() < berryChanceOnGrow
                    }
                    if (!tryPlaceBlock(nextBlock, nextHead))
                        return@repeat
                    createBodyState(cursorState[BERRIES] == true)?.let { cursor.setBlockData(it, false) }
                    cursor = nextBlock
                    cursorState = nextHead
                    currentLen++
                    grown = true
                }
                if (!grown)
                    return InteractionResult.Pass
                emitBonemealEffects(cursor, player)
                return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
        }
    }
    
    private fun createBodyState(berries: Boolean): NovaBlockState? {
        val bodyDefault = bodyBlock.get().createBlockData() as? NovaBlockState ?: return null
        return if (hasBerries && bodyDefault[BERRIES] != null) {
            bodyDefault.clone().apply { this[BERRIES] = berries }
        } else {
            bodyDefault
        }
    }
    
    private fun isValidAnchor(anchor: Block, selfType: BlockType): Boolean {
        val anchorNova = anchor.blockData as? NovaBlockState
        if (anchorNova != null && (anchorNova.blockType == selfType || anchorNova.blockType == bodyBlock.get()))
            return true
        val nmsState = anchor.blockData.nmsBlockState
        if (underwaterOnly && nmsState.`is`(Blocks.MAGMA_BLOCK))
            return false
        val nmsDir = CraftBlock.blockFaceToNotch(direction) ?: return false
        return nmsState.isFaceSturdy(anchor.world.serverLevel, anchor.nmsPos, nmsDir, SupportType.FULL)
    }
    
    private fun canGrowInto(target: Block): Boolean {
        if (target.y < target.world.minHeight || target.y >= target.world.maxHeight)
            return false
        return if (underwaterOnly) {
            WaterPlant.isFullWaterSource(target) && target.blockData.nmsBlockState.block == Blocks.WATER
        } else {
            target.isEmpty
        }
    }
    
    private fun measureLength(tip: Block, bodyType: BlockType): Int {
        var len = 1
        val opp = direction.oppositeFace
        var cursor = tip.getRelative(opp)
        while (len < 256) {
            val nova = cursor.blockData as? NovaBlockState
            if (nova != null && nova.blockType == bodyType) {
                len++
                cursor = cursor.getRelative(opp)
            } else {
                break
            }
        }
        return len
    }
    
    private fun tryPlaceBlock(target: Block, data: BlockData): Boolean {
        if (fireGrowEvent) {
            val event = BlockGrowEvent(target, target.state.apply { blockData = data })
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return false
            target.setBlockData(event.newState.blockData, true)
        } else {
            target.setBlockData(data, true)
        }
        return true
    }
    
    private fun emptyReplacement(): BlockData =
        if (underwaterOnly) BlockType.WATER.createBlockData() else BlockType.AIR.createBlockData()
    
    companion object {
        
        internal fun emitBonemealEffects(block: Block, player: org.bukkit.entity.Player?) {
            val loc = block.location.add(0.5, 0.5, 0.5)
            block.world.spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.35, 0.35, 0.35, 0.0)
            block.world.playSound(loc, "minecraft:item.bone_meal.use", SoundCategory.BLOCKS, 1.0f, 1.0f)
            block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        }
        
        internal fun tryHarvestBerries(
            block: Block,
            state: NovaBlockState,
            ctx: Context<BlockInteract>,
            hasBerries: Boolean,
            harvestBerries: ((Block, NovaBlockState) -> List<ItemStack>)?,
            harvestSound: Key
        ): InteractionResult {
            if (!hasBerries || harvestBerries == null || state[BERRIES] != true)
                return InteractionResult.Pass
            val drops = harvestBerries(block, state)
            if (drops.isEmpty())
                return InteractionResult.Pass
            val picked = state.clone().apply { this[BERRIES] = false }
            block.setBlockData(picked, true)
            val loc = block.location.add(0.5, 0.5, 0.5)
            drops.forEach { block.world.dropItemNaturally(loc, it) }
            block.world.playSound(loc, harvestSound.asString(), SoundCategory.BLOCKS, 1.0f, 0.8f + Random.nextFloat() * 0.4f)
            block.world.sendGameEvent(ctx[BlockInteract.SOURCE_PLAYER], GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
            return InteractionResult.Success(swing = true)
        }
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using shared `dead_tube_coral[waterlogged=true]` when [underwater] is `true` or
         * `pitcher_crop[half=upper, age=4]` otherwise.
         *
         * Prefer `stateBacked(BackingStateCategory.KELP)` (underwater) or
         * `stateBacked(BackingStateCategory.CAVE_VINES / WEEPING_VINES / TWISTING_VINES)` first.
         */
        fun collider(underwater: Boolean = false): BlockSelectorScope.() -> BlockData = {
            if (underwater) SharedPlantColliders.deadCoralWaterlogged() else SharedPlantColliders.pitcherCropTop()
        }
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }
        
    }
    
}

/**
 * Paired body segment behavior (`GrowingPlantBodyBlock`) for [GrowingPlantHead].
 *
 * - Converts back into [headBlock] if the segment ahead in [direction] is removed
 * - Cascades destruction cleanly if the anchor behind is broken
 * - Delegates `GROW_STEM` bone meal forward to the tip's [GrowingPlantHead], or sets `berries = true`
 *   in `GROW_BERRIES` mode
 * - Supports right-click berry harvesting when [hasBerries] is `true`
 */
open class GrowingPlantBody(
    private val headBlockProvider: () -> RegistryEntry.Paper<BlockType>,
    val direction: BlockFace = BlockFace.DOWN,
    val underwaterOnly: Boolean = false,
    private val climbable: Boolean = !underwaterOnly,
    val hasBerries: Boolean = false,
    private val bonemealMode: GrowingPlantHead.BonemealMode = if (hasBerries) GrowingPlantHead.BonemealMode.GROW_BERRIES else GrowingPlantHead.BonemealMode.GROW_STEM,
    private val harvestBerries: ((block: Block, state: NovaBlockState) -> List<ItemStack>)? = null,
    private val harvestSound: Key = Key.key("minecraft", "block.cave_vines.pick_berries"),
    private val fireGrowEvent: Boolean = true
) : BlockBehavior {
    
    constructor(
        headBlock: RegistryEntry.Paper<BlockType>,
        direction: BlockFace = BlockFace.DOWN,
        underwaterOnly: Boolean = false,
        climbable: Boolean = !underwaterOnly,
        hasBerries: Boolean = false,
        bonemealMode: GrowingPlantHead.BonemealMode = if (hasBerries) GrowingPlantHead.BonemealMode.GROW_BERRIES else GrowingPlantHead.BonemealMode.GROW_STEM,
        harvestBerries: ((block: Block, state: NovaBlockState) -> List<ItemStack>)? = null,
        harvestSound: Key = Key.key("minecraft", "block.cave_vines.pick_berries"),
        fireGrowEvent: Boolean = true
    ) : this(
        headBlockProvider = { headBlock },
        direction = direction,
        underwaterOnly = underwaterOnly,
        climbable = climbable,
        hasBerries = hasBerries,
        bonemealMode = bonemealMode,
        harvestBerries = harvestBerries,
        harvestSound = harvestSound,
        fireGrowEvent = fireGrowEvent
    )
    
    val headBlock: RegistryEntry.Paper<BlockType> by lazy(headBlockProvider)
    
    init {
        require(direction == BlockFace.UP || direction == BlockFace.DOWN) {
            "GrowingPlantBody direction must be UP or DOWN (got $direction)"
        }
    }
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = if (hasBerries) setOf(BERRIES) else emptySet()
    
    override val tags = provider {
        if (climbable) setOf(BlockTypeTags.CLIMBABLE) else emptySet()
    }
    
    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { if (underwaterOnly) FluidFlowMode.BLOCK else FluidFlowMode.BREAK }
    
    override fun getFixedFluid(state: NovaBlockState): Fluid? =
        if (underwaterOnly) Fluid.WATER else null
    
    override fun canPlaceLiquid(block: Block, state: NovaBlockState): Boolean = !underwaterOnly
    
    override fun isPathFindable(state: NovaBlockState, type: PathComputationType): Boolean =
        if (underwaterOnly) type == PathComputationType.WATER else type == PathComputationType.AIR
    
    override fun canSurvive(block: Block, state: NovaBlockState): Boolean {
        val anchor = block.getRelative(direction.oppositeFace)
        val anchorNova = anchor.blockData as? NovaBlockState
        if (anchorNova != null && (anchorNova.blockType == state.blockType || anchorNova.blockType == headBlock.get()))
            return true
        val nmsState = anchor.blockData.nmsBlockState
        if (underwaterOnly && nmsState.`is`(Blocks.MAGMA_BLOCK))
            return false
        val nmsDir = CraftBlock.blockFaceToNotch(direction) ?: return false
        return nmsState.isFaceSturdy(anchor.world.serverLevel, anchor.nmsPos, nmsDir, SupportType.FULL)
    }
    
    override fun updateStateOnNeighborChange(
        block: Block,
        state: NovaBlockState,
        neighbor: Block,
        neighborState: BlockData
    ): BlockData {
        if (underwaterOnly) {
            val level = block.world.serverLevel
            level.scheduleTick(block.nmsPos, Fluids.WATER, Fluids.WATER.getTickDelay(level))
        }
        val dir = BlockFaceUtils.determineBlockFaceBetween(block, neighbor) ?: return state
        if (dir == direction.oppositeFace && !canSurvive(block, state)) {
            BlockUtils.playBreakEffects(state, block, null)
            return if (underwaterOnly) BlockType.WATER.createBlockData() else BlockType.AIR.createBlockData()
        }
        if (dir == direction) {
            val neighborNova = neighborState as? NovaBlockState
            val stillConnected = neighborNova != null &&
                (neighborNova.blockType == state.blockType || neighborNova.blockType == headBlock.get())
            if (!stillConnected) {
                val headDefault = headBlock.get().createBlockData() as? NovaBlockState
                if (headDefault != null) {
                    return if (hasBerries && headDefault[BERRIES] != null) {
                        headDefault.clone().apply { this[BERRIES] = state[BERRIES] == true }
                    } else {
                        headDefault
                    }
                }
            }
        }
        return state
    }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (heldItem.type.asItemType() != ItemType.BONE_MEAL)
            return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        return when (bonemealMode) {
            GrowingPlantHead.BonemealMode.NONE -> InteractionResult.Pass
            GrowingPlantHead.BonemealMode.GROW_BERRIES -> {
                if (!hasBerries || state[BERRIES] == true)
                    return InteractionResult.Pass
                val updated = state.clone().apply { this[BERRIES] = true }
                if (fireGrowEvent) {
                    val event = BlockGrowEvent(block, block.state.apply { blockData = updated })
                    Bukkit.getPluginManager().callEvent(event)
                    if (event.isCancelled)
                        return InteractionResult.Pass
                    block.setBlockData(event.newState.blockData, true)
                } else {
                    block.setBlockData(updated, true)
                }
                GrowingPlantHead.emitBonemealEffects(block, player)
                InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
            }
            GrowingPlantHead.BonemealMode.GROW_STEM -> {
                val tip = findHeadBlock(block, state.blockType) ?: return InteractionResult.Pass
                val tipState = tip.blockData as? NovaBlockState ?: return InteractionResult.Pass
                val headBehavior = tipState.blockType.novaBlock?.behaviors?.filterIsInstance<GrowingPlantHead>()?.firstOrNull()
                    ?: return InteractionResult.Pass
                headBehavior.applyBonemeal(tip, tipState, player)
            }
        }
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        return GrowingPlantHead.tryHarvestBerries(block, state, ctx, hasBerries, harvestBerries, harvestSound)
    }
    
    private fun findHeadBlock(start: Block, bodyType: BlockType): Block? {
        var cursor = start.getRelative(direction)
        val headType = headBlock.get()
        for (i in 0 until 256) {
            if (cursor.y < cursor.world.minHeight || cursor.y >= cursor.world.maxHeight)
                return null
            val nova = cursor.blockData as? NovaBlockState ?: return null
            if (nova.blockType == headType)
                return cursor
            if (nova.blockType != bodyType)
                return null
            cursor = cursor.getRelative(direction)
        }
        return null
    }
    
    companion object {
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using shared `dead_tube_coral[waterlogged=true]` when [underwater] is `true` or
         * `pitcher_crop[half=upper, age=4]` otherwise.
         */
        fun collider(underwater: Boolean = false): BlockSelectorScope.() -> BlockData = {
            if (underwater) SharedPlantColliders.deadCoralWaterlogged() else SharedPlantColliders.pitcherCropTop()
        }
        
        /**
         * Creates a bootstrap-safe non-solid `stateSelector` for `NovaBlockBuilder.entityBacked`
         * using an explicit vanilla [baseBlock].
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType>): BlockSelectorScope.() -> BlockData = {
            baseBlock.get().createBlockData()
        }
        
    }
    
}
