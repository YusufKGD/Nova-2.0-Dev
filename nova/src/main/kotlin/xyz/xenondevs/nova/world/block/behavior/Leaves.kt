/*
 * Implemented for Nova 2.0 following vanilla LeavesBlock semantics with log-distance propagation
 * (1..7), persistent player-placed flag, natural decay on random ticks with LeavesDecayEvent and
 * configurable sapling/stick/fruit drops, shears/silk-touch/fortune support, waterlogging, and
 * bootstrap-safe collider helpers.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.tags.BlockTags
import net.minecraft.world.level.block.state.properties.BlockStateProperties
import org.bukkit.Bukkit
import org.bukkit.Fluid
import org.bukkit.GameRules
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.type.Leaves as BukkitLeaves
import org.bukkit.enchantments.Enchantment
import org.bukkit.event.block.LeavesDecayEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.ContextParamResolver
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockPlace
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.registry.tags.BlockTypeTags
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.BlockUtils
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.scheduleTick
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.block.FluidFlowMode
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.blockType
import xyz.xenondevs.nova.world.block.itemTypeOrNull
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.DISTANCE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.PERSISTENT
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import xyz.xenondevs.nova.world.item.behavior.Shearing
import xyz.xenondevs.nova.world.item.behavior.Tool
import xyz.xenondevs.nova.world.item.itemType
import xyz.xenondevs.nova.world.item.novaItem
import kotlin.random.Random

/**
 * Implements vanilla-accurate leaves behavior:
 * - Tracks `distance` (`1..7`) from the nearest `minecraft:logs` block across both vanilla and custom leaves
 * - Marks player-placed leaves as `persistent = true` so they do not decay
 * - Schedules 1-tick distance updates when neighbors change, matching `LeavesBlock.updateShape`
 * - Decays non-persistent leaves at `distance == 7` on random ticks, firing [LeavesDecayEvent]
 *   (when [fireDecayEvent] is `true`) and spawning drops from [decayDrops]
 * - When [decayDrops] is configured, also implements vanilla leaf break drops: drops the leaf block
 *   itself when broken with shears or Silk Touch (if [dropSelfWithShearsOrSilkTouch] is `true`), and
 *   otherwise rolls [decayDrops] with the tool's Fortune level
 * - Supports waterlogging (`FluidFlowMode.WATERLOG_OUT`) and registers the `minecraft:leaves` tag
 *
 * Use [Leaves.withDrops] for a vanilla-style sapling/stick/fruit drop configuration without
 * writing custom loot lambdas.
 *
 * @param decayDrops Optional loot provider invoked on natural decay (`fortuneLevel = 0`) and
 * non-shears/non-silk-touch breaking.
 * @param dropSelfWithShearsOrSilkTouch When `true` and [decayDrops] is configured, breaking these
 * leaves with shears or a Silk Touch tool drops the leaf block item itself.
 * @param fireDecayEvent Whether to fire [LeavesDecayEvent] before decaying (defaults to `true`).
 */
