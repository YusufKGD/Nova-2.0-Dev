@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import org.bukkit.FluidCollisionMode
import org.bukkit.GameEvent
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Registry
import org.bukkit.entity.Boat as BukkitBoat
import org.bukkit.entity.ChestBoat as BukkitChestBoat
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.vehicle.VehicleDestroyEvent
import org.bukkit.event.vehicle.VehicleEnterEvent
import org.bukkit.event.vehicle.VehicleExitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import org.bukkit.persistence.PersistentDataType
import org.bukkit.util.Vector
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.entry
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.ItemUse
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage.PRE_WORLD
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.network.event.serverbound.ServerboundPickItemFromEntityPacketEvent
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.tags.ItemTypeTags
import xyz.xenondevs.nova.util.novaKey
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTask
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.entity.boat.BoatDisplayManager
import xyz.xenondevs.nova.world.entity.boat.BoatModelKind
import xyz.xenondevs.nova.world.item.ItemAction
import xyz.xenondevs.nova.world.item.novaItem
import net.kyori.adventure.key.Key
import java.util.concurrent.ConcurrentHashMap

internal data class CustomBoatSpec(
    val kind: BoatModelKind,
    val texture: Key
)

internal object CustomBoatRegistry {
    private val specs = ConcurrentHashMap<Key, CustomBoatSpec>()
    
    fun register(itemKey: Key, kind: BoatModelKind, texture: Key) {
        specs[itemKey] = CustomBoatSpec(kind, texture)
    }
    
    fun all(): Map<Key, CustomBoatSpec> = specs.toMap()
}

/**
 * Defines custom lifecycle callbacks for a [Boat] or chest boat item.
 */
interface BoatLogic {
    
    /**
     * Whether [player] may place a boat from [itemStack] at [location].
     */
    fun canPlace(player: Player, itemStack: ItemStack, location: Location): Boolean = true
    
    /**
     * Called immediately after [boat] is spawned by [player] from [itemStack].
     */
    fun onPlace(player: Player, itemStack: ItemStack, boat: BukkitBoat) = Unit
    
    /**
     * Called when [player] enters [boat].
     */
    fun onEnter(player: Player, boat: BukkitBoat) = Unit
    
    /**
     * Called when [player] exits [boat].
     */
    fun onExit(player: Player, boat: BukkitBoat) = Unit
    
    /**
     * Called right before [boat] is destroyed.
     */
    fun onDestroy(boat: BukkitBoat, attacker: org.bukkit.entity.Entity?) = Unit
    
    object Vanilla : BoatLogic
    
}

/**
 * Creates a factory for [Boat] item behaviors (rideable custom boats) using the given values,
 * if not specified otherwise in the item's config.
 *
 * @param baseBoatType Vanilla boat [EntityType] used as the underlying rideable vehicle entity when
 * [texture] is `null`. When [texture] is provided, Nova automatically routes the boat onto a dedicated
 * visual host entity (`PALE_OAK_BOAT`, `PALE_OAK_CHEST_BOAT`, `BAMBOO_RAFT`, or `BAMBOO_CHEST_RAFT`)
 * and renders the boat with the exact custom entity texture!
 * @param chest Whether this boat is a chest boat (27-slot rideable chest boat). Defaults to `false`.
 * @param raft Whether this vessel uses raft geometry (`128x64` / `128x128` raft). Defaults to `false`.
 * @param texture Optional custom boat entity texture [Key] (e.g. `Key.key("myaddon", "entity/boat/maple")`
 * for a `128x64` boat texture or `"entity/chest_boat/maple"` for a `128x128` chest boat texture).
 * @param logic Optional [BoatLogic] callbacks for custom placement/riding/destruction handling.
 */
