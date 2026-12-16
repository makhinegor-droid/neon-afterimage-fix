package dev.neonafterimage.mixin;

import dev.neonafterimage.client.AfterimageStore;
import dev.neonafterimage.client.AfterimageStore.Snapshot;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @Unique
    private static final int[] SANDEVISTAN_PALETTE = {
            0xFF39FF14,
            0xFF00F5D4,
            0xFF00BBF9,
            0xFF7B2CBF,
            0xFFF15BB5,
            0xFFFF2A6D,
            0xFFFF9E00,
            0xFFFEE440
    };

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private <E extends Entity> void neon$capturePlayers(
            E entity, float partialTicks,
            CallbackInfoReturnable<EntityRenderState> cir
    ) {
        if (!(entity instanceof Player player)) return;

        boolean hasSpeedEffect = player.hasEffect(MobEffects.SPEED);
        var speedAttr = player.getAttribute(Attributes.MOVEMENT_SPEED);
        boolean hasSpeedAttribute = speedAttr != null && speedAttr.getValue() > speedAttr.getBaseValue();

        if ((!hasSpeedEffect && !hasSpeedAttribute) || player.isInvisible()) {
            AfterimageStore.removePlayer(player.getUUID());
            return;
        }

        AfterimageStore.capture(
                player.getUUID(),
                cir.getReturnValue(),
                player.getX(),
                player.getY(),
                player.getZ()
        );
    }

    @Inject(method = "submit", at = @At("HEAD"))
    private <S extends EntityRenderState> void neon$submitAfterimages(
            S state,
            CameraRenderState camera,
            double x, double y, double z,
            PoseStack poseStack,
            SubmitNodeCollector submitNodeCollector,
            CallbackInfo ci
    ) {
        if (AfterimageStore.isRenderingGhost()) return;

        Snapshot current = AfterimageStore.currentForState(state);
        if (current == null) return;

        long now = System.currentTimeMillis();
        List<Snapshot> oldStates = AfterimageStore.previousSnapshotsForState(state);
        int count = oldStates.size();
        for (int i = 0; i < count; i++) {
            Snapshot old = oldStates.get(i);

            float lifeProgress = 1.0f - ((float) (now - old.timestampMs()) / AfterimageStore.LIFETIME_MS);
            lifeProgress = Math.max(0.0f, Math.min(1.0f, lifeProgress));
            int alpha = Math.max(5, Math.round(lifeProgress * 150));

            int tint = SANDEVISTAN_PALETTE[i % SANDEVISTAN_PALETTE.length];

            AfterimageStore.beginGhost(alpha, tint);
            try {
                ((EntityRenderDispatcher) (Object) this).submit(
                        old.state(),
                        camera,
                        x + old.x() - current.x(),
                        y + old.y() - current.y(),
                        z + old.z() - current.z(),
                        poseStack,
                        submitNodeCollector
                );
            } finally {
                AfterimageStore.endGhost();
            }
        }
    }
}