/*
 * Implemented for Nova 2.0 to support axe-strippable logs/woods/blocks with full state property
 * preservation, vanilla & custom axe detection, EntityChangeBlockEvent support, tool durability
 * consumption, strip sounds, and game events.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.core.component.DataComponents
import net.minecraft.tags.BlockTags
import net.minecraft.tags.ItemTags
import net.minecraft.world.item.component.BlockTransformers
import net.minecraft.world.level.block.state.properties.Property
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockType
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.bukkitBlockData
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.behavior.Stripping
import xyz.xenondevs.nova.world.item.novaItem
import kotlin.random.Random

/**
 * Allows players to right-click a block (such as a custom log or wood block) with an axe or
 * custom stripping tool to convert it into [strippedBlock], optionally preserving all shared
 * block-state properties (such as `axis`, `facing`, or `waterlogged`).
 *
 * By default ([isAxe]), stripping works with:
 * - Any item in the `minecraft:axes` tag (vanilla axes and category-based Nova axes)
 * - Any item carrying the `minecraft:block_transformer` `minecraft:axe` component (including Nova's [Stripping] behavior)
 * - Any custom axe whose `minecraft:tool` component has a mining rule for `#minecraft:mineable/axe`
 *   (even if the item does not carry the `minecraft:axes` tag)
 *
 * Accepts a bootstrap-safe [RegistryEntry.Paper] of [BlockType] so it can be declared during
 * `InitStage.PRE_PACK` before registries are frozen.
 *
 * @param strippedBlock The target block to convert into when stripped.
 * @param stripSound Sound key played when stripping (defaults to `minecraft:item.axe.strip`).
 * @param canStrip Predicate determining whether the held [ItemStack] can strip this block (defaults to [isAxe]).
 * @param preserveProperties Whether to copy matching block-state properties onto [strippedBlock] (defaults to `true`).
 * @param damageTool Durability damage applied to the tool (`0` disables durability loss; defaults to `1`).
 * @param fireChangeEvent Whether to fire [EntityChangeBlockEvent] when stripped by an entity (defaults to `true`).
 */
open class Strippable(
    private val strippedBlock: RegistryEntry.Paper<BlockType>,
    private val stripSound: Key = Key.key("minecraft", "item.axe.strip"),
    private val canStrip: (ItemStack) -> Boolean = ::isAxe,
    private val preserveProperties: Boolean = true,
    private val damageTool: Int = 1,
    private val fireChangeEvent: Boolean = true
) : BlockBehavior {
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (!canStrip(heldItem))
            return InteractionResult.Pass
        
        val currentNms = state.nmsBlockState
        var targetNms = strippedBlock.get().nmsBlock.defaultBlockState()
        if (preserveProperties) {
            for (prop in currentNms.properties) {
                if (targetNms.hasProperty(prop)) {
                    targetNms = copyProperty(currentNms, targetNms, prop)
                }
            }
        }
        val targetData = targetNms.bukkitBlockData
        
        val sourceEntity = ctx[BlockInteract.SOURCE_ENTITY]
        if (fireChangeEvent && sourceEntity != null) {
            val event = EntityChangeBlockEvent(sourceEntity, block, targetData)
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled)
                return InteractionResult.Pass
        }
        
        block.setBlockData(targetData, true)
        
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.5, 0.5)
        block.world.playSound(loc, stripSound.asString(), SoundCategory.BLOCKS, 1.0f, 0.95f + Random.nextFloat() * 0.1f)
        block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        val action = if (damageTool > 0) ItemAction.Damage(damageTool) else null
        return InteractionResult.Success(swing = true, action = action)
    }
    
    @Suppress("UNCHECKED_CAST")
    private fun copyProperty(
        source: net.minecraft.world.level.block.state.BlockState,
        target: net.minecraft.world.level.block.state.BlockState,
        property: Property<*>
    ): net.minecraft.world.level.block.state.BlockState {
        val typed = property as Property<Comparable<Any>>
        return target.setValue(typed, source.getValue(typed))
    }
    
    companion object {
        
        /**
         * Returns `true` if [itemStack] is a vanilla or custom axe capable of stripping blocks:
         * - Tagged with `minecraft:axes`
         * - Has the `minecraft:axe` `DataComponents.BLOCK_TRANSFORMER` component or Nova's [Stripping] behavior
         * - Has a `DataComponents.TOOL` rule targeting `#minecraft:mineable/axe` (not denying drops)
         */
        fun isAxe(itemStack: ItemStack): Boolean {
            if (itemStack.isEmpty)
                return false
            val nmsStack = itemStack.unwrap()
            if (nmsStack.`is`(ItemTags.AXES))
                return true
            if (nmsStack.get(DataComponents.BLOCK_TRANSFORMER)?.`is`(BlockTransformers.AXE) == true)
                return true
            if (itemStack.novaItem?.behaviors?.any { it is Stripping } == true)
                return true
            val tool = nmsStack.get(DataComponents.TOOL)
            if (tool != null && tool.rules().any { rule ->
                    rule.correctForDrops().orElse(true) &&
                        rule.blocks().unwrapKey().map { it == BlockTags.MINEABLE_WITH_AXE }.orElse(false)
                }) {
                return true
            }
            return false
        }
        
    }
    
}
