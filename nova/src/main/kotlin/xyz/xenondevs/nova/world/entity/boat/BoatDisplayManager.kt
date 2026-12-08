package xyz.xenondevs.nova.world.entity.boat

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import com.mojang.math.Transformation
import io.papermc.paper.event.player.PlayerTrackEntityEvent
import io.papermc.paper.event.player.PlayerUntrackEntityEvent
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Display as NmsDisplay
import net.minecraft.world.entity.Entity as NmsEntity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.animal.Animal
import net.minecraft.world.entity.vehicle.boat.AbstractBoat
import net.minecraft.world.entity.vehicle.boat.AbstractChestBoat
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.item.ItemStack as NmsItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.level.LightLayer
import net.minecraft.world.phys.Vec3
import org.bukkit.Bukkit
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.craftbukkit.entity.CraftEntity
import org.bukkit.entity.Boat as BukkitBoat
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.joml.Matrix4f
import xyz.xenondevs.nova.initialize.DisableFun
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.clientbound.ClientboundSetPassengersPacketEvent
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.network.packet.ClientboundSetPassengersPacket
import xyz.xenondevs.nova.resources.lookup.ResourceLookups
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTaskTimer
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.world.item.behavior.Boat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders custom-textured boats (and preserves vanilla host boats) using 3 packet-only `ItemDisplay`
 * entities (`body`, `left_paddle`, `right_paddle`) mounted onto each host boat (when empty) or its
 * first passenger (when occupied) for zero movement lag and 100% vanilla boat physics.
 */
internal object BoatDisplayManager : Listener, PacketListener {
    
    private const val PIECE_COUNT = 3
    private val HOST_KINDS_BY_TYPE: Map<EntityType, BoatModelKind> = mapOf(
        EntityType.PALE_OAK_BOAT to BoatModelKind.BOAT,
        EntityType.PALE_OAK_CHEST_BOAT to BoatModelKind.CHEST_BOAT,
        EntityType.BAMBOO_RAFT to BoatModelKind.RAFT,
        EntityType.BAMBOO_CHEST_RAFT to BoatModelKind.CHEST_RAFT
    )
    
    private val activeBoats = ConcurrentHashMap<Int, TrackedBoat>()
    private val activeHostTypes = ConcurrentHashMap.newKeySet<EntityType>()
    
    private class ViewerState(val playerId: UUID) {
        var spawned = false
        var mountVehicleId = -1
        var mountRealRiders: IntArray = IntArray(0)
        val lastTransforms = arrayOfNulls<Transformation>(PIECE_COUNT)
        var lastBrightness = Int.MIN_VALUE
        var lastFlags: Byte = -1
        var lastGlowColor = Int.MIN_VALUE
        var needsRemount = false
    }
    
    private class TrackedBoat(
        val bukkitBoat: BukkitBoat,
        val handle: AbstractBoat,
        val kind: BoatModelKind,
        val models: BoatDisplayModels
    ) {
        val displayIds = IntArray(PIECE_COUNT) { (bukkitBoat.world as CraftWorld).handle.nextEntityId }
        val displayUuids = Array(PIECE_COUNT) { UUID.randomUUID() }
        val viewers = ConcurrentHashMap<UUID, ViewerState>()
        val itemStacks: Array<NmsItemStack> = arrayOf(
            makeModelStack(models.body),
            makeModelStack(models.leftPaddle),
            makeModelStack(models.rightPaddle)
        )
    }
    
    @InternalInit(stage = InternalInitStage.POST_WORLD)
    private fun init() {
        val modelMap = ResourceLookups.boatModels
        if (modelMap.isEmpty())
            return
        
        for ([entityType, kind] in HOST_KINDS_BY_TYPE) {
            if (kind.vanillaLookupKey in modelMap) {
                activeHostTypes += entityType
            }
        }
        if (activeHostTypes.isEmpty())
            return
        
        registerEvents()
        registerPacketListener()
        
        // Attach to any already-loaded host boats
        for (world in Bukkit.getWorlds()) {
            for (entity in world.entities) {
                if (entity is BukkitBoat && entity.type in activeHostTypes) {
                    trackBoat(entity)
                }
            }
        }
        
        runTaskTimer(1L, 1L) {
            tickAll()
        }
    }
    
