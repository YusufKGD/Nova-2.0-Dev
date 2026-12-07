package xyz.xenondevs.nova.world.block.logic

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component as NmsComponent
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket
import net.minecraft.world.item.DyeColor as NmsDyeColor
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.CeilingHangingSignBlock
import net.minecraft.world.level.block.StandingSignBlock
import net.minecraft.world.level.block.WallHangingSignBlock
import net.minecraft.world.level.block.WallSignBlock
import net.minecraft.world.level.block.entity.HangingSignBlockEntity
import net.minecraft.world.level.block.entity.SignBlockEntity
import net.minecraft.world.level.block.entity.SignText
import net.minecraft.world.level.block.entity.SignTextSlot
import net.minecraft.world.level.block.state.BlockState
import org.bukkit.Bukkit
import org.bukkit.DyeColor
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.sign.Side
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.SignChangeEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerQuitEvent
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.initialize.InternalInitStage
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.network.event.serverbound.ServerboundSignUpdatePacketEvent
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTask
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.world.block.novaTileEntity
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.ATTACH_FACE
import xyz.xenondevs.nova.world.block.state.property.DefaultBlockStateProperties.FACING_HORIZONTAL
import xyz.xenondevs.nova.world.block.tileentity.SignTileEntity
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages native Minecraft Sign Editor sessions (`ClientboundOpenSignEditorPacket` +
 * `ServerboundSignUpdatePacketEvent`) for custom Nova [SignTileEntity] blocks.
 *
 * Sends a temporary client-only vanilla sign block state + `SignBlockEntity` data strictly to the
 * editing player so the client opens the authentic vanilla `SignEditScreen` or `HangingSignEditScreen`
 * pre-populated with existing text, intercepts the resulting `ServerboundSignUpdatePacket`, fires
 * Bukkit's [SignChangeEvent], updates [SignTileEntity], and restores the client's block state.
 */
@InternalInit(stage = InternalInitStage.POST_WORLD)
internal object SignEditorManager : PacketListener, Listener {
    
    private data class ActiveSession(
        val worldName: String,
        val pos: BlockPos,
        val expectedSlot: SignTextSlot
    )
    
    private val sessions = ConcurrentHashMap<UUID, ActiveSession>()
    
    private fun init() {
        registerPacketListener()
        registerEvents()
    }
    
    fun openEditor(player: Player, tileEntity: SignTileEntity, slot: SignTextSlot) {
        if (!player.isOnline || !tileEntity.isEnabled || tileEntity.isWaxed)
            return
        
        val block = tileEntity.block
        if (player.world != block.world)
            return
        
        // Close any previous pending session for this player and restore its block
        sessions.remove(player.uniqueId)?.let { prev ->
            restoreClientBlock(player, prev.worldName, prev.pos)
        }
        
        val pos = block.nmsPos
        val tempState = createTempVanillaSignState(tileEntity)
        val serverLevel = block.world.serverLevel
        val tempBe: SignBlockEntity = if (tileEntity.isHangingSign) {
            HangingSignBlockEntity(pos, tempState)
        } else {
            SignBlockEntity(pos, tempState)
        }
        tempBe.setLevel(serverLevel)
        tempBe.setText(toNmsSignText(tileEntity.frontLines, tileEntity.getColor(Side.FRONT), tileEntity.frontGlowing), SignTextSlot.FRONT)
        tempBe.setText(toNmsSignText(tileEntity.backLines, tileEntity.getColor(Side.BACK), tileEntity.backGlowing), SignTextSlot.BACK)
        tempBe.setWaxed(false)
        
        sessions[player.uniqueId] = ActiveSession(block.world.name, pos, slot)
        
        val connection = player.serverPlayer.connection
        connection.send(ClientboundBlockUpdatePacket(pos, tempState))
        connection.send(ClientboundBlockEntityDataPacket.create(tempBe))
        connection.send(ClientboundOpenSignEditorPacket(pos, slot))
    }
    
    fun closeEditorsFor(block: Block) {
        val worldName = block.world.name
        val pos = block.nmsPos
        val iterator = sessions.entries.iterator()
        while (iterator.hasNext()) {
            val [playerId, session] = iterator.next()
            if (session.worldName == worldName && session.pos == pos) {
                iterator.remove()
                Bukkit.getPlayer(playerId)?.let { player ->
                    restoreClientBlock(player, worldName, pos)
                }
            }
        }
    }
    
