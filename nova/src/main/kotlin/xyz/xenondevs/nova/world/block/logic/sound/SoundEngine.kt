package xyz.xenondevs.nova.world.block.logic.sound

import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.network.protocol.game.ClientboundSoundPacket
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvent
import net.minecraft.sounds.SoundSource
import net.minecraft.sounds.SoundEvents
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.context.BlockPlaceContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.AbstractCauldronBlock
import net.minecraft.world.level.block.Block
import net.minecraft.world.level.block.ButtonBlock
import net.minecraft.world.level.block.ComposterBlock
import net.minecraft.world.level.block.DoorBlock
import net.minecraft.world.level.block.FenceGateBlock
import net.minecraft.world.level.block.FlowerPotBlock
import net.minecraft.world.level.block.LeverBlock
import net.minecraft.world.level.block.NoteBlock
import net.minecraft.world.level.block.ShelfBlock
import net.minecraft.world.level.block.SignBlock
import net.minecraft.world.level.block.SweetBerryBushBlock
import net.minecraft.world.level.block.TrapDoorBlock
import net.minecraft.world.level.block.state.BlockState
import org.bukkit.Sound
import org.bukkit.craftbukkit.CraftSound
import org.bukkit.event.Listener
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.clientbound.ClientboundSoundEntityPacketEvent
import xyz.xenondevs.nova.network.event.clientbound.ClientboundSoundPacketEvent
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.resources.lookup.ResourceLookups
import xyz.xenondevs.nova.util.MINECRAFT_SERVER
import xyz.xenondevs.nova.util.nmsBlockState
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.take
import xyz.xenondevs.nova.world.block.NovaBlock
import xyz.xenondevs.nova.world.block.NovaBlockState
import xyz.xenondevs.nova.world.block.logic.PacketBlocks
import xyz.xenondevs.nova.world.block.sound.SoundGroup
import xyz.xenondevs.nova.world.format.WorldDataManager
import kotlin.random.Random

internal object SoundEngine : Listener, PacketListener {

    @InternalInit(
        stage = PRE_WORLD,
        runAfter = [WorldDataManager::class]
    )
    private fun init() {
        registerEvents()
        registerPacketListener()
    }

    fun overridesSound(sound: String): Boolean {
        return sound.removePrefix("minecraft:") in ResourceLookups.soundOverrides
    }

    fun overridesSound(sound: Sound): Boolean {
        return overridesSound(CraftSound.bukkitToMinecraft(sound))
    }

    fun overridesSound(sound: SoundEvent): Boolean {
        return overridesSound(sound.location.toString())
    }

    @JvmStatic
    fun overridesSound(sound: Holder<SoundEvent>): Boolean {
        val location = sound.unwrap().mapBoth({ it.identifier() }, { it.location }).take()
        return location.namespace == "minecraft" && location.path in ResourceLookups.soundOverrides
    }

    /**
     * Returns `true` if the interacting player should be excluded from a server-broadcast
     * interaction sound (open/close/click) because their client already plays an un-overridden
     * vanilla sound for [state]'s clientside collider.
     *
     * When the collider does not predict a client sound (e.g. `IRON_DOOR` / `IRON_TRAPDOOR`) or
     * its predicted sound is silenced in [ResourceLookups.soundOverrides], this returns `false`
     * so the server sends the configured custom sound to ALL players, including the clicking player.
     */
    fun shouldExcludeInteractingPlayer(state: NovaBlockState, active: Boolean): Boolean {
        val clientsideBlock = PacketBlocks.getClientSideState(state.nmsBlockState).block
        val predictedSound = when (clientsideBlock) {
            is FenceGateBlock -> if (active) clientsideBlock.type.fenceGateOpen() else clientsideBlock.type.fenceGateClose()
            is ButtonBlock -> if (active) clientsideBlock.type.buttonClickOn() else clientsideBlock.type.buttonClickOff()
            is DoorBlock -> if (clientsideBlock.type().canOpenByHand()) {
                if (active) clientsideBlock.type().doorOpen() else clientsideBlock.type().doorClose()
            } else null

            is TrapDoorBlock -> if (clientsideBlock.type.canOpenByHand()) {
                if (active) clientsideBlock.type.trapdoorOpen() else clientsideBlock.type.trapdoorClose()
            } else null

            is LeverBlock -> SoundEvents.LEVER_CLICK
            else -> null
        } ?: return false
        return !overridesSound(predictedSound)
    }

