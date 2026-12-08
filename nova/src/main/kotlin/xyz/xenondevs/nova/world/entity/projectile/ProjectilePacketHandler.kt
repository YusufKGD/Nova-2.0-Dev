/*
 * Implemented for Nova 2.0 using nova-network packet events and native MC 26.3 Display.ItemDisplay
 * entity data to render custom projectiles as client-side ItemDisplay entities with aligned flight
 * orientation and smooth interpolation.
 */
package xyz.xenondevs.nova.world.entity.projectile

import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.world.entity.Display as NmsDisplay
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.item.ItemDisplayContext
import net.minecraft.world.phys.Vec3
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.clientbound.ClientboundAddEntityPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundEntityPositionSyncPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundMoveEntityPosRotPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundMoveEntityRotPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundSetEntityDataPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundTeleportEntityPacketEvent
import xyz.xenondevs.nova.network.packetHandler
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.item.logic.PacketItems

/**
 * Intercepts outgoing entity packets for [CustomProjectile]s that declare a [ProjectileDisplay],
 * presenting them to clients as `EntityType.ITEM_DISPLAY` entities with aligned flight orientation
 * and per-viewer client-side item stacks.
 */
internal object ProjectilePacketHandler : PacketListener {

    @PacketHandler
    private fun handleAddEntity(event: ClientboundAddEntityPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        val display = custom.meta.display ?: return

        val displayYaw = toDisplayYaw(event.yRot)
        val displayPitch = toDisplayPitch(event.xRot)

        event.type = EntityTypes.ITEM_DISPLAY
        event.data = 0
        event.movement = Vec3.ZERO
        event.yRot = displayYaw
        event.xRot = displayPitch
        event.yHeadRot = displayYaw

        // Emit initial ItemDisplay metadata immediately after the spawn packet on the Netty event loop
        val handler = event.player.packetHandler ?: return
        val entityId = event.id
        val player = event.player
        handler.channel.eventLoop().execute {
            val dataValues = buildItemDisplayData(player, custom, display)
            handler.injectOutgoing(ClientboundSetEntityDataPacket(entityId, dataValues))
        }
    }

    @PacketHandler
    private fun handleSetEntityData(event: ClientboundSetEntityDataPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        val display = custom.meta.display ?: return
        event.packedItems = buildItemDisplayData(event.player, custom, display)
    }

    @PacketHandler
    private fun handleEntityPositionSync(event: ClientboundEntityPositionSyncPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        if (custom.meta.display == null)
            return
        event.yRot = toDisplayYaw(event.yRot)
        event.xRot = toDisplayPitch(event.xRot)
    }

