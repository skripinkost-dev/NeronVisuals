package neron.mixin;

import neron.NeronVisuals;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.util.SkinTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractClientPlayerEntity.class)
public class SkinMixin {
    @Inject(method = "getSkinTextures", at = @At("RETURN"), cancellable = true)
    private void neron$skin(CallbackInfoReturnable<SkinTextures> cir) {
        SkinTextures mine = NeronVisuals.skin(this, cir.getReturnValue());
        if (mine != null) cir.setReturnValue(mine);
    }
}
