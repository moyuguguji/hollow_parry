package com.hollowparry.compat.kubejs;

import com.hollowparry.api.ParrySource;
import com.hollowparry.api.event.ParryAttemptEvent;
import dev.latvian.mods.kubejs.player.KubePlayerEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * KubeJS wrapper around {@link ParryAttemptEvent}.
 */
public class ParryAttemptKubeEvent implements KubePlayerEvent {
    private final ParryAttemptEvent delegate;
    @Nullable
    private final ResourceLocation attackerId;

    public ParryAttemptKubeEvent(ParryAttemptEvent delegate, @Nullable ResourceLocation attackerId) {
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

    public int getUpcomingStreak() {
        return delegate.getUpcomingStreak();
    }

    public boolean isPogo() {
        return delegate.isPogo();
    }

    public void setPogo(boolean pogo) {
        delegate.setPogo(pogo);
    }

    public boolean isDealDamageOnDirectHit() {
        return delegate.isDealDamageOnDirectHit();
    }

    public void setDealDamageOnDirectHit(boolean dealDamageOnDirectHit) {
        delegate.setDealDamageOnDirectHit(dealDamageOnDirectHit);
    }

    public boolean isFreezeMob() {
        return delegate.isFreezeMob();
    }

    public void setFreezeMob(boolean freezeMob) {
        delegate.setFreezeMob(freezeMob);
    }

    public int getHitstopTicks() {
        return delegate.getHitstopTicks();
    }

    public void setHitstopTicks(int hitstopTicks) {
        delegate.setHitstopTicks(hitstopTicks);
    }

    public int getPostFreezeInvulnTicks() {
        return delegate.getPostFreezeInvulnTicks();
    }

    public void setPostFreezeInvulnTicks(int postFreezeInvulnTicks) {
        delegate.setPostFreezeInvulnTicks(postFreezeInvulnTicks);
    }

    public int getClientHitstopDurationMs() {
        return delegate.getClientHitstopDurationMs();
    }

    public void setClientHitstopDurationMs(int clientHitstopDurationMs) {
        delegate.setClientHitstopDurationMs(clientHitstopDurationMs);
    }

    public double getHorizontalRecoil() {
        return delegate.getHorizontalRecoil();
    }

    public void setHorizontalRecoil(double horizontalRecoil) {
        delegate.setHorizontalRecoil(horizontalRecoil);
    }

    public double getPogoBounceVelocity() {
        return delegate.getPogoBounceVelocity();
    }

    public void setPogoBounceVelocity(double pogoBounceVelocity) {
        delegate.setPogoBounceVelocity(pogoBounceVelocity);
    }

    public double getMobKnockback() {
        return delegate.getMobKnockback();
    }

    public void setMobKnockback(double mobKnockback) {
        delegate.setMobKnockback(mobKnockback);
    }

    public Vec3 getClashPoint() {
        return delegate.getClashPoint();
    }

    public void setClashPoint(Vec3 clashPoint) {
        delegate.setClashPoint(clashPoint);
    }

    public void setClashPoint(double x, double y, double z) {
        delegate.setClashPoint(new Vec3(x, y, z));
    }
}
