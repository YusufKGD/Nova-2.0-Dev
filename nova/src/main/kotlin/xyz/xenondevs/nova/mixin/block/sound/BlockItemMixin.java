package xyz.xenondevs.nova.mixin.block.sound;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.xenondevs.nova.world.block.logic.sound.SoundEngine;

@Mixin(BlockItem.class)
abstract class BlockItemMixin {

    @WrapOperation(
        method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"
        )
    )
    private void includePlayerForUnpredictedPlacementSound(
        Level level,
        Entity except,
        BlockPos pos,
        SoundEvent sound,
        SoundSource source,
        float volume,
        float pitch,
        Operation<Void> original,
        @Local(argsOnly = true) BlockPlaceContext placeContext
    ) {
        if (except instanceof Player player && SoundEngine.shouldIncludePlacingPlayer(level, player, placeContext, sound)) {
            original.call(level, null, pos, sound, source, volume, pitch);
            return;
        }
        original.call(level, except, pos, sound, source, volume, pitch);
    }

}
