package xyz.xenondevs.nova.mixin.item.fishing;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.xenondevs.nova.world.item.behavior.FishingRod;

@Mixin(FishingHook.class)
abstract class FishingHookMixin {

    @WrapOperation(
            method = "shouldStopFishing",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;is(Ljava/lang/Object;)Z"
            )
    )
    private boolean isFishingRod(ItemStack instance, Object item, Operation<Boolean> original) {
        return original.call(instance, item) || (item == Items.FISHING_ROD && FishingRod.isNovaFishingRod(instance));
    }

    @Inject(method = "updateOwnerInfo", at = @At("HEAD"), cancellable = true)
    private void skipOwnerOverwriteForExtraHook(FishingHook hook, CallbackInfo ci) {
        if (FishingRod.isExtraHook((FishingHook) (Object) this)) {
            ci.cancel();
        }
    }

}