    @PacketHandler(priority = EventPriority.HIGHEST)
    private fun handleSignUpdate(event: ServerboundSignUpdatePacketEvent) {
        val player = event.player
        val session = sessions[player.uniqueId] ?: return
        if (session.pos != event.pos)
            return
        
        event.isCancelled = true
        sessions.remove(player.uniqueId)
        
        val rawLines = List(4) { i -> event.lines.getOrNull(i) ?: "" }
        val slot = event.slot
        val worldName = session.worldName
        val pos = session.pos
        
        runTask {
            restoreClientBlock(player, worldName, pos)
            if (!player.isOnline)
                return@runTask
            
            val world = Bukkit.getWorld(worldName) ?: return@runTask
            if (player.world != world)
                return@runTask
            
            val block = world.getBlockAt(pos.x, pos.y, pos.z)
            val signTe = block.novaTileEntity as? SignTileEntity ?: return@runTask
            if (!signTe.isEnabled || signTe.isWaxed)
                return@runTask
            
            if (player.location.distanceSquared(block.location.add(0.5, 0.5, 0.5)) > 144.0)
                return@runTask
            
            val side = if (slot == SignTextSlot.FRONT) Side.FRONT else Side.BACK
            val components = rawLines.map { Component.text(it) }
            val changeEvent = SignChangeEvent(block, player, components, side)
            Bukkit.getPluginManager().callEvent(changeEvent)
            if (changeEvent.isCancelled)
                return@runTask
            
            val serializer = PlainTextComponentSerializer.plainText()
            val updatedLines = List(4) { i ->
                changeEvent.line(i)?.let(serializer::serialize) ?: ""
            }
            signTe.setLines(side, updatedLines)
        }
    }
    
    @EventHandler
    private fun handleQuit(event: PlayerQuitEvent) {
        sessions.remove(event.player.uniqueId)
    }
    
    @EventHandler
    private fun handleWorldChange(event: PlayerChangedWorldEvent) {
        sessions.remove(event.player.uniqueId)
    }
    
    private fun restoreClientBlock(player: Player, worldName: String, pos: BlockPos) {
        if (!player.isOnline || player.world.name != worldName)
            return
        val world: World = Bukkit.getWorld(worldName) ?: return
        val block = world.getBlockAt(pos.x, pos.y, pos.z)
        val clientState = PacketBlocks.getClientSideState(block.blockData.nmsBlockState)
        player.serverPlayer.connection.send(ClientboundBlockUpdatePacket(pos, clientState))
    }
    
    private fun createTempVanillaSignState(tileEntity: SignTileEntity): BlockState {
        val attachFace = tileEntity.blockState[ATTACH_FACE]
            ?: if (tileEntity.isHangingSign) FaceAttachable.AttachedFace.CEILING else FaceAttachable.AttachedFace.FLOOR
        val facing = tileEntity.blockState[FACING_HORIZONTAL] ?: BlockFace.NORTH
        val nmsDir = when (facing) {
            BlockFace.EAST -> Direction.EAST
            BlockFace.SOUTH -> Direction.SOUTH
            BlockFace.WEST -> Direction.WEST
            else -> Direction.NORTH
        }
        val rot16 = when (facing) {
            BlockFace.SOUTH -> 0
            BlockFace.WEST -> 4
            BlockFace.NORTH -> 8
            BlockFace.EAST -> 12
            else -> 0
        }
        return if (tileEntity.isHangingSign) {
            if (attachFace == FaceAttachable.AttachedFace.WALL) {
                Blocks.OAK_WALL_HANGING_SIGN.defaultBlockState().setValue(WallHangingSignBlock.FACING, nmsDir)
            } else {
                Blocks.OAK_HANGING_SIGN.defaultBlockState().setValue(CeilingHangingSignBlock.ROTATION, rot16)
            }
        } else {
            if (attachFace == FaceAttachable.AttachedFace.WALL) {
                Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, nmsDir)
            } else {
                Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot16)
            }
        }
    }
    
    private fun toNmsSignText(lines: List<String>, dyeColor: DyeColor, glowing: Boolean): SignText {
        val messages = List(4) { i -> NmsComponent.literal(lines.getOrNull(i) ?: "") }
        val nmsDye = NmsDyeColor.entries.firstOrNull { it.name == dyeColor.name } ?: NmsDyeColor.BLACK
        return SignText(messages, messages, nmsDye, glowing)
    }
    
}
