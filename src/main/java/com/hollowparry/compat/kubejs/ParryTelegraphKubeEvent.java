package com.hollowparry.compat.kubejs;

import com.hollowparry.api.ParrySource;
import com.hollowparry.api.event.ParryTelegraphEvent;
import dev.latvian.mods.kubejs.entity.KubeLivingEntityEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

/**
 * KubeJS wrapper around {@link ParryTelegraphEvent}.
 */
public class ParryTelegraphKubeEvent implements KubeLivingEntityEvent {
    private final ParryTelegraphEvent delegate;
    @Nullable
    private final ResourceLocation attackerId;

    public ParryTelegraphKubeEvent(ParryTelegraphEvent delegate, @Nullable ResourceLocation attackerId) {
        this.delegate = delegate;
        this.attackerId = attackerId != null ? attackerId : BuiltInRegistries.ENTITY_TYPE.getKey(delegate.getAttacker().getType());
    }

    @Override
    public Mob getEntity() {
        return delegate.getAttacker();
    }

    public Mob getAttacker() {
        return delegate.getAttacker();
    }

    @Nullable
    public String getAttackerId() {
        return attackerId == null ? null : attackerId.toString();
    }

    public String getSource() {
        return delegate.getSource().getId();
    }

    public ParrySource getParrySource() {
        return delegate.getSource();
    }

    @Nullable
    public String getAttackId() {
        return delegate.getAttackId();
    }

    @Nullable
    public String getWindowLabel() {
        return delegate.getWindowLabel();
    }
}
