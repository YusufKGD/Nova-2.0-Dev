package xyz.xenondevs.nova.world.item.behavior

import net.minecraft.server.level.ServerLevel
import net.minecraft.world.item.Items
import net.minecraft.world.item.TridentItem
import net.minecraft.world.item.enchantment.EnchantmentHelper
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.persistence.PersistentDataType
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.nmsEntity
import xyz.xenondevs.nova.util.novaKey
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.entity.projectile.ProjectileDisplay
import xyz.xenondevs.nova.world.entity.projectile.ProjectileMeta
import xyz.xenondevs.nova.world.entity.projectile.ProjectileMetaBuilder
import xyz.xenondevs.nova.world.entity.projectile.projectileMeta
import xyz.xenondevs.nova.world.item.ItemAction

/**
 * Defines how [Trident] items charge, throw, and perform Riptide spin attacks.
 */
interface TridentLogic {
    
    /**
     * Whether [entity] can currently begin charging [trident].
     */
    fun canCharge(entity: LivingEntity, trident: ItemStack): Boolean
    
    /**
     * Called every tick while [entity] is charging [trident], with [tick] counting up from `0`.
     */
    fun handleChargeTick(entity: LivingEntity, trident: ItemStack, tick: Int) = Unit
    
    /**
     * Called when [entity] releases [trident] from [hand] after charging for [chargeTime] ticks.
     *
     * Returns the resulting [ItemStack] to place back in [hand] (e.g., an empty stack when thrown
     * in survival, or the damaged stack after a Riptide dash), or `null` if no action was taken.
     */
    fun release(entity: LivingEntity, hand: EquipmentSlot, trident: ItemStack, chargeTime: Int): ItemStack?
    
    /**
     * Default vanilla-faithful trident logic supporting charging, throwing a native `ThrownTrident`
     * with item-identity preservation, Loyalty, Channeling, Impaling, Riptide spin attacks,
     * durability protection on the last durability point, and creative-mode pickup rules.
     */
    object Vanilla : TridentLogic {
        
        private val tridentItem: TridentItem by lazy { Items.TRIDENT as TridentItem }
        
        override fun canCharge(entity: LivingEntity, trident: ItemStack): Boolean {
            val nmsStack = trident.unwrap()
            if (nmsStack.nextDamageWillBreak())
                return false
            
            val nmsEntity = entity.nmsEntity
            val spinAttack = EnchantmentHelper.getTridentSpinAttackStrength(nmsStack, nmsEntity)
            if (spinAttack > 0f && !nmsEntity.isInWaterOrRain)
                return false
            
            return true
        }
        
        override fun release(entity: LivingEntity, hand: EquipmentSlot, trident: ItemStack, chargeTime: Int): ItemStack? {
            if (chargeTime < TridentItem.THROW_THRESHOLD_TIME)
                return null
            
            val nmsEntity = entity.nmsEntity
            val level = nmsEntity.level() as? ServerLevel ?: return null
            val nmsStack = trident.unwrap().copy()
            val remainingTime = USE_DURATION - chargeTime
            
            val released = tridentItem.releaseUsing(nmsStack, level, nmsEntity, remainingTime)
            if (!released)
                return null
            
            return nmsStack.asBukkitCopy()
        }
        
    }
    
}

private val CAN_USE_TRIDENT_KEY = novaKey("can_use_trident")
private const val USE_DURATION: Int = 72000

/**
 * Makes a custom Nova item behave like a native Minecraft trident with full support for:
 *
 * - Charging pose and animation (client-side `ItemType.TRIDENT` prediction)
 * - Native `ThrownTrident` projectile physics, collision, damage, and persistence
 * - Custom projectile appearance via Nova's projectile engine ([ProjectileMeta] / [ProjectileDisplay])
 * - Loyalty return behavior and return callbacks
 * - Channeling lightning effects during thunderstorms
 * - Impaling damage bonus
 * - Riptide spin-attack movement in water or rain
 * - Durability, pickup, owner tracking, item-identity preservation, and enchanting tags
 *
 * Example item model definition using `tridentModel(...)`:
 * ```kotlin
 * modelDefinition {
 *     model = tridentModel(
 *         inventoryModel = { getModel("example:item/custom_trident") },
 *         inHandModel = { getModel("example:item/custom_trident_in_hand") },
 *         throwingModel = { getModel("example:item/custom_trident_throwing") }
 *     )
 * }
 * ```
 */
