package xyz.xenondevs.nova.mixin.block.particle;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.xenondevs.nova.world.block.logic.particle.BlockParticles;

@Mixin(Entity.class)
abstract class EntityMixin {

    @Inject(method = "spawnSprintParticle", at = @At("HEAD"), cancellable = true)
    private void spawnCustomSprintParticle(CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player && player.level() instanceof ServerLevel level) {
            if (BlockParticles.handleSprintParticle(level, player)) {
                ci.cancel();
            }
        }
    }

}
