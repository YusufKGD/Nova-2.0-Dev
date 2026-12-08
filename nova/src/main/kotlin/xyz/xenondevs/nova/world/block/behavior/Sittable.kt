/*
 * Implemented for Nova 2.0 as a genuine block-based seating behavior: chairs, benches, stools,
 * and sofas remain real NovaBlocks (full mining, hardness, tool tags, colliders, and drops) while
 * spawning a lightweight, automatically cleaned-up seat mount on right-click.
 */
package xyz.xenondevs.nova.world.block.behavior

import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Waterlogged
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDismountEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.ChunkUnloadEvent
import org.bukkit.util.Vector
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.BlockInteract
import xyz.xenondevs.nova.initialize.DisableFun
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import xyz.xenondevs.nova.resources.builder.layout.block.BlockSelectorScope
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTask
import xyz.xenondevs.nova.world.InteractionResult
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.WATERLOGGED
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Defines a local seat position relative to a block's center `(0.5, 0.0, 0.5)` when facing
 * [BlockFace.NORTH] (`x`: right, `y`: height above block floor, `z`: forward).
 */
data class SeatOffset(
    val x: Double = 0.0,
    val y: Double = 0.5,
    val z: Double = 0.0,
    val yawOffset: Float = 0f
)

/**
 * Makes any real [NovaBlock] sittable on right-click without sacrificing real block mechanics:
 * the block keeps normal hardness, mining animation, tool categories, hitboxes, colliders, and drops.
 *
 * - Supports one or multiple [seats] (e.g., wide benches or multi-seat blocks); automatically
 *   rotates offsets according to the block's [FACING_HORIZONTAL] property if present
 * - Picks the closest unoccupied seat to the player's click location
 * - Cleans up seat entities immediately on dismount, block break/removal, chunk unload, player
 *   quit, and server shutdown (zero persistent or leaked entities)
 */
open class Sittable(
    private val seats: List<SeatOffset> = listOf(SeatOffset(0.0, 0.5, 0.0)),
    private val requireEmptyHand: Boolean = false
) : BlockBehavior {
    
    constructor(seatHeight: Double, requireEmptyHand: Boolean = false) : this(
        seats = listOf(SeatOffset(0.0, seatHeight, 0.0)),
        requireEmptyHand = requireEmptyHand
    )
    
    init {
        require(seats.isNotEmpty()) { "Sittable requires at least one SeatOffset" }
    }
    
    override fun use(block: Block, state: NovaBlockState, ctx: Context<BlockInteract>): InteractionResult {
        val player = ctx[BlockInteract.SOURCE_PLAYER] ?: return InteractionResult.Pass
        if (player.isSneaking || player.isInsideVehicle)
            return InteractionResult.Pass
        if (requireEmptyHand) {
            val held = ctx[BlockInteract.HELD_HAND]?.let(player.inventory::getItem) ?: player.inventory.itemInMainHand
            if (!held.isEmpty)
                return InteractionResult.Pass
        }
        
        val facing = state[FACING_HORIZONTAL] ?: BlockFace.NORTH
        val clickLoc = ctx[BlockInteract.CLICKED_LOCATION] ?: block.location.add(0.5, 0.5, 0.5)
        
        val seatIndex = SeatManager.findAvailableSeatIndex(block, facing, seats, clickLoc)
            ?: return InteractionResult.Pass
        
        val seated = SeatManager.sitPlayer(player, block, facing, seatIndex, seats[seatIndex])
        return if (seated) InteractionResult.Success(swing = true) else InteractionResult.Pass
    }
    
    override fun handleBreak(block: Block, state: NovaBlockState, ctx: Context<BlockBreak>) {
        SeatManager.removeSeatsAt(block)
    }
    
    override fun handlePostRemove(block: Block, state: NovaBlockState, movedByPiston: Boolean) {
        SeatManager.removeSeatsAt(block)
    }
    
    companion object : Sittable() {
        
        /**
         * Creates a bootstrap-safe non-occluding chair/stool collider `stateSelector` for
         * `NovaBlockBuilder.entityBacked` using `minecraft:heavy_core` (`8x8x8` centered seat
         * collision box with zero worldgen and zero bottom-face floor culling).
         */
        fun collider(): BlockSelectorScope.() -> BlockData = {
            BlockTypeEntries.HEAVY_CORE.get().createBlockData().also { data ->
                if (data is Waterlogged) {
                    data.isWaterlogged = getPropertyValueOrNull(WATERLOGGED) == true
                }
            }
        }
        
        /**
         * Rotates a local [SeatOffset] (defined for [BlockFace.NORTH]) into world-space `(dx, dy, dz)`
         * relative to the block center `(0.5, 0.0, 0.5)` and returns `(worldOffset, yaw)`.
         */
        internal fun resolveWorldOffset(offset: SeatOffset, facing: BlockFace): Pair<Vector, Float> {
            val [rx, rz, baseYaw] = when (facing) {
                BlockFace.NORTH -> Triple(offset.x, offset.z, 180f)
                BlockFace.EAST -> Triple(-offset.z, offset.x, -90f)
                BlockFace.SOUTH -> Triple(-offset.x, -offset.z, 0f)
                BlockFace.WEST -> Triple(offset.z, -offset.x, 90f)
                else -> Triple(offset.x, offset.z, 0f)
            }
            return Vector(rx, offset.y, rz) to (baseYaw + offset.yawOffset)
        }
        
    }
    
}

