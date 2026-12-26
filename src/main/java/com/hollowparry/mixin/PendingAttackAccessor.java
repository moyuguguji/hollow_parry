package com.hollowparry.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "cc.sighs.strikeafterswing.common.PendingAttackManager$PendingAttack", remap = false)
public interface PendingAttackAccessor {
    @Accessor("attacker")
    Object hollow_parry$getAttacker();

    @Accessor("target")
    Object hollow_parry$getTarget();

    @Accessor("executeTick")
    long hollow_parry$getExecuteTick();

    @Mutable
    @Accessor("executeTick")
    void hollow_parry$setExecuteTick(long executeTick);

    @Accessor("committedDistanceSq")
    double hollow_parry$getCommittedDistanceSq();
}
