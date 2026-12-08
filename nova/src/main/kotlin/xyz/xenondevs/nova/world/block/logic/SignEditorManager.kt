package xyz.xenondevs.nova.world.block.logic

import io.papermc.paper.event.packet.PlayerChunkLoadEvent
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.chat.Component as NmsComponent
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket
import net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket
import net.minecraft.world.item.DyeColor as NmsDyeColor
import net.minecraft.world.level.block.CeilingHangingSignBlock
import net.minecraft.world.level.block.SignBlock as NmsSignBlock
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
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.runTask
import xyz.xenondevs.nova.util.runTaskLater
import xyz.xenondevs.nova.util.serverLevel
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.world.block.behavior.Sign
import xyz.xenondevs.nova.world.block.behavior.SignHostWood
import xyz.xenondevs.nova.world.block.novaTileEntity
import xyz.xenondevs.nova.world.block.tileentity.SignTileEntity
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Manages native Minecraft Sign Editor sessions (`ClientboundOpenSignEditorPacket` +
 * `ServerboundSignUpdatePacketEvent`) and real-sign `ClientboundBlockEntityDataPacket` text sync
 * for custom Nova [SignTileEntity] blocks.
 *
 * When backed by a real vanilla sign block (`Sign.collider()` / `HangingSign.collider()`), the client
 * already holds a genuine sign block of the sign's [SignHostWood] — so opening the editor shows that
 * wood's custom GUI texture (`gui/signs/<wood>.png` / `gui/hanging_signs/<wood>.png`) and the client's
 * native `SignRenderer` renders front & back text directly from `ClientboundBlockEntityDataPacket`.
 */
internal object SignEditorManager : PacketListener, Listener {
    
    private data class ActiveSession(
        val worldName: String,
        val pos: BlockPos,
        val expectedSlot: SignTextSlot
    )
    
    private data class ChunkKey(val worldUid: UUID, val chunkX: Int, val chunkZ: Int)
    
    private val sessions = ConcurrentHashMap<UUID, ActiveSession>()
    private val realSignsByChunk = ConcurrentHashMap<ChunkKey, MutableSet<SignTileEntity>>()
    
    @InternalInit(stage = InternalInitStage.POST_WORLD)
    private fun init() {
        registerPacketListener()
        registerEvents()
    }
    
    fun registerRealSign(tileEntity: SignTileEntity) {
        if (!tileEntity.usesNativeSignBacking()) return
        val block = tileEntity.block
        val key = ChunkKey(block.world.uid, block.x shr 4, block.z shr 4)
        realSignsByChunk.computeIfAbsent(key) { ConcurrentHashMap.newKeySet() }.add(tileEntity)
    }
    
    fun unregisterRealSign(tileEntity: SignTileEntity) {
        val block = tileEntity.block
        val key = ChunkKey(block.world.uid, block.x shr 4, block.z shr 4)
        realSignsByChunk[key]?.let { set ->
            set.remove(tileEntity)
            if (set.isEmpty()) realSignsByChunk.remove(key, set)
        }
    }
    
    fun broadcastSignData(tileEntity: SignTileEntity) {
        if (!tileEntity.isEnabled || !tileEntity.usesNativeSignBacking())
            return
        val packet = createBlockEntityPacket(tileEntity) ?: return
        val block = tileEntity.block
        val chunkX = block.x shr 4
        val chunkZ = block.z shr 4
        for (player in block.world.players) {
            if (player.isChunkSent(block.world.getChunkAt(chunkX, chunkZ))) {
                player.serverPlayer.connection.send(packet)
            }
        }
    }
    
    fun sendSignDataTo(player: Player, tileEntity: SignTileEntity) {
        if (!player.isOnline || !tileEntity.isEnabled || !tileEntity.usesNativeSignBacking())
            return
        val packet = createBlockEntityPacket(tileEntity) ?: return
        player.serverPlayer.connection.send(packet)
    }
    
