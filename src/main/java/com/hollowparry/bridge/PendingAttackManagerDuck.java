package com.hollowparry.bridge;

/**
 * Duck interface mixed into {@code cc.sighs.strikeafterswing.common.PendingAttackManager}.
 */
public interface PendingAttackManagerDuck {
    long hollow_parry$getTickCounter();

    boolean hollow_parry$isBypassing();

    boolean hollow_parry$cancelPendingAttack(Object attacker);

    boolean hollow_parry$hasPendingAttackFor(Object attacker);

    long hollow_parry$getExecuteTick(Object attacker);

    boolean hollow_parry$deferPendingAttack(Object attacker, long extraTicks);
}
