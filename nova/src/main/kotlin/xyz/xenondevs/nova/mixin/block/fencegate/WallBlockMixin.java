package xyz.xenondevs.nova.mixin.block.fencegate;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.xenondevs.nova.world.block.NovaBlock;
import xyz.xenondevs.nova.world.block.behavior.Pane;

@Mixin(WallBlock.class)
abstract class WallBlockMixin {
    
    @ModifyReturnValue(method = "connectsTo", at = @At("RETURN"))
    private boolean connectsToNovaFenceGate(
        boolean original,
        @Local(argsOnly = true) BlockState state,
        @Local(argsOnly = true) Direction direction
    ) {
        if (original)
            return true;
        if (Pane.isConnectablePane(state))
            return true;
        if (state.getBlock() instanceof NovaBlock
            && state.is(BlockTags.FENCE_GATES)
            && state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
        ) {
            return state.getValue(BlockStateProperties.HORIZONTAL_FACING).getAxis() == direction.getClockWise().getAxis();
        }
        return false;
    }
    
}
