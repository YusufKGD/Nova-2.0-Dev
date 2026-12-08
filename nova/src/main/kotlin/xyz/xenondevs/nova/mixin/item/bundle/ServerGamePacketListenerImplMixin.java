package xyz.xenondevs.nova.mixin.item.bundle;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import xyz.xenondevs.nova.world.item.behavior.Bundle;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {

    @WrapOperation(
            method = "handleContainerClick",
            constant = @Constant(classValue = BundleItem.class)
    )
    private boolean isBundleItem(Object object, Operation<Boolean> original) {
        return original.call(object) || (object instanceof Item item && Bundle.isNovaBundleItem(item));
    }

}
