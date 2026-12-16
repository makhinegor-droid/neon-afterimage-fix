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
    private static final int MAX_STATES = 16;
    private static final long CAPTURE_INTERVAL_MS = 240L;

    private static final Map<UUID, PlayerTrail> TRAILS = new HashMap<>();
    private static final Map<EntityRenderState, UUID> STATE_TO_UUID = new IdentityHashMap<>();

    private static final ThreadLocal<Boolean> RENDERING_GHOST =
            ThreadLocal.withInitial(() -> false);
    private static final ThreadLocal<Integer> GHOST_ALPHA =
            ThreadLocal.withInitial(() -> 255);
    private static final ThreadLocal<Integer> GHOST_TINT =
            ThreadLocal.withInitial(() -> 0xFFFFFFFF);

    private AfterimageStore() {}

    public record Snapshot(EntityRenderState state, double x, double y, double z, long timestampMs) {}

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

    public static int ghostColorArgb() {
        int alpha = GHOST_ALPHA.get();
        int rgb = GHOST_TINT.get() & 0x00FFFFFF;
        return (alpha << 24) | rgb;
    }

    public static void beginGhost(int alpha, int tint) {
        RENDERING_GHOST.set(true);
        GHOST_ALPHA.set(alpha);
        GHOST_TINT.set(tint);
    }

    public static void endGhost() {
        RENDERING_GHOST.set(false);
        GHOST_ALPHA.set(255);
        GHOST_TINT.set(0xFFFFFFFF);
    }
}
