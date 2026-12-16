package dev.neonafterimage.mixin;

import dev.neonafterimage.client.AfterimageStore;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void neon$tintAfterimage(
            LivingEntityRenderState state,
            CallbackInfoReturnable<Integer> cir
    ) {
        if (!AfterimageStore.isRenderingGhost()) return;

        int alpha = AfterimageStore.ghostAlpha();
        int rgb = AfterimageStore.ghostTint() & 0x00FFFFFF;
        cir.setReturnValue((alpha << 24) | rgb);
    }
}
