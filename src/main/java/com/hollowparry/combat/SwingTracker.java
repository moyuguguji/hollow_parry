package com.hollowparry.combat;

import com.hollowparry.api.ParrySource;
import com.hollowparry.config.HollowParryConfig;
import com.hollowparry.mixin.MobAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks mob melee swings intercepted and delayed by StrikeAfterSwing.
 */
public final class SwingTracker {
    private static final Map<UUID, ActiveMobSwing> ACTIVE_SWINGS = new ConcurrentHashMap<>();

    private SwingTracker() {
    }

    public static void onMobSwingQueued(Mob mob, Entity target, long currentTick, long executeTick, int delayTicks) {
        if (mob == null || mob.level().isClientSide()) {
            return;
        }
        UUID mobId = mob.getUUID();
        ActiveMobSwing existing = ACTIVE_SWINGS.get(mobId);
        // StrikeAfterSwing returns true when an attacker already has a pending attack queued;
        // avoid resetting startTick or telegraph state for the same swing.
        if (existing != null && !existing.parried && existing.executeTick == executeTick) {
            return;
        }

        long windowStart = ParryWindowMath.computeParryWindowStartTick(
                currentTick,
                executeTick,
                HollowParryConfig.SERVER.parryWindowRatio.get(),
                HollowParryConfig.SERVER.minParryWindowTicks.get(),
                HollowParryConfig.SERVER.maxParryWindowTicks.get()
        );

        ActiveMobSwing swing = new ActiveMobSwing(
                mobId,
                new WeakReference<>(mob),
                target != null ? target.getUUID() : null,
                currentTick,
                executeTick,
                delayTicks,
                windowStart
        );
        ACTIVE_SWINGS.put(mobId, swing);

        if (currentTick >= windowStart && HollowParryConfig.SERVER.showParryTelegraph.get()
                && ParryManager.isMobParryable(mob)) {
            swing.telegraphSent = true;
            ParryManager.dispatchTelegraph(mob, ParrySource.STRIKE_AFTER_SWING, null, null);
        }
    }

    public static void onServerSwingTick(long currentTick) {
        if (ACTIVE_SWINGS.isEmpty()) {
            return;
        }
        boolean sendTelegraph = HollowParryConfig.SERVER.showParryTelegraph.get();
        Iterator<Map.Entry<UUID, ActiveMobSwing>> iterator = ACTIVE_SWINGS.entrySet().iterator();
        while (iterator.hasNext()) {
            ActiveMobSwing swing = iterator.next().getValue();
            Mob mob = swing.mobRef.get();
            if (mob == null || !mob.isAlive() || mob.isRemoved() || currentTick > swing.executeTick + 2L) {
                iterator.remove();
                continue;
            }
            if (sendTelegraph && !swing.parried && !swing.telegraphSent
                    && ParryWindowMath.isInParryWindow(currentTick, swing.parryWindowStartTick, swing.executeTick)
                    && ParryManager.isMobParryable(mob)) {
                swing.telegraphSent = true;
                ParryManager.dispatchTelegraph(mob, ParrySource.STRIKE_AFTER_SWING, null, null);
            }
        }
    }

    @Nullable
    public static ActiveMobSwing getActiveSwing(UUID mobId) {
        return ACTIVE_SWINGS.get(mobId);
    }

    @Nullable
    public static ActiveMobSwing findParryableSwing(Mob mob, long currentTick) {
        if (mob == null) {
            return null;
        }
        ActiveMobSwing swing = ACTIVE_SWINGS.get(mob.getUUID());
        if (swing == null || swing.parried) {
            return null;
        }
        return ParryWindowMath.isInParryWindow(currentTick, swing.parryWindowStartTick, swing.executeTick)
                ? swing
                : null;
    }

    /**
     * Finds all parryable swinging mobs whose clash box intersects the player's melee swing arc.
     * Used for safe-distance air-swing blade clashes (matching Hollow Knight's hitbox-to-hitbox parry).
     */
    public static List<SwingMatch> findSwingsInArc(ServerPlayer player, long currentTick) {
        List<SwingMatch> matches = new ArrayList<>();
        if (ACTIVE_SWINGS.isEmpty()) {
            return matches;
        }

        Vec3 eyePos = player.getEyePosition();
        Vec3 lookDir = player.getLookAngle();
        double maxReach = player.entityInteractionRange() + HollowParryConfig.SERVER.clashReachBonus.get();
        double expand = HollowParryConfig.SERVER.clashHitboxExpansion.get();
        double minDot = HollowParryConfig.SERVER.clashArcMinDot.get();
        boolean allowOthers = HollowParryConfig.SERVER.allowParryingAttacksOnOthers.get();

        for (ActiveMobSwing swing : ACTIVE_SWINGS.values()) {
            if (swing.parried) {
                continue;
            }
            if (!ParryWindowMath.isInParryWindow(currentTick, swing.parryWindowStartTick, swing.executeTick)) {
                continue;
            }
            Mob mob = swing.mobRef.get();
            if (mob == null || !mob.isAlive() || mob.isRemoved() || mob.level() != player.level()) {
                continue;
            }
            if (!allowOthers && swing.targetId != null && !swing.targetId.equals(player.getUUID())) {
                continue;
            }
            if (!ParryManager.isMobParryable(mob)) {
                continue;
            }

            AABB attackBox = ((MobAccessor) mob).hollow_parry$getAttackBoundingBox()
                    .minmax(mob.getBoundingBox())
                    .inflate(expand);

            if (ParryWindowMath.isWithinSwingArc(eyePos, lookDir, attackBox, maxReach, minDot)) {
                double distSq = eyePos.distanceToSqr(mob.getBoundingBox().getCenter());
                matches.add(new SwingMatch(mob, swing, distSq));
            }
        }

        matches.sort(Comparator.comparingDouble(SwingMatch::distanceSq));
        return matches;
    }

    public static void remove(UUID mobId) {
        if (mobId != null) {
            ACTIVE_SWINGS.remove(mobId);
        }
    }

    public static void clear() {
        ACTIVE_SWINGS.clear();
    }

    public record SwingMatch(Mob mob, ActiveMobSwing swing, double distanceSq) {
    }

    public static final class ActiveMobSwing {
        public final UUID mobId;
        public final WeakReference<Mob> mobRef;
        @Nullable
        public final UUID targetId;
        public final long startTick;
        public final long executeTick;
        public final int totalDelayTicks;
        public final long parryWindowStartTick;
        public boolean telegraphSent;
        public boolean parried;

        public ActiveMobSwing(
                UUID mobId,
                WeakReference<Mob> mobRef,
                @Nullable UUID targetId,
                long startTick,
                long executeTick,
                int totalDelayTicks,
                long parryWindowStartTick
        ) {
            this.mobId = mobId;
            this.mobRef = mobRef;
            this.targetId = targetId;
            this.startTick = startTick;
            this.executeTick = executeTick;
            this.totalDelayTicks = totalDelayTicks;
            this.parryWindowStartTick = parryWindowStartTick;
        }
    }
}
