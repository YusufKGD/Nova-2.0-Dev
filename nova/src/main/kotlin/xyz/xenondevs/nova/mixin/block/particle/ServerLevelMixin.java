package xyz.xenondevs.nova.mixin.block.particle;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.xenondevs.nova.world.block.logic.particle.BlockParticles;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {

    @Inject(method = "levelEvent", at = @At("HEAD"))
    private void broadcastHiddenVanillaBreakParticles(
            Entity source,
            int type,
            BlockPos pos,
            int data,
            CallbackInfo ci
    ) {
        if (type != 2001)
            return;

        BlockParticles.handleVanillaBreakLevelEvent((ServerLevel) (Object) this, pos, data);
    }

}
