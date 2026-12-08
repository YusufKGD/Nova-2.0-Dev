package xyz.xenondevs.nova.world.entity.boat

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent
import io.papermc.paper.event.player.PlayerTrackEntityEvent
import io.papermc.paper.event.player.PlayerUntrackEntityEvent
import net.minecraft.core.BlockPos
import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.Display as NmsDisplay
import net.minecraft.world.entity.Entity as NmsEntity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.PositionPath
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
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.joml.Quaternionf
import org.joml.Vector3f
import xyz.xenondevs.nova.initialize.DisableFun
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.clientbound.ClientboundSetPassengersPacketEvent
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.network.event.serverbound.ServerboundMoveVehiclePacketEvent
import xyz.xenondevs.nova.network.packet.ClientboundSetPassengersPacket
import xyz.xenondevs.nova.resources.lookup.ResourceLookups
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTaskTimer
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.world.item.behavior.Boat
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/**
 * Renders custom-textured boats & rafts (while preserving untouched vanilla host boats) using 3
 * packet-only `ItemDisplay` entities (`body`, `left_paddle`, `right_paddle`) driven by native entity
 * yaw interpolation and analytical SVD-free unit quaternions:
 *
 * - **Empty boats** leave the real `AbstractBoat`'s passenger list 100% untouched (zero buoyancy,
 *   seat, or right-click interference) and sync displays directly via `ClientboundEntityPositionSyncPacket`.
 * - **Occupied boats** mount the displays onto the boat's first passenger (never onto the boat itself)
 *   for zero position lag at any ping, while syncing native `yRot` immediately on
 *   [ServerboundMoveVehiclePacketEvent] for instant, butter-smooth vanilla turning.
 * - The real `AbstractBoat` remains intact with transparent hull texture, preserving 100% authentic
 *   vanilla water masking (`waterPatchModel`), buoyancy, physics, shadow, chest GUI, and 2-seat capacity.
 */
internal object BoatDisplayManager : Listener, PacketListener {
    
    private const val PIECE_COUNT = 3
    private val UNIT_SCALE = Vector3f(1f, 1f, 1f)
    private val IDENTITY_ROT = Quaternionf()
    
    private val HOST_KINDS_BY_TYPE: Map<EntityType, BoatModelKind> = mapOf(
        EntityType.PALE_OAK_BOAT to BoatModelKind.BOAT,
        EntityType.PALE_OAK_CHEST_BOAT to BoatModelKind.CHEST_BOAT,
        EntityType.BAMBOO_RAFT to BoatModelKind.RAFT,
        EntityType.BAMBOO_CHEST_RAFT to BoatModelKind.CHEST_RAFT
    )
    
    private val activeBoats = ConcurrentHashMap<Int, TrackedBoat>()
    private val driverToBoat = ConcurrentHashMap<UUID, TrackedBoat>()
    private val activeHostTypes = ConcurrentHashMap.newKeySet<EntityType>()
    