fun Boat(
    baseBoatType: EntityType = EntityType.OAK_BOAT,
    chest: Boolean = false,
    raft: Boolean = false,
    texture: Key? = null,
    logic: BoatLogic = BoatLogic.Vanilla
) = ItemBehaviorFactory { entry, cfg ->
    val kind = BoatModelKind.of(raft = raft, chest = chest)
    val effectiveBase = if (texture != null) kind.hostEntityName else baseBoatType.name
    if (texture != null) {
        CustomBoatRegistry.register(entry.key, kind, texture)
    }
    Boat(
        baseBoatType = cfg.entry(effectiveBase, "base_boat_type"),
        chest = cfg.entry(chest, "chest"),
        raft = provider(raft),
        texture = texture,
        logic = logic
    )
}

/**
 * Convenience factory for custom Chest Boats (spawns a real rideable 27-slot [BukkitChestBoat]
 * preserving custom item identity on break and middle-click pick, with optional custom entity [texture]).
 */
fun ChestBoat(
    baseBoatType: EntityType = EntityType.OAK_CHEST_BOAT,
    raft: Boolean = false,
    texture: Key? = null,
    logic: BoatLogic = BoatLogic.Vanilla
) = Boat(baseBoatType = baseBoatType, chest = true, raft = raft, texture = texture, logic = logic)

/**
 * Allows custom Nova items to place real, rideable, driveable Minecraft [Boat][BukkitBoat] and
 * [ChestBoat][BukkitChestBoat] entities with optional custom entity textures while preserving the
 * custom Nova item on destruction and Creative pick-item.
 */
class Boat(
    baseBoatType: Provider<String>,
    chest: Provider<Boolean> = provider(false),
    raft: Provider<Boolean> = provider(false),
    val texture: Key? = null,
    internal val logic: BoatLogic = BoatLogic.Vanilla
) : ItemBehavior {
    
    val baseBoatTypeName: String by baseBoatType
    val chest: Boolean by chest
    val raft: Boolean by raft
    
    val resolvedEntityType: EntityType
        get() {
            if (texture != null) {
                val hostName = BoatModelKind.of(raft = raft, chest = chest).hostEntityName
                return EntityType.valueOf(hostName)
            }
            val parsed = runCatching { EntityType.valueOf(baseBoatTypeName.uppercase()) }.getOrNull()
            return parsed ?: if (chest) EntityType.OAK_CHEST_BOAT else EntityType.OAK_BOAT
        }
    
    override val tags = chest.map { isChest ->
        if (isChest) setOf(ItemTypeTags.BOATS, ItemTypeTags.CHEST_BOATS)
        else setOf(ItemTypeTags.BOATS)
    }
    
    override fun use(itemStack: ItemStack, ctx: Context<ItemUse>): InteractionResult {
        val player = ctx[ItemUse.SOURCE_PLAYER] ?: return InteractionResult.Pass
        val hit = player.rayTraceBlocks(5.0, FluidCollisionMode.ALWAYS) ?: return InteractionResult.Pass
        val hitLoc = hit.hitPosition.toLocation(player.world)
        val spawnLoc = Location(
            player.world,
            hitLoc.x,
            hitLoc.y,
            hitLoc.z,
            player.location.yaw,
            0f
        )
        
        if (!logic.canPlace(player, itemStack.clone(), spawnLoc))
            return InteractionResult.Fail
        
        val itemKey = itemStack.novaItem?.key?.asString()
        val entity = player.world.spawn(spawnLoc, resolvedEntityType.entityClass!!) { spawned ->
            if (itemKey != null) {
                spawned.persistentDataContainer.set(CUSTOM_BOAT_ITEM_KEY, PersistentDataType.STRING, itemKey)
            }
        } as? BukkitBoat ?: return InteractionResult.Fail
        
        val nmsBoat = (entity as org.bukkit.craftbukkit.entity.CraftEntity).handle
        if (!nmsBoat.level().noCollision(nmsBoat, nmsBoat.boundingBox)) {
            entity.remove()
            return InteractionResult.Fail
        }
        if (texture != null) {
            BoatDisplayManager.trackBoat(entity)
        }
        
        player.world.sendGameEvent(player, GameEvent.ENTITY_PLACE, Vector(spawnLoc.x, spawnLoc.y, spawnLoc.z))
        logic.onPlace(player, itemStack.clone(), entity)
        
        val action = if (player.gameMode == GameMode.CREATIVE) ItemAction.None else ItemAction.Consume(1)
        return InteractionResult.Success(swing = true, action = action)
    }
    
    override fun toString(itemStack: ItemStack): String =
        "Boat(baseBoatType=$baseBoatTypeName, chest=$chest)"
    
    companion object : ItemBehaviorFactory<Boat> {
        
        internal val CUSTOM_BOAT_ITEM_KEY = novaKey("custom_boat_item")
        
        private val defaultFactory by lazy { Boat() }
        
        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): Boat =
            defaultFactory.create(entry, config)
        
        fun getCustomBoatItemKey(boat: BukkitBoat): Key? {
            val raw = boat.persistentDataContainer.get(CUSTOM_BOAT_ITEM_KEY, PersistentDataType.STRING) ?: return null
            return runCatching { Key.key(raw) }.getOrNull()
        }
        
        internal fun getBehaviorFor(boat: BukkitBoat): Pair<ItemType, Boat>? {
            val key = getCustomBoatItemKey(boat) ?: return null
            val itemType = Registry.ITEM.get(key) ?: return null
            val novaItem = itemType.createItemStack().novaItem ?: return null
            val behavior = novaItem.getBehaviorOrNull(Boat::class.java) ?: return null
            return itemType to behavior
        }
        
    }
    
}

