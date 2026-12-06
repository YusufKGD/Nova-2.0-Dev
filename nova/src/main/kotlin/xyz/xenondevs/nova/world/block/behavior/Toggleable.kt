/*
 * Implemented for Nova 2.0 following vanilla CopperBulb / ToggleableLamp semantics: right-click
 * and/or redstone-pulse toggling of the LIT property with configurable sounds and optional item
 * requirement.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.BlockStateProperty
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.LIT
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.POWERED

/**
 * Toggles a block's [LIT] state by right-clicking (e.g., table lamps, lanterns, candelabrums)
 * and/or on a redstone rising edge (like vanilla Copper Bulbs when [toggleWithRedstone] is `true`).
 *
 * Pair with `NovaBlockBuilder.lightEmission { if (getPropertyValueOrNull(LIT) == true) 15 else 0 }`
 * so lighting automatically tracks the toggled state!
 *
 * @param canToggleWithHand Whether bare-hand or general right-clicking toggles [LIT] (defaults to `true`).
 * @param toggleWithRedstone Whether a rising redstone signal toggles [LIT] (adds [POWERED] property).
 * @param toggleOnSound Optional sound played when turning on.
 * @param toggleOffSound Optional sound played when turning off.
 * @param requiredItemPredicate Optional predicate for an item required in hand to toggle (e.g., Flint & Steel).
 */
open class Toggleable(
    private val canToggleWithHand: Boolean = true,
    private val toggleWithRedstone: Boolean = false,
    private val toggleOnSound: Key? = Key.key("minecraft", "block.copper_bulb.turn_on"),
    private val toggleOffSound: Key? = Key.key("minecraft", "block.copper_bulb.turn_off"),
    private val requiredItemPredicate: ((ItemStack) -> Boolean)? = null
) : BlockBehavior {
    
    override val stateProperties: Set<BlockStateProperty<*>>
        get() = buildSet {
            add(LIT)
            if (toggleWithRedstone) add(POWERED)
        }
    
    override fun useItemOn(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val pred = requiredItemPredicate ?: return InteractionResult.Pass
        val held = ctx[BlockInteract.HELD_ITEM_STACK]
        if (!pred(held))
            return InteractionResult.Pass
        return toggle(block, state, ctx[BlockInteract.SOURCE_PLAYER])
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        if (!canToggleWithHand || requiredItemPredicate != null)
            return InteractionResult.Pass
        val player = ctx[BlockInteract.SOURCE_PLAYER]
        if (player != null && player.isSneaking)
            return InteractionResult.Pass
        return toggle(block, state, player)
    }
    
    override fun handleNeighborChanged(block: Block, state: NovaBlockState) {
        if (!toggleWithRedstone)
            return
        val hasSignal = block.isBlockIndirectlyPowered
        val wasPowered = state[POWERED] == true
        if (hasSignal == wasPowered)
            return
        val nowLit = if (hasSignal && !wasPowered) state[LIT] != true else state[LIT] == true
        val updated = state.clone().apply {
            this[POWERED] = hasSignal
            this[LIT] = nowLit
        }
        block.setBlockData(updated, true)
        if (hasSignal && !wasPowered) {
            emitToggleSound(block, nowLit, null)
        }
    }
    
    private fun toggle(block: Block, state: NovaBlockState, source: org.bukkit.entity.Entity?): InteractionResult {
        val nowLit = state[LIT] != true
        val updated = state.clone().apply { this[LIT] = nowLit }
        block.setBlockData(updated, true)
        emitToggleSound(block, nowLit, source)
        return InteractionResult.Success(swing = true)
    }
    
    private fun emitToggleSound(block: Block, lit: Boolean, source: org.bukkit.entity.Entity?) {
        val sound = if (lit) toggleOnSound else toggleOffSound
        if (sound != null) {
            block.world.playSound(
                block.location.add(0.5, 0.5, 0.5),
                sound.asString(),
                SoundCategory.BLOCKS,
                1.0f,
                if (lit) 1.0f else 0.9f
            )
        }
        block.world.sendGameEvent(source, GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
    }
    
    companion object : Toggleable()
    
}
