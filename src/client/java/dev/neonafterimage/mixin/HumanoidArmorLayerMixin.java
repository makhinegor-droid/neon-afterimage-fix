package dev.neonafterimage.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.neonafterimage.client.AfterimageStore;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    @Inject(method = "submit*", at = @At("HEAD"), cancellable = true, require = 0)
    private void neon$cancelArmorSubmit(CallbackInfo ci) {
        if (AfterimageStore.isRenderingGhost()) {
            ci.cancel();
        }
    }

    @Inject(method = "renderArmorPiece", at = @At("HEAD"), cancellable = true, require = 0)
    private void neon$hideArmorOnGhost(
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            ItemStack itemStack,
            EquipmentSlot slot,
            int light,
            HumanoidModel<?> model,
            HumanoidRenderState renderState,
            CallbackInfo ci
    ) {
        if (AfterimageStore.isRenderingGhost()) {
            ci.cancel();
        }
    }
}