open class Leaves(
    private val decayDrops: ((block: Block, state: NovaBlockState, fortuneLevel: Int, random: Random) -> List<ItemStack>)? = null,
    private val dropSelfWithShearsOrSilkTouch: Boolean = true,
    private val fireDecayEvent: Boolean = true
) : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = setOf(DISTANCE, PERSISTENT, WATERLOGGED)
    
    override val tags = provider { setOf(BlockTypeTags.LEAVES) }
    
    override val defaultFluidFlowMode: BlockSelectorScope.() -> FluidFlowMode
        get() = { FluidFlowMode.WATERLOG_OUT }
    
    override fun chooseBlockState(block: Block, state: NovaBlockState, ctx: ContextParamResolver<BlockPlace>): NovaBlockState {
        val waterlogged = block.world.getFluidData(block.x, block.y, block.z).fluidType == Fluid.WATER
        val distance = computeDistanceFromNeighbors(block)
        return state.clone().apply {
            this[PERSISTENT] = true
            this[DISTANCE] = distance
            this[WATERLOGGED] = waterlogged
        }
    }
    
    override fun updateShape(block: Block, state: NovaBlockState, neighbor: Block, neighborState: BlockData): NovaBlockState {
        val neighborDistance = distanceFromNeighbor(neighborState)
        val currentDistance = state[DISTANCE] ?: MAX_DISTANCE
        if (neighborDistance != 1 || currentDistance != 1) {
            block.scheduleTick(1)
        }
        return state
    }
    
    override fun handleScheduledTick(block: Block, state: NovaBlockState) {
        val newDistance = computeDistanceFromNeighbors(block)
        if (state[DISTANCE] != newDistance) {
            val updated = state.clone().apply { this[DISTANCE] = newDistance }
            block.setBlockData(updated, true)
        }
    }
    
    override fun ticksRandomly(state: NovaBlockState): Boolean =
        shouldDecay(state[PERSISTENT] == true, state[DISTANCE] ?: MAX_DISTANCE)
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        if (!shouldDecay(state[PERSISTENT] == true, state[DISTANCE] ?: MAX_DISTANCE))
            return
        
        if (fireDecayEvent) {
            val event = LeavesDecayEvent(block)
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return
        }
        
        if (block.world.getGameRuleValue(GameRules.BLOCK_DROPS) != false) {
            val drops = decayDrops?.invoke(block, state, 0, Random.Default).orEmpty()
            if (drops.isNotEmpty()) {
                val dropLoc = block.location.add(0.5, 0.5, 0.5)
                for (drop in drops) {
                    if (!drop.isEmpty) {
                        block.world.dropItemNaturally(dropLoc, drop)
                    }
                }
            }
        }
        
        BlockUtils.playBreakEffects(state, block, null)
        val replacement = if (state[WATERLOGGED] == true) BlockType.WATER.createBlockData() else BlockType.AIR.createBlockData()
        block.setBlockData(replacement, true)
    }
    
    override fun getDrops(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): List<ItemStack> {
        val provider = decayDrops ?: return emptyList()
        val heldItem = ctx[BlockBreak.HELD_ITEM_STACK]
        if (dropSelfWithShearsOrSilkTouch && isShearsOrSilkTouch(heldItem)) {
            return state.blockType.itemTypeOrNull?.createItemStack()?.let(::listOf) ?: emptyList()
        }
        val fortuneLevel = heldItem.getEnchantmentLevel(Enchantment.FORTUNE)
        return provider(block, state, fortuneLevel, Random.Default)
    }
    
    private fun isShearsOrSilkTouch(item: ItemStack): Boolean {
        if (item.isEmpty)
            return false
        if (item.itemType == ItemType.SHEARS)
            return true
        if (item.novaItem?.hasBehavior(Shearing::class.java) == true)
            return true
        if (item.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0)
            return true
        // Support custom Nova shears tools via their Tool rules
        val novaTool = item.novaItem?.behaviors?.filterIsInstance<Tool>()?.firstOrNull()
        if (novaTool != null && novaTool.toolRules.any { it.blocks == BlockTypeTags.SHEARS_MAJOR_BREAKING_SPEED })
            return true
        val nmsTool = item.unwrap().get(net.minecraft.core.component.DataComponents.TOOL)
        if (nmsTool != null && nmsTool.rules().any { rule ->
                rule.blocks().unwrapKey().map { it == BlockTags.LEAVES }.orElse(false) &&
                    rule.speed().orElse(0f) >= 5f
            }) {
            return true
        }
        return false
    }
    
    private fun computeDistanceFromNeighbors(block: Block): Int {
        var best = MAX_DISTANCE
        for (face in CARDINAL_FACES) {
            best = minOf(best, distanceFromNeighbor(block.getRelative(face).blockData))
            if (best == 1)
                break
        }
        return best
    }
    
    private fun distanceFromNeighbor(data: BlockData): Int {
        val nmsState = data.nmsBlockState
        if (nmsState.`is`(BlockTags.LOGS))
            return 1
        val distOpt = nmsState.getOptionalValue(BlockStateProperties.DISTANCE)
        if (distOpt.isPresent)
            return (distOpt.get() + 1).coerceAtMost(MAX_DISTANCE)
        return MAX_DISTANCE
    }
    
    companion object : Leaves() {
        
        const val MAX_DISTANCE: Int = 7
        
        private val CARDINAL_FACES = arrayOf(
            BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST, BlockFace.UP, BlockFace.DOWN
        )
        
        /**
         * Creates a [Leaves] behavior with vanilla-style sapling, stick, and optional extra (e.g.
         * apple or coconut) drops on both natural decay and non-shears/non-silk-touch breaking.
         *
         * All [RegistryEntry.Paper] references are resolved lazily when drops are generated, so
         * this factory is safe to call during `InitStage.PRE_PACK`.
         *
         * @param sapling Optional sapling item to drop (default `5%` base chance, scaled with Fortune).
         * @param saplingChance Base drop chance for [sapling] at Fortune 0 (vanilla default: `0.05`).
         * @param stickChance Base drop chance for 1–2 sticks at Fortune 0 (vanilla default: `0.02`; set `0.0` to disable).
         * @param extraDrop Optional secondary item such as apples or fruit (vanilla oak default: `0.005`).
         * @param extraDropChance Base drop chance for [extraDrop] at Fortune 0 (vanilla default: `0.005`).
         * @param dropSelfWithShearsOrSilkTouch Whether shears or Silk Touch drop the leaf block itself.
         * @param fireDecayEvent Whether to fire [LeavesDecayEvent] on natural decay.
         */
        fun withDrops(
            sapling: RegistryEntry.Paper<ItemType>? = null,
            saplingChance: Double = 0.05,
            stickChance: Double = 0.02,
            extraDrop: RegistryEntry.Paper<ItemType>? = null,
            extraDropChance: Double = 0.005,
            dropSelfWithShearsOrSilkTouch: Boolean = true,
            fireDecayEvent: Boolean = true
        ): Leaves = withLazyDrops(
            saplingProvider = sapling?.let { { it } },
            saplingChance = saplingChance,
            stickChance = stickChance,
            extraDropProvider = extraDrop?.let { { it } },
            extraDropChance = extraDropChance,
            dropSelfWithShearsOrSilkTouch = dropSelfWithShearsOrSilkTouch,
            fireDecayEvent = fireDecayEvent
        )
        
        /**
         * Cycle-safe variant of [withDrops] accepting lazy [RegistryEntry.Paper] suppliers so
         * `Blocks` objects can reference `Items` entries without static initialization cycles.
         */
        fun withLazyDrops(
            saplingProvider: (() -> RegistryEntry.Paper<ItemType>)? = null,
            saplingChance: Double = 0.05,
            stickChance: Double = 0.02,
            extraDropProvider: (() -> RegistryEntry.Paper<ItemType>)? = null,
            extraDropChance: Double = 0.005,
            dropSelfWithShearsOrSilkTouch: Boolean = true,
            fireDecayEvent: Boolean = true
        ): Leaves = Leaves(
            decayDrops = { _, _, fortuneLevel, random ->
                val rolls = computeLootRolls(
                    fortuneLevel = fortuneLevel,
                    saplingChance = if (saplingProvider != null) saplingChance else 0.0,
                    stickChance = stickChance,
                    extraDropChance = if (extraDropProvider != null) extraDropChance else 0.0,
                    random = random
                )
                buildList {
                    if (rolls.dropSapling && saplingProvider != null) {
                        add(saplingProvider().get().createItemStack())
                    }
                    if (rolls.stickCount > 0) {
                        add(ItemType.STICK.createItemStack(rolls.stickCount))
                    }
                    if (rolls.dropExtra && extraDropProvider != null) {
                        add(extraDropProvider().get().createItemStack())
                    }
                }
            },
            dropSelfWithShearsOrSilkTouch = dropSelfWithShearsOrSilkTouch,
            fireDecayEvent = fireDecayEvent
        )
        
        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked` mapping
         * `distance`, `persistent`, and `waterlogged` onto [baseBlock] (defaulting to
         * [BlockTypeEntries.AZALEA_LEAVES] so oak leaves remain untouched).
         */
        fun collider(baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.AZALEA_LEAVES): BlockSelectorScope.() -> BlockData = {
            val data = baseBlock.get().createBlockData() as BukkitLeaves
            data.distance = (getPropertyValueOrNull(DISTANCE) ?: MAX_DISTANCE).coerceIn(1, MAX_DISTANCE)
            data.isPersistent = getPropertyValueOrNull(PERSISTENT) ?: false
            data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) ?: false
            data
        }
        
        internal data class LootRolls(
            val dropSapling: Boolean,
            val stickCount: Int,
            val dropExtra: Boolean
        )
        
        internal fun scaleFortuneChance(baseChance: Double, fortuneLevel: Int): Double {
            if (baseChance <= 0.0)
                return 0.0
            val multiplier = when {
                fortuneLevel <= 0 -> 1.0
                fortuneLevel == 1 -> 1.25
                fortuneLevel == 2 -> 1.6666667
                else -> 2.0
            }
            return (baseChance * multiplier).coerceAtMost(1.0)
        }
        
        internal fun computeLootRolls(
            fortuneLevel: Int,
            saplingChance: Double,
            stickChance: Double,
            extraDropChance: Double,
            random: Random = Random.Default
        ): LootRolls {
            val effSapling = scaleFortuneChance(saplingChance, fortuneLevel)
            val effStick = scaleFortuneChance(stickChance, fortuneLevel)
            val effExtra = scaleFortuneChance(extraDropChance, fortuneLevel)
            return LootRolls(
                dropSapling = effSapling > 0.0 && random.nextDouble() < effSapling,
                stickCount = if (effStick > 0.0 && random.nextDouble() < effStick) random.nextInt(1, 3) else 0,
                dropExtra = effExtra > 0.0 && random.nextDouble() < effExtra
            )
        }
        
        internal fun shouldDecay(persistent: Boolean, distance: Int): Boolean =
            !persistent && distance >= MAX_DISTANCE
        
        internal fun computeDistance(neighborDistances: Collection<Int>): Int =
            neighborDistances.minOrNull()?.coerceIn(1, MAX_DISTANCE) ?: MAX_DISTANCE
        
    }
    
}
