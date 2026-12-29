package com.hollowparry.compat.kubejs;

import com.hollowparry.api.ParrySource;
import com.hollowparry.api.event.ParrySuccessEvent;
import dev.latvian.mods.kubejs.player.KubePlayerEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * KubeJS wrapper around {@link ParrySuccessEvent}.
 */
public class ParrySuccessKubeEvent implements KubePlayerEvent {
    private final ParrySuccessEvent delegate;
    @Nullable
    private final ResourceLocation attackerId;

    public ParrySuccessKubeEvent(ParrySuccessEvent delegate, @Nullable ResourceLocation attackerId) {
        this.delegate = delegate;
        this.attackerId = attackerId != null ? attackerId : BuiltInRegistries.ENTITY_TYPE.getKey(delegate.getAttacker().getType());
    }

    @Override
    public ServerPlayer getEntity() {
        return delegate.getPlayer();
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

    public boolean isDirectHit() {
        return delegate.isDirectHit();
    }

    @Nullable
    public String getAttackId() {
        return delegate.getAttackId();
    }

    @Nullable
    public String getWindowLabel() {
        return delegate.getWindowLabel();
    }

    public int getParryStreak() {
        return delegate.getParryStreak();
    }

    public boolean isPogo() {
        return delegate.isPogo();
    }

    public boolean isDealtDamageOnDirectHit() {
        return delegate.isDealtDamageOnDirectHit();
    }

    public boolean isMobFrozen() {
        return delegate.isMobFrozen();
    }

    public int getHitstopTicks() {
        return delegate.getHitstopTicks();
    }

    public int getTotalInvulnTicks() {
        return delegate.getTotalInvulnTicks();
    }

    public Vec3 getClashPoint() {
        return delegate.getClashPoint();
    }
}
