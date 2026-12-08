package xyz.xenondevs.nova.mixin.block.sound;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.xenondevs.nova.world.block.logic.sound.SoundEngine;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
    
    @ModifyVariable(
        method = "playSeededSound(Lnet/minecraft/world/entity/Entity;DDDLnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private Entity includePlayerForOverriddenSound(
        Entity except,
        @Local(argsOnly = true) Holder<SoundEvent> sound
    ) {
        if (except != null && SoundEngine.overridesSound(sound)) {
            return null;
        }
        return except;
    }
    
    @Inject(method = "levelEvent", at = @At("HEAD"))
    private void playerWillDestroy(
        Entity source,
        int type,
        BlockPos pos,
        int data,
        CallbackInfo ci
    ) {
        if (type != 2001) // block break
            return;
        
        SoundEngine.broadcastBreakSoundIfOverridden((ServerLevel) (Object) this, pos, data);
    }
    
}
