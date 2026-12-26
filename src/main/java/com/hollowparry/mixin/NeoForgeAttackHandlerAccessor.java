package com.hollowparry.mixin;

import cc.sighs.strikeafterswing.NeoForgeAttackHandler;
import cc.sighs.strikeafterswing.common.PendingAttackManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = NeoForgeAttackHandler.class, remap = false)
public interface NeoForgeAttackHandlerAccessor {
    @Accessor("PENDING_ATTACKS")
    static PendingAttackManager<Mob, Entity> hollow_parry$getPendingAttacks() {
        throw new AssertionError();
    }
}
