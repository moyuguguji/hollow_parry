package com.hollowparry.api.event;

import com.hollowparry.api.ParrySource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Fired on {@link net.neoforged.neoforge.common.NeoForge#EVENT_BUS} on the logical server
 * immediately before a Hollow Knight parry is committed.
 *
 * <p>Cancelling this event prevents the parry from occurring (the mob's pending attack is NOT
 * cancelled and no i-frames/hitstop/recoil are applied). Listeners may also tune per-parry
 * parameters such as hitstop duration, i-frames, recoil, pogo bounce, direct damage behavior,
 * and visual clash point.</p>
 */
public class ParryAttemptEvent extends Event implements ICancellableEvent {
    private final ServerPlayer player;
    private final Mob attacker;
    private final ParrySource source;
    private final boolean directHit;
    @Nullable
    private final String attackId;
    @Nullable
    private final String windowLabel;
    private final int upcomingStreak;

    private boolean pogo;
    private boolean dealDamageOnDirectHit;
    private boolean freezeMob;
    private int hitstopTicks;
    private int postFreezeInvulnTicks;
    private int clientHitstopDurationMs;
    private double horizontalRecoil;
    private double pogoBounceVelocity;
    private double mobKnockback;
    private Vec3 clashPoint;

    public ParryAttemptEvent(
            ServerPlayer player,
            Mob attacker,
            ParrySource source,
            boolean directHit,
            @Nullable String attackId,
            @Nullable String windowLabel,
            int upcomingStreak,
            boolean pogo,
            boolean dealDamageOnDirectHit,
            boolean freezeMob,
            int hitstopTicks,
            int postFreezeInvulnTicks,
            int clientHitstopDurationMs,
            double horizontalRecoil,
            double pogoBounceVelocity,
            double mobKnockback,
            Vec3 clashPoint
    ) {
        this.player = Objects.requireNonNull(player, "player");
        this.attacker = Objects.requireNonNull(attacker, "attacker");
        this.source = Objects.requireNonNull(source, "source");
        this.directHit = directHit;
        this.attackId = attackId;
        this.windowLabel = windowLabel;
        this.upcomingStreak = Math.max(1, upcomingStreak);
        this.pogo = pogo;
        this.dealDamageOnDirectHit = dealDamageOnDirectHit;
        this.freezeMob = freezeMob;
        this.hitstopTicks = Math.max(0, hitstopTicks);
        this.postFreezeInvulnTicks = Math.max(0, postFreezeInvulnTicks);
        this.clientHitstopDurationMs = Math.max(0, clientHitstopDurationMs);
        this.horizontalRecoil = sanitizeNonNegative(horizontalRecoil);
        this.pogoBounceVelocity = sanitizeNonNegative(pogoBounceVelocity);
        this.mobKnockback = sanitizeNonNegative(mobKnockback);
        this.clashPoint = Objects.requireNonNull(clashPoint, "clashPoint");
    }

    public ServerPlayer getPlayer() {
        return player;
    }

    public Mob getAttacker() {
        return attacker;
    }

    public ParrySource getSource() {
        return source;
    }

    public boolean isDirectHit() {
        return directHit;
    }

    @Nullable
    public String getAttackId() {
        return attackId;
    }

    @Nullable
    public String getWindowLabel() {
        return windowLabel;
    }

    public int getUpcomingStreak() {
        return upcomingStreak;
    }

    public boolean isPogo() {
        return pogo;
    }

    public void setPogo(boolean pogo) {
        this.pogo = pogo;
    }

    public boolean isDealDamageOnDirectHit() {
        return dealDamageOnDirectHit;
    }

    public void setDealDamageOnDirectHit(boolean dealDamageOnDirectHit) {
        this.dealDamageOnDirectHit = dealDamageOnDirectHit;
    }

    public boolean isFreezeMob() {
        return freezeMob;
    }

    public void setFreezeMob(boolean freezeMob) {
        this.freezeMob = freezeMob;
    }

    public int getHitstopTicks() {
        return hitstopTicks;
    }

    public void setHitstopTicks(int hitstopTicks) {
        this.hitstopTicks = Math.max(0, hitstopTicks);
    }

    public int getPostFreezeInvulnTicks() {
        return postFreezeInvulnTicks;
    }

    public void setPostFreezeInvulnTicks(int postFreezeInvulnTicks) {
        this.postFreezeInvulnTicks = Math.max(0, postFreezeInvulnTicks);
    }

    public int getClientHitstopDurationMs() {
        return clientHitstopDurationMs;
    }

    public void setClientHitstopDurationMs(int clientHitstopDurationMs) {
        this.clientHitstopDurationMs = Math.max(0, clientHitstopDurationMs);
    }

    public double getHorizontalRecoil() {
        return horizontalRecoil;
    }

    public void setHorizontalRecoil(double horizontalRecoil) {
        this.horizontalRecoil = sanitizeNonNegative(horizontalRecoil);
    }

    public double getPogoBounceVelocity() {
        return pogoBounceVelocity;
    }

    public void setPogoBounceVelocity(double pogoBounceVelocity) {
        this.pogoBounceVelocity = sanitizeNonNegative(pogoBounceVelocity);
    }

    public double getMobKnockback() {
        return mobKnockback;
    }

    public void setMobKnockback(double mobKnockback) {
        this.mobKnockback = sanitizeNonNegative(mobKnockback);
    }

    public Vec3 getClashPoint() {
        return clashPoint;
    }

    public void setClashPoint(Vec3 clashPoint) {
        if (clashPoint != null
                && Double.isFinite(clashPoint.x)
                && Double.isFinite(clashPoint.y)
                && Double.isFinite(clashPoint.z)) {
            this.clashPoint = clashPoint;
        }
    }

    private static double sanitizeNonNegative(double value) {
        if (!Double.isFinite(value) || value < 0.0) {
            return 0.0;
        }
        return value;
    }
}