    @DisableFun
    private fun disable() {
        for (tracked in activeBoats.values.toList()) {
            despawnForAll(tracked)
        }
        activeBoats.clear()
    }
    
    fun trackBoat(boat: BukkitBoat) {
        val kind = HOST_KINDS_BY_TYPE[boat.type] ?: return
        if (boat.type !in activeHostTypes) return
        val handle = (boat as CraftEntity).handle as? AbstractBoat ?: return
        
        val customKey = Boat.getCustomBoatItemKey(boat)?.asString()
        val models = (customKey?.let(ResourceLookups.boatModels::get))
            ?: ResourceLookups.boatModels[kind.vanillaLookupKey]
            ?: return
        
        val existing = activeBoats[boat.entityId]
        if (existing != null && existing.models == models)
            return
        if (existing != null) {
            despawnForAll(existing)
        }
        activeBoats[boat.entityId] = TrackedBoat(boat, handle, kind, models)
    }
    
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleEntityAdd(event: EntityAddToWorldEvent) {
        val boat = event.entity as? BukkitBoat ?: return
        if (boat.type in activeHostTypes) {
            trackBoat(boat)
        }
    }
    
    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleEntityRemove(event: EntityRemoveFromWorldEvent) {
        val tracked = activeBoats.remove(event.entity.entityId) ?: return
        despawnForAll(tracked)
    }
    
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleTrack(event: PlayerTrackEntityEvent) {
        val handle = (event.entity as CraftEntity).handle
        val boat = (handle as? AbstractBoat) ?: (handle.vehicle as? AbstractBoat) ?: return
        val tracked = activeBoats[boat.id] ?: return
        tracked.viewers[event.player.uniqueId]?.needsRemount = true
    }
    
    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleUntrack(event: PlayerUntrackEntityEvent) {
        val tracked = activeBoats[event.entity.entityId] ?: return
        val viewer = tracked.viewers.remove(event.player.uniqueId) ?: return
        if (viewer.spawned && event.player.isOnline) {
            event.player.serverPlayer.connection.send(ClientboundRemoveEntitiesPacket(*tracked.displayIds))
        }
    }
    
    @EventHandler
    private fun handleQuit(event: PlayerQuitEvent) {
        val uid = event.player.uniqueId
        for (tracked in activeBoats.values) {
            tracked.viewers.remove(uid)
        }
    }
    
    @PacketHandler(priority = EventPriority.HIGHEST)
    private fun handleSetPassengers(event: ClientboundSetPassengersPacketEvent) {
        val vehicleId = event.vehicle
        val playerId = event.player.uniqueId
        for (tracked in activeBoats.values) {
            val viewer = tracked.viewers[playerId] ?: continue
            if (!viewer.spawned || viewer.mountVehicleId != vehicleId) continue
            val incoming = event.passengers
            val alreadyContains = tracked.displayIds.all { id -> incoming.contains(id) }
            if (!alreadyContains) {
                val merged = IntArray(incoming.size + PIECE_COUNT)
                incoming.copyInto(merged, 0)
                tracked.displayIds.copyInto(merged, incoming.size)
                event.passengers = merged
                viewer.mountRealRiders = incoming.copyOf()
            }
            return
        }
    }
    
    private fun tickAll() {
        val iter = activeBoats.entries.iterator()
        while (iter.hasNext()) {
            val [_, tracked] = iter.next()
            if (!tracked.bukkitBoat.isValid || tracked.handle.isRemoved) {
                despawnForAll(tracked)
                iter.remove()
                continue
            }
            tickBoat(tracked)
        }
    }
    