    fun openEditor(player: Player, tileEntity: SignTileEntity, slot: SignTextSlot) {
        if (!player.isOnline || !tileEntity.isEnabled || tileEntity.isWaxed)
            return
        
        val block = tileEntity.block
        if (player.world != block.world)
            return
        
        val pos = block.nmsPos
        val worldName = block.world.name
        // Enforce vanilla single-editor lock: another player cannot open the editor for the same sign simultaneously
        val lockedByOther = sessions.any { [uid, session] ->
            uid != player.uniqueId && session.worldName == worldName && session.pos == pos
        }
        if (lockedByOther)
            return
        
        // Close any previous pending session for this player and restore its block
        sessions.remove(player.uniqueId)?.let { prev ->
            restoreClientBlock(player, prev.worldName, prev.pos)
        }
        
        val nativeSign = tileEntity.usesNativeSignBacking()
        val hostWood = tileEntity.signBehavior?.hostWood ?: SignHostWood.WARPED
        val editorWood = tileEntity.signBehavior?.editorWood ?: hostWood
        val needsTempState = !nativeSign || editorWood != hostWood
        val signState = if (needsTempState) {
            createTempVanillaSignState(tileEntity, editorWood)
        } else {
            PacketBlocks.getClientSideState(block.blockData.nmsBlockState)
        }
        val bePacket = createBlockEntityPacket(tileEntity, signState) ?: return
        
        sessions[player.uniqueId] = ActiveSession(block.world.name, pos, slot)
        
        val connection = player.serverPlayer.connection
        if (needsTempState) {
            connection.send(ClientboundBlockUpdatePacket(pos, signState))
        }
        connection.send(bePacket)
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
    
    @EventHandler(priority = EventPriority.MONITOR)
    private fun handleChunkLoad(event: PlayerChunkLoadEvent) {
        val chunk = event.chunk
        val key = ChunkKey(chunk.world.uid, chunk.x, chunk.z)
        val signs = realSignsByChunk[key] ?: return
        if (signs.isEmpty()) return
        val player = event.player
        // Send 1 tick after chunk packet so client has created the sign block entities
        runTaskLater(1L) {
            if (!player.isOnline || player.world != chunk.world) return@runTaskLater
            for (sign in signs) {
                if (sign.isEnabled) {
                    sendSignDataTo(player, sign)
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
            if (!player.isOnline)
                return@runTask
            
            val world = Bukkit.getWorld(worldName) ?: return@runTask
            if (player.world != world)
                return@runTask
            
            val block = world.getBlockAt(pos.x, pos.y, pos.z)
            val signTe = block.novaTileEntity as? SignTileEntity
            if (signTe == null || !signTe.isEnabled || signTe.isWaxed) {
                restoreClientBlock(player, worldName, pos)
                return@runTask
            }
            
            if (player.location.distanceSquared(block.location.add(0.5, 0.5, 0.5)) > 144.0) {
                restoreClientBlock(player, worldName, pos)
                return@runTask
            }
            
            val side = if (slot == SignTextSlot.FRONT) Side.FRONT else Side.BACK
            val components = rawLines.map { Component.text(it) }
            val changeEvent = SignChangeEvent(block, player, components, side)
            Bukkit.getPluginManager().callEvent(changeEvent)
            if (changeEvent.isCancelled) {
                restoreClientBlock(player, worldName, pos)
                return@runTask
            }
            
            val serializer = PlainTextComponentSerializer.plainText()
            val updatedLines = List(4) { i ->
                changeEvent.line(i)?.let(serializer::serialize) ?: ""
            }
            val hostWood = signTe.signBehavior?.hostWood ?: SignHostWood.WARPED
            val editorWood = signTe.signBehavior?.editorWood ?: hostWood
            if (!signTe.usesNativeSignBacking() || editorWood != hostWood) {
                restoreClientBlock(player, worldName, pos)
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
        val signTe = block.novaTileEntity as? SignTileEntity
        if (signTe != null && signTe.isEnabled && signTe.usesNativeSignBacking()) {
            sendSignDataTo(player, signTe)
        }
    }
    
    private fun createBlockEntityPacket(
        tileEntity: SignTileEntity,
        signState: BlockState = PacketBlocks.getClientSideState(tileEntity.block.blockData.nmsBlockState)
    ): ClientboundBlockEntityDataPacket? {
        if (signState.block !is NmsSignBlock)
            return null
        val block = tileEntity.block
        val pos = block.nmsPos
        val serverLevel = block.world.serverLevel
        val be: SignBlockEntity = if (tileEntity.isHangingSign) {
            HangingSignBlockEntity(pos, signState)
        } else {
            SignBlockEntity(pos, signState)
        }
        be.setLevel(serverLevel)
        be.setText(toNmsSignText(tileEntity.frontLines, tileEntity.getColor(Side.FRONT), tileEntity.frontGlowing), SignTextSlot.FRONT)
        be.setText(toNmsSignText(tileEntity.backLines, tileEntity.getColor(Side.BACK), tileEntity.backGlowing), SignTextSlot.BACK)
        be.setWaxed(tileEntity.isWaxed)
        return ClientboundBlockEntityDataPacket.create(be)
    }
    
    private fun createTempVanillaSignState(
        tileEntity: SignTileEntity,
        wood: SignHostWood = tileEntity.signBehavior?.editorWood ?: tileEntity.signBehavior?.hostWood ?: SignHostWood.WARPED
    ): BlockState {
        val attachFace = tileEntity.currentAttachFace()
        val facing = tileEntity.currentFacing()
        val cardinal = Sign.toCardinalFace(facing)
        val nmsDir = when (cardinal) {
            BlockFace.EAST -> Direction.EAST
            BlockFace.SOUTH -> Direction.SOUTH
            BlockFace.WEST -> Direction.WEST
            else -> Direction.NORTH
        }
        val rot16 = Sign.faceToRotation16(facing)
        return if (tileEntity.isHangingSign) {
            if (attachFace == FaceAttachable.AttachedFace.WALL) {
                wood.wallHangingBlock.get().nmsBlock.defaultBlockState().setValue(WallHangingSignBlock.FACING, nmsDir)
            } else {
                wood.hangingBlock.get().nmsBlock.defaultBlockState().setValue(CeilingHangingSignBlock.ROTATION, rot16)
            }
        } else {
            if (attachFace == FaceAttachable.AttachedFace.WALL) {
                wood.wallBlock.get().nmsBlock.defaultBlockState().setValue(WallSignBlock.FACING, nmsDir)
            } else {
                wood.standingBlock.get().nmsBlock.defaultBlockState().setValue(StandingSignBlock.ROTATION, rot16)
            }
        }
    }
    
    private fun toNmsSignText(lines: List<String>, dyeColor: DyeColor, glowing: Boolean): SignText {
        val messages = List(4) { i -> NmsComponent.literal(lines.getOrNull(i) ?: "") }
        val nmsDye = NmsDyeColor.entries.firstOrNull { it.name == dyeColor.name } ?: NmsDyeColor.BLACK
        return SignText(messages, messages, nmsDye, glowing)
    }
    
}
