package com.hollowparry.api.event;

import com.hollowparry.api.ParrySource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Fired on {@link net.neoforged.neoforge.common.NeoForge#EVENT_BUS} on the logical server
 * immediately after a Hollow Knight parry succeeds and its core effects have been applied.
 *
 * <p>Ideal for awarding buffs, healing, restoring durability, granting custom resources,
 * triggering counter-effects, or tracking stats from Java mods or KubeJS scripts.</p>
 */
public class ParrySuccessEvent extends Event {
    private final ServerPlayer player;
    private final Mob attacker;
    private final ParrySource source;
    private final boolean directHit;
    @Nullable
    private final String attackId;
    @Nullable
    private final String windowLabel;
    private final int parryStreak;
    private final boolean pogo;
    private final boolean dealtDamageOnDirectHit;
    private final boolean mobFrozen;
    private final int hitstopTicks;
    private final int totalInvulnTicks;
    private final Vec3 clashPoint;

    public ParrySuccessEvent(
            ServerPlayer player,
            Mob attacker,
            ParrySource source,
            boolean directHit,
            @Nullable String attackId,
            @Nullable String windowLabel,
            int parryStreak,
            boolean pogo,
            boolean dealtDamageOnDirectHit,
            boolean mobFrozen,
            int hitstopTicks,
            int totalInvulnTicks,
            Vec3 clashPoint
    ) {
        this.player = Objects.requireNonNull(player, "player");
        this.attacker = Objects.requireNonNull(attacker, "attacker");
        this.source = Objects.requireNonNull(source, "source");
        this.directHit = directHit;
        this.attackId = attackId;
        this.windowLabel = windowLabel;
        this.parryStreak = parryStreak;
        this.pogo = pogo;
        this.dealtDamageOnDirectHit = dealtDamageOnDirectHit;
        this.mobFrozen = mobFrozen;
        this.hitstopTicks = hitstopTicks;
        this.totalInvulnTicks = totalInvulnTicks;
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

    public int getParryStreak() {
        return parryStreak;
    }

    public boolean isPogo() {
        return pogo;
    }

    public boolean isDealtDamageOnDirectHit() {
        return dealtDamageOnDirectHit;
    }

    public boolean isMobFrozen() {
        return mobFrozen;
    }

    public int getHitstopTicks() {
        return hitstopTicks;
    }

    public int getTotalInvulnTicks() {
        return totalInvulnTicks;
    }

    public Vec3 getClashPoint() {
        return clashPoint;
    }
}
