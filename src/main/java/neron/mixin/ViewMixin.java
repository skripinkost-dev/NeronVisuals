package neron.mixin;

import neron.NeronVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import net.minecraft.client.render.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class ViewMixin {
    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void neron$zoom(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(cir.getReturnValue() * NeronVisuals.zoomFactor());
    }

    @Inject(method = "getBasicProjectionMatrix", at = @At("RETURN"))
    private void neron$aspect(CallbackInfoReturnable<Matrix4f> cir) {
        float k = NeronVisuals.aspectFactor();
        if (k != 1f) cir.getReturnValue().m00(cir.getReturnValue().m00() * k);
    }
}
