package xyz.xenondevs.nova.world.block.logic.breaking

import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData.customModelData
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket.AttributeSnapshot
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.level.block.entity.BlockEntity
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.shapes.CollisionContext
import org.bukkit.SoundCategory
import org.bukkit.block.Block
import org.bukkit.entity.Display.Brightness
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.world.WorldUnloadEvent
import org.bukkit.inventory.ItemStack
import org.joml.Vector3f
import xyz.xenondevs.commons.provider.MutableProvider
import xyz.xenondevs.commons.provider.mutableProvider
import xyz.xenondevs.commons.provider.provider
import xyz.xenondevs.invui.dsl.itemProvider
import xyz.xenondevs.invui.item.ItemProvider
import xyz.xenondevs.nova.context.Context
import xyz.xenondevs.nova.context.intention.BlockBreak
import xyz.xenondevs.nova.context.intention.ImplicitIntentions
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.network.event.PacketHandler
import xyz.xenondevs.nova.network.event.PacketListener
import xyz.xenondevs.nova.network.event.clientbound.ClientboundUpdateAttributesPacketEvent
import xyz.xenondevs.nova.network.event.registerPacketListener
import xyz.xenondevs.nova.network.send
import xyz.xenondevs.nova.packetentity.PacketItemDisplay
import xyz.xenondevs.nova.packetentity.packetItemDisplay
import xyz.xenondevs.nova.packetentity.transform
import xyz.xenondevs.nova.util.asBukkitCopy
import xyz.xenondevs.nova.util.exec
import xyz.xenondevs.nova.util.novaSoundGroup
import xyz.xenondevs.nova.util.playSound
import xyz.xenondevs.nova.util.nmsPos
import xyz.xenondevs.nova.util.registerEvents
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.toBlock
import xyz.xenondevs.nova.world.block.NovaBlock
import xyz.xenondevs.nova.world.block.NovaBlockStateImpl
import xyz.xenondevs.nova.world.block.NovaTileEntityProxy
import xyz.xenondevs.nova.world.block.clientsideBlockState
import xyz.xenondevs.nova.world.block.logic.particle.BlockParticles
import xyz.xenondevs.nova.world.block.logic.sound.SoundEngine
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelData
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityModelProviderManager
import xyz.xenondevs.nova.world.item.DefaultBlockOverlays
import java.util.UUID
import java.util.function.Supplier
import net.minecraft.world.item.ItemStack as NmsItemStack
import net.minecraft.world.level.block.state.BlockState as NmsBlockState

internal object BlockBreaking : Listener, PacketListener {

