package xyz.xenondevs.nova.registry

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.JukeboxSong

/**
 * A builder for custom [JukeboxSong] entries registered into `minecraft:jukebox_song`.
 */
@RegistryElementBuilderDsl
sealed interface JukeboxSongBuilder : RegistryEntryBuilder.Paper<JukeboxSong> {
    
    /**
     * Sets the sound event key played by this jukebox song (e.g. `Key.key("myaddon", "music_disc.my_song")`).
     *
     * @param sound The sound event key declared in `assets/sounds.json` or vanilla Minecraft.
     * @param fixedRange Optional fixed attenuation range in blocks, or `null` for default vanilla jukebox range.
     */
    fun sound(sound: Key, fixedRange: Float? = null)
    
    /**
     * Sets the sound event key in `"namespace:path"` or `"path"` (using the registrar's namespace) format.
     */
    fun sound(sound: String, fixedRange: Float? = null)
    
    /**
     * Sets the description component displayed in the music disc tooltip and "Now Playing" actionbar.
     * Defaults to `Component.translatable("jukebox_song.<namespace>.<name>")`.
     */
    fun description(description: Component)
    
    /**
     * Sets the description translation key displayed in the music disc tooltip and "Now Playing" actionbar.
     */
    fun description(translationKey: String)
    
    /**
     * Sets the song duration in seconds (must be positive).
     */
    fun lengthInSeconds(seconds: Float)
    
    /**
     * Sets the redstone comparator output signal (`1..15`) emitted while this song is playing in a jukebox.
     * Defaults to `15`.
     */
    fun comparatorOutput(output: Int)
    
}
