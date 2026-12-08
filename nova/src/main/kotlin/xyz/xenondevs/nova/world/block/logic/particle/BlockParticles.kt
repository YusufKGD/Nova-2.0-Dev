package xyz.xenondevs.nova.world.block.logic.particle

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.core.particles.BlockParticleOption
import net.minecraft.core.particles.ItemParticleOption
import net.minecraft.core.particles.ParticleOptions
import net.minecraft.core.particles.ParticleTypes
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStackTemplate
import net.minecraft.world.item.Items
import net.minecraft.world.level.block.Block as NmsBlock
import net.minecraft.world.level.block.RenderShape
import net.minecraft.world.level.block.state.BlockState as NmsBlockState
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.shapes.CollisionContext
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import xyz.xenondevs.nova.network.send
import xyz.xenondevs.nova.util.MINECRAFT_SERVER
import xyz.xenondevs.nova.util.nmsBlock
import xyz.xenondevs.nova.util.nmsItem
import xyz.xenondevs.nova.util.serverPlayer
import xyz.xenondevs.nova.util.unwrap
import xyz.xenondevs.nova.world.block.NovaBlock
import xyz.xenondevs.nova.world.block.state.model.BackingStateBlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityBlockModelProvider
import xyz.xenondevs.nova.world.block.state.model.DisplayEntityModelProviderManager
import kotlin.random.Random

internal data class HitParticlePlacement(
    val x: Double,
    val y: Double,
    val z: Double,
    val offsetX: Float,
    val offsetY: Float,
    val offsetZ: Float
)

internal data class BreakParticleLayout(
    val x: Double,
    val y: Double,
    val z: Double,
    val offsetX: Float,
    val offsetY: Float,
    val offsetZ: Float,
    val amount: Int
)

internal object BlockParticles {

    private val UNIT_BOX = AABB(0.0, 0.0, 0.0, 1.0, 1.0, 1.0)
    private const val HIT_FACE_MARGIN = 0.08
    private const val BREAK_BROADCAST_RADIUS = 64.0
    private const val SPRINT_BROADCAST_RADIUS = 32.0

    /**
     * Returns `true` if the Minecraft client renders no visible terrain particles for [clientsideState]
     * (e.g. invisible render shape like barrier/air, terrain particles disabled, or a vanilla state
     * whose model was hidden with `nova:block/empty` as `#particle`).
     */
    fun hasInvisibleClientParticles(clientsideState: NmsBlockState): Boolean =
        clientsideState.renderShape == RenderShape.INVISIBLE
                || !clientsideState.shouldSpawnTerrainParticles()
                || DisplayEntityModelProviderManager.isVanillaDisplayModel(clientsideState)

    /**
     * Returns `true` if [state] relies on server-side particles for hitting, breaking, landing,
     * and sprinting because its client-side block model does not emit visible block particles.
     */
    fun needsServerSideParticles(state: NmsBlockState): Boolean {
        if (state.isAir)
            return false

        val novaBlock = state.block as? NovaBlock
        if (novaBlock != null) {
            val modelProvider = novaBlock.modelProviders.get()[state]
                ?: return false
            if (modelProvider is BackingStateBlockModelProvider)
                return false
            return hasInvisibleClientParticles(modelProvider.clientsideBlockState)
        }

        return DisplayEntityModelProviderManager.isVanillaDisplayModel(state)
    }

    /**
     * Resolves the break/landing particle options for [state], falling back cleanly to the block's
     * display entity model item or Nova item so custom blocks never fall back to missing or vanilla particles.
     */
    fun resolveBreakParticle(state: NmsBlockState): ParticleOptions? {
        val novaBlock = state.block as? NovaBlock
        if (novaBlock != null) {
            novaBlock.breakParticles?.let { blockType ->
                val targetState = blockType.nmsBlock.defaultBlockState()
                return if (!hasInvisibleClientParticles(targetState)) {
                    BlockParticleOption(ParticleTypes.BLOCK, targetState)
                } else {
                    resolveVanillaDisplayItemParticle(targetState)
                }
            }

            novaBlock.hitParticles?.let {
                return ItemParticleOption(ParticleTypes.ITEM, it.nmsItem)
            }

            val modelProvider = novaBlock.modelProviders.get()[state]
            if (modelProvider is DisplayEntityBlockModelProvider) {
                modelProvider.info.models.firstOrNull()?.itemStack?.let(::itemParticleOption)?.let { return it }
            }

            novaBlock.item?.get()?.createItemStack()?.let(::itemParticleOption)?.let { return it }
            return null
        }

        if (DisplayEntityModelProviderManager.isVanillaDisplayModel(state)) {
            return resolveVanillaDisplayItemParticle(state)
        }

        return null
    }

