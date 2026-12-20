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
            0x39FF14,
            0x00F5D4,
            0x00BBF9,
            0x7B2CBF,
            0xF15BB5,
            0xFF2A6D,
            0xFF9E00,
            0xFEE440
    };

    @Inject(method = "extractEntity", at = @At("RETURN"))
    private <E extends Entity> void neon$capturePlayers(
            E entity, float partialTicks,
            CallbackInfoReturnable<EntityRenderState> cir
    ) {
        if (!(entity instanceof Player player)) return;

        if (!player.hasEffect(MobEffects.SPEED) || player.isInvisible()) {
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

            float ageProgress = Math.max(0.0f, Math.min(1.0f, (float) (now - old.timestampMs()) / AfterimageStore.LIFETIME_MS));
            float lifeProgress = 1.0f - ageProgress;
            int alpha = Math.max(5, Math.round(lifeProgress * 150));

            float pos = (old.timestampMs() / 120.0f) % SANDEVISTAN_PALETTE.length;
            int idxA = (int) Math.floor(pos) % SANDEVISTAN_PALETTE.length;
            int idxB = (idxA + 1) % SANDEVISTAN_PALETTE.length;
            float localT = pos - (float) Math.floor(pos);
            int tint = AfterimageStore.lerpRgb(SANDEVISTAN_PALETTE[idxA], SANDEVISTAN_PALETTE[idxB], localT);

            AfterimageStore.beginGhost(alpha, tint, ageProgress);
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
