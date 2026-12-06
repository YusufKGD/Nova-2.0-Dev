package xyz.xenondevs.nova.mixin.block.sound;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.xenondevs.nova.util.BlockUtilsKt;
import xyz.xenondevs.nova.world.block.logic.PacketBlocks;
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
        
        var level = (ServerLevel) (Object) this;
        var block = level.getWorld().getBlockAt(pos.getX(), pos.getY(), pos.getZ());
        var soundGroup = BlockUtilsKt.getNovaSoundGroup(block);
        if (soundGroup == null)
            return;
        
        var volume = soundGroup.getBreakVolume();
        var serverBlockState = Block.BLOCK_STATE_REGISTRY.byId(data);
        var clientBlockState = serverBlockState != null
            ? PacketBlocks.getClientSideState(serverBlockState)
            : null;
        var oldSound = clientBlockState != null
            ? clientBlockState.getSoundType().getBreakSound().location().toString()
            : "";
        
        SoundEngine.broadcastIfOverridden(
            level,
            pos.getX() + 0.5,
            pos.getY() + 0.5,
            pos.getZ() + 0.5,
            volume > 1 ? 16 * volume : 16.0,
            oldSound,
            soundGroup.getBreakSound(),
            volume,
            soundGroup.getBreakPitch(),
            SoundSource.BLOCKS
        );
    }
    
}
