package neron.mixin;

import neron.NeronVisuals;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void neron$freeLook(double dx, double dy, CallbackInfo ci) {
        if (NeronVisuals.looking && (Object) this instanceof ClientPlayerEntity) {
            NeronVisuals.lookYaw += (float) dx * 0.15f;
            NeronVisuals.lookPitch = Math.max(-90, Math.min(90, NeronVisuals.lookPitch + (float) dy * 0.15f));
            ci.cancel();
        }
    }
}
