/*
 * Implemented for Nova 2.0 following vanilla DropExperienceBlock semantics: awards configurable
 * experience orbs when broken without Silk Touch (ideal for custom ores and spawner-like blocks).
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.block.Block
import org.bukkit.enchantments.Enchantment
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.world.block.NovaBlockState
import kotlin.random.Random

/**
 * Drops a random amount of experience in [expRange] when this block is broken (matching vanilla
 * ore blocks).
 *
 * By default, drops `0` experience when mined with a Silk Touch tool ([dropWithSilkTouch] = `false`).
 */
open class ExperienceDrops(
    private val expRange: IntRange,
    private val dropWithSilkTouch: Boolean = false
) : BlockBehavior {
    
    constructor(minExp: Int, maxExp: Int, dropWithSilkTouch: Boolean = false) : this(minExp..maxExp, dropWithSilkTouch)
    
    init {
        require(!expRange.isEmpty() && expRange.first >= 0) {
            "ExperienceDrops expRange must be non-empty and non-negative (got $expRange)"
        }
    }
    
    override fun getExp(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>): Int {
        if (!dropWithSilkTouch) {
            val held = ctx[BlockBreak.HELD_ITEM_STACK]
            if (!held.isEmpty && held.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0)
                return 0
        }
        return rollExp(expRange, Random.Default)
    }
    
    companion object {
        
        internal fun rollExp(range: IntRange, random: Random): Int =
            if (range.first == range.last) range.first else random.nextInt(range.first, range.last + 1)
        
    }
    
}