internal object BoatListener : Listener, PacketListener {
    
    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerEvents()
        registerPacketListener()
    }
    
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    private fun handleVehicleDestroy(event: VehicleDestroyEvent) {
        val boat = event.vehicle as? BukkitBoat ?: return
        val [itemType, behavior] = Boat.getBehaviorFor(boat) ?: return
        
        // Cancel vanilla boat destruction so we drop the exact custom Nova boat item instead of vanilla oak/acacia boat
        event.isCancelled = true
        behavior.logic.onDestroy(boat, event.attacker)
        
        val loc = boat.location
        if (boat is BukkitChestBoat) {
            for (content in boat.inventory.contents) {
                if (content != null && !content.isEmpty) {
                    boat.world.dropItemNaturally(loc, content)
                }
            }
            boat.inventory.clear()
        }
        
        val isCreativePlayer = (event.attacker as? Player)?.gameMode == GameMode.CREATIVE
        if (!isCreativePlayer) {
            boat.world.dropItemNaturally(loc, itemType.createItemStack())
        }
        
        boat.eject()
        boat.remove()
    }
    
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleVehicleEnter(event: VehicleEnterEvent) {
        val boat = event.vehicle as? BukkitBoat ?: return
        val player = event.entered as? Player ?: return
        val [_, behavior] = Boat.getBehaviorFor(boat) ?: return
        behavior.logic.onEnter(player, boat)
    }
    
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleVehicleExit(event: VehicleExitEvent) {
        val boat = event.vehicle as? BukkitBoat ?: return
        val player = event.exited as? Player ?: return
        val [_, behavior] = Boat.getBehaviorFor(boat) ?: return
        behavior.logic.onExit(player, boat)
    }
    
    @PacketHandler(priority = EventPriority.HIGHEST)
    private fun handlePickBoat(event: ServerboundPickItemFromEntityPacketEvent) {
        val player = event.player
        if (player.gameMode != GameMode.CREATIVE)
            return
        val entityId = event.id
        runTask {
            if (!player.isOnline) return@runTask
            val boat = player.world.entities.firstOrNull { it.entityId == entityId } as? BukkitBoat ?: return@runTask
            val [itemType, _] = Boat.getBehaviorFor(boat) ?: return@runTask
            val picked = itemType.createItemStack()
            val slot = player.inventory.heldItemSlot
            player.inventory.setItem(slot, picked)
        }
    }
    
}
