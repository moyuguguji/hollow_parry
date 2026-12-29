package com.hollowparry.combat;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParryWindowMathTest {

    @Test
    void vanillaSixTickSwingProducesTightFourTickParryWindow() {
        long startTick = 100L;
        long executeTick = 106L;

        long windowStart = ParryWindowMath.computeParryWindowStartTick(startTick, executeTick, 0.70, 4, 8);
        assertEquals(102L, windowStart);

        assertFalse(ParryWindowMath.isInParryWindow(100L, windowStart, executeTick));
        assertFalse(ParryWindowMath.isInParryWindow(101L, windowStart, executeTick));
        assertTrue(ParryWindowMath.isInParryWindow(102L, windowStart, executeTick));
        assertTrue(ParryWindowMath.isInParryWindow(105L, windowStart, executeTick));
        assertTrue(ParryWindowMath.isInParryWindow(106L, windowStart, executeTick));
        assertFalse(ParryWindowMath.isInParryWindow(107L, windowStart, executeTick));
    }

    @Test
    void fastMobSwingWindowNeverStartsBeforeSwingStart() {
        long windowStart = ParryWindowMath.computeParryWindowStartTick(50L, 52L, 0.70, 4, 8);
        assertEquals(50L, windowStart);
        assertTrue(ParryWindowMath.isInParryWindow(50L, windowStart, 52L));
        assertTrue(ParryWindowMath.isInParryWindow(52L, windowStart, 52L));
    }

    @Test
    void slowBossSwingWindowIsClampedToMaxWindowTicks() {
        long windowStart = ParryWindowMath.computeParryWindowStartTick(200L, 220L, 0.70, 4, 8);
        assertEquals(212L, windowStart);
        assertFalse(ParryWindowMath.isInParryWindow(211L, windowStart, 220L));
        assertTrue(ParryWindowMath.isInParryWindow(212L, windowStart, 220L));
    }

    @Test
    void downSlashPogoRequiresAirborneAndDownwardAngle() {
        assertFalse(ParryWindowMath.shouldTriggerPogo(true, 75.0F, 70.0, 65.0, 40.0F));
        assertTrue(ParryWindowMath.shouldTriggerPogo(false, 45.0F, 65.0, 65.0, 40.0F));
        assertTrue(ParryWindowMath.shouldTriggerPogo(false, 25.0F, 66.0, 65.5, 40.0F));
        assertFalse(ParryWindowMath.shouldTriggerPogo(false, 5.0F, 66.0, 65.5, 40.0F));
        assertFalse(ParryWindowMath.shouldTriggerPogo(false, 25.0F, 64.0, 65.5, 40.0F));
    }

    @Test
    void clashPitchEscalatesWithConsecutiveParriesAndClamps() {
        float first = ParryWindowMath.computeClashPitch(1);
        float second = ParryWindowMath.computeClashPitch(2);
        float tenth = ParryWindowMath.computeClashPitch(10);

        assertTrue(second > first);
        assertEquals(1.48F, tenth, 1.0E-4F);
    }

    @Test
    void swingArcMatchesTargetsInFrontWithinReachOnly() {
        Vec3 eyePos = new Vec3(0.0, 1.62, 0.0);
        Vec3 lookForward = new Vec3(0.0, 0.0, 1.0);

        AABB inFront = new AABB(-0.5, 0.5, 2.0, 0.5, 2.0, 3.0);
        assertTrue(ParryWindowMath.isWithinSwingArc(eyePos, lookForward, inFront, 3.65, 0.35));

        AABB tooFar = new AABB(-0.5, 0.5, 5.0, 0.5, 2.0, 6.0);
        assertFalse(ParryWindowMath.isWithinSwingArc(eyePos, lookForward, tooFar, 3.65, 0.35));

        AABB behindPlayer = new AABB(-0.5, 0.5, -3.0, 0.5, 2.0, -2.0);
        assertFalse(ParryWindowMath.isWithinSwingArc(eyePos, lookForward, behindPlayer, 3.65, 0.35));

        AABB overlappingEyes = new AABB(-0.5, 1.0, -0.5, 0.5, 2.2, 0.5);
        assertTrue(ParryWindowMath.isWithinSwingArc(eyePos, lookForward, overlappingEyes, 3.65, 0.35));
    }

    @Test
    void clashPointStaysInFrontOfPlayerEvenAgainstDistantBosses() {
        Vec3 eyePos = new Vec3(0.0, 1.62, 0.0);
        Vec3 lookForward = new Vec3(0.0, 0.0, 1.0);
        Vec3 distantBossChest = new Vec3(0.0, 3.5, 5.5);

        Vec3 clashPoint = ParryWindowMath.computeClashPoint(eyePos, lookForward, distantBossChest);
        assertEquals(0.0, clashPoint.x, 1.0E-4);
        assertEquals(1.52, clashPoint.y, 1.0E-4);
        assertEquals(1.15, clashPoint.z, 1.0E-4);

        // Very close mob keeps clash point cleanly in front of the player (clamped >= 0.65)
        Vec3 pointBlankMob = new Vec3(0.0, 1.5, 0.4);
        Vec3 closeClash = ParryWindowMath.computeClashPoint(eyePos, lookForward, pointBlankMob);
        assertEquals(0.65, closeClash.z, 1.0E-4);
    }

    @Test
    void attackStrengthRequirementBlocksCooldownAndDesyncAndSpoofing() {
        assertTrue(ParryWindowMath.meetsAttackStrengthRequirement(1.0F, 1.0F, 1.0));
        assertFalse(ParryWindowMath.meetsAttackStrengthRequirement(0.95F, 0.95F, 1.0));
        assertFalse(ParryWindowMath.meetsAttackStrengthRequirement(1.0F, 0.4F, 1.0));
        assertFalse(ParryWindowMath.meetsAttackStrengthRequirement(0.3F, 1.0F, 1.0));
        assertFalse(ParryWindowMath.meetsAttackStrengthRequirement(Float.NaN, 1.0F, 1.0));
        assertFalse(ParryWindowMath.meetsAttackStrengthRequirement(1.0F, Float.NaN, 1.0));
        assertFalse(ParryWindowMath.meetsAttackStrengthRequirement(-0.2F, 1.0F, 0.5));
        assertTrue(ParryWindowMath.meetsAttackStrengthRequirement(0.6F, 0.55F, 0.5));
    }
}
