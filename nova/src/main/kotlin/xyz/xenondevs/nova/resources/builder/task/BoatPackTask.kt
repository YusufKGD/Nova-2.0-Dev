@file:OptIn(InternalResourcePackDTO::class)

package xyz.xenondevs.nova.resources.builder.task

import net.kyori.adventure.key.Key
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.ResourcePackBuilder
import xyz.xenondevs.nova.resources.builder.data.InternalResourcePackDTO
import xyz.xenondevs.nova.resources.builder.data.ItemModel
import xyz.xenondevs.nova.resources.builder.data.ItemModelDefinition
import xyz.xenondevs.nova.resources.lookup.ResourceLookups
import xyz.xenondevs.nova.util.data.writeImage
import xyz.xenondevs.nova.world.entity.boat.BoatDisplayModels
import xyz.xenondevs.nova.world.entity.boat.BoatGeometry
import xyz.xenondevs.nova.world.entity.boat.BoatModelKind
import xyz.xenondevs.nova.world.item.behavior.CustomBoatRegistry
import java.awt.image.BufferedImage
import java.nio.file.Path
import kotlin.io.path.copyTo
import kotlin.io.path.createParentDirectories
import kotlin.io.path.exists

/**
 * Generates custom boat & chest-boat display models (`body`, `left_paddle`, `right_paddle`) for all
 * registered custom [Boat][xyz.xenondevs.nova.world.item.behavior.Boat] items with a custom texture:
 *
 * 1. Replaces the dedicated host boat's vanilla entity texture (e.g. `entity/boat/pale_oak.png`)
 *    with a fully transparent PNG of identical dimensions so the vanilla entity stays invisible while
 *    retaining 100% vanilla physics, water mask, shadow, rowing, hitbox, and chest inventory.
 * 2. Copies both the original vanilla host texture (so genuine vanilla pale oak boats still render
 *    identically!) and every custom boat texture into `assets/nova/textures/item/boat/...` (which is
 *    automatically included in Minecraft's item/block atlas).
 * 3. Emits exact MC 26.3 hull & paddle item models via [ModelContent] and [ItemModelContent], storing
 *    the generated keys in [ResourceLookups.boatModels].
 */
class BoatPackTask(private val builder: ResourcePackBuilder) : PackTask {
    
    override val stage = BuildStage.POST_WORLD
    override val runsAfter = setOf(ExtractTask::class, ModelContent.LoadCustom::class)
    override val runsBefore = setOf(ModelContent.Write::class, ItemModelContent.Write::class)
    
    private val modelContent by builder.getBuildDataLazily<ModelContent>()
    private val itemModelContent by builder.getBuildDataLazily<ItemModelContent>()
    
    override suspend fun run() {
        val entries = CustomBoatRegistry.all()
        if (entries.isEmpty()) {
            ResourceLookups.boatModels = emptyMap()
            return
        }
        
        val result = LinkedHashMap<String, BoatDisplayModels>()
        val activeKinds = entries.values.mapTo(LinkedHashSet()) { it.kind }
        
        for (kind in activeKinds) {
            // 1. Copy original vanilla host texture into nova's item atlas BEFORE blanking it out
            val vanillaSrc = builder.resolveVanilla(ResourcePath(ResourceType.Texture, "minecraft", kind.vanillaTexturePath))
            val vanillaAtlasName = "item/boat/vanilla_${kind.name.lowercase()}"
            if (vanillaSrc.exists()) {
                copyToAtlas(vanillaSrc, vanillaAtlasName)
                result[kind.vanillaLookupKey] = registerBoatModels(kind, "nova:$vanillaAtlasName")
            }
            
            // 2. Make the vanilla host boat texture transparent so display entities render cleanly
            val hostDest = builder.resolve(ResourcePath(ResourceType.Texture, "minecraft", kind.vanillaTexturePath))
            hostDest.createParentDirectories()
            val blank = BufferedImage(kind.textureWidth, kind.textureHeight, BufferedImage.TYPE_INT_ARGB)
            hostDest.writeImage(blank, "PNG")
        }
        
        // 3. Copy each custom boat texture into nova's item atlas and build its 3 display models
        for ([itemKey, spec] in entries) {
            val srcPath = ResourcePath.of(ResourceType.Texture, spec.texture)
            val srcFile = builder.resolve(srcPath)
            if (!srcFile.exists()) {
                builder.logger.warn("Custom boat texture '${spec.texture.asString()}' for '${itemKey.asString()}' not found at $srcPath")
                continue
            }
            val safeName = "${itemKey.namespace()}_${itemKey.value()}".replace('/', '_')
            val atlasName = "item/boat/$safeName"
            copyToAtlas(srcFile, atlasName)
            result[itemKey.asString()] = registerBoatModels(spec.kind, "nova:$atlasName")
        }
        
        ResourceLookups.boatModels = result
    }
    
    private fun copyToAtlas(source: Path, novaTexturePath: String) {
        val dest = builder.resolve(ResourcePath(ResourceType.Texture, "nova", novaTexturePath))
        dest.createParentDirectories()
        source.copyTo(dest, overwrite = true)
    }
    
    private fun registerBoatModels(kind: BoatModelKind, textureRef: String): BoatDisplayModels {
        val bodyId = registerPieceModel(BoatGeometry.buildBodyModel(kind, textureRef))
        val leftId = registerPieceModel(BoatGeometry.buildPaddleModel(kind, 0, textureRef))
        val rightId = registerPieceModel(BoatGeometry.buildPaddleModel(kind, 1, textureRef))
        return BoatDisplayModels(bodyId, leftId, rightId)
    }
    
    private fun registerPieceModel(model: xyz.xenondevs.nova.resources.builder.model.Model): Key {
        val modelId = modelContent.getOrPutGenerated(model)
        modelContent.rememberUsage(modelId)
        return itemModelContent.getOrPutGenerated(ItemModelDefinition(ItemModel.Default(modelId)))
    }
    
}
