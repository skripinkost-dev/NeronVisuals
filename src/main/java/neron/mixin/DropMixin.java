package neron.mixin;

import neron.NeronVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import net.minecraft.client.network.ClientPlayerEntity;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientPlayerEntity.class)
public class DropMixin {
    @Inject(method = "dropSelectedItem", at = @At("HEAD"), cancellable = true)
    private void neron$lock(boolean entireStack, CallbackInfoReturnable<Boolean> cir) {
        if (NeronVisuals.slotLocked()) cir.setReturnValue(false);
    }
}