    internal const val OVERLAY_INFLATE = 0.008f
    internal const val MAX_OVERLAY_BOXES = 4
    internal const val MAX_LINKED_STATE_OVERLAYS = 256
    private val UNIT_BOX = AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)

    private val displayBreakers = HashMap<Int, ActiveBreakOverlay>()

    @InternalInit(stage = PRE_WORLD)
    private fun init() {
        registerEvents()
        registerPacketListener()
    }

    fun getDestroyProgress(player: Player): Double? {
        val gameMode = player.serverPlayer.gameMode
        if (!gameMode.isDestroyingBlock)
            return null

        val ticksSpent = gameMode.gameTicks - gameMode.destroyProgressStart
        if (ticksSpent < 0)
            return 0.0

        val level = player.serverPlayer.level()
        val state = level.getBlockStateIfLoaded(gameMode.destroyPos)
            ?: return null

        return (state.getDestroyProgress(player.serverPlayer, level, gameMode.destroyPos) * (ticksSpent + 1))
            .toDouble()
            .coerceIn(0.0, 1.0)
    }

    @JvmStatic
    fun handleDestroyBlockProgress(level: ServerLevel, id: Int, pos: BlockPos, progress: Int): Boolean {
        val block = pos.toBlock(level.world)
        val state = level.getBlockStateIfLoaded(pos)
        val novaBlock = state?.block as? NovaBlock

        if (progress in 0..9 && state != null) {
            if (novaBlock != null && !novaBlock.showBreakAnimation) {
                clearOverlay(id)
                sendSelfBreakStage(level, id, pos, -1)
                return true
            }

            val targets = resolveBreakTargets(level, block, pos, state, novaBlock)
            val entityTargets = ArrayList<EntityBreakTarget>()
            val extraStatePositions = ArrayList<BlockPos>()
            var primaryIsEntityBacked = false

            for ([targetPos, targetState] in targets) {
                val displayProvider = resolveDisplayProvider(targetState)
                if (displayProvider != null) {
                    if (targetPos == pos)
                        primaryIsEntityBacked = true
                    entityTargets += EntityBreakTarget(
                        targetPos,
                        targetPos.toBlock(level.world),
                        targetState,
                        displayProvider
                    )
                } else if (targetPos != pos && extraStatePositions.size < MAX_LINKED_STATE_OVERLAYS) {
                    extraStatePositions += targetPos
                }
            }

            if (entityTargets.isNotEmpty() || extraStatePositions.isNotEmpty()) {
                var overlay = displayBreakers[id]
                if (overlay == null || overlay.level != level || overlay.primaryPos != pos || overlay.targetStates != targets) {
                    overlay?.stop()
                    overlay = createOverlay(level, id, pos, targets, entityTargets, extraStatePositions, progress)
                    displayBreakers[id] = overlay
                } else {
                    overlay.updateStage(progress)
                }

                if (primaryIsEntityBacked)
                    return true

                sendSelfBreakStage(level, id, pos, progress)
                return false
            }
        }

        clearOverlay(id)
        sendSelfBreakStage(level, id, pos, if (progress in 0..9) progress else -1)
        return false
    }

    private fun resolveBreakTargets(
        level: ServerLevel,
        primaryBlock: Block,
        primaryPos: BlockPos,
        primaryState: NmsBlockState,
        novaBlock: NovaBlock?
    ): Map<BlockPos, NmsBlockState> {
        val targets = LinkedHashMap<BlockPos, NmsBlockState>()
        targets[primaryPos] = primaryState
        if (novaBlock == null)
            return targets

        val linkedBlocks = novaBlock.getLinkedBlocks(primaryBlock, NovaBlockStateImpl(primaryState))
        for (linked in linkedBlocks) {
            if (linked.world != level.world)
                continue
            val linkedPos = linked.nmsPos
            if (linkedPos in targets)
                continue
            val linkedState = level.getBlockStateIfLoaded(linkedPos) ?: continue
            if (linkedState.isAir)
                continue
            val linkedNova = linkedState.block as? NovaBlock
            if (linkedNova != null && !linkedNova.showBreakAnimation)
                continue
            targets[linkedPos] = linkedState
        }
        return targets
    }

    private fun createOverlay(
        level: ServerLevel,
        breakerEntityId: Int,
        primaryPos: BlockPos,
        targetStates: Map<BlockPos, NmsBlockState>,
        entityTargets: List<EntityBreakTarget>,
        extraStatePositions: List<BlockPos>,
        initialStage: Int
    ): ActiveBreakOverlay {
        val partModels = entityTargets.map { target ->
            val models = target.provider.info.models.filter { it.breakOverlayModel != null }
            if (models.isEmpty()) {
                emptyList()
            } else {
                val brightness = target.provider.sampleBrightness(level, target.pos)
                models.map { model -> ModelOverlaySpec(target.block, model, brightness) }
            }
        }
        val [selectedModels, selectedBoxes] = selectMultiblockDisplayMode(
            partModels = partModels,
            partBoxes = if (partModels.any { it.isNotEmpty() }) {
                emptyList()
            } else {
                entityTargets.map { target ->
                    val brightness = target.provider.sampleBrightness(level, target.pos)
                    resolveOverlayBoxes(level, target.pos, target.state, target.provider).map { box ->
                        BoxOverlaySpec(target.block, box, brightness)
                    }
                }
            }
        )
        return ActiveBreakOverlay.create(
            level = level,
            breakerEntityId = breakerEntityId,
            primaryPos = primaryPos,
            targetStates = targetStates,
            modelSpecs = selectedModels,
            boxSpecs = selectedBoxes,
            extraStatePositions = extraStatePositions,
            initialStage = initialStage
        )
    }

    private fun resolveDisplayProvider(state: NmsBlockState): DisplayEntityBlockModelProvider? {
        val novaBlock = state.block as? NovaBlock
        if (novaBlock != null)
            return novaBlock.modelProviders.get()[state] as? DisplayEntityBlockModelProvider
        return DisplayEntityModelProviderManager.getVanillaProvider(state)
    }

    private fun resolveOverlayBoxes(
        level: ServerLevel,
        pos: BlockPos,
        state: NmsBlockState,
        provider: DisplayEntityBlockModelProvider
    ): List<AABB> {
        val shape = state.getShape(level, pos, CollisionContext.empty())
        if (!shape.isEmpty) {
            val boxes = shape.toAabbs()
            return selectOverlayBoxes(boxes, shape.bounds())
        }
        val extraHitboxes = provider.info.extraHitboxes
        if (extraHitboxes.isNotEmpty()) {
            val boxes = extraHitboxes.map { AABB(it.minX, it.minY, it.minZ, it.maxX, it.maxY, it.maxZ) }
            val bounds = BlockParticles.resolveShapeBounds(level, pos, state)
            return selectOverlayBoxes(boxes, bounds)
        }
        return listOf(UNIT_BOX)
    }

    internal fun <T> selectOverlayBoxes(boxes: List<T>, fallbackBounds: T): List<T> =
        if (boxes.isNotEmpty() && boxes.size <= MAX_OVERLAY_BOXES) boxes else listOf(fallbackBounds)

    /**
     * Selects model-shaped break overlays across all entity-backed parts of a multi-block structure when
     * any part has generated model overlays (suppressing fallback hitbox cubes on empty filler parts),
     * falling back to hitbox boxes only when no part has model-shaped overlays.
     */
    internal fun <M, B> selectMultiblockDisplayMode(
        partModels: List<List<M>>,
        partBoxes: List<List<B>>
    ): Pair<List<M>, List<B>> {
        val models = partModels.flatten()
        if (models.isNotEmpty())
            return models to emptyList()
        return emptyList<M>() to partBoxes.flatten()
    }

    /**
     * Computes a synthetic breaker entity ID for linked state-backed multi-block parts that never
     * collides with real Minecraft entity IDs (`>= 1`), `id.inv()`, other breakers, or sibling indices.
     */
    internal fun syntheticBreakId(breakerEntityId: Int, linkedIndex: Int): Int =
        Int.MIN_VALUE + ((breakerEntityId and 0xFFFF) shl 8) + (linkedIndex and 0xFF)

    internal fun computeOverlayTransform(
        minX: Double, minY: Double, minZ: Double,
        maxX: Double, maxY: Double, maxZ: Double
    ): Pair<Vector3f, Vector3f> {
        val translation = Vector3f(
            ((minX + maxX) * 0.5 - 0.5).toFloat(),
            ((minY + maxY) * 0.5 - 0.5).toFloat(),
            ((minZ + maxZ) * 0.5 - 0.5).toFloat()
        )
        val scale = Vector3f(
            ((maxX - minX).coerceAtLeast(0.0)).toFloat() + OVERLAY_INFLATE,
            ((maxY - minY).coerceAtLeast(0.0)).toFloat() + OVERLAY_INFLATE,
            ((maxZ - minZ).coerceAtLeast(0.0)).toFloat() + OVERLAY_INFLATE
        )
        return translation to scale
    }

    private fun clearOverlay(id: Int) {
        displayBreakers.remove(id)?.stop()
    }

    private fun sendSelfBreakStage(level: ServerLevel, id: Int, pos: BlockPos, progress: Int) {
        val breaker = level.getEntity(id) as? ServerPlayer ?: return
        breaker.connection.send(ClientboundBlockDestructionPacket(id.inv(), pos, progress))
    }

    @JvmStatic
    fun handleBreakTickEffects(
        player: ServerPlayer,
        level: ServerLevel,
        pos: BlockPos,
        direction: Direction,
        state: NmsBlockState,
        ticksSpent: Int
    ) {
        val block = pos.toBlock(level.world)
        val clientsideState = block.clientsideBlockState

        if (ticksSpent % 4 == 0 && SoundEngine.overridesSound(clientsideState.soundGroup.hitSound)) {
            val soundGroup = block.novaSoundGroup
            block.playSound(soundGroup.hitSound, SoundCategory.BLOCKS, soundGroup.hitVolume, soundGroup.hitPitch)
        }

        if (BlockParticles.needsServerSideParticles(state)) {
            BlockParticles.sendHitParticle(player, level, pos, direction, state)
        }
    }

    @JvmStatic
    fun <T> runWithBreakContext(
        level: ServerLevel,
        pos: BlockPos,
        player: ServerPlayer,
        state: NmsBlockState,
        blockEntity: BlockEntity?,
        nmsTool: NmsItemStack,
        blockDrops: Boolean,
        blockStorageDrops: Boolean,
        action: Supplier<T>
    ): T {
        val bukkitPlayer = player.bukkitEntity
        val tool = nmsTool.takeUnless { it.isEmpty }?.asBukkitCopy()
        val ctxBuilder = Context.intention(BlockBreak)
            .param(BlockBreak.BLOCK, pos.toBlock(level.world))
            .param(BlockBreak.SOURCE_ENTITY, bukkitPlayer)
            .param(BlockBreak.TOOL_ITEM_STACK, tool)
            .param(BlockBreak.HELD_ITEM_STACK, tool)
            .param(BlockBreak.TILE_ENTITY_NOVA, (blockEntity as? NovaTileEntityProxy)?.tileEntity)
            .param(BlockBreak.BLOCK_DROPS, blockDrops)
            .param(BlockBreak.BLOCK_STORAGE_DROPS, blockStorageDrops)
        if (state.block is NovaBlock)
            ctxBuilder.param(BlockBreak.BLOCK_STATE, NovaBlockStateImpl(state))
        return ScopedValue.where(ImplicitIntentions.BLOCK_BREAK, ctxBuilder.build()).exec(action::get)
    }

    @PacketHandler
    private fun handleAttributes(event: ClientboundUpdateAttributesPacketEvent) {
        if (event.player.entityId != event.entityId)
            return

        event.values = event.values.map {
            if (it.attribute.value() == Attributes.BLOCK_BREAK_SPEED.value())
                AttributeSnapshot(it.attribute, 0.0, emptyList())
            else it
        }
    }

    @EventHandler
    private fun handleJoin(event: PlayerJoinEvent) {
        val player = event.player
        player.send(
            ClientboundUpdateAttributesPacket(
                player.entityId,
                listOf(AttributeSnapshot(Attributes.BLOCK_BREAK_SPEED, 0.0, emptyList()))
            )
        )
    }

    @EventHandler(priority = EventPriority.LOWEST)
    private fun handleQuit(event: PlayerQuitEvent) {
        val serverPlayer = event.player.serverPlayer
        val gameMode = serverPlayer.gameMode
        if (gameMode.isDestroyingBlock)
            gameMode.abortDestroyBlock(gameMode.destroyPos, 0)
        clearOverlay(serverPlayer.id)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    private fun handleWorldUnload(event: WorldUnloadEvent) {
        displayBreakers.values.removeIf { overlay ->
            if (overlay.level.world == event.world) {
                overlay.stop()
                return@removeIf true
            }
            false
        }
    }

}

