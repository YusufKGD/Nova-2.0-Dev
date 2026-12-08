/*
 * Implemented for Nova 2.0 following vanilla SweetBerryBushBlock semantics: multi-stage bush crop
 * that slows/damages moving entities inside and allows repeated right-click berry harvesting.
 */
package xyz.xenondevs.nova.world.block.behavior

import net.kyori.adventure.key.Key
import net.minecraft.world.phys.Vec3
import org.bukkit.Bukkit
import org.bukkit.GameEvent
import org.bukkit.GameMode
import org.bukkit.NamespacedKey
import org.bukkit.SoundCategory
import org.bukkit.attribute.Attribute
import org.bukkit.attribute.AttributeModifier
import org.bukkit.block.Block
import org.bukkit.block.BlockType
import org.bukkit.block.data.BlockData
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlotGroup
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.initialize.DisableFun
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BackingStateCategory
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTaskTimer
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.AGE_3
import xyz.xenondevs.nova.world.block.state.property.IntProperty
import xyz.xenondevs.nova.world.item.behavior.Fertilizing
import xyz.xenondevs.nova.world.item.novaItem
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.max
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
            // Resets fall distance and slows server-controlled mobs identically to vanilla SweetBerryBushBlock.
            nmsEntity.makeStuckInBlock(state.nmsBlockState, Vec3(slowMultiplier, 0.75, slowMultiplier))
            // Because state-backed bushes use tripwire/sugar_cane client-side, apply a transient
            // MOVEMENT_SPEED attribute modifier so players also feel smooth client-predicted slowdown.
            if (entity is Player) {
                BerryBushSlowdownManager.applySlowdown(entity, slowMultiplier)
            }
        }
        val age = state[ageProperty] ?: 0
        if (damageAmount > 0.0 && age >= damageMinAge) {
            // Match vanilla SweetBerryBushBlock.entityInside: use known movement (plus server-tracked
            // tick-to-tick player XZ delta so non-berry-backed blocks reliably detect player movement)
            // and deal sweetBerryBush damage once horizontal displacement reaches >= 0.003 blocks/tick.
            val [dx, dz] = if (entity is Player) {
                val known = nmsEntity.knownMovement
                val [trackedDx, trackedDz] = BerryBushSlowdownManager.updateAndGetDeltaXZ(entity)
                max(abs(known.x), trackedDx) to max(abs(known.z), trackedDz)
            } else {
                val movement = if (nmsEntity.isClientAuthoritative) {
                    nmsEntity.knownMovement
                } else {
                    nmsEntity.oldPosition().subtract(nmsEntity.position())
                }
                abs(movement.x) to abs(movement.z)
            }
            if (dx >= HURT_SPEED_THRESHOLD || dz >= HURT_SPEED_THRESHOLD) {
                val serverLevel = block.world.serverLevel
                val source = serverLevel.damageSources().sweetBerryBush().eventBlockDamager(serverLevel, block.nmsPos)
                nmsEntity.hurtServer(serverLevel, source, damageAmount.toFloat())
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
        
        internal const val HURT_SPEED_THRESHOLD = 0.003
        
        /**
         * Computes the `Attribute.MOVEMENT_SPEED` `MULTIPLY_SCALAR_1` modifier amount that reproduces
         * vanilla `SweetBerryBushBlock`'s `makeStuckInBlock` walking slowdown for players when backed
         * by non-sweet-berry-bush states (`tripwire` / `sugar_cane`).
         */
        internal fun computePlayerSpeedModifierAmount(slowMultiplier: Double): Double {
            if (slowMultiplier !in 0.0..<1.0)
                return 0.0
            val effectiveRatio = (slowMultiplier * slowMultiplier * 0.7).coerceIn(0.1, 0.99)
            return -(1.0 - effectiveRatio)
        }
        
        /**
         * Resolves progressive [BackingStateCategory] priority for a berry bush at [age]:
         * - Young stage (`age <= attachedMaxAge`) -> [BackingStateCategory.TRIPWIRE_ATTACHED] (short tripwire)
         * - Middle stages -> [BackingStateCategory.TRIPWIRE_UNATTACHED] (tall 8px tripwire)
         * - Mature stage (`age >= sugarCaneMinAge`) -> [BackingStateCategory.SUGAR_CANE] (`sugar_cane[age=1..15]` tall hitbox)
         */
        internal fun resolveBackingCategories(
            age: Int,
            maxAge: Int,
            attachedMaxAge: Int = 0,
            sugarCaneMinAge: Int = maxAge
        ): List<BackingStateCategory> = when {
            age <= attachedMaxAge -> listOf(
                BackingStateCategory.TRIPWIRE_ATTACHED,
                BackingStateCategory.TRIPWIRE_UNATTACHED,
                BackingStateCategory.SUGAR_CANE
            )
            
            age >= sugarCaneMinAge -> listOf(
                BackingStateCategory.SUGAR_CANE,
                BackingStateCategory.TRIPWIRE_UNATTACHED,
                BackingStateCategory.TRIPWIRE_ATTACHED
            )
            
            else -> listOf(
                BackingStateCategory.TRIPWIRE_UNATTACHED,
                BackingStateCategory.SUGAR_CANE,
                BackingStateCategory.TRIPWIRE_ATTACHED
            )
        }
        
        /**
         * Creates a per-state `categorySelector` assigning young berry bush stages to
         * [BackingStateCategory.TRIPWIRE_ATTACHED], growing stages to
         * [BackingStateCategory.TRIPWIRE_UNATTACHED], and the mature stage to
         * [BackingStateCategory.SUGAR_CANE] (`sugar_cane[age=1..15]`) without touching vanilla
         * `sweet_berry_bush`.
         */
        fun backingCategories(
            ageProperty: () -> IntProperty = { AGE_3 },
            attachedMaxAge: Int? = 0,
            sugarCaneMinAge: Int? = null
        ): BlockSelectorScope.() -> List<BackingStateCategory> = {
            val prop = ageProperty()
            val age = getPropertyValueOrNull(prop) ?: 0
            val maxPropAge = prop.values.max().coerceAtLeast(1)
            resolveBackingCategories(
                age = age,
                maxAge = maxPropAge,
                attachedMaxAge = attachedMaxAge ?: 0,
                sugarCaneMinAge = sugarCaneMinAge ?: maxPropAge
            )
        }
        
        /**
         * Creates a bootstrap-safe `stateSelector` for `NovaBlockBuilder.entityBacked`
         * defaulting to `minecraft:torchflower_crop` so vanilla `sweet_berry_bush` is never stolen.
         * Prefer `stateBacked(categorySelector = BerryBush.backingCategories(...))` for zero-entity
         * progressive hitboxes.
         */
        fun collider(
            ageProperty: () -> IntProperty = { AGE_3 },
            baseBlock: RegistryEntry.Paper<BlockType> = BlockTypeEntries.TORCHFLOWER_CROP
        ): BlockSelectorScope.() -> BlockData = Crop.collider(ageProperty, baseBlock)
        
    }
    
}

