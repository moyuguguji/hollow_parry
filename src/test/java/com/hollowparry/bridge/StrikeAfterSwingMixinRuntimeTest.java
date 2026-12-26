package com.hollowparry.bridge;

import cc.sighs.strikeafterswing.common.AttackBridge;
import cc.sighs.strikeafterswing.common.PendingAttackManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies real NeoForge runtime Mixin application on StrikeAfterSwing's PendingAttackManager,
 * PendingAttack inner class, and NeoForgeAttackHandler.
 */
class StrikeAfterSwingMixinRuntimeTest {

    @Test
    void mixinsApplyCleanlyAndCancelPendingAttackWorks() {
        AtomicInteger executedCount = new AtomicInteger(0);
        PendingAttackManager<String, String> manager = new PendingAttackManager<>(new AttackBridge<>() {
            @Override
            public boolean isAttackerUsable(String attacker) {
                return true;
            }

            @Override
            public boolean isTargetUsable(String target) {
                return true;
            }

            @Override
            public double horizontalDistanceSq(String attacker, String target) {
                return 4.0;
            }

            @Override
            public boolean isTargetInReach(String attacker, String target, double committedDistanceSq) {
                return true;
            }

            @Override
            public void performAttack(String attacker, String target) {
                executedCount.incrementAndGet();
            }
        });

        // Verify PendingAttackManagerMixin applied cleanly
        assertInstanceOf(PendingAttackManagerDuck.class, manager);
        PendingAttackManagerDuck duck = (PendingAttackManagerDuck) (Object) manager;

        assertTrue(manager.delayAttack("zombie_a", "player_1", 6));
        assertTrue(duck.hollow_parry$hasPendingAttackFor("zombie_a"));
        assertEquals(6L, duck.hollow_parry$getExecuteTick("zombie_a"));

        // Verify deferring pending attack (used during mob hitstop) works on final field via @Mutable accessor
        assertTrue(duck.hollow_parry$deferPendingAttack("zombie_a", 2L));
        assertEquals(8L, duck.hollow_parry$getExecuteTick("zombie_a"));

        // Verify cancelling a parried attack prevents execution
        assertTrue(duck.hollow_parry$cancelPendingAttack("zombie_a"));
        assertFalse(duck.hollow_parry$hasPendingAttackFor("zombie_a"));

        for (int i = 0; i < 10; i++) {
            manager.tick();
        }
        assertEquals(0, executedCount.get(), "Cancelled pending attack must never execute");

        // Verify NeoForgeAttackHandlerAccessor bridges to StrikeAfterSwing's real static manager
        PendingAttackManager<Mob, Entity> realManager =
                com.hollowparry.mixin.NeoForgeAttackHandlerAccessor.hollow_parry$getPendingAttacks();
        assertNotNull(realManager);
        assertInstanceOf(PendingAttackManagerDuck.class, realManager);
        assertEquals(StrikeAfterSwingBridge.currentTick(), ((PendingAttackManagerDuck) (Object) realManager).hollow_parry$getTickCounter());
    }
}
