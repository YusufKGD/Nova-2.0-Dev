package xyz.xenondevs.nova.mixin.block.stairs;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.xenondevs.nova.world.block.NovaBlock;

@Mixin(StairBlock.class)
abstract class StairBlockMixin {
    
    @ModifyReturnValue(method = "isStairs", at = @At("RETURN"))
    private static boolean isNovaStairs(boolean original, @Local(argsOnly = true, name = "state") BlockState state) {
        return original || (
            state.getBlock() instanceof NovaBlock
                && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                && state.hasProperty(BlockStateProperties.HALF)
                && state.hasProperty(BlockStateProperties.STAIRS_SHAPE)
        );
    }
    
}