    @PacketHandler
    private fun handleMoveEntityPosRot(event: ClientboundMoveEntityPosRotPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.entityId) ?: return
        if (custom.meta.display == null)
            return
        event.yRot = toDisplayYaw(event.yRot)
        event.xRot = toDisplayPitch(event.xRot)
    }

    @PacketHandler
    private fun handleMoveEntityRot(event: ClientboundMoveEntityRotPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.entityId) ?: return
        if (custom.meta.display == null)
            return
        event.yRot = toDisplayYaw(event.yRot)
        event.xRot = toDisplayPitch(event.xRot)
    }

    @PacketHandler
    private fun handleTeleportEntity(event: ClientboundTeleportEntityPacketEvent) {
        val custom = ProjectileManager.getByEntityId(event.id) ?: return
        if (custom.meta.display == null)
            return
        val change = event.change
        event.change = change.withRotation(
            toDisplayYaw(change.yRot()),
            toDisplayPitch(change.xRot())
        )
    }

    internal fun buildItemDisplayData(
        player: Player,
        custom: CustomProjectile,
        display: ProjectileDisplay
    ): List<SynchedEntityData.DataValue<*>> {
        val baseItem = display.item?.invoke() ?: custom.item.clone()
        val resolvedItem = display.viewerItemResolver?.invoke(player, baseItem) ?: baseItem
        val nmsDisplayStack =
            PacketItems.getClientSideStack(player, resolvedItem.unwrap().copy(), storeServerSideTag = false)

        if (display.inheritVisualComponents && display.item != null) {
            val sourceNms = custom.item.unwrap()
            if (sourceNms.hasFoil() && !nmsDisplayStack.hasFoil()) {
                nmsDisplayStack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
            }
            val dyedColor = sourceNms[DataComponents.DYED_COLOR]
            if (dyedColor != null && !nmsDisplayStack.has(DataComponents.DYED_COLOR)) {
                nmsDisplayStack.set(DataComponents.DYED_COLOR, dyedColor)
            }
        }

        val interpolation = display.interpolationDuration.coerceAtLeast(0)
        return listOf(
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSFORMATION_INTERPOLATION_START_DELTA_TICKS_ID, 0),
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSFORMATION_INTERPOLATION_DURATION_ID, interpolation),
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_POS_ROT_INTERPOLATION_DURATION_ID, interpolation),
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_TRANSLATION_ID, display.translation),
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_SCALE_ID, display.scale),
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_LEFT_ROTATION_ID, display.leftRotation),
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_RIGHT_ROTATION_ID, display.rightRotation),
            SynchedEntityData.DataValue.create(
                NmsDisplay.DATA_BILLBOARD_RENDER_CONSTRAINTS_ID,
                toBillboardId(display.billboard)
            ),
            SynchedEntityData.DataValue.create(NmsDisplay.DATA_VIEW_RANGE_ID, display.viewRange),
            SynchedEntityData.DataValue.create(NmsDisplay.ItemDisplay.DATA_ITEM_STACK_ID, nmsDisplayStack),
            SynchedEntityData.DataValue.create(
                NmsDisplay.ItemDisplay.DATA_ITEM_DISPLAY_ID,
                toItemDisplayContextId(display.displayTransform)
            )
        )
    }

    /**
     * Converts a vanilla projectile's yaw (`atan2(dx, dz)`) to `ItemDisplay` entity yaw (`-atan2(dx, dz)`).
     */
    internal fun toDisplayYaw(projectileYaw: Float): Float = -projectileYaw

    /**
     * Converts a vanilla projectile's pitch (`atan2(dy, horiz)`) to clamped `ItemDisplay` pitch (`-atan2(dy, horiz)`).
     */
    internal fun toDisplayPitch(projectilePitch: Float): Float = clampPitch(-projectilePitch)

    /**
     * Clamps pitch degrees to the valid `[-90, 90]` `ItemDisplay` range.
     */
    internal fun clampPitch(pitch: Float): Float = pitch.coerceIn(-90.0f, 90.0f)

    private fun toBillboardId(billboard: Display.Billboard): Byte = when (billboard) {
        Display.Billboard.FIXED -> NmsDisplay.BillboardConstraints.FIXED.ordinal.toByte()
        Display.Billboard.VERTICAL -> NmsDisplay.BillboardConstraints.VERTICAL.ordinal.toByte()
        Display.Billboard.HORIZONTAL -> NmsDisplay.BillboardConstraints.HORIZONTAL.ordinal.toByte()
        Display.Billboard.CENTER -> NmsDisplay.BillboardConstraints.CENTER.ordinal.toByte()
    }

    private fun toItemDisplayContextId(transform: ItemDisplay.ItemDisplayTransform): Byte = when (transform) {
        ItemDisplay.ItemDisplayTransform.NONE -> ItemDisplayContext.NONE.id
        ItemDisplay.ItemDisplayTransform.THIRDPERSON_LEFTHAND -> ItemDisplayContext.THIRD_PERSON_LEFT_HAND.id
        ItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND -> ItemDisplayContext.THIRD_PERSON_RIGHT_HAND.id
        ItemDisplay.ItemDisplayTransform.FIRSTPERSON_LEFTHAND -> ItemDisplayContext.FIRST_PERSON_LEFT_HAND.id
        ItemDisplay.ItemDisplayTransform.FIRSTPERSON_RIGHTHAND -> ItemDisplayContext.FIRST_PERSON_RIGHT_HAND.id
        ItemDisplay.ItemDisplayTransform.HEAD -> ItemDisplayContext.HEAD.id
        ItemDisplay.ItemDisplayTransform.GUI -> ItemDisplayContext.GUI.id
        ItemDisplay.ItemDisplayTransform.GROUND -> ItemDisplayContext.GROUND.id
        ItemDisplay.ItemDisplayTransform.FIXED -> ItemDisplayContext.FIXED.id
    }

}