    private fun tickBoat(tracked: TrackedBoat) {
        val handle = tracked.handle
        val trackingPlayers = tracked.bukkitBoat.trackedBy
        val currentIds = HashSet<UUID>(trackingPlayers.size)
        for (p in trackingPlayers) currentIds += p.uniqueId
        
        // Clean up viewers no longer tracking
        val vIter = tracked.viewers.entries.iterator()
        while (vIter.hasNext()) {
            val [uid, viewer] = vIter.next()
            if (uid !in currentIds) {
                vIter.remove()
                if (viewer.spawned) {
                    Bukkit.getPlayer(uid)?.takeIf { it.isOnline }?.serverPlayer?.connection?.send(
                        ClientboundRemoveEntitiesPacket(*tracked.displayIds)
                    )
                }
            }
        }
        
        if (trackingPlayers.isEmpty())
            return
        
        val pose = BoatPose(
            hurtTime = handle.hurtTime.toFloat(),
            hurtDir = handle.hurtDir,
            damage = handle.damage,
            bubbleAngle = handle.getBubbleAngle(1f),
            underWater = handle.isUnderWater
        )
        val pieceLocal = arrayOf(
            BoatGeometry.bodyTransform(pose),
            BoatGeometry.paddleTransform(tracked.kind, 0, handle.getRowingTime(0, 1f), pose),
            BoatGeometry.paddleTransform(tracked.kind, 1, handle.getRowingTime(1, 1f), pose)
        )
        
        val yawRad = Math.toRadians(handle.yRot.toDouble()).toFloat()
        val brightness = computeBrightness(handle)
        val flags: Byte = if (handle.isCurrentlyGlowing) 0x40 else 0
        val glowColor = handle.teamColor.takeIf { it != 0xFFFFFF } ?: -1
        val firstPassenger = handle.firstPassenger
        
        for (player in trackingPlayers) {
            val viewer = tracked.viewers.computeIfAbsent(player.uniqueId) { ViewerState(it) }
            val packets = ArrayList<Packet<in ClientGamePacketListener>>(8)
            
            val useFirstPassenger = firstPassenger != null &&
                (firstPassenger.uuid == player.uniqueId || firstPassenger.bukkitEntity.isTrackedBy(player))
            val mountEntity: NmsEntity = if (useFirstPassenger) firstPassenger!! else handle
            val realRiders = mountEntity.passengers.map { it.id }.toIntArray()
            
            if (!viewer.spawned) {
                spawnDisplaysForViewer(tracked, viewer, mountEntity, packets)
            }
            
            val mountChanged = viewer.mountVehicleId != mountEntity.id ||
                !viewer.mountRealRiders.contentEquals(realRiders) ||
                viewer.needsRemount
            
            if (mountChanged) {
                // Detach from previous mount if different
                if (viewer.mountVehicleId != -1 && viewer.mountVehicleId != mountEntity.id) {
                    packets += ClientboundSetPassengersPacket(viewer.mountVehicleId, viewer.mountRealRiders)
                }
                val merged = IntArray(realRiders.size + PIECE_COUNT)
                realRiders.copyInto(merged, 0)
                tracked.displayIds.copyInto(merged, realRiders.size)
                packets += ClientboundSetPassengersPacket(mountEntity.id, merged)
                viewer.mountVehicleId = mountEntity.id
                viewer.mountRealRiders = realRiders
                viewer.needsRemount = false
            }
            
            val rideHeight = handle.getDimensions(handle.pose).height().toDouble() / 3.0
            val sinY = sin(-yawRad.toDouble())
            val cosY = cos(-yawRad.toDouble())
            
            // Shared anchor offset when riding the first passenger
            val sharedOffset = if (useFirstPassenger) {
                val rider = firstPassenger!!
                val boatSeat = computeBoatPassengerOffset(handle, rider, rideHeight, sinY, cosY)
                val riderVehicleAttach = rider.getVehicleAttachmentPoint(handle)
                val riderPassengerAttach = rider.getPassengerAttachmentPoint(rider, rider.getDimensions(rider.pose), 1f)
                // riderPos = boatPos + boatSeat - riderVehicleAttach
                // displayPos = riderPos + riderPassengerAttach
                // boatPos - displayPos = riderVehicleAttach - boatSeat - riderPassengerAttach
                Vec3(
                    riderVehicleAttach.x - boatSeat.x - riderPassengerAttach.x,
                    riderVehicleAttach.y - boatSeat.y - riderPassengerAttach.y,
                    riderVehicleAttach.z - boatSeat.z - riderPassengerAttach.z
                )
            } else null
            
            val metadataDirtyCommon = viewer.lastBrightness != brightness ||
                viewer.lastFlags != flags ||
                viewer.lastGlowColor != glowColor
            
            for (i in 0 until PIECE_COUNT) {
                val offset = if (sharedOffset != null) {
                    sharedOffset
                } else {
                    // Riding the empty boat directly: displays are at indices realRiders.size + i (0, 1, 2)
                    val zForward = if (realRiders.size + i == 0) 0.2 else -0.6
                    val attachX = zForward * sinY
                    val attachZ = zForward * cosY
                    Vec3(-attachX, -rideHeight, -attachZ)
                }
                
                val worldMatrix = Matrix4f()
                    .translate(offset.x.toFloat(), offset.y.toFloat(), offset.z.toFloat())
                    .rotateY(-yawRad)
                    .mul(pieceLocal[i])
                
                val transform = Transformation(worldMatrix)
                val prev = viewer.lastTransforms[i]
                val transformChanged = prev == null || !transformsClose(prev, transform)
                
                if (transformChanged || metadataDirtyCommon) {
                    val values = ArrayList<SynchedEntityData.DataValue<*>>(8)
                    if (transformChanged) {
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID, 0)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID, if (prev == null) 0 else 1)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSLATION_ID, transform.translation())
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_SCALE_ID, transform.scale())
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_LEFT_ROTATION_ID, transform.leftRotation())
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_RIGHT_ROTATION_ID, transform.rightRotation())
                        viewer.lastTransforms[i] = transform
                    }
                    if (metadataDirtyCommon) {
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_BRIGHTNESS_OVERRIDE_ID, brightness)
                        values += SynchedEntityData.DataValue.create(NmsEntity.DATA_SHARED_FLAGS_ID, flags)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_GLOW_COLOR_OVERRIDE_ID, glowColor)
                    }
                    packets += ClientboundSetEntityDataPacket(tracked.displayIds[i], values)
                }
            }
            
            if (metadataDirtyCommon) {
                viewer.lastBrightness = brightness
                viewer.lastFlags = flags
                viewer.lastGlowColor = glowColor
            }
            
            if (packets.isNotEmpty()) {
                val connection = player.serverPlayer.connection
                if (packets.size == 1) {
                    connection.send(packets[0])
                } else {
                    connection.send(ClientboundBundlePacket(packets))
                }
            }
        }
    }
    
    private fun spawnDisplaysForViewer(
        tracked: TrackedBoat,
        viewer: ViewerState,
        mount: NmsEntity,
        packets: MutableList<Packet<in ClientGamePacketListener>>
    ) {
        val x = mount.x
        val y = mount.y
        val z = mount.z
        for (i in 0 until PIECE_COUNT) {
            packets += ClientboundAddEntityPacket(
                tracked.displayIds[i],
                tracked.displayUuids[i],
                x, y, z,
                0f, 0f,
                EntityTypes.ITEM_DISPLAY,
                0,
                Vec3.ZERO,
                0.0
            )
            val initData = listOf(
                SynchedEntityData.DataValue.create(NmsDisplay.ItemDisplay.DATA_ITEM_STACK_ID, tracked.itemStacks[i]),
                SynchedEntityData.DataValue.create(NmsDisplay.ItemDisplay.DATA_ITEM_DISPLAY_ID, ItemDisplayContext.NONE.id),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_VIEW_RANGE_ID, 1.0f),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_WIDTH_ID, 2.6f),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_HEIGHT_ID, 1.6f),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_POS_ROT_INTERPOLATION_DURATION_ID, 1)
            )
            packets += ClientboundSetEntityDataPacket(tracked.displayIds[i], initData)
        }
        viewer.spawned = true
    }
    
    private fun computeBoatPassengerOffset(
        boat: AbstractBoat,
        rider: NmsEntity,
        rideHeight: Double,
        sinNegYaw: Double,
        cosNegYaw: Double
    ): Vec3 {
        val passengers = boat.passengers
        var zOffset = if (boat is AbstractChestBoat) 0.15 else 0.0
        if (passengers.size > 1) {
            val idx = passengers.indexOf(rider)
            zOffset = if (idx == 0) 0.2 else -0.6
            if (rider is Animal) zOffset += 0.2
        }
        return Vec3(zOffset * sinNegYaw, rideHeight, zOffset * cosNegYaw)
    }
    
    private fun computeBrightness(boat: AbstractBoat): Int {
        val pos = BlockPos.containing(boat.x, boat.y + 0.5, boat.z)
        val level = boat.level()
        val blockLight = level.getBrightness(LightLayer.BLOCK, pos).coerceIn(0, 15)
        val skyLight = level.getBrightness(LightLayer.SKY, pos).coerceIn(0, 15)
        return (blockLight shl 4) or (skyLight shl 20)
    }
    
    private fun transformsClose(a: Transformation, b: Transformation): Boolean {
        val ta = a.translation(); val tb = b.translation()
        if (abs(ta.x() - tb.x()) > 1e-4f || abs(ta.y() - tb.y()) > 1e-4f || abs(ta.z() - tb.z()) > 1e-4f) return false
        val la = a.leftRotation(); val lb = b.leftRotation()
        if (abs(la.x() - lb.x()) > 1e-4f || abs(la.y() - lb.y()) > 1e-4f || abs(la.z() - lb.z()) > 1e-4f || abs(la.w() - lb.w()) > 1e-4f) return false
        val sa = a.scale(); val sb = b.scale()
        if (abs(sa.x() - sb.x()) > 1e-4f || abs(sa.y() - sb.y()) > 1e-4f || abs(sa.z() - sb.z()) > 1e-4f) return false
        val ra = a.rightRotation(); val rb = b.rightRotation()
        return abs(ra.x() - rb.x()) <= 1e-4f && abs(ra.y() - rb.y()) <= 1e-4f && abs(ra.z() - rb.z()) <= 1e-4f && abs(ra.w() - rb.w()) <= 1e-4f
    }
    
    private fun despawnForAll(tracked: TrackedBoat) {
        val removePacket = ClientboundRemoveEntitiesPacket(*tracked.displayIds)
        for ([uid, viewer] in tracked.viewers) {
            if (!viewer.spawned) continue
            val player = Bukkit.getPlayer(uid)?.takeIf { it.isOnline } ?: continue
            val conn = player.serverPlayer.connection
            if (viewer.mountVehicleId != -1) {
                conn.send(ClientboundSetPassengersPacket(viewer.mountVehicleId, viewer.mountRealRiders))
            }
            conn.send(removePacket)
        }
        tracked.viewers.clear()
    }
    
    private fun makeModelStack(modelKey: net.kyori.adventure.key.Key): NmsItemStack {
        val stack = NmsItemStack(Items.SHULKER_SHELL)
        stack.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(modelKey.namespace(), modelKey.value()))
        return stack
    }
    
}
