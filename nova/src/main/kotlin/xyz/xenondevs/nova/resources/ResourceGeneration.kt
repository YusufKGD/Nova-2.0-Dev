package xyz.xenondevs.nova.resources

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.jsonObject
import xyz.xenondevs.nova.LOGGER
import xyz.xenondevs.nova.NOVA_JAR
import xyz.xenondevs.nova.NOVA_VERSION
import xyz.xenondevs.nova.addon.AddonBootstrapper
import xyz.xenondevs.nova.addon.version
import xyz.xenondevs.nova.config.MAIN_CONFIG
import xyz.xenondevs.nova.config.PermanentStorage
import xyz.xenondevs.nova.initialize.InternalInit
import xyz.xenondevs.nova.integration.HooksLoader
import xyz.xenondevs.nova.resources.builder.ResourcePackBuilder
import xyz.xenondevs.nova.resources.builder.task.BlockModelTask
import xyz.xenondevs.nova.resources.lookup.ResourceLookups
import xyz.xenondevs.nova.resources.upload.AutoUploadManager
import xyz.xenondevs.nova.ui.overlay.guitexture.DefaultGuiTextures
import xyz.xenondevs.nova.util.data.update
import xyz.xenondevs.nova.world.block.DefaultBlocks
import xyz.xenondevs.nova.world.item.DefaultBlockOverlays
import xyz.xenondevs.nova.world.item.DefaultGuiItems
import xyz.xenondevs.nova.world.item.DefaultItems
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.*

/**
 * Handles resource pack generation on startup.
 * Decides whether the resource pack needs to be regenerated and splits the generation into two parts: PreWorld and PostWorld (async)
 */
internal object ResourceGeneration {
    
    private const val FORCE_REBUILD_FLAG = "NovaForceRegenerateResourcePack"
    const val RESOURCES_HASH = "resources_hash"
    
    private lateinit var resourcesHash: String
    private val activeBuilders = ArrayList<ResourcePackBuilder>()
    
    object PreWorld {
        
        @InternalInit(
            stage = BOOTSTRAP,
            dispatcher = ASYNC,
            runAfter = [
                DefaultItems::class,
                DefaultGuiItems::class,
                DefaultBlocks::class,
                DefaultBlockOverlays::class,
                DefaultGuiTextures::class,
            ]
        )
        private suspend fun preWorld() {
            resourcesHash = calculateResourcesHash()
            if (System.getProperty(FORCE_REBUILD_FLAG) != null
                || PermanentStorage.retrieve<String>(RESOURCES_HASH) != resourcesHash
                || !ResourceLookups.hasAll()
                || hasMissingBlockModels()
            ) {
                // Build resource pack
                LOGGER.info("Building resource pack(s)")
                coroutineScope {
                    for ([_, config] in ResourcePackBuilder.configurations) {
                        val builder = config.create()
                        activeBuilders += builder
                        launch { builder.buildPackPreWorld() }
                    }
                }
                LOGGER.info("Pre-world resource pack building done")
            }
        }
        
    }
    
    object PostWorld {
        
        @InternalInit(
            stage = POST_WORLD,
            dispatcher = ASYNC,
            runAfter = [HooksLoader::class]
        )
        private suspend fun postWorld() {
            if (activeBuilders.isNotEmpty()) {
                LOGGER.info("Continuing to build resource pack(s)")
                coroutineScope {
                    for (builder in activeBuilders) {
                        launch {
                            val bin = builder.buildPackPostWorld()
                            AutoUploadManager.uploadPack(builder.id, bin)
                            AutoCopier.copyToDestinations(builder.id, bin)
                            builder.postBuildHooks.forEach { it() }
                        }
                    }
                }
                
                activeBuilders.clear()
                PermanentStorage.store(RESOURCES_HASH, resourcesHash)
            } else {
                // load here at the latest to ensure initialization failure on broken lookups
                ResourceLookups.loadAll()
            }
        }
        
    }
    
    /**
     * Invalidates the stored resources hash, forcing a pack-rebuild on the next server start.
     */
    fun invalidateResourcesHash() {
        PermanentStorage.remove(RESOURCES_HASH)
    }
    
    /**
     * Calculates a hash based on the version and name of Nova and all addons
     * and the resource_pack config section.
     */
    private fun calculateResourcesHash(): String {
        val digest = MessageDigest.getInstance("MD5")
        
        // Nova version & JAR digest (ensures dev-build changes in Nova always rebuild pack & lookups in sync)
        digest.update(NOVA_VERSION.toString().toByteArray())
        updateDigestWithFile(digest, NOVA_JAR)
        
        // Addon versions & JAR digests
        for (addon in AddonBootstrapper.addons.sortedBy { it.namespace() }) {
            digest.update(addon.namespace().toByteArray())
            digest.update(addon.version.toByteArray())
            updateDigestWithFile(digest, addon.file)
        }
        
        // resource_pack config section
        digest.update(MAIN_CONFIG.get().jsonObject["resource_pack"].hashCode())
        
        // Registered block states & model layouts (catches dev-build changes even when addon version stays unchanged)
        for ([block, request] in BlockModelTask.requests.entries.sortedBy { it.key.key.asString() }) {
            val [layout, _, states] = request
            digest.update(block.key.asString().toByteArray())
            digest.update((layout::class.qualifiedName ?: "").toByteArray())
            digest.update(layout.toString().toByteArray())
            for (state in states) {
                digest.update(state.toString().toByteArray())
            }
        }
        
        return HexFormat.of().formatHex(digest.digest())
    }
    
    private fun updateDigestWithFile(digest: MessageDigest, path: Path) {
        if (!Files.isRegularFile(path))
            return
        val buffer = ByteArray(65536)
        Files.newInputStream(path).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
    }
    
    private fun hasMissingBlockModels(): Boolean {
        val cached = runCatching { ResourceLookups.blockModel }.getOrNull() ?: return true
        return BlockModelTask.requests.values.any { [_, _, states] ->
            states.any { it !in cached }
        }
    }
    
}