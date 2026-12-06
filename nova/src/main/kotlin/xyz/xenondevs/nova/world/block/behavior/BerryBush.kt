/*
 * Implemented for Nova 2.0 following vanilla SweetBerryBushBlock semantics: multi-stage bush crop
 * that slows/damages moving entities inside and allows repeated right-click berry harvesting.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import org.bukkit.GameEvent
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_3
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import kotlin.random.Random

/**
 * Implements vanilla Sweet Berry Bush / thorny or magma berry bush behavior:
 * - Grows through stages (`0..3` by default) on dirt/grass/farmland (does not require farmland)
 * - Slows living entities moving through the bush and deals [damageAmount] when `age >= damageMinAge`
 *   (exempting [exemptEntityTypes] such as foxes and bees)
 * - Right-clicking when `age >= harvestMinAge` drops [harvestDrops] and resets age to [replantAge]
 */
open class BerryBush(
    agePropertyProvider: () -> IntProperty = { AGE_3 },
    minLightLevel: Int = 9,
    growthSpeedMultiplier: Double = 1.0,
    bonemealGrowthRange: IntRange = 1..1,
    requireFarmland: Boolean = false,
    private val harvestMinAge: Int = 2,
    private val replantAge: Int = 1,
    private val slowMultiplier: Double = 0.8,
    private val damageAmount: Double = 1.0,
    private val damageMinAge: Int = 1,
    private val exemptEntityTypes: Set<EntityType> = setOf(EntityType.FOX, EntityType.BEE),
    private val harvestSound: Key = Key.key("minecraft", "block.sweet_berry_bush.pick_berries"),
    fireGrowEvent: Boolean = true,
    private val harvestDrops: (block: Block, state: NovaBlockState) -> List<ItemStack>
) : Crop(
    agePropertyProvider = agePropertyProvider,
    minLightLevel = minLightLevel,
    growthSpeedMultiplier = growthSpeedMultiplier,
    bonemealGrowthRange = bonemealGrowthRange,
    requireFarmland = requireFarmland,
    replantAge = replantAge,
    fireGrowEvent = fireGrowEvent,
    harvestOnRightClick = null
) {
    
    override fun handleEntityInside(block: Block, state: NovaBlockState, entity: Entity) {
        if (entity !is LivingEntity || entity.type in exemptEntityTypes)
            return
        if (slowMultiplier in 0.0..<1.0) {
            val vel = entity.velocity
            entity.velocity = Vector(vel.x * slowMultiplier, vel.y * slowMultiplier, vel.z * slowMultiplier)
        }
        val age = state[ageProperty] ?: 0
        if (damageAmount > 0.0 && age >= damageMinAge && entity.velocity.lengthSquared() > 0.0001) {
            entity.damage(damageAmount)
        }
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val currentAge = state[ageProperty] ?: return InteractionResult.Pass
        if (currentAge < harvestMinAge)
            return InteractionResult.Pass
        
        val drops = harvestDrops(block, state)
        if (drops.isEmpty())
            return InteractionResult.Pass
        
        val resetState = state.clone().apply { this[ageProperty] = replantAge.coerceIn(0, maxAge) }
        block.setBlockData(resetState, true)
        val dropLoc = block.location.add(0.5, 0.5, 0.5)
        drops.forEach { block.world.dropItemNaturally(dropLoc, it) }
        block.world.playSound(dropLoc, harvestSound.asString(), SoundCategory.BLOCKS, 1.0f, 0.8f + Random.nextFloat() * 0.4f)
        block.world.sendGameEvent(ctx[BlockInteract.SOURCE_PLAYER], GameEvent.BLOCK_CHANGE, Vector(block.x, block.y, block.z))
        return InteractionResult.Success(swing = true)
    }
    
    companion object {
        
        /**
         * Creates a per-state `categorySelector` assigning young berry bush stages to
         * [BackingStateCategory.TRIPWIRE_ATTACHED] and grown stages to
         * [BackingStateCategory.TRIPWIRE_UNATTACHED].
         */
        fun backingCategories(
            ageProperty: () -> IntProperty = { AGE_3 },
            attachedMaxAge: Int? = 0
        ): BlockSelectorScope.() -> List<BackingStateCategory> =
            Crop.backingCategories(ageProperty, attachedMaxAge)
        
        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked`
         * (defaulting to shared [BlockTypeEntries.TORCHFLOWER_CROP]).
         */
        fun collider(
            ageProperty: () -> IntProperty = { AGE_3 },
            baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.TORCHFLOWER_CROP
        ): BlockSelectorScope.() -> BlockData = Crop.collider(ageProperty, baseBlock)
        
    }
    
}
