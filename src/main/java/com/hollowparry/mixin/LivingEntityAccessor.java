package com.hollowparry.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("attackStrengthTicker")
    int hollow_parry$getAttackStrengthTicker();

    @Accessor("attackStrengthTicker")
    void hollow_parry$setAttackStrengthTicker(int ticks);
}
