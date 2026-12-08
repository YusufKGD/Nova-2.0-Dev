@file:Suppress("FunctionName")

package xyz.xenondevs.nova.world.item.behavior

import io.papermc.paper.datacomponent.DataComponentTypes
import net.minecraft.core.component.DataComponents
import org.bukkit.JukeboxSong
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.ItemType
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.flatten
import xyz.xenondevs.commons.provider.orElse
import xyz.xenondevs.nova.config.ConfigProvider
import xyz.xenondevs.nova.config.optionalEntry
import xyz.xenondevs.nova.registry.RegistryEntry
import xyz.xenondevs.nova.registry.entries.JukeboxSongEntries
import xyz.xenondevs.nova.world.item.DataComponentMap
import xyz.xenondevs.nova.world.item.buildDataComponentMapProvider
import io.papermc.paper.datacomponent.item.JukeboxPlayable as PaperJukeboxPlayable

/**
 * Creates a factory for [JukeboxPlayable] behaviors using the given [song], if not specified otherwise in the item's config.
 *
 * @param song The [JukeboxSong] registry entry to play when inserted into a jukebox
 * (e.g. [JukeboxSongEntries.PIGSTEP] or a custom datapack song entry).
 * Defaults to [JukeboxSongEntries.THIRTEEN].
 * Used when `song` is not specified in the config.
 */
fun JukeboxPlayable(
    song: RegistryEntry.Paper<JukeboxSong> = JukeboxSongEntries.THIRTEEN
) = ItemBehaviorFactory { _, cfg ->
    JukeboxPlayable(cfg.optionalEntry<RegistryEntry.Paper<JukeboxSong>>("song").orElse(song))
}

/**
 * Allows items to be played as music discs inside jukeboxes via `minecraft:jukebox_playable`.
 *
 * @param song The [JukeboxSong] registry entry to play.
 */
class JukeboxPlayable(
    song: Provider<RegistryEntry.Paper<JukeboxSong>>
) : ItemBehavior {

    /**
     * The registry entry of the jukebox song played by this item.
     */
    val songEntry: RegistryEntry.Paper<JukeboxSong> by song

    /**
     * The resolved [JukeboxSong] played by this item.
     */
    val song: JukeboxSong
        get() = songEntry.get()

    override val baseDataComponents: Provider<DataComponentMap> = buildDataComponentMapProvider {
        this[DataComponents.MAX_STACK_SIZE] = 1
        this[DataComponentTypes.JUKEBOX_PLAYABLE] = song.flatten().map { jukeboxSong ->
            PaperJukeboxPlayable.jukeboxPlayable(jukeboxSong).build()
        }
    }

    override fun toString(itemStack: ItemStack): String =
        "JukeboxPlayable(song=${songEntry.key.asString()})"

    companion object : ItemBehaviorFactory<JukeboxPlayable> {

        private val defaultFactory by lazy { JukeboxPlayable() }

        override fun create(entry: RegistryEntry.Paper<ItemType>, config: ConfigProvider): JukeboxPlayable =
            defaultFactory.create(entry, config)

    }

}
