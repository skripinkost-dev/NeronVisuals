package neron.mixin;

import neron.NeronVisuals;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientWorld.class)
public class SkyMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void neron$sky(CallbackInfoReturnable<Integer> cir) {
        int color = NeronVisuals.skyColor();
        if (color != -1) cir.setReturnValue(0xFF000000 | color);
    }

    @Inject(method = "getCloudsColor", at = @At("RETURN"), cancellable = true)
    private void neron$clouds(CallbackInfoReturnable<Integer> cir) {
        int color = NeronVisuals.skyColor();
        if (color != -1) cir.setReturnValue(0xFF000000 | color);
    }
}
