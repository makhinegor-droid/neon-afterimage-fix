package dev.neonafterimage.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

public final class AfterimageStore {
    public static final long LIFETIME_MS = 1000L;
    private static final int MAX_STATES = 24;
    // 1.5x frequency: 240ms -> 160ms
    private static final long CAPTURE_INTERVAL_MS = 160L;

    private static final Map<UUID, PlayerTrail> TRAILS = new HashMap<>();
    private static final Map<EntityRenderState, UUID> STATE_TO_UUID = new IdentityHashMap<>();

    private static final ThreadLocal<Boolean> RENDERING_GHOST =
            ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Integer> GHOST_ALPHA =
            ThreadLocal.withInitial(() -> 255);
    private static final ThreadLocal<Integer> GHOST_TINT =
            ThreadLocal.withInitial(() -> 0xFFFFFFFF);
    private static final ThreadLocal<Float> GHOST_AGE =
            ThreadLocal.withInitial(() -> 0.0f);

    // Neon palette for smooth gradient interpolation (RGB)
    private static final int[] PALETTE = {
            0x00F5FF, // cyan
            0x7B2CBF, // violet
            0xFF007F  // magenta
    };

    private AfterimageStore() {}

    public record Snapshot(EntityRenderState state, double x, double y, double z, long timestampMs) {
        public float ageProgress(long nowMs) {
            float t = (nowMs - timestampMs) / (float) LIFETIME_MS;
            return Math.max(0.0f, Math.min(1.0f, t));
        }
    }

    private static final class PlayerTrail {
        final ArrayDeque<Snapshot> history = new ArrayDeque<>();
        Snapshot current;
        long lastCaptureTime = 0L;
    }

    public static void capture(UUID uuid, EntityRenderState state, double x, double y, double z) {
        long now = System.currentTimeMillis();
        PlayerTrail trail = TRAILS.computeIfAbsent(uuid, k -> new PlayerTrail());
        if (trail.current != null) {
            STATE_TO_UUID.remove(trail.current.state());
        }

        Snapshot snap = new Snapshot(state, x, y, z, now);
        trail.current = snap;
        STATE_TO_UUID.put(state, uuid);

        while (!trail.history.isEmpty() && (now - trail.history.peekFirst().timestampMs()) > LIFETIME_MS) {
            trail.history.removeFirst();
        }

        if (now - trail.lastCaptureTime >= CAPTURE_INTERVAL_MS) {
            trail.history.addLast(snap);
            trail.lastCaptureTime = now;
            while (trail.history.size() > MAX_STATES) {
                trail.history.removeFirst();
            }
        }
    }

    public static void removePlayer(UUID uuid) {
        PlayerTrail trail = TRAILS.remove(uuid);
        if (trail != null && trail.current != null) {
            STATE_TO_UUID.remove(trail.current.state());
        }
    }

    public static Snapshot currentForState(EntityRenderState state) {
        UUID uuid = STATE_TO_UUID.get(state);
        if (uuid == null) return null;
        PlayerTrail trail = TRAILS.get(uuid);
        if (trail == null || trail.current == null || trail.current.state() != state) return null;
        return trail.current;
    }

    public static List<Snapshot> previousSnapshotsForState(EntityRenderState state) {
        UUID uuid = STATE_TO_UUID.get(state);
        if (uuid == null) return List.of();
        PlayerTrail trail = TRAILS.get(uuid);
        if (trail == null) return List.of();

        long now = System.currentTimeMillis();
        while (!trail.history.isEmpty() && (now - trail.history.peekFirst().timestampMs()) > LIFETIME_MS) {
            trail.history.removeFirst();
        }

        if (trail.history.isEmpty()) return List.of();
        List<Snapshot> result = new ArrayList<>(trail.history);
        if (!result.isEmpty() && trail.current != null && result.get(result.size() - 1) == trail.current) {
            result.remove(result.size() - 1);
        }
        return result;
    }

    public static void clear() {
        TRAILS.clear();
        STATE_TO_UUID.clear();
    }

    public static boolean isRenderingGhost() {
        return RENDERING_GHOST.get();
    }

    public static int ghostAlpha() {
        return GHOST_ALPHA.get();
    }

    public static int ghostTint() {
        return GHOST_TINT.get();
    }

    public static float ghostAge() {
        return GHOST_AGE.get();
    }

    public static int ghostColorArgb() {
        return ghostColorArgbForAge(GHOST_AGE.get());
    }

    public static int ghostColorArgbForAge(float ageProgress) {
        float t = Math.max(0.0f, Math.min(1.0f, ageProgress));
        int baseAlpha = Math.max(0, Math.min(255, GHOST_ALPHA.get()));
        // Smooth ease-out fade as afterimage ages
        float fade = 1.0f - (t * t);
        int alpha = Math.max(0, Math.min(255, Math.round(baseAlpha * fade)));

        int baseTint = GHOST_TINT.get() & 0x00FFFFFF;
        int paletteTint = samplePalette(t);
        int rgb = baseTint == 0x00FFFFFF ? paletteTint : lerpRgb(baseTint, paletteTint, 0.65f);
        return (alpha << 24) | rgb;
    }

    public static void beginGhost(int alpha, int tint) {
        beginGhost(alpha, tint, 0.0f);
    }

    public static void beginGhost(int alpha, int tint, float ageProgress) {
        RENDERING_GHOST.set(true);
        GHOST_ALPHA.set(alpha);
        GHOST_TINT.set(tint);
        GHOST_AGE.set(Math.max(0.0f, Math.min(1.0f, ageProgress)));
    }

    public static void endGhost() {
        RENDERING_GHOST.set(false);
        GHOST_ALPHA.set(255);
        GHOST_TINT.set(0xFFFFFFFF);
        GHOST_AGE.set(0.0f);
    }

    public static int lerpRgb(int colorA, int colorB, float t) {
        float clamped = Math.max(0.0f, Math.min(1.0f, t));
        // Smoothstep for softer color transitions
        float s = clamped * clamped * (3.0f - 2.0f * clamped);

        int rA = (colorA >> 16) & 0xFF;
        int gA = (colorA >> 8) & 0xFF;
        int bA = colorA & 0xFF;

        int rB = (colorB >> 16) & 0xFF;
        int gB = (colorB >> 8) & 0xFF;
        int bB = colorB & 0xFF;

        int r = Math.round(rA + (rB - rA) * s);
        int g = Math.round(gA + (gB - gA) * s);
        int b = Math.round(bA + (bB - bA) * s);
        return (r << 16) | (g << 8) | b;
    }

    private static int samplePalette(float t) {
        if (PALETTE.length == 1) return PALETTE[0];
        float scaled = t * (PALETTE.length - 1);
        int idx = Math.min(PALETTE.length - 2, (int) Math.floor(scaled));
        float localT = scaled - idx;
        return lerpRgb(PALETTE[idx], PALETTE[idx + 1], localT);
    }
}
