package neron.mixin;

import neron.NeronVisuals;
import net.minecraft.client.render.BackgroundRenderer;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.Fog;
import net.minecraft.client.render.FogShape;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BackgroundRenderer.class)
public class BlizzardFogMixin {
    @Inject(method = "applyFog", at = @At("RETURN"), cancellable = true)
    private static void neron$blizzard(Camera camera, BackgroundRenderer.FogType type, Vector4f color,
                                       float viewDistance, boolean thick, float tickDelta,
                                       CallbackInfoReturnable<Fog> cir) {
        if (type != BackgroundRenderer.FogType.FOG_TERRAIN) return;
        float[] f = NeronVisuals.fog(viewDistance);
        if (f == null) return;
        cir.setReturnValue(new Fog(f[0], f[1], FogShape.CYLINDER, f[2], f[3], f[4], 1f));
    }
}
