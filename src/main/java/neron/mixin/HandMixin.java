package neron.mixin;

import neron.NeronVisuals;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemRenderer.class)
public class HandMixin {
    @Inject(method = "applyEquipOffset", at = @At("TAIL"))
    private void neron$hand(MatrixStack matrices, Arm arm, float progress, CallbackInfo ci) {
        NeronVisuals.hand(matrices, arm);
    }
}
