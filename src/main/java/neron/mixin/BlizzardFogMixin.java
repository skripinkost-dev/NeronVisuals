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
        float amount = NeronVisuals.blizzardFog();
        if (amount <= 0 || type != BackgroundRenderer.FogType.FOG_TERRAIN) return;
        float end = Math.max(12, viewDistance * (1 - amount * 0.9f));
        cir.setReturnValue(new Fog(end * 0.1f, end, FogShape.CYLINDER, 0.75f, 0.79f, 0.85f, 1f));
    }
}