private class EntityBreakTarget(
    val pos: BlockPos,
    val block: Block,
    val state: NmsBlockState,
    val provider: DisplayEntityBlockModelProvider
)

private class ModelOverlaySpec(
    val block: Block,
    val model: DisplayEntityBlockModelData.Model,
    val brightness: Brightness?
)

private class BoxOverlaySpec(
    val block: Block,
    val box: AABB,
    val brightness: Brightness?
)

private class ActiveBreakOverlay(
    val level: ServerLevel,
    private val breakerEntityId: Int,
    val primaryPos: BlockPos,
    val targetStates: Map<BlockPos, NmsBlockState>,
    _breakStage: MutableProvider<Int>,
    private val itemDisplays: List<PacketItemDisplay>,
    private val extraStatePositions: List<BlockPos>
) {

    private var breakStage by _breakStage
    private val notifiedPlayers = HashSet<UUID>()

    fun updateStage(progress: Int) {
        breakStage = progress
        if (extraStatePositions.isNotEmpty())
            broadcastStateProgress(progress)
    }

    fun stop() {
        itemDisplays.forEach { it.despawn() }
        if (extraStatePositions.isNotEmpty() && notifiedPlayers.isNotEmpty()) {
            val playerList = level.server.playerList
            for (uuid in notifiedPlayers) {
                val player = playerList.getPlayer(uuid) ?: continue
                for (index in extraStatePositions.indices) {
                    val syntheticId = BlockBreaking.syntheticBreakId(breakerEntityId, index)
                    player.connection.send(
                        ClientboundBlockDestructionPacket(
                            syntheticId,
                            extraStatePositions[index],
                            -1
                        )
                    )
                }
            }
            notifiedPlayers.clear()
        }
    }

    private fun broadcastStateProgress(progress: Int) {
        for (player in level.players()) {
            for (index in extraStatePositions.indices) {
                val targetPos = extraStatePositions[index]
                val dx = targetPos.x.toDouble() - player.x
                val dy = targetPos.y.toDouble() - player.y
                val dz = targetPos.z.toDouble() - player.z
                if (dx * dx + dy * dy + dz * dz < 1024.0) {
                    val syntheticId = BlockBreaking.syntheticBreakId(breakerEntityId, index)
                    player.connection.send(ClientboundBlockDestructionPacket(syntheticId, targetPos, progress))
                    notifiedPlayers += player.uuid
                }
            }
        }
    }

    companion object {
        private val items = (0..9).map { stage ->
            itemProvider(DefaultBlockOverlays.BREAK_STAGE_OVERLAY) {
                data[DataComponentTypes.CUSTOM_MODEL_DATA] by customModelData().addFloat(stage.toFloat()).build()
            }.map(ItemProvider::get)
        }

        fun create(
            level: ServerLevel,
            breakerEntityId: Int,
            primaryPos: BlockPos,
            targetStates: Map<BlockPos, NmsBlockState>,
            modelSpecs: List<ModelOverlaySpec>,
            boxSpecs: List<BoxOverlaySpec>,
            extraStatePositions: List<BlockPos>,
            initialStage: Int
        ): ActiveBreakOverlay {
            val stage = mutableProvider(initialStage)
            val displays = if (modelSpecs.isNotEmpty()) {
                modelSpecs.map { spec ->
                    val stageItems = (0..9).map { s -> spec.model.breakOverlayItemStack(s) ?: ItemStack.empty() }
                    val overlayTransform = spec.model.breakOverlayTransform()
                    packetItemDisplay {
                        location by spec.block.location.add(.5, .5, .5)
                        metadata {
                            itemStack by stage.map { stageItems.getOrNull(it) ?: ItemStack.empty() }
                            if (spec.brightness != null)
                                brightnessOverride by spec.brightness
                        }
                    }.apply {
                        metadata.transform = overlayTransform
                        spawn()
                    }
                }
            } else {
                boxSpecs.map { spec ->
                    val [overlayTranslation, overlayScale] = BlockBreaking.computeOverlayTransform(
                        spec.box.minX, spec.box.minY, spec.box.minZ,
                        spec.box.maxX, spec.box.maxY, spec.box.maxZ
                    )
                    packetItemDisplay {
                        location by spec.block.location.add(.5, .5, .5)
                        metadata {
                            itemStack by stage.flatMap { items.getOrNull(it) ?: provider(ItemStack.empty()) }
                            translation by overlayTranslation
                            scale by overlayScale
                            if (spec.brightness != null)
                                brightnessOverride by spec.brightness
                        }
                    }.apply { spawn() }
                }
            }
            return ActiveBreakOverlay(
                level, breakerEntityId, primaryPos, targetStates, stage, displays, extraStatePositions
            ).apply {
                if (extraStatePositions.isNotEmpty())
                    broadcastStateProgress(initialStage)
            }
        }
    }

}
