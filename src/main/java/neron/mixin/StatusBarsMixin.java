package neron.mixin;

import neron.NeronVisuals;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public class StatusBarsMixin {
    @Inject(method = "renderStatusBars", at = @At("HEAD"), cancellable = true)
    private void neron$bars(DrawContext context, CallbackInfo ci) {
        if (NeronVisuals.statusBars(context)) ci.cancel();
    }
}