open class Trident(
    val logic: TridentLogic = TridentLogic.Vanilla,
    val projectileMeta: ProjectileMeta = ProjectileMeta(display = ProjectileDisplay.trident())
) : ProjectileProvider {
    
    constructor(
        logic: TridentLogic = TridentLogic.Vanilla,
        configureProjectile: ProjectileMetaBuilder.() -> Unit
    ) : this(
        logic = logic,
        projectileMeta = projectileMeta {
            display = ProjectileDisplay.trident()
            configureProjectile()
        }
    )
    
    override val tags = provider {
        setOf(
            ItemTypeTags.ENCHANTABLE_TRIDENT,
            ItemTypeTags.ENCHANTABLE_DURABILITY
        )
    }
    
    override fun getProjectileMeta(itemStack: ItemStack): ProjectileMeta = projectileMeta
    
    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val entity = ctx[ItemUse.SOURCE_LIVING_ENTITY] ?: return InteractionResult.Pass
        val hand = ctx[ItemUse.HELD_HAND] ?: return InteractionResult.Pass
        if (!logic.canCharge(entity, itemStack.clone()))
            return InteractionResult.Fail
        
        entity.startUsingItem(hand)
        return InteractionResult.Success(swing = false, action = ItemAction.None)
    }
    
    override fun modifyUseDuration(entity: LivingEntity, itemStack: ItemStack, duration: Int): Int {
        if (logic.canCharge(entity, itemStack.clone()))
            return USE_DURATION
        return 0
    }
    
    override fun handleUseTick(entity: LivingEntity, itemStack: ItemStack, hand: EquipmentSlot, remainingUseTicks: Int): ItemAction? {
        val tick = USE_DURATION - remainingUseTicks
        logic.handleChargeTick(entity, itemStack.clone(), tick)
        return null
    }
    
    override fun handleUseStopped(entity: LivingEntity, itemStack: ItemStack, hand: EquipmentSlot, remainingUseTicks: Int): ItemAction? {
        val chargeTime = USE_DURATION - remainingUseTicks
        val result = logic.release(entity, hand, itemStack.clone(), chargeTime)
            ?: return null
        return ItemAction.ConvertStack(result)
    }
    
    //<editor-fold desc="disabling client-side prediction if necessary">
    override fun handleEquipmentTick(player: Player, itemStack: ItemStack, slot: EquipmentSlot) {
        if (logic == TridentLogic.Vanilla || !slot.isHand)
            return
        
        val currentCanUse = itemStack.persistentDataContainer.has(CAN_USE_TRIDENT_KEY)
        val canUse = logic.canCharge(player, itemStack.clone())
        
        if (currentCanUse && !canUse) {
            itemStack.editPersistentDataContainer { pdc -> pdc.remove(CAN_USE_TRIDENT_KEY) }
            player.inventory.setItem(slot, itemStack)
        } else if (!currentCanUse && canUse) {
            itemStack.editPersistentDataContainer { pdc -> pdc.set(CAN_USE_TRIDENT_KEY, PersistentDataType.BOOLEAN, true) }
            player.inventory.setItem(slot, itemStack)
        }
    }
    
    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType {
        if (logic == TridentLogic.Vanilla || server.persistentDataContainer.has(CAN_USE_TRIDENT_KEY))
            return ItemType.TRIDENT
        return client
    }
    //</editor-fold>
    
    override fun toString(itemStack: ItemStack): String =
        "Trident(logic=${logic::class.simpleName})"
    
}
