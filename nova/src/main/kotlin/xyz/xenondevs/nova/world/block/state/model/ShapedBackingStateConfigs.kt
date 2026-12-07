package xyz.xenondevs.nova.world.block.state.model

import xyz.xenondevs.nova.registry.ProtoBlockState

/**
 * Base class for optional real-state backing slots mapped from a custom [ProtoBlockState]'s
 * shape properties onto a vanilla shaped block's state space.
 */
internal abstract class ShapedBackingStateConfigType<T : BackingStateConfig>(
    maxId: Int,
    fileName: String
) : BackingStateConfigType<T>(maxId, fileName) {

    override val blockedIds: Set<Int> = emptySet()

    /**
     * Maps a custom [ProtoBlockState]'s shape properties onto the corresponding vanilla backing state
     * within this slot.
     */
    abstract fun fromProtoState(state: ProtoBlockState): T

}
