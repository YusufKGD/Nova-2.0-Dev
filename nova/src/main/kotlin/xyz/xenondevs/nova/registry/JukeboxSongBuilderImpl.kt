package xyz.xenondevs.nova.registry

import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.minecraft.core.Holder
import net.minecraft.resources.RegistryOps
import net.minecraft.sounds.SoundEvent
import org.bukkit.JukeboxSong
import xyz.xenondevs.commons.provider.Provider
import xyz.xenondevs.commons.provider.mutableProvider
import xyz.xenondevs.nova.util.component.adventure.toNMSComponent
import xyz.xenondevs.nova.util.toIdentifier
import java.util.*
import net.minecraft.world.item.JukeboxSong as NmsJukeboxSong

internal class JukeboxSongBuilderImpl(
    override val entry: RegistryEntry.Paper<JukeboxSong>
) : RegistryElementBuilder.Vanilla<JukeboxSong, NmsJukeboxSong>, JukeboxSongBuilder {
    
    override val tags: Provider<Set<RegistryEntrySet.Paper.Tag<JukeboxSong>>>
        field = mutableProvider(emptySet())
    
    private var sound: Holder<SoundEvent>? = null
    private var description: Component = Component.translatable("jukebox_song.${entry.key.namespace()}.${entry.key.value()}")
    private var lengthInSeconds: Float = 180.0f
    private var comparatorOutput: Int = 15
    
    override fun tags(vararg tags: RegistryEntrySet.Paper.Tag<JukeboxSong>) {
        this.tags.set(this.tags.get() + tags)
    }
    
    override fun sound(sound: Key, fixedRange: Float?) {
        this.sound = Holder.direct(SoundEvent(sound.toIdentifier(), Optional.ofNullable(fixedRange)))
    }
    
    override fun sound(sound: String, fixedRange: Float?) {
        val key = if (':' in sound) Key.key(sound) else Key.key(entry.key.namespace(), sound)
        sound(key, fixedRange)
    }
    
    override fun description(description: Component) {
        this.description = description
    }
    
    override fun description(translationKey: String) {
        this.description = Component.translatable(translationKey)
    }
    
    override fun lengthInSeconds(seconds: Float) {
        require(seconds > 0f) { "JukeboxSong lengthInSeconds must be positive, got $seconds" }
        this.lengthInSeconds = seconds
    }
    
    override fun comparatorOutput(output: Int) {
        require(output in 0..15) { "JukeboxSong comparatorOutput must be in 0..15, got $output" }
        this.comparatorOutput = output
    }
    
    override fun build(lookup: RegistryOps.RegistryInfoLookup): NmsJukeboxSong {
        val resolvedSound = sound ?: Holder.direct(SoundEvent(entry.key.toIdentifier(), Optional.empty()))
        return NmsJukeboxSong(
            resolvedSound,
            description.toNMSComponent(),
            lengthInSeconds,
            comparatorOutput
        )
    }
    
}
