package com.hollowparry.mixin;

import cc.sighs.strikeafterswing.common.PendingAttackManager;
import com.hollowparry.bridge.PendingAttackManagerDuck;
import com.hollowparry.combat.ParryManager;
import com.hollowparry.combat.SwingTracker;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Iterator;
import java.util.List;

@Mixin(value = PendingAttackManager.class, remap = false)
public abstract class PendingAttackManagerMixin implements PendingAttackManagerDuck {
    @Shadow
    @Final
    private List<?> pendingAttacks;

    @Shadow
    private boolean bypassing;

    @Shadow
    private long tickCounter;

    @Override
    public long hollow_parry$getTickCounter() {
        return this.tickCounter;
    }

    @Override
    public boolean hollow_parry$isBypassing() {
        return this.bypassing;
    }

    @Override
    public boolean hollow_parry$cancelPendingAttack(Object attacker) {
        if (attacker == null) {
            return false;
        }
        Iterator<?> iterator = this.pendingAttacks.iterator();
        boolean removed = false;
        while (iterator.hasNext()) {
            PendingAttackAccessor entry = (PendingAttackAccessor) iterator.next();
            if (entry.hollow_parry$getAttacker() == attacker) {
                iterator.remove();
                removed = true;
            }
        }
        return removed;
    }

    @Override
    public boolean hollow_parry$hasPendingAttackFor(Object attacker) {
        if (attacker == null) {
            return false;
        }
        for (Object raw : this.pendingAttacks) {
            PendingAttackAccessor entry = (PendingAttackAccessor) raw;
            if (entry.hollow_parry$getAttacker() == attacker) {
                return true;
            }
        }
        return false;
    }

    @Override
    public long hollow_parry$getExecuteTick(Object attacker) {
        if (attacker == null) {
            return -1L;
        }
        for (Object raw : this.pendingAttacks) {
            PendingAttackAccessor entry = (PendingAttackAccessor) raw;
            if (entry.hollow_parry$getAttacker() == attacker) {
                return entry.hollow_parry$getExecuteTick();
            }
        }
        return -1L;
    }

    @Override
    public boolean hollow_parry$deferPendingAttack(Object attacker, long extraTicks) {
        if (attacker == null || extraTicks <= 0L) {
            return false;
        }
        boolean deferred = false;
        for (Object raw : this.pendingAttacks) {
            PendingAttackAccessor entry = (PendingAttackAccessor) raw;
            if (entry.hollow_parry$getAttacker() == attacker) {
                entry.hollow_parry$setExecuteTick(entry.hollow_parry$getExecuteTick() + extraTicks);
                deferred = true;
            }
        }
        return deferred;
    }

    @Inject(method = "delayAttack", at = @At("RETURN"))
    private void hollow_parry$onDelayAttack(Object attacker, Object target, int delayTicks, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() || this.bypassing) {
            return;
        }
        if (attacker instanceof Mob mob && target instanceof Entity targetEntity) {
            long executeTick = this.hollow_parry$getExecuteTick(mob);
            if (executeTick > 0L) {
                SwingTracker.onMobSwingQueued(mob, targetEntity, this.tickCounter, executeTick, Math.max(1, delayTicks));
            }
        }
    }

    @Inject(method = "execute", at = @At("HEAD"), cancellable = true)
    private void hollow_parry$onBeforeExecute(@Coerce Object rawAttack, CallbackInfo ci) {
        PendingAttackAccessor attack = (PendingAttackAccessor) rawAttack;
        Object attackerObj = attack.hollow_parry$getAttacker();
        Object targetObj = attack.hollow_parry$getTarget();
        if (attackerObj instanceof Mob mob) {
            Entity targetEntity = targetObj instanceof Entity e ? e : null;
            if (ParryManager.shouldCancelDelayedExecution(mob, targetEntity)) {
                SwingTracker.remove(mob.getUUID());
                ci.cancel();
                return;
            }
            SwingTracker.remove(mob.getUUID());
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void hollow_parry$onAfterTick(CallbackInfo ci) {
        SwingTracker.onServerSwingTick(this.tickCounter);
    }
}
