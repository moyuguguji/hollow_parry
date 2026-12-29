package com.hollowparry.combat;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Pure math helpers for Hollow Knight parry timing windows, swing arc clash detection,
 * down-slash pogo detection, and consecutive parry pitch scaling.
 */
public final class ParryWindowMath {
    private ParryWindowMath() {
    }

    /**
     * Computes the first StrikeAfterSwing tick at which a delayed mob swing becomes parryable.
     *
     * <p>For example, a vanilla 6-tick mob swing with ratio 0.70, min 4, max 8 gives a 4-tick
     * active window covering ticks [startTick + 2, executeTick].</p>
     */
    public static long computeParryWindowStartTick(
            long startTick,
            long executeTick,
            double windowRatio,
            int minWindowTicks,
            int maxWindowTicks
    ) {
        long total = Math.max(1L, executeTick - startTick);
        int clampedMin = Math.max(1, minWindowTicks);
        int clampedMax = Math.max(clampedMin, maxWindowTicks);
        double clampedRatio = Math.max(0.0, Math.min(1.0, windowRatio));

        long window = Math.round(total * clampedRatio);
        window = Math.max(clampedMin, Math.min(clampedMax, window));
        window = Math.min(total, Math.max(1L, window));
        return executeTick - window;
    }

    /**
     * Returns true if {@code currentTick} falls inside the active parryable clash window.
     */
    public static boolean isInParryWindow(long currentTick, long windowStartTick, long executeTick) {
        return currentTick >= windowStartTick && currentTick <= executeTick;
    }

    /**
     * Determines whether an airborne player parrying a mob should trigger a Hollow Knight-style
     * downward slash pogo bounce instead of horizontal knockback recoil.
     */
    public static boolean shouldTriggerPogo(
            boolean onGround,
            float playerPitchDeg,
            double playerFeetY,
            double mobCenterY,
            float minPitchDeg
    ) {
        if (onGround) {
            return false;
        }
        if (playerPitchDeg >= minPitchDeg) {
            return true;
        }
        return playerPitchDeg >= 20.0F && playerFeetY >= mobCenterY - 0.15;
    }

    /**
     * Computes metallic clang sound pitch for consecutive parries (escalates slightly on chains).
     */
    public static float computeClashPitch(int streak) {
        int clamped = Math.max(1, streak);
        return Math.min(1.48F, 1.04F + (clamped - 1) * 0.06F);
    }

    /**
     * Checks whether a mob's clash hitbox intersects the player's melee swing reach and forward arc.
     */
    public static boolean isWithinSwingArc(
            Vec3 eyePos,
            Vec3 lookDir,
            AABB targetClashBox,
            double maxReach,
            double minDotProduct
    ) {
        double nearestX = clamp(eyePos.x, targetClashBox.minX, targetClashBox.maxX);
        double nearestY = clamp(eyePos.y, targetClashBox.minY, targetClashBox.maxY);
        double nearestZ = clamp(eyePos.z, targetClashBox.minZ, targetClashBox.maxZ);
        Vec3 nearest = new Vec3(nearestX, nearestY, nearestZ);

        double distSq = eyePos.distanceToSqr(nearest);
        if (distSq > maxReach * maxReach) {
            return false;
        }

        // If the player's eyes are already inside or touching the expanded clash box, always count it.
        if (distSq < 1.0E-4) {
            return true;
        }

        Vec3 normLook = lookDir.normalize();
        Vec3 toNearest = nearest.subtract(eyePos).normalize();
        if (normLook.dot(toNearest) >= minDotProduct) {
            return true;
        }

        Vec3 center = targetClashBox.getCenter();
        Vec3 toCenter = center.subtract(eyePos);
        if (toCenter.lengthSqr() < 1.0E-4) {
            return true;
        }
        return normLook.dot(toCenter.normalize()) >= minDotProduct;
    }

    /**
     * Computes the visual parry clash position directly in front of the player along their
     * look/blade direction, rather than on the mob's body.
     *
     * <p>When the mob is far (e.g. large bosses with long reach), the effect stays locked at
     * blade range (~1.15 blocks) in front of the player; when the mob is pressed right up against
     * the player, it smoothly pulls in slightly (down to 0.65 blocks) so it remains clearly visible.</p>
     */
    public static Vec3 computeClashPoint(Vec3 playerEyePos, Vec3 playerLookDir, Vec3 mobChestPos) {
        Vec3 forward = playerLookDir.lengthSqr() > 1.0E-6
                ? playerLookDir.normalize()
                : new Vec3(0.0, 0.0, 1.0);
        double forwardDist = 1.15;
        if (mobChestPos != null) {
            double distToMob = playerEyePos.distanceTo(mobChestPos);
            forwardDist = Math.min(1.15, Math.max(0.65, distToMob * 0.65));
        }
        double yOffset = -0.10 * (1.0 - Math.abs(forward.y));
        return playerEyePos.add(forward.scale(forwardDist)).add(0.0, yOffset, 0.0);
    }

    /**
     * Checks whether both the server-side and client-reported vanilla attack strength scales meet
     * the minimum threshold required to parry. Using {@code Math.min(server, client)} prevents
     * both air-swing cooldown desync (server still at 1.0 while client already reset/cooling down)
     * and client spoofing.
     */
    public static boolean meetsAttackStrengthRequirement(
            float serverStrength,
            float clientStrength,
            double minAttackStrength
    ) {
        float clampedServer = Float.isFinite(serverStrength) ? Math.max(0.0F, Math.min(1.0F, serverStrength)) : 0.0F;
        float clampedClient = Float.isFinite(clientStrength) ? Math.max(0.0F, Math.min(1.0F, clientStrength)) : 0.0F;
        float effective = Math.min(clampedServer, clampedClient);
        double required = Double.isFinite(minAttackStrength) ? Math.max(0.0, Math.min(1.0, minAttackStrength)) : 1.0;
        return effective + 1.0E-4F >= required;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