    /**
     * Resolves the mining hit / sprint particle options for [state].
     */
    fun resolveHitParticle(state: NmsBlockState): ParticleOptions? {
        val novaBlock = state.block as? NovaBlock
        if (novaBlock != null) {
            novaBlock.hitParticles?.let {
                return ItemParticleOption(ParticleTypes.ITEM, it.nmsItem)
            }

            val modelProvider = novaBlock.modelProviders.get()[state]
            if (modelProvider is DisplayEntityBlockModelProvider) {
                modelProvider.info.models.firstOrNull()?.itemStack?.let(::itemParticleOption)?.let { return it }
            }

            novaBlock.breakParticles?.let { blockType ->
                val targetState = blockType.nmsBlock.defaultBlockState()
                return if (!hasInvisibleClientParticles(targetState)) {
                    BlockParticleOption(ParticleTypes.BLOCK, targetState)
                } else {
                    resolveVanillaDisplayItemParticle(targetState)
                }
            }

            novaBlock.item?.get()?.createItemStack()?.let(::itemParticleOption)?.let { return it }
            return null
        }

        if (DisplayEntityModelProviderManager.isVanillaDisplayModel(state)) {
            return resolveVanillaDisplayItemParticle(state)
        }

        return null
    }

    fun sendHitParticle(
        player: ServerPlayer,
        level: ServerLevel,
        pos: BlockPos,
        direction: Direction,
        state: NmsBlockState
    ) {
        val options = resolveHitParticle(state) ?: return
        val bounds = resolveShapeBounds(level, pos, state)
        val placement = computeHitParticlePlacement(
            bounds.minX, bounds.minY, bounds.minZ,
            bounds.maxX, bounds.maxY, bounds.maxZ,
            direction.stepX, direction.stepY, direction.stepZ
        )
        val packet = ClientboundLevelParticlesPacket(
            options,
            false,
            false,
            pos.x + placement.x,
            pos.y + placement.y,
            pos.z + placement.z,
            placement.offsetX,
            placement.offsetY,
            placement.offsetZ,
            0f,
            1
        )
        player.bukkitEntity.send(packet)
    }

    fun broadcastBreakParticles(
        level: ServerLevel,
        pos: BlockPos,
        state: NmsBlockState,
        excludedPlayer: Player?
    ) {
        val options = resolveBreakParticle(state) ?: return
        val bounds = resolveShapeBounds(level, pos, state)
        val layout = computeBreakParticleLayout(
            bounds.minX, bounds.minY, bounds.minZ,
            bounds.maxX, bounds.maxY, bounds.maxZ
        )
        val packet = ClientboundLevelParticlesPacket(
            options,
            false,
            false,
            pos.x + layout.x,
            pos.y + layout.y,
            pos.z + layout.z,
            layout.offsetX,
            layout.offsetY,
            layout.offsetZ,
            0.1f,
            layout.amount
        )
        MINECRAFT_SERVER.playerList.broadcast(
            excludedPlayer?.serverPlayer,
            pos.x + layout.x,
            pos.y + layout.y,
            pos.z + layout.z,
            BREAK_BROADCAST_RADIUS,
            level.dimension(),
            packet
        )
    }

    @JvmStatic
    fun handleVanillaBreakLevelEvent(level: ServerLevel, pos: BlockPos, data: Int) {
        val state = NmsBlock.BLOCK_STATE_REGISTRY.byId(data) ?: return
        if (state.block !is NovaBlock && DisplayEntityModelProviderManager.isVanillaDisplayModel(state)) {
            broadcastBreakParticles(level, pos, state, excludedPlayer = null)
        }
    }

    @JvmStatic
    fun handleSprintParticle(level: ServerLevel, player: ServerPlayer): Boolean {
        if (!player.onGround())
            return false

        @Suppress("DEPRECATION")
        val onPos = player.onPosLegacy
        val state = level.getBlockStateIfLoaded(onPos) ?: return false
        if (!needsServerSideParticles(state))
            return false

        val options = resolveHitParticle(state) ?: return true

        val width = player.bbWidth.toDouble()
        var x = player.x + (Random.nextDouble() - 0.5) * width
        var z = player.z + (Random.nextDouble() - 0.5) * width
        if (player.blockX != onPos.x)
            x = x.coerceIn(onPos.x.toDouble(), onPos.x + 1.0)
        if (player.blockZ != onPos.z)
            z = z.coerceIn(onPos.z.toDouble(), onPos.z + 1.0)
        val y = player.y + 0.1

        val packet = ClientboundLevelParticlesPacket(
            options,
            false,
            false,
            x,
            y,
            z,
            0.05f,
            0.05f,
            0.05f,
            0.08f,
            1
        )
        MINECRAFT_SERVER.playerList.broadcast(
            null,
            x,
            y,
            z,
            SPRINT_BROADCAST_RADIUS,
            level.dimension(),
            packet
        )
        return true
    }

