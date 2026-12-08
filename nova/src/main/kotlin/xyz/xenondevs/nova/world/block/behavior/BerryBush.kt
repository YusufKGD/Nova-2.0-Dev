/*
 * Implemented for Nova 2.0 following vanilla SweetBerryBushBlock semantics: multi-stage bush crop
 * that slows/damages moving entities inside and allows repeated right-click berry harvesting.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.world.phys.Vec3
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
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.serverLevel
import kotlin.math.abs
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
import xyz.xenondevs.nova.world.item.behavior.Fertilizing
import xyz.xenondevs.nova.world.item.novaItem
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
        val nmsEntity = entity.nmsEntity
        if (slowMultiplier in 0.0..<1.0) {
            nmsEntity.makeStuckInBlock(state.nmsBlockState, Vec3(slowMultiplier, 0.75, slowMultiplier))
        }
        val age = state[ageProperty] ?: 0
        if (damageAmount > 0.0 && age >= damageMinAge) {
            // Match vanilla SweetBerryBushBlock.entityInside: use getKnownMovement() for client-authoritative
            // entities (players) and oldPosition - position for server-controlled mobs, dealing sweetBerryBush damage
            val movement = if (nmsEntity.isClientAuthoritative) {
                nmsEntity.knownMovement
            } else {
                nmsEntity.oldPosition().subtract(nmsEntity.position())
            }
            if (movement.horizontalDistanceSqr() > 0.0) {
                val dx = abs(movement.x)
                val dz = abs(movement.z)
                if (dx >= 0.003 || dz >= 0.003) {
                    val serverLevel = block.world.serverLevel
                    val source = serverLevel.damageSources().sweetBerryBush().eventBlockDamager(serverLevel, block.nmsPos)
                    nmsEntity.hurtServer(serverLevel, source, damageAmount.toFloat())
                }
            }
        }
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val heldItem = ctx[BlockInteract.HELD_ITEM_STACK]
        if (heldItem.novaItem?.getBehaviorOrNull(Fertilizing::class.java)?.overrideVanilla == true)
            return InteractionResult.Pass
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
         * defaulting to `minecraft:sweet_berry_bush` (`age = 0..3`) so the client receives the
         * exact vanilla sweet berry bush hitbox and smooth movement slowdown prediction.
         */
        fun collider(
            ageProperty: () -> IntProperty = { AGE_3 },
            baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.SWEET_BERRY_BUSH
        ): BlockSelectorScope.() -> BlockData = Crop.collider(ageProperty, baseBlock)
        
    }
    
}
