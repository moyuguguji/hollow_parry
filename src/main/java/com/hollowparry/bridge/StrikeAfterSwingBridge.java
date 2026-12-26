package com.hollowparry.bridge;

import cc.sighs.strikeafterswing.common.PendingAttackManager;
import com.hollowparry.mixin.NeoForgeAttackHandlerAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/**
 * Safe bridge for querying and cancelling StrikeAfterSwing's pending mob melee attacks.
 */
public final class StrikeAfterSwingBridge {
    private StrikeAfterSwingBridge() {
    }

    private static PendingAttackManagerDuck duck() {
        PendingAttackManager<Mob, Entity> manager = NeoForgeAttackHandlerAccessor.hollow_parry$getPendingAttacks();
        return (PendingAttackManagerDuck) (Object) manager;
    }

    public static long currentTick() {
        return duck().hollow_parry$getTickCounter();
    }

    public static boolean isBypassing() {
        return duck().hollow_parry$isBypassing();
    }

    public static boolean hasPendingAttack(Mob mob) {
        return mob != null && duck().hollow_parry$hasPendingAttackFor(mob);
    }

    public static boolean cancelPendingAttack(Mob mob) {
        return mob != null && duck().hollow_parry$cancelPendingAttack(mob);
    }

    public static long getExecuteTick(Mob mob) {
        return mob == null ? -1L : duck().hollow_parry$getExecuteTick(mob);
    }

    public static boolean deferPendingAttack(Mob mob, long extraTicks) {
        return mob != null && duck().hollow_parry$deferPendingAttack(mob, extraTicks);
    }
}