    /**
     * Returns `true` if the server should include [player] when broadcasting a vanilla `BlockItem`
     * placement [sound], because the client skipped local `BlockItem.place()` prediction.
     *
     * This happens whenever [player] places a vanilla block (such as a pressure plate or button)
     * against a [NovaBlock] whose clientside backing state intercepts right-click (e.g. `NoteBlock`,
     * `FenceGateBlock`, `ButtonBlock`, `DoorBlock`, `TrapDoorBlock`, `SignBlock`, `ShelfBlock`,
     * `FlowerPotBlock`, `SweetBerryBushBlock`) while not sneaking, or lacks face sturdiness on the
     * clicked face, or when [sound] itself is overridden in [ResourceLookups.soundOverrides].
     */
    @JvmStatic
    fun shouldIncludePlacingPlayer(
        level: Level,
        player: Player,
        context: BlockPlaceContext,
        sound: SoundEvent
    ): Boolean {
        if (overridesSound(sound))
            return true
        if (context.replacingClickedOnBlock())
            return false

        val clickedFace = context.clickedFace
        val supportPos = context.clickedPos.relative(clickedFace.opposite)
        val supportState = level.getBlockState(supportPos)
        if (supportState.block !is NovaBlock)
            return false

        val clientsideState = PacketBlocks.getClientSideState(supportState)
        if (!player.isSecondaryUseActive && clientsideInterceptsRightClick(clientsideState))
            return true
        if (!clientsideState.isFaceSturdy(level, supportPos, clickedFace))
            return true
        return false
    }

    private fun clientsideInterceptsRightClick(state: BlockState): Boolean =
        when (val block = state.block) {
            is NoteBlock,
            is FenceGateBlock,
            is ButtonBlock,
            is LeverBlock,
            is SignBlock,
            is ShelfBlock,
            is FlowerPotBlock,
            is SweetBerryBushBlock,
            is ComposterBlock,
            is AbstractCauldronBlock -> true

            is DoorBlock -> block.type().canOpenByHand()
            is TrapDoorBlock -> block.type.canOpenByHand()
            else -> false
        }

    @JvmStatic
    fun broadcast(entity: Entity, oldSound: SoundEvent, newSound: SoundEvent, volume: Float, pitch: Float) {
        val level = entity.level()
        val player = if (overridesSound(oldSound)) null else entity as? Player

        level.playSound(
            player,
            entity.x, entity.y, entity.z,
            newSound,
            entity.soundSource,
            volume, pitch
        )
    }

    /**
     * Broadcasts the true break sound for a `levelEvent(2001)` (`PARTICLES_DESTROY_BLOCK`) packet
     * whenever the clientside block's break sound has been silenced by [ResourceLookups.soundOverrides].
     *
     * Resolves the sound group directly from [blockStateId] (the broken state carried in the event
     * payload) rather than reading the world at [pos], because vanilla blocks such as `DoublePlantBlock`
     * (in Creative mode `preventDropFromBottomPart`) replace the block with `AIR` (whose default
     * `SoundType` is `STONE`) *before* emitting `levelEvent(2001)`.
     */
    @JvmStatic
    fun broadcastBreakSoundIfOverridden(level: Level, pos: BlockPos, blockStateId: Int) {
        val serverBlockState = Block.BLOCK_STATE_REGISTRY.byId(blockStateId) ?: return
        if (serverBlockState.isAir)
            return
        val soundGroup = SoundGroup.from(serverBlockState.soundType)
        val clientBlockState = PacketBlocks.getClientSideState(serverBlockState)
        val oldSound = clientBlockState.soundType.breakSound.location.toString()
        val volume = soundGroup.breakVolume
        broadcastIfOverridden(
            level,
            pos.x + 0.5,
            pos.y + 0.5,
            pos.z + 0.5,
            if (volume > 1f) 16.0 * volume else 16.0,
            oldSound,
            soundGroup.breakSound,
            volume,
            soundGroup.breakPitch,
            SoundSource.BLOCKS
        )
    }

    @JvmStatic
    fun broadcastIfOverridden(
        level: Level, x: Double, y: Double, z: Double, radius: Double,
        oldSound: String, newSound: String, volume: Float, pitch: Float, source: SoundSource
    ) {
        if (!overridesSound(oldSound))
            return

        MINECRAFT_SERVER.playerList.broadcast(
            null,
            x, y, z,
            radius,
            level.dimension(),
            ClientboundSoundPacket(
                Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.parse(newSound))),
                source,
                x, y, z,
                volume, pitch,
                Random.nextLong()
            )
        )
    }

    @PacketHandler
    private fun handleSoundPacket(event: ClientboundSoundPacketEvent) {
        val location = event.sound.unwrap().mapBoth({ it.identifier() }, { it.location }).take()
        if (location.namespace == "minecraft" && location.path in ResourceLookups.soundOverrides) {
            event.sound = getNovaSound(location.path)
        }
    }

    @PacketHandler
    private fun handleSoundPacket(event: ClientboundSoundEntityPacketEvent) {
        val location = event.sound.unwrap().mapBoth({ it.identifier() }, { it.location }).take()
        if (location.namespace == "minecraft" && location.path in ResourceLookups.soundOverrides) {
            event.sound = getNovaSound(location.path)
        }
    }

    private fun getNovaSound(path: String): Holder<SoundEvent> =
        Holder.direct(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("nova", path)))

}