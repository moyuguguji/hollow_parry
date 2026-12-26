package com.hollowparry.client;

import com.hollowparry.config.HollowParryConfig;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;

/**
 * Manages client-side Hollow Knight parry hitstop (visual frame-freeze), white flash vignette,
 * and decaying camera micro-shake.
 */
public final class ClientHitstopState {
    private static long freezeStartMs = 0L;
    private static long freezeEndMs = 0L;
    private static boolean hasSnapshot = false;
    private static float frozenPartialTick = 0.0F;

    private static long flashStartMs = 0L;
    private static long flashDurationMs = 180L;

    private static long shakeStartMs = 0L;
    private static long shakeDurationMs = 150L;
    private static float shakeStrength = 0.0F;

    private ClientHitstopState() {
    }

    public static void triggerParryFeedback(int serverHitstopMs, int streak, boolean isPogo) {
        long now = Util.getMillis();

        if (HollowParryConfig.CLIENT.enableClientHitstop.get() && serverHitstopMs > 0) {
            double scale = HollowParryConfig.CLIENT.hitstopDurationScale.get();
            long duration = Math.round(serverHitstopMs * scale);
            if (duration > 0L) {
                freezeStartMs = now;
                freezeEndMs = Math.max(freezeEndMs, now + duration);
                hasSnapshot = false;
            }
        }

        if (HollowParryConfig.CLIENT.enableScreenFlash.get()) {
            flashStartMs = now;
            flashDurationMs = Math.max(150L, serverHitstopMs + 40L);
        }

        float shakeCfg = HollowParryConfig.CLIENT.cameraShakeIntensity.get().floatValue();
        if (shakeCfg > 0.0F) {
            shakeStartMs = now;
            shakeDurationMs = 160L;
            float streakBoost = 1.0F + Math.min(streak - 1, 4) * 0.12F;
            shakeStrength = shakeCfg * streakBoost * (isPogo ? 1.15F : 1.0F);
        }
    }

    public static boolean isFrozen() {
        return Util.getMillis() < freezeEndMs;
    }

    public static DeltaTracker wrapDeltaTracker(DeltaTracker original) {
        long now = Util.getMillis();
        if (now >= freezeEndMs) {
            hasSnapshot = false;
            return original;
        }
        if (!hasSnapshot) {
            frozenPartialTick = original.getGameTimeDeltaPartialTick(false);
            hasSnapshot = true;
        }
        final float lockedPartial = frozenPartialTick;
        return new DeltaTracker() {
            @Override
            public float getGameTimeDeltaTicks() {
                return 0.0F;
            }

            @Override
            public float getGameTimeDeltaPartialTick(boolean runsNormally) {
                return lockedPartial;
            }

            @Override
            public float getRealtimeDeltaTicks() {
                return original.getRealtimeDeltaTicks();
            }
        };
    }

    /**
     * Returns [0, 1] alpha multiplier for the white parry screen-edge flash overlay.
     */
    public static float getFlashProgress() {
        long now = Util.getMillis();
        long elapsed = now - flashStartMs;
        if (elapsed < 0L || elapsed >= flashDurationMs || flashStartMs == 0L) {
            return 0.0F;
        }
        float t = (float) elapsed / (float) flashDurationMs;
        // Crisp snap-in, smooth quadratic fade-out
        return (1.0F - t) * (1.0F - t);
    }

    /**
     * Returns [yawOffsetDeg, pitchOffsetDeg] for decaying impact camera shake.
     */
    public static float[] getCameraShakeAngles() {
        long now = Util.getMillis();
        long elapsed = now - shakeStartMs;
        if (elapsed < 0L || elapsed >= shakeDurationMs || shakeStrength <= 0.0F || shakeStartMs == 0L) {
            return null;
        }
        float t = (float) elapsed / (float) shakeDurationMs;
        float decay = (1.0F - t) * (1.0F - t);
        double phase = elapsed * 0.095;
        float yaw = (float) (Math.sin(phase) * shakeStrength * decay * 1.4F);
        float pitch = (float) (Math.cos(phase * 1.37) * shakeStrength * decay);
        return new float[]{yaw, pitch};
    }

    public static void reset() {
        freezeStartMs = 0L;
        freezeEndMs = 0L;
        hasSnapshot = false;
        flashStartMs = 0L;
        shakeStartMs = 0L;
        shakeStrength = 0.0F;
    }
}
