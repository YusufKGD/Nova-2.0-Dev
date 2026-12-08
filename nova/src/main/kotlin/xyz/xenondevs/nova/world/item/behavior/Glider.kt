@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityToggleGlideEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage.PRE_WORLD
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTaskTimer
import xyz.xenondevs.nova.world.item.DataComponentMap
import xyz.xenondevs.nova.world.item.buildDataComponentMapProvider
import xyz.xenondevs.nova.world.item.novaItem

/**
 * Defines custom lifecycle callbacks for a glider / custom elytra item created with [Glider(logic)].
 */
interface GliderLogic {
    
    /**
     * Whether [player] is currently allowed to start gliding with [elytra].
     */
    fun canGlide(player: Player, elytra: ItemStack): Boolean = true
    
    /**
     * Called when [player] starts gliding while wearing [elytra].
     */
    fun onGlideStart(player: Player, elytra: ItemStack) = Unit
    
    /**
     * Called when [player] stops gliding while wearing [elytra].
     */
    fun onGlideStop(player: Player, elytra: ItemStack) = Unit
    
    /**
     * Called once per second (every 20 ticks) while [player] is actively gliding with [elytra] equipped.
     */
    fun onGlideTick(player: Player, elytra: ItemStack, slot: EquipmentSlot, glideSeconds: Int) = Unit
    
    object Vanilla : GliderLogic
    
}

/**
 * Allows elytra-like gliding if equipped (pair with [Equippable] on [EquipmentSlot.CHEST] and [Damageable]).
 */
object Glider : ItemBehavior {
    
    override val baseDataComponents: Provider<DataComponentMap> = buildDataComponentMapProvider {
        set(DataComponentTypes.GLIDER)
    }
    
    override val tags = provider(
        setOf(
            ItemTypeTags.ENCHANTABLE_EQUIPPABLE,
            ItemTypeTags.ENCHANTABLE_DURABILITY
        )
    )
    
    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType =
        ItemType.ELYTRA
    
}

/**
 * Creates a [GliderBehavior] with custom [GliderLogic] lifecycle callbacks (start, stop, and per-second glide tick).
 */
fun Glider(logic: GliderLogic): ItemBehavior = GliderBehavior(logic)

/**
 * Glider [ItemBehavior] supporting custom [GliderLogic] callbacks while staying fully compatible with
 * vanilla `DataComponents.GLIDER`, Unbreaking, and Mending.
 */
class GliderBehavior(
    internal val logic: GliderLogic = GliderLogic.Vanilla
) : ItemBehavior {
    
    override val baseDataComponents: Provider<DataComponentMap> = buildDataComponentMapProvider {
        set(DataComponentTypes.GLIDER)
    }
    
    override val tags = provider(
        setOf(
            ItemTypeTags.ENCHANTABLE_EQUIPPABLE,
            ItemTypeTags.ENCHANTABLE_DURABILITY
        )
    )
    
    override fun modifyClientSideItemType(player: Player?, server: ItemStack, client: ItemType): ItemType =
        ItemType.ELYTRA
    
}

internal object GliderListener : Listener {
    
    private val GLIDE_SLOTS = listOf(EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET)
    private val glideSeconds = HashMap<java.util.UUID, Int>()
    
    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerEvents()
        runTaskTimer(20L, 20L) {
            val activeIds = HashSet<java.util.UUID>()
            for (player in Bukkit.getOnlinePlayers()) {
                if (!player.isGliding)
                    continue
                val found = findGlider(player) ?: continue
                val [slot, stack, behavior] = found
                activeIds += player.uniqueId
                val sec = (glideSeconds[player.uniqueId] ?: 0) + 1
                glideSeconds[player.uniqueId] = sec
                behavior.logic.onGlideTick(player, stack, slot, sec)
            }
            glideSeconds.keys.retainAll(activeIds)
        }
    }
    
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    private fun handleToggleGlide(event: EntityToggleGlideEvent) {
        val player = event.entity as? Player ?: return
        val found = findGlider(player) ?: return
        val [_, stack, behavior] = found
        if (event.isGliding) {
            if (!behavior.logic.canGlide(player, stack)) {
                event.isCancelled = true
                return
            }
            glideSeconds[player.uniqueId] = 0
            behavior.logic.onGlideStart(player, stack)
        } else {
            glideSeconds.remove(player.uniqueId)
            behavior.logic.onGlideStop(player, stack)
        }
    }
    
    private fun findGlider(player: Player): Triple<EquipmentSlot, ItemStack, GliderBehavior>? {
        val equipment = player.equipment
        for (slot in GLIDE_SLOTS) {
            val stack = equipment.getItem(slot)
            if (stack.isEmpty) continue
            val behavior = stack.novaItem?.getBehaviorOrNull(GliderBehavior::class.java) ?: continue
            return Triple(slot, stack, behavior)
        }
        return null
    }
    
}
