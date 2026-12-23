package neron.mixin;

import neron.NeronVisuals;
import net.minecraft.client.render.BackgroundRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BackgroundRenderer.class)
public class FogMixin {
    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private static void neron$fog(CallbackInfoReturnable<Vector4f> cir) {
        int color = NeronVisuals.skyColor();
        if (color == -1) return;
        cir.setReturnValue(new Vector4f(((color >> 16) & 255) / 255f, ((color >> 8) & 255) / 255f,
                (color & 255) / 255f, cir.getReturnValue().w));
    }
}
