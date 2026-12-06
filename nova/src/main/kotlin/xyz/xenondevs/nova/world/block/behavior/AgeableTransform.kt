/*
 * Implemented for Nova 2.0 following vanilla WeatheringCopper / ChangeOverTimeBlock semantics:
 * random-tick transformation into a next-stage block with property preservation, BlockFormEvent,
 * and optional waxing / axe-scraping support.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.minecraft.world.level.block.state.properties.Property
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.Particle
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockType
import org.bukkit.event.block.BlockFormEvent
import org.bukkit.inventory.ItemType
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.util.bukkitBlockData
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.item.ItemAction
import kotlin.random.Random

/**
 * Transforms a block into [nextBlock] over time on random ticks (e.g., copper oxidation, drying
 * mud/bricks, fermenting barrels), preserving shared block-state properties and firing
 * [BlockFormEvent].
 *
 * Optionally supports waxing with honeycomb into [waxedBlock] and scraping back to [previousBlock]
 * with any axe (`Strippable.isAxe`).
 */
open class AgeableTransform(
    private val nextBlock: RegistryEntry.Paper<BlockType>,
    private val changeChance: Double = 0.057,
    private val preserveProperties: Boolean = true,
    private val excludedProperties: Set<String> = emptySet(),
    private val waxedBlock: RegistryEntry.Paper<BlockType>? = null,
    private val previousBlock: RegistryEntry.Paper<BlockType>? = null,
    private val fireFormEvent: Boolean = true
) : BlockBehavior {
    
    override fun ticksRandomly(state: NovaBlockState): Boolean = true
    
    override fun handleRandomTick(block: Block, state: NovaBlockState) {
        if (Random.nextDouble() >= changeChance)
            return
        val targetData = buildTargetData(state, nextBlock.get())
        if (fireFormEvent) {
            val event = BlockFormEvent(block, block.state.apply { blockData = targetData })
            Bukkit.getPluginManager().callEvent(event)
            if (event.isCancelled) return
            block.setBlockData(event.newState.blockData, true)
        } else {
            block.setBlockData(targetData, true)
        }
    }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        val loc = block.location.add(0.5, 0.5, 0.5)
        
        if (waxedBlock != null && heldItem.type.asItemType() == ItemType.HONEYCOMB) {
            block.setBlockData(buildTargetData(state, waxedBlock.get()), true)
            block.world.spawnParticle(Particle.WAX_ON, loc, 10, 0.4, 0.4, 0.4, 0.0)
            block.world.playSound(loc, "minecraft:item.honeycomb.wax_on", SoundCategory.BLOCKS, 1.0f, 1.0f)
            block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
            return InteractionResult.Success(swing = true, action = ItemAction.Consume(1))
        }
        
        if (previousBlock != null && Strippable.isAxe(heldItem)) {
            block.setBlockData(buildTargetData(state, previousBlock.get()), true)
            block.world.spawnParticle(Particle.SCRAPE, loc, 10, 0.4, 0.4, 0.4, 0.0)
            block.world.playSound(loc, "minecraft:item.axe.scrape", SoundCategory.BLOCKS, 1.0f, 1.0f)
            block.world.sendGameEvent(player, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
            return InteractionResult.Success(swing = true, action = ItemAction.Damage(1))
        }
        
        return InteractionResult.Pass
    }
    
    private fun buildTargetData(source: NovaBlockState, targetType: BlockType): org.bukkit.block.data.BlockData {
        val sourceNms = source.nmsBlockState
        var targetNms = targetType.nmsBlock.defaultBlockState()
        if (preserveProperties) {
            for (prop in sourceNms.properties) {
                if (prop.name !in excludedProperties && targetNms.hasProperty(prop)) {
                    targetNms = copyProperty(sourceNms, targetNms, prop)
                }
            }
        }
        return targetNms.bukkitBlockData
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
    
}