    private class ViewerState(val playerId: UUID) {
        @Volatile var spawned = false
        @Volatile var mountVehicleId = -1
        @Volatile var lastYaw = Float.NaN
        var mountRealRiders: IntArray = IntArray(0)
        var lastPosX = Double.NaN
        var lastPosY = Double.NaN
        var lastPosZ = Double.NaN
        var lastPosRotDuration = -1
        val lastTransforms = arrayOfNulls<BoatPieceTransform>(PIECE_COUNT)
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
        @Volatile var currentDriverId: UUID? = null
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
        driverToBoat.clear()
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
            val conn = event.player.serverPlayer.connection
            if (viewer.mountVehicleId != -1) {
                conn.send(ClientboundSetPassengersPacket(viewer.mountVehicleId, viewer.mountRealRiders))
            }
            conn.send(ClientboundRemoveEntitiesPacket(*tracked.displayIds))
        }
    }
    
    @EventHandler
    private fun handleQuit(event: PlayerQuitEvent) {
        val uid = event.player.uniqueId
        driverToBoat.remove(uid)
        for (tracked in activeBoats.values) {
            tracked.viewers.remove(uid)
            if (tracked.currentDriverId == uid) {
                tracked.currentDriverId = null
            }
        }
    }
    
    @PacketHandler(priority = EventPriority.HIGHEST)
    private fun handleSetPassengers(event: ClientboundSetPassengersPacketEvent) {
        val vehicleId = event.vehicle
        val playerId = event.player.uniqueId
        for (tracked in activeBoats.values) {
            val viewer = tracked.viewers[playerId] ?: continue
            // Only keep our displays attached when the packet targets the rider entity we are mounted on
            if (!viewer.spawned || viewer.mountVehicleId == -1 || viewer.mountVehicleId != vehicleId) continue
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
    
    /**
     * Immediately mirrors the driver's client-authoritative boat yaw back to their display entities
     * on the Netty thread, giving sub-tick turning responsiveness identical to vanilla boats.
     */
    @PacketHandler(priority = EventPriority.MONITOR)
    private fun handleMoveVehicle(event: ServerboundMoveVehiclePacketEvent) {
        val player = event.player
        val tracked = driverToBoat[player.uniqueId] ?: return
        val viewer = tracked.viewers[player.uniqueId] ?: return
        if (!viewer.spawned || viewer.mountVehicleId != player.entityId)
            return
        
        val targetYaw = event.movingTo.yRot()
        if (!viewer.lastYaw.isNaN() && abs(angleDeltaDegrees(viewer.lastYaw, targetYaw)) < 0.05f)
            return
        viewer.lastYaw = targetYaw
        
        val path = PositionPath.of(event.movingTo.position())
        val packets = ArrayList<Packet<in ClientGamePacketListener>>(PIECE_COUNT)
        for (i in 0 until PIECE_COUNT) {
            packets += ClientboundEntityPositionSyncPacket(tracked.displayIds[i], path, targetYaw, 0f, false)
        }
        player.serverPlayer.connection.send(ClientboundBundlePacket(packets))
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
        val firstPassenger = handle.firstPassenger
        
        // Maintain fast driver -> boat lookup for sub-tick MoveVehicle yaw sync
        val newDriverId = (firstPassenger as? net.minecraft.server.level.ServerPlayer)?.uuid
        val oldDriverId = tracked.currentDriverId
        if (oldDriverId != newDriverId) {
            if (oldDriverId != null) {
                driverToBoat.remove(oldDriverId, tracked)
            }
            if (newDriverId != null) {
                driverToBoat[newDriverId] = tracked
            }
            tracked.currentDriverId = newDriverId
        }
        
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
                    val conn = Bukkit.getPlayer(uid)?.takeIf { it.isOnline }?.serverPlayer?.connection
                    if (conn != null) {
                        if (viewer.mountVehicleId != -1) {
                            conn.send(ClientboundSetPassengersPacket(viewer.mountVehicleId, viewer.mountRealRiders))
                        }
                        conn.send(ClientboundRemoveEntitiesPacket(*tracked.displayIds))
                    }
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
        val rowingLeft = handle.getRowingTime(0, 1f)
        val rowingRight = handle.getRowingTime(1, 1f)
        
        val boatYaw = handle.yRot
        val boatPos = handle.position()
        val brightness = computeBrightness(handle)
        val flags: Byte = if (handle.isCurrentlyGlowing) 0x40 else 0
        val glowColor = handle.teamColor.takeIf { it != 0xFFFFFF } ?: -1
        
        // Precompute local offset when mounted on firstPassenger (yaw-independent in display local space!)
        val riderLocalOffset: Vector3f? = if (firstPassenger != null) {
            val rideHeight = tracked.kind.rideHeight(handle.getDimensions(handle.pose).height().toDouble())
            val seatZ = computeSeatZOffset(handle, firstPassenger)
            val riderVehicleAttach = firstPassenger.getVehicleAttachmentPoint(handle)
            val riderPassengerAttach = firstPassenger.getPassengerAttachmentPoint(
                firstPassenger,
                firstPassenger.getDimensions(firstPassenger.pose),
                1f
            )
            Vector3f(
                0f,
                (riderVehicleAttach.y - riderPassengerAttach.y - rideHeight).toFloat(),
                (-seatZ).toFloat()
            )
        } else null
        
        val unmountedTransforms = arrayOf(
            BoatGeometry.bodyPieceTransform(pose),
            BoatGeometry.paddlePieceTransform(tracked.kind, 0, rowingLeft, pose),
            BoatGeometry.paddlePieceTransform(tracked.kind, 1, rowingRight, pose)
        )
        val mountedTransforms = riderLocalOffset?.let { offset ->
            arrayOf(
                BoatGeometry.bodyPieceTransform(pose, offset),
                BoatGeometry.paddlePieceTransform(tracked.kind, 0, rowingLeft, pose, offset),
                BoatGeometry.paddlePieceTransform(tracked.kind, 1, rowingRight, pose, offset)
            )
        }
        
        for (player in trackingPlayers) {
            val viewer = tracked.viewers.computeIfAbsent(player.uniqueId) { ViewerState(it) }
            val packets = ArrayList<Packet<in ClientGamePacketListener>>(12)
            
            val useFirstPassenger = firstPassenger != null &&
                (firstPassenger.uuid == player.uniqueId || firstPassenger.bukkitEntity.isTrackedBy(player))
            val mountEntity: NmsEntity? = if (useFirstPassenger) firstPassenger else null
            val targetMountId = mountEntity?.id ?: -1
            val realRiders = mountEntity?.passengers?.map { it.id }?.toIntArray() ?: IntArray(0)
            val isDriver = newDriverId != null && player.uniqueId == newDriverId
            val desiredPosRotDuration = if (isDriver) 1 else 2
            
            val justSpawned = !viewer.spawned
            if (justSpawned) {
                val spawnPos = mountEntity?.position() ?: boatPos
                spawnDisplaysForViewer(tracked, viewer, spawnPos, boatYaw, desiredPosRotDuration, packets)
            }
            
            val mountChanged = viewer.mountVehicleId != targetMountId ||
                (targetMountId != -1 && !viewer.mountRealRiders.contentEquals(realRiders)) ||
                viewer.needsRemount
            
            if (mountChanged) {
                // Cleanly detach from previous rider if any
                if (viewer.mountVehicleId != -1 && viewer.mountVehicleId != targetMountId) {
                    packets += ClientboundSetPassengersPacket(viewer.mountVehicleId, viewer.mountRealRiders)
                }
                if (mountEntity != null) {
                    val merged = IntArray(realRiders.size + PIECE_COUNT)
                    realRiders.copyInto(merged, 0)
                    tracked.displayIds.copyInto(merged, realRiders.size)
                    packets += ClientboundSetPassengersPacket(mountEntity.id, merged)
                    viewer.mountVehicleId = mountEntity.id
                    viewer.mountRealRiders = realRiders
                } else {
                    viewer.mountVehicleId = -1
                    viewer.mountRealRiders = IntArray(0)
                }
                viewer.needsRemount = false
            }
            
            // Sync entity position & native yaw (full float precision, shortest-angle Mth.rotLerp!)
            val yawChanged = viewer.lastYaw.isNaN() || abs(angleDeltaDegrees(viewer.lastYaw, boatYaw)) > 0.05f
            if (mountEntity == null) {
                val posChanged = viewer.lastPosX.isNaN() ||
                    abs(viewer.lastPosX - boatPos.x) > 1e-4 ||
                    abs(viewer.lastPosY - boatPos.y) > 1e-4 ||
                    abs(viewer.lastPosZ - boatPos.z) > 1e-4
                if (mountChanged || posChanged || yawChanged) {
                    val path = PositionPath.of(boatPos)
                    for (i in 0 until PIECE_COUNT) {
                        packets += ClientboundEntityPositionSyncPacket(tracked.displayIds[i], path, boatYaw, 0f, handle.onGround())
                    }
                    viewer.lastPosX = boatPos.x
                    viewer.lastPosY = boatPos.y
                    viewer.lastPosZ = boatPos.z
                    viewer.lastYaw = boatYaw
                }
            } else if (mountChanged || yawChanged) {
                val path = PositionPath.of(mountEntity.position())
                for (i in 0 until PIECE_COUNT) {
                    packets += ClientboundEntityPositionSyncPacket(tracked.displayIds[i], path, boatYaw, 0f, false)
                }
                viewer.lastYaw = boatYaw
                viewer.lastPosX = Double.NaN
            }
            
            val metadataDirtyCommon = viewer.lastBrightness != brightness ||
                viewer.lastFlags != flags ||
                viewer.lastGlowColor != glowColor ||
                viewer.lastPosRotDuration != desiredPosRotDuration
            
            val targetTransforms = if (mountEntity != null) mountedTransforms!! else unmountedTransforms
            
            for (i in 0 until PIECE_COUNT) {
                val prev = viewer.lastTransforms[i]
                val rawNext = targetTransforms[i]
                // Ensure shortest-arc quaternion hemisphere continuity so SLERP never flips 360°
                val alignedRot = Quaternionf(rawNext.leftRotation)
                if (prev != null && prev.leftRotation.dot(alignedRot) < 0f) {
                    alignedRot.set(-alignedRot.x, -alignedRot.y, -alignedRot.z, -alignedRot.w)
                }
                val next = BoatPieceTransform(Vector3f(rawNext.translation), alignedRot)
                val transformChanged = prev == null || !transformsClose(prev, next)
                
                if (transformChanged || metadataDirtyCommon) {
                    val values = ArrayList<SynchedEntityData.DataValue<*>>(8)
                    if (transformChanged) {
                        // Snap immediately on spawn or mount/dismount transitions; smooth 1-tick interp for paddles/wobble
                        val interpTicks = if (prev == null || justSpawned || mountChanged) 0 else 1
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID, 0)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID, interpTicks)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSLATION_ID, next.translation)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_LEFT_ROTATION_ID, next.leftRotation)
                        viewer.lastTransforms[i] = next
                    }
                    if (metadataDirtyCommon) {
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_BRIGHTNESS_OVERRIDE_ID, brightness)
                        values += SynchedEntityData.DataValue.create(NmsEntity.DATA_SHARED_FLAGS_ID, flags)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_GLOW_COLOR_OVERRIDE_ID, glowColor)
                        values += SynchedEntityData.DataValue.create(NmsDisplay.DATA_POS_ROT_INTERPOLATION_DURATION_ID, desiredPosRotDuration)
                    }
                    packets += ClientboundSetEntityDataPacket(tracked.displayIds[i], values)
                }
            }
            
            if (metadataDirtyCommon) {
                viewer.lastBrightness = brightness
                viewer.lastFlags = flags
                viewer.lastGlowColor = glowColor
                viewer.lastPosRotDuration = desiredPosRotDuration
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
        spawnPos: Vec3,
        initialYaw: Float,
        posRotDuration: Int,
        packets: MutableList<Packet<in ClientGamePacketListener>>
    ) {
        for (i in 0 until PIECE_COUNT) {
            packets += ClientboundAddEntityPacket(
                tracked.displayIds[i],
                tracked.displayUuids[i],
                spawnPos.x, spawnPos.y, spawnPos.z,
                0f, initialYaw,
                EntityTypes.ITEM_DISPLAY,
                0,
                Vec3.ZERO,
                0.0
            )
            // width = 0, height = 0 disables culling box so translated passenger displays never frustum-cull
            val initData = listOf(
                SynchedEntityData.DataValue.create(NmsDisplay.ItemDisplay.DATA_ITEM_STACK_ID, tracked.itemStacks[i]),
                SynchedEntityData.DataValue.create(NmsDisplay.ItemDisplay.DATA_ITEM_DISPLAY_ID, ItemDisplayContext.NONE.id),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_VIEW_RANGE_ID, 1.0f),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_WIDTH_ID, 0.0f),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_HEIGHT_ID, 0.0f),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_SCALE_ID, UNIT_SCALE),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_RIGHT_ROTATION_ID, IDENTITY_ROT),
                SynchedEntityData.DataValue.create(NmsDisplay.DATA_POS_ROT_INTERPOLATION_DURATION_ID, posRotDuration)
            )
            packets += ClientboundSetEntityDataPacket(tracked.displayIds[i], initData)
        }
        viewer.spawned = true
        viewer.lastYaw = initialYaw
        viewer.lastPosRotDuration = posRotDuration
    }
    
    private fun computeSeatZOffset(boat: AbstractBoat, rider: NmsEntity): Double {
        val passengers = boat.passengers
        var zOffset = if (boat is AbstractChestBoat) 0.15 else 0.0
        if (passengers.size > 1) {
            val idx = passengers.indexOf(rider)
            zOffset = if (idx == 0) 0.2 else -0.6
            if (rider is Animal) zOffset += 0.2
        }
        return zOffset
    }
    
    private fun computeBrightness(boat: AbstractBoat): Int {
        val pos = BlockPos.containing(boat.x, boat.y + 0.5, boat.z)
        val level = boat.level()
        val blockLight = level.getBrightness(LightLayer.BLOCK, pos).coerceIn(0, 15)
        val skyLight = level.getBrightness(LightLayer.SKY, pos).coerceIn(0, 15)
        return (blockLight shl 4) or (skyLight shl 20)
    }
    
    private fun angleDeltaDegrees(from: Float, to: Float): Float {
        var delta = (to - from) % 360f
        if (delta >= 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        return delta
    }
    
    private fun transformsClose(a: BoatPieceTransform, b: BoatPieceTransform): Boolean {
        val ta = a.translation; val tb = b.translation
        if (abs(ta.x - tb.x) > 1e-4f || abs(ta.y - tb.y) > 1e-4f || abs(ta.z - tb.z) > 1e-4f) return false
        val la = a.leftRotation; val lb = b.leftRotation
        return abs(la.x - lb.x) <= 1e-4f && abs(la.y - lb.y) <= 1e-4f && abs(la.z - lb.z) <= 1e-4f && abs(la.w - lb.w) <= 1e-4f
    }
    
    private fun despawnForAll(tracked: TrackedBoat) {
        tracked.currentDriverId?.let { driverToBoat.remove(it, tracked) }
        tracked.currentDriverId = null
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