    internal fun resolveShapeBounds(level: ServerLevel, pos: BlockPos, state: NmsBlockState): AABB {
        val shape = state.getShape(level, pos, CollisionContext.empty())
        if (!shape.isEmpty)
            return shape.bounds()

        val novaBlock = state.block as? NovaBlock
        val extraHitboxes = (novaBlock?.modelProviders?.get()?.get(state) as? DisplayEntityBlockModelProvider)
            ?.info
            ?.extraHitboxes
        if (!extraHitboxes.isNullOrEmpty()) {
            var minX = Double.POSITIVE_INFINITY
            var minY = Double.POSITIVE_INFINITY
            var minZ = Double.POSITIVE_INFINITY
            var maxX = Double.NEGATIVE_INFINITY
            var maxY = Double.NEGATIVE_INFINITY
            var maxZ = Double.NEGATIVE_INFINITY
            for (hitbox in extraHitboxes) {
                minX = minOf(minX, hitbox.minX)
                minY = minOf(minY, hitbox.minY)
                minZ = minOf(minZ, hitbox.minZ)
                maxX = maxOf(maxX, hitbox.maxX)
                maxY = maxOf(maxY, hitbox.maxY)
                maxZ = maxOf(maxZ, hitbox.maxZ)
            }
            return AABB(minX, minY, minZ, maxX, maxY, maxZ)
        }

        return UNIT_BOX
    }

    internal fun computeHitParticlePlacement(
        minX: Double, minY: Double, minZ: Double,
        maxX: Double, maxY: Double, maxZ: Double,
        stepX: Int, stepY: Int, stepZ: Int
    ): HitParticlePlacement {
        val cx = (minX + maxX) * 0.5
        val cy = (minY + maxY) * 0.5
        val cz = (minZ + maxZ) * 0.5

        val x = when {
            stepX > 0 -> maxX + HIT_FACE_MARGIN
            stepX < 0 -> minX - HIT_FACE_MARGIN
            else -> cx
        }
        val y = when {
            stepY > 0 -> maxY + HIT_FACE_MARGIN
            stepY < 0 -> minY - HIT_FACE_MARGIN
            else -> cy
        }
        val z = when {
            stepZ > 0 -> maxZ + HIT_FACE_MARGIN
            stepZ < 0 -> minZ - HIT_FACE_MARGIN
            else -> cz
        }

        val offsetX = if (stepX != 0) 0f else ((maxX - minX) * 0.35).coerceIn(0.05, 0.25).toFloat()
        val offsetY = if (stepY != 0) 0f else ((maxY - minY) * 0.35).coerceIn(0.05, 0.25).toFloat()
        val offsetZ = if (stepZ != 0) 0f else ((maxZ - minZ) * 0.35).coerceIn(0.05, 0.25).toFloat()

        return HitParticlePlacement(x, y, z, offsetX, offsetY, offsetZ)
    }

    internal fun computeBreakParticleLayout(
        minX: Double, minY: Double, minZ: Double,
        maxX: Double, maxY: Double, maxZ: Double
    ): BreakParticleLayout {
        val dx = (maxX - minX).coerceAtLeast(0.0)
        val dy = (maxY - minY).coerceAtLeast(0.0)
        val dz = (maxZ - minZ).coerceAtLeast(0.0)

        val cx = (minX + maxX) * 0.5
        val cy = (minY + maxY) * 0.5
        val cz = (minZ + maxZ) * 0.5

        val offsetX = (dx * 0.3).coerceIn(0.08, 0.35).toFloat()
        val offsetY = (dy * 0.3).coerceIn(0.08, 0.35).toFloat()
        val offsetZ = (dz * 0.3).coerceIn(0.08, 0.35).toFloat()

        val volume = (dx * dy * dz).coerceIn(0.15, 1.0)
        val amount = (volume * 64.0).toInt().coerceIn(12, 64)

        return BreakParticleLayout(cx, cy, cz, offsetX, offsetY, offsetZ, amount)
    }

    private fun resolveVanillaDisplayItemParticle(state: NmsBlockState): ParticleOptions? {
        DisplayEntityModelProviderManager.getVanillaProvider(state)
            ?.info
            ?.models
            ?.firstOrNull()
            ?.itemStack
            ?.let(::itemParticleOption)
            ?.let { return it }

        val item = state.block.asItem()
        return if (item != Items.AIR) ItemParticleOption(ParticleTypes.ITEM, item) else null
    }

    private fun itemParticleOption(stack: ItemStack): ItemParticleOption? {
        val nmsStack = stack.unwrap()
        if (nmsStack.isEmpty)
            return null
        return ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(nmsStack))
    }

}