internal object BerryBushSlowdownManager : Listener {
    
    private val SLOW_MODIFIER_KEY = NamespacedKey("nova", "berry_bush_slow")
    
    private data class TrackedPlayer(
        var lastInsideTick: Int,
        var lastModifierAmount: Double,
        var lastPosTick: Int,
        var lastX: Double,
        var lastZ: Double
    )
    
    private val tracked = ConcurrentHashMap<UUID, TrackedPlayer>()
    
    @InternalInit(stage = InternalInitStage.POST_WORLD)
    private fun init() {
        registerEvents()
        runTaskTimer(1L, 1L) {
            if (tracked.isEmpty())
                return@runTaskTimer
            val currentTick = Bukkit.getCurrentTick()
            val iter = tracked.entries.iterator()
            while (iter.hasNext()) {
                val [uid, state] = iter.next()
                if (currentTick - state.lastInsideTick > 1) {
                    iter.remove()
                    Bukkit.getPlayer(uid)?.let(::removeModifier)
                }
            }
        }
    }
    
    @DisableFun
    private fun disable() {
        for (uid in tracked.keys.toList()) {
            Bukkit.getPlayer(uid)?.let(::removeModifier)
        }
        tracked.clear()
    }
    
    fun applySlowdown(player: Player, slowMultiplier: Double) {
        if (player.gameMode == GameMode.SPECTATOR || player.isFlying) {
            removePlayer(player)
            return
        }
        val currentTick = Bukkit.getCurrentTick()
        val amount = BerryBush.computePlayerSpeedModifierAmount(slowMultiplier)
        val loc = player.location
        val state = tracked.compute(player.uniqueId) { _, existing ->
            if (existing == null) {
                TrackedPlayer(currentTick, Double.NaN, currentTick, loc.x, loc.z)
            } else {
                existing.lastInsideTick = currentTick
                existing
            }
        } ?: return
        
        if (abs(state.lastModifierAmount - amount) > 1e-6) {
            state.lastModifierAmount = amount
            val attr = player.getAttribute(Attribute.MOVEMENT_SPEED) ?: return
            attr.getModifier(SLOW_MODIFIER_KEY)?.let(attr::removeModifier)
            if (amount != 0.0) {
                attr.addTransientModifier(
                    AttributeModifier(
                        SLOW_MODIFIER_KEY,
                        amount,
                        AttributeModifier.Operation.MULTIPLY_SCALAR_1,
                        EquipmentSlotGroup.ANY
                    )
                )
            }
        }
    }
    
    fun updateAndGetDeltaXZ(player: Player): Pair<Double, Double> {
        val currentTick = Bukkit.getCurrentTick()
        val loc = player.location
        val existing = tracked[player.uniqueId]
        if (existing == null) {
            tracked[player.uniqueId] = TrackedPlayer(currentTick, Double.NaN, currentTick, loc.x, loc.z)
            return 0.0 to 0.0
        }
        existing.lastInsideTick = currentTick
        val dx = abs(loc.x - existing.lastX)
        val dz = abs(loc.z - existing.lastZ)
        if (currentTick != existing.lastPosTick) {
            existing.lastPosTick = currentTick
            existing.lastX = loc.x
            existing.lastZ = loc.z
        }
        // Ignore teleports / large position jumps
        if (dx > 4.0 || dz > 4.0)
            return 0.0 to 0.0
        return dx to dz
    }
    
    private fun removePlayer(player: Player) {
        tracked.remove(player.uniqueId)
        removeModifier(player)
    }
    
    private fun removeModifier(player: Player) {
        val attr = player.getAttribute(Attribute.MOVEMENT_SPEED) ?: return
        attr.getModifier(SLOW_MODIFIER_KEY)?.let(attr::removeModifier)
    }
    
    @EventHandler
    private fun handleQuit(event: PlayerQuitEvent) = removePlayer(event.player)
    
    @EventHandler
    private fun handleDeath(event: PlayerDeathEvent) = removePlayer(event.entity)
    
    @EventHandler
    private fun handleWorldChange(event: PlayerChangedWorldEvent) = removePlayer(event.player)
    
    @EventHandler
    private fun handleGameModeChange(event: PlayerGameModeChangeEvent) {
        if (event.newGameMode == GameMode.SPECTATOR) {
            removePlayer(event.player)
        }
    }
    
}
