package com.hollowparry.bridge;

import cc.sighs.strikeafterswing.common.AttackBridge;
import cc.sighs.strikeafterswing.common.PendingAttackManager;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies compile and runtime compatibility with StrikeAfterSwing's PendingAttackManager lifecycle.
 */
class StrikeAfterSwingLifecycleTest {

    @Test
    void pendingAttackExecutesExactlyAfterConfiguredWindupTicks() {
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

        assertTrue(manager.delayAttack("zombie", "player", 6));
        for (int i = 0; i < 5; i++) {
            manager.tick();
            assertEquals(0, executedCount.get(), "Attack should still be in windup at tick " + (i + 1));
        }
        manager.tick();
        assertEquals(1, executedCount.get(), "Attack should execute on tick 6");
    }
}
