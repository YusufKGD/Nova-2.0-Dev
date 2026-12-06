package xyz.xenondevs.nova.mixin.block.pane;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import xyz.xenondevs.nova.world.block.behavior.Pane;

@Mixin(IronBarsBlock.class)
abstract class IronBarsBlockMixin {
    
    @ModifyReturnValue(method = "attachsTo", at = @At("RETURN"))
    private boolean attachsToNovaPane(
        boolean original,
        @Local(argsOnly = true) BlockState state
    ) {
        return original || Pane.isConnectablePane(state);
    }
    
}