internal object SeatManager : Listener {
    
    private data class BlockKey(val worldUid: UUID, val x: Int, val y: Int, val z: Int)
    private data class SeatKey(val block: BlockKey, val index: Int)
    
    private val activeSeats = ConcurrentHashMap<SeatKey, Entity>()
    private val seatByEntityId = ConcurrentHashMap<UUID, SeatKey>()
    
    @InternalInit(stage = InternalInitStage.POST_WORLD)
    private fun init() {
        registerEvents()
    }
    
    @DisableFun
    private fun disable() {
        for (stand in activeSeats.values.toList()) {
            stand.eject()
            stand.remove()
        }
        activeSeats.clear()
        seatByEntityId.clear()
    }
    
    fun findAvailableSeatIndex(
        block: Block,
        facing: BlockFace,
        seats: List<SeatOffset>,
        clickLoc: Location
    ): Int? {
        val blockKey = keyOf(block)
        var bestIndex: Int? = null
        var bestDistSq = Double.MAX_VALUE
        for (i in seats.indices) {
            val existing = activeSeats[SeatKey(blockKey, i)]
            if (existing != null && existing.isValid && existing.passengers.isNotEmpty())
                continue
            val [rel, _] = Sittable.resolveWorldOffset(seats[i], facing)
            val seatLoc = block.location.add(0.5 + rel.x, rel.y, 0.5 + rel.z)
            val distSq = seatLoc.distanceSquared(clickLoc)
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                bestIndex = i
            }
        }
        return bestIndex
    }
    
    fun sitPlayer(
        player: Player,
        block: Block,
        facing: BlockFace,
        seatIndex: Int,
        offset: SeatOffset
    ): Boolean {
        val seatKey = SeatKey(keyOf(block), seatIndex)
        activeSeats.remove(seatKey)?.let { old ->
            seatByEntityId.remove(old.uniqueId)
            old.remove()
        }
        
        val [rel, yaw] = Sittable.resolveWorldOffset(offset, facing)
        // TextDisplay extends Entity (NOT LivingEntity), so Minecraft's Entity.showVehicleHealth()
        // returns false (zero horse/vehicle health hearts on the HUD). It is also non-pickable
        // (never intercepts block clicks), has noPhysics=true, and is sized 0x0 with passenger
        // attachment Y = 0.0, seating the player flush on top of the cushion at block.y + rel.y.
        val spawnLoc = Location(
            block.world,
            block.x + 0.5 + rel.x,
            block.y + rel.y,
            block.z + 0.5 + rel.z,
            yaw,
            0f
        )
        
        val seat = block.world.spawn(spawnLoc, TextDisplay::class.java) { d ->
            d.text(null)
            d.backgroundColor = Color.fromARGB(0, 0, 0, 0)
            d.isInvulnerable = true
            d.isSilent = true
            d.isPersistent = false
            d.viewRange = 0f
        }
        
        activeSeats[seatKey] = seat
        seatByEntityId[seat.uniqueId] = seatKey
        
        if (!seat.addPassenger(player)) {
            activeSeats.remove(seatKey)
            seatByEntityId.remove(seat.uniqueId)
            seat.remove()
            return false
        }
        return true
    }
    
    fun removeSeatsAt(block: Block) {
        val blockKey = keyOf(block)
        val keys = activeSeats.keys.filter { it.block == blockKey }
        for (k in keys) {
            val stand = activeSeats.remove(k) ?: continue
            seatByEntityId.remove(stand.uniqueId)
            stand.eject()
            stand.remove()
        }
    }
    
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleDismount(event: EntityDismountEvent) {
        val seatKey = seatByEntityId.remove(event.dismounted.uniqueId) ?: return
        activeSeats.remove(seatKey)
        val dismounted = event.dismounted
        val passenger = event.entity
        val safeUpLoc = Location(
            dismounted.world,
            seatKey.block.x + 0.5,
            seatKey.block.y + 1.0,
            seatKey.block.z + 0.5,
            passenger.location.yaw,
            passenger.location.pitch
        )
        runTask {
            if (dismounted.isValid) dismounted.remove()
            val feetPassable = safeUpLoc.block.isPassable
            val headPassable = safeUpLoc.block.getRelative(BlockFace.UP).isPassable
            if (passenger.isValid && !passenger.isDead && feetPassable && headPassable) {
                passenger.teleport(safeUpLoc)
            }
        }
    }
    
    @EventHandler
    private fun handleQuit(event: PlayerQuitEvent) {
        val vehicle: Entity = event.player.vehicle ?: return
        val seatKey = seatByEntityId.remove(vehicle.uniqueId) ?: return
        activeSeats.remove(seatKey)
        vehicle.eject()
        vehicle.remove()
    }
    
    @EventHandler
    private fun handleChunkUnload(event: ChunkUnloadEvent) {
        val worldUid = event.world.uid
        val cx = event.chunk.x
        val cz = event.chunk.z
        val toRemove = activeSeats.keys.filter {
            it.block.worldUid == worldUid && (it.block.x shr 4) == cx && (it.block.z shr 4) == cz
        }
        for (k in toRemove) {
            val stand = activeSeats.remove(k) ?: continue
            seatByEntityId.remove(stand.uniqueId)
            stand.eject()
            stand.remove()
        }
    }
    
    private fun keyOf(block: Block): BlockKey =
        BlockKey(block.world.uid, block.x, block.y, block.z)
    
}
