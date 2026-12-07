package xyz.xenondevs.nova.resources.builder.layout.block

import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import net.kyori.adventure.key.Key
import org.bukkit.block.BlockType
import org.bukkit.block.data.AnaloguePowerable
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Directional
import org.bukkit.block.data.MultipleFacing
import org.bukkit.block.data.Orientable
import org.bukkit.block.data.Powerable
import org.bukkit.block.data.Waterlogged
import org.bukkit.block.data.type.Fence as BukkitFence
import org.bukkit.block.data.type.Gate as BukkitGate
import org.bukkit.block.data.type.Lantern as BukkitLantern
import org.bukkit.block.data.type.Stairs as BukkitStairs
import org.bukkit.block.data.type.Switch as BukkitSwitch
import org.bukkit.block.data.type.Wall as BukkitWall
import xyz.xenondevs.nova.LOGGER
import xyz.xenondevs.nova.config.MAIN_CONFIG
import xyz.xenondevs.nova.config.optionalEntry
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.BlockTypeEntries
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolves configurable craftable vanilla backing blocks from `config.yml` under
 * `resource_pack.generation.backing_blocks`, falling back to Minecraft 26.3
 * zero-worldgen audited defaults if unset or invalid.
 */
internal object BackingBlockConfig {

    private val warnedKeys = ConcurrentHashMap.newKeySet<String>()

    fun stairs(): BukkitStairs =
        resolveBlockData("stairs", BlockTypeEntries.END_STONE_BRICK_STAIRS, BukkitStairs::class.java)

    fun fence(): BukkitFence =
        resolveBlockData("fence", BlockTypeEntries.CRIMSON_FENCE, BukkitFence::class.java)

    fun fenceGate(): BukkitGate =
        resolveBlockData("fence_gate", BlockTypeEntries.CRIMSON_FENCE_GATE, BukkitGate::class.java)

    fun wall(): BukkitWall =
        resolveBlockData("wall", BlockTypeEntries.END_STONE_BRICK_WALL, BukkitWall::class.java)

    fun button(): BukkitSwitch =
        resolveBlockData("button", BlockTypeEntries.CRIMSON_BUTTON, BukkitSwitch::class.java)

    fun pressurePlate(): Powerable =
        resolveBlockData("pressure_plate", BlockTypeEntries.CRIMSON_PRESSURE_PLATE, Powerable::class.java)

    fun weightedPressurePlate(): AnaloguePowerable =
        resolveBlockData(
            "weighted_pressure_plate",
            BlockTypeEntries.HEAVY_WEIGHTED_PRESSURE_PLATE,
            AnaloguePowerable::class.java
        )

    fun pane(): MultipleFacing =
        resolveBlockData(
            "pane",
            BlockTypeEntries.WAXED_WEATHERED_COPPER_BARS,
            MultipleFacing::class.java
        ) { it is Waterlogged }

    fun lantern(): BukkitLantern =
        resolveBlockData("lantern", BlockTypeEntries.WAXED_WEATHERED_COPPER_LANTERN, BukkitLantern::class.java)

    fun directionalRod(): Directional =
        resolveBlockData("directional_rod", BlockTypeEntries.WAXED_WEATHERED_LIGHTNING_ROD, Directional::class.java)

    fun chain(): Orientable =
        resolveBlockData("chain", BlockTypeEntries.WAXED_WEATHERED_COPPER_CHAIN, Orientable::class.java)

    fun pot(): BlockData =
        resolveBlockData("pot", BlockTypeEntries.POTTED_WITHER_ROSE, BlockData::class.java)

    private fun <T : BlockData> resolveBlockData(
        configKey: String,
        defaultBlock: RegistryEntry.Paper<BlockType>,
        expectedType: Class<T>,
        extraCheck: (T) -> Boolean = { true }
    ): T {
        val raw = runCatching {
            MAIN_CONFIG.optionalEntry<String>("resource_pack", "generation", "backing_blocks", configKey).get()
        }.getOrNull()?.trim()

        if (!raw.isNullOrEmpty()) {
            val resolved = runCatching {
                val key = Key.key(raw)
                if (key.namespace() != "minecraft") {
                    warnOnce(
                        configKey,
                        "Configured backing block '$raw' for '$configKey' must be in the 'minecraft' namespace; using default '${defaultBlock.key.asString()}'"
                    )
                    return@runCatching null
                }
                val blockType = RegistryAccess.registryAccess().getRegistry(RegistryKey.BLOCK).get(key)
                if (blockType == null) {
                    warnOnce(
                        configKey,
                        "Unknown backing block '$raw' for '$configKey'; using default '${defaultBlock.key.asString()}'"
                    )
                    return@runCatching null
                }
                val data = blockType.createBlockData()
                val typed = if (expectedType.isInstance(data)) expectedType.cast(data) else null
                if (typed == null || !extraCheck(typed)) {
                    warnOnce(
                        configKey,
                        "Backing block '$raw' for '$configKey' is not a ${expectedType.simpleName}; using default '${defaultBlock.key.asString()}'"
                    )
                    return@runCatching null
                }
                typed
            }.onFailure { e ->
                warnOnce(
                    configKey,
                    "Invalid backing block '$raw' for '$configKey' (${e.message}); using default '${defaultBlock.key.asString()}'"
                )
            }.getOrNull()

            if (resolved != null)
                return resolved
        }

        return expectedType.cast(defaultBlock.get().createBlockData())
    }

    private fun warnOnce(configKey: String, message: String) {
        if (warnedKeys.add("$configKey:$message")) {
            LOGGER.warn(message)
        }
    }

}
