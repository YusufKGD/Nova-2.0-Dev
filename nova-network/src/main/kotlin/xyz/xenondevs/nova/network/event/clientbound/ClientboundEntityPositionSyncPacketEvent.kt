package xyz.xenondevs.nova.network.event.clientbound

import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.world.entity.PositionPath
import org.bukkit.entity.Player
import xyz.xenondevs.nova.network.event.PlayerPacketEvent

class ClientboundEntityPositionSyncPacketEvent(
    player: Player,
    packet: ClientboundEntityPositionSyncPacket
) : PlayerPacketEvent<ClientboundEntityPositionSyncPacket>(player, packet) {
    
    var id: Int = packet.id
        set(value) {
            field = value
            changed = true
        }
    
    var position: PositionPath = packet.position
        set(value) {
            field = value
            changed = true
        }
    
    var yRot: Float = packet.yRot
        set(value) {
            field = value
            changed = true
        }
    
    var xRot: Float = packet.xRot
        set(value) {
            field = value
            changed = true
        }
    
    var onGround: Boolean = packet.onGround
        set(value) {
            field = value
            changed = true
        }
    
    override fun buildChangedPacket(): ClientboundEntityPositionSyncPacket =
        ClientboundEntityPositionSyncPacket(id, position, yRot, xRot, onGround)
    
}
