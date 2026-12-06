/*
 * Ported and adapted from CraftEngine's ProjectilePacketHandler (GPL-3.0).
 * Original copyright (C) Momirealms / CraftEngine contributors.
 * Modified for Nova 2.0 using nova-network typed packet events, Paper 26.3 accesswideners,
 * PacketItems client-side conversion, and per-viewer appearance customization.
 */
package xyz.xenondevs.nova.world.entity.projectile

import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.item.ItemDisplayContext
import org.bukkit.entity.Display as BukkitDisplay
import org.bukkit.entity.ItemDisplay as BukkitItemDisplay
import org.bukkit.entity.Player
import org.bukkit.event.EventPriority
import org.joml.Quaternionf
import org.joml.Vector3f
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.clientbound.ClientboundAddEntityPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundEntityPositionSyncPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundMoveEntityPosRotPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundMoveEntityRotPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundSetEntityDataPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundTeleportEntityPacketEvent
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.network.packetHandler
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.item.logic.PacketItems

/**
 * Rewrites entity spawn, metadata, and movement/rotation packets on the wire for tracked
 * [CustomProjectile]s that specify a [ProjectileDisplay], rendering them client-side as
 * smoothly interpolated `ItemDisplay` entities while preserving native server-side physics.
 */
internal object ProjectilePacketHandler : PacketListener {
    
    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerPacketListener()
    }
    
    @PacketHandler(priority = EventPriority.HIGH)
    private fun handleAddEntity(event: ClientboundAddEntityPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        val display = custom.meta.display ?: return
        
        event.type = EntityTypes.ITEM_DISPLAY
        event.xRot = clampPitch(-event.xRot)
        event.yRot = -event.yRot
        
        // Queue ItemDisplay metadata immediately after the AddEntity packet on the Netty event loop.
        // Passing channel.voidPromise() avoids Netty rejecting a null promise when ServerEntity.sendPairingData
        // omits SetEntityData (e.g. an unenchanted ThrownTrident whose synced fields are all at defaults).
        val handler = event.player.packetHandler
        if (handler != null) {
            val dataValues = buildItemDisplayData(event.player, custom, display)
            val metadataPacket = ClientboundSetEntityDataPacket(event.id, dataValues)
            handler.channel.eventLoop().execute {
                handler.injectOutgoing(metadataPacket, handler.channel.voidPromise())
                handler.channel.flush()
            }
        }
    }
    
    @PacketHandler(priority = EventPriority.HIGH)
    private fun handleSetEntityData(event: ClientboundSetEntityDataPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        val display = custom.meta.display ?: return
        
        event.packedItems = buildItemDisplayData(event.player, custom, display)
    }
    
    @PacketHandler(priority = EventPriority.HIGH)
    private fun handlePositionSync(event: ClientboundEntityPositionSyncPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        if (custom.meta.display == null) return
        
        event.yRot = -event.yRot
        event.xRot = clampPitch(-event.xRot)
    }
    
    @PacketHandler(priority = EventPriority.HIGH)
    private fun handleMovePosRot(event: ClientboundMoveEntityPosRotPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.entityId) ?: return
        if (custom.meta.display == null) return
        
        event.yRot = -event.yRot
        event.xRot = clampPitch(-event.xRot)
    }
    
    @PacketHandler(priority = EventPriority.HIGH)
    private fun handleMoveRot(event: ClientboundMoveEntityRotPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.entityId) ?: return
        if (custom.meta.display == null) return
        
        event.yRot = -event.yRot
        event.xRot = clampPitch(-event.xRot)
    }
    
    @PacketHandler(priority = EventPriority.HIGH)
    private fun handleTeleport(event: ClientboundTeleportEntityPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        if (custom.meta.display == null) return
        
        val change = event.change
        event.change = change.withRotation(-change.yRot(), clampPitch(-change.xRot()))
    }
    
    internal fun buildItemDisplayData(
        player: Player,
        custom: CustomProjectile,
        display: ProjectileDisplay
    ): List<SynchedEntityData.DataValue<*>> {
        val baseItem = display.item?.invoke() ?: custom.item.clone()
        val resolvedItem = display.viewerItemResolver?.invoke(player, baseItem) ?: baseItem
        val nmsDisplayStack = PacketItems.getClientSideStack(player, resolvedItem.unwrap().copy(), storeServerSideTag = false)
        
        if (display.inheritVisualComponents) {
            val sourceNms = custom.item.unwrap()
            sourceNms.get(DataComponents.ENCHANTMENTS)?.let { nmsDisplayStack.set(DataComponents.ENCHANTMENTS, it) }
            sourceNms.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)?.let { nmsDisplayStack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, it) }
            sourceNms.get(DataComponents.TRIM)?.let { nmsDisplayStack.set(DataComponents.TRIM, it) }
        }
        
        val values = ArrayList<SynchedEntityData.DataValue<*>>(11)
        values += SynchedEntityData.DataValue.create(Display.DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID, 0)
        values += SynchedEntityData.DataValue.create(Display.DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID, 0)
        values += SynchedEntityData.DataValue.create(Display.DATA_POS_ROT_INTERPOLATION_DURATION_ID, display.interpolationDuration)
        values += SynchedEntityData.DataValue.create(Display.DATA_TRANSLATION_ID, Vector3f(display.translation))
        values += SynchedEntityData.DataValue.create(Display.DATA_SCALE_ID, Vector3f(display.scale))
        values += SynchedEntityData.DataValue.create(Display.DATA_LEFT_ROTATION_ID, Quaternionf(display.leftRotation))
        values += SynchedEntityData.DataValue.create(Display.DATA_RIGHT_ROTATION_ID, Quaternionf(display.rightRotation))
        values += SynchedEntityData.DataValue.create(Display.DATA_BILLBOARD_RENDER_CONSTRAINTS_ID, display.billboard.toNmsId())
        values += SynchedEntityData.DataValue.create(Display.DATA_VIEW_RANGE_ID, display.viewRange)
        values += SynchedEntityData.DataValue.create(Display.ItemDisplay.DATA_ITEM_STACK_ID, nmsDisplayStack)
        values += SynchedEntityData.DataValue.create(Display.ItemDisplay.DATA_ITEM_DISPLAY_ID, display.displayTransform.toNmsId())
        return values
    }
    
    internal fun clampPitch(pitch: Float): Float = pitch.coerceIn(-90.0f, 90.0f)
    
    private fun BukkitDisplay.Billboard.toNmsId(): Byte = when (this) {
        BukkitDisplay.Billboard.FIXED -> 0
        BukkitDisplay.Billboard.VERTICAL -> 1
        BukkitDisplay.Billboard.HORIZONTAL -> 2
        BukkitDisplay.Billboard.CENTER -> 3
    }
    
    private fun BukkitItemDisplay.ItemDisplayTransform.toNmsId(): Byte = when (this) {
        BukkitItemDisplay.ItemDisplayTransform.NONE -> ItemDisplayContext.NONE.id
        BukkitItemDisplay.ItemDisplayTransform.THIRDPERSON_LEFTHAND -> ItemDisplayContext.THIRD_PERSON_LEFT_HAND.id
        BukkitItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND -> ItemDisplayContext.THIRD_PERSON_RIGHT_HAND.id
        BukkitItemDisplay.ItemDisplayTransform.FIRSTPERSON_LEFTHAND -> ItemDisplayContext.FIRST_PERSON_LEFT_HAND.id
        BukkitItemDisplay.ItemDisplayTransform.FIRSTPERSON_RIGHTHAND -> ItemDisplayContext.FIRST_PERSON_RIGHT_HAND.id
        BukkitItemDisplay.ItemDisplayTransform.HEAD -> ItemDisplayContext.HEAD.id
        BukkitItemDisplay.ItemDisplayTransform.GUI -> ItemDisplayContext.GUI.id
        BukkitItemDisplay.ItemDisplayTransform.GROUND -> ItemDisplayContext.GROUND.id
        BukkitItemDisplay.ItemDisplayTransform.FIXED -> ItemDisplayContext.FIXED.id
    }
    
}
