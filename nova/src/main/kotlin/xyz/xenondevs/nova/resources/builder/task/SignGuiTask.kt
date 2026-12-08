package xyz.xenondevs.nova.resources.builder.task

import net.minecraft.core.registries.BuiltInRegistries
import xyz.xenondevs.nova.resources.ResourcePath
import xyz.xenondevs.nova.resources.ResourceType
import xyz.xenondevs.nova.resources.builder.ResourcePackBuilder
import xyz.xenondevs.nova.world.block.NovaBlock
import xyz.xenondevs.nova.world.block.behavior.HangingSign
import xyz.xenondevs.nova.world.block.behavior.Sign
import xyz.xenondevs.nova.world.block.behavior.SignHostWood
import kotlin.io.path.copyTo
import kotlin.io.path.createParentDirectories
import kotlin.io.path.exists

/**
 * Copies custom Sign Editor GUI silhouette textures declared by [Sign] and [HangingSign] behaviors
 * onto their host vanilla wood's `assets/minecraft/textures/gui/signs/<wood>.png` or
 * `assets/minecraft/textures/gui/hanging_signs/<wood>.png` path so the native Minecraft Sign Editor
 * displays the custom sign's own wood silhouette.
 */
class SignGuiTask(private val builder: ResourcePackBuilder) : PackTask {
    
    override val stage = BuildStage.POST_WORLD
    override val runsAfter = setOf(ExtractTask::class)
    
    override suspend fun run() {
        val written = HashMap<Pair<Boolean, SignHostWood>, String>()
        
        for (block in BuiltInRegistries.BLOCK) {
            if (block !is NovaBlock) continue
            val signBehavior = block.behaviors.firstOrNull { it is Sign } as? Sign ?: continue
            // Never overwrite a vanilla sign's editor GUI texture unless explicitly opted in,
            // so vanilla signs (such as warped_sign / warped_hanging_sign) keep their own GUI art.
            if (!signBehavior.overwriteHostGuiTexture) continue
            val guiTexture = signBehavior.editorGuiTexture ?: continue
            val isHanging = signBehavior is HangingSign
            val targetWood = signBehavior.editorWood
            val slot = isHanging to targetWood
            
            val blockId = BuiltInRegistries.BLOCK.getKey(block).toString()
            val existingOwner = written[slot]
            if (existingOwner != null) {
                builder.logger.warn(
                    "Sign GUI slot '${targetWood.woodKey}' (hanging=$isHanging) already assigned to '$existingOwner'; " +
                        "ignoring GUI texture for '$blockId'. Use a distinct SignHostWood to give each sign its own editor GUI."
                )
                continue
            }
            
            val srcPath = ResourcePath.of(ResourceType.Texture, guiTexture)
            val srcFile = builder.resolve(srcPath)
            if (!srcFile.exists()) {
                builder.logger.warn(
                    "Sign GUI texture '${guiTexture.asString()}' declared by '$blockId' was not found at ${srcPath.asString()}"
                )
                continue
            }
            
            val targetSubdir = if (isHanging) "gui/hanging_signs" else "gui/signs"
            val targetPath = ResourcePath(ResourceType.Texture, "minecraft", "$targetSubdir/${targetWood.woodKey}")
            val destFile = builder.resolve(targetPath)
            destFile.createParentDirectories()
            srcFile.copyTo(destFile, overwrite = true)
            written[slot] = blockId
        }
    }
    
}
