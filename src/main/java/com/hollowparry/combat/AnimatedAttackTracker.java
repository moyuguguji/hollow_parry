package com.hollowparry.combat;

import com.hollowparry.api.ParrySource;
import com.hollowparry.compat.AnimatedAttackProviders;
import com.hollowparry.compat.AnimatedAttackProviders.ActiveAttackState;
import com.hollowparry.config.HollowParryConfig;
import com.hollowparry.data.AttackParryRule.AttackMoveRule;
import com.hollowparry.data.AttackParryRule.EntityAttackRuleSet;
import com.hollowparry.data.AttackParryRule.ParryTickWindow;
import com.hollowparry.data.AttackRuleManager;
import com.hollowparry.mixin.MobAccessor;
import net.minecraft.server.level.ServerPlayer;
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
 * Tracks active data-driven animated attacks (Cataclysm, Mowzie's Mobs, and custom datapack mobs),
 * sends parry telegraph glints at exact window start ticks, matches direct/air-swing parries,
 * and remembers parried windows so an early-window parry cleanly negates that strike's hit tick.
 */
public final class AnimatedAttackTracker {
    private static final Map<UUID, TrackedMob> TRACKED_MOBS = new ConcurrentHashMap<>();
    private static final Map<ParriedWindowKey, Long> PARRIED_WINDOWS = new ConcurrentHashMap<>();

    private AnimatedAttackTracker() {
    }

    /**
     * Called on {@code EntityTickEvent.Post} for server-side mobs.
     * Exits in O(1) for mobs that have no data-driven attack rule.
     */
    public static void onMobTickPost(Mob mob) {
        if (mob == null || !mob.isAlive() || mob.isRemoved()) {
            return;
        }
        EntityAttackRuleSet rules = AttackRuleManager.getRulesFor(mob);
        if (rules == null) {
            return;
        }

        ActiveAttackState state = AnimatedAttackProviders.inspect(mob, rules.provider());
        UUID mobId = mob.getUUID();
        if (state == null) {
            TRACKED_MOBS.remove(mobId);
            return;
        }

        AttackMoveRule moveRule = rules.getMoveRule(state.attackId());
        if (moveRule == null || !moveRule.parryable()) {
            TRACKED_MOBS.remove(mobId);
            return;
        }

        TrackedMob tracked = TRACKED_MOBS.computeIfAbsent(mobId, id -> new TrackedMob(new WeakReference<>(mob)));
        tracked.mobRef = new WeakReference<>(mob);
        tracked.rules = rules;
        tracked.moveRule = moveRule;

        // Detect a new animation/state instance (either attackId changed or tick wrapped back)
        if (!state.attackId().equals(tracked.attackId) || state.currentTick() < tracked.lastTick) {
            tracked.attackId = state.attackId();
            tracked.instanceEpoch++;
            tracked.lastTelegraphedWindowIndex = -1;
        }
        tracked.lastTick = state.currentTick();
        tracked.lastSeenGameTime = mob.level().getGameTime();

        ParryTickWindow activeWindow = moveRule.findActiveWindow(state.currentTick());
        if (activeWindow != null
                && activeWindow.windowIndex() != tracked.lastTelegraphedWindowIndex
                && HollowParryConfig.SERVER.showParryTelegraph.get()
                && ParryManager.isMobParryable(mob)) {
            tracked.lastTelegraphedWindowIndex = activeWindow.windowIndex();
            ParryManager.dispatchTelegraph(mob, ParrySource.ANIMATED_RULE, moveRule.id(), activeWindow.label());
        }
    }

    /**
     * Checks if {@code mob} is currently inside an unparried data-driven parry window for {@code player}.
     */
    @Nullable
    public static AnimatedParryMatch findParryableWindow(Mob mob, ServerPlayer player) {
        if (mob == null || player == null) {
            return null;
        }
        EntityAttackRuleSet rules = AttackRuleManager.getRulesFor(mob);
        if (rules == null) {
            return null;
        }
        ActiveAttackState state = AnimatedAttackProviders.inspect(mob, rules.provider());
        if (state == null) {
            return null;
        }
        AttackMoveRule moveRule = rules.getMoveRule(state.attackId());
        if (moveRule == null || !moveRule.parryable()) {
            return null;
        }
        ParryTickWindow window = moveRule.findActiveWindow(state.currentTick());
        if (window == null) {
            return null;
        }

        TrackedMob tracked = TRACKED_MOBS.computeIfAbsent(mob.getUUID(), id -> new TrackedMob(new WeakReference<>(mob)));
        if (!state.attackId().equals(tracked.attackId) || state.currentTick() < tracked.lastTick) {
            tracked.attackId = state.attackId();
            tracked.instanceEpoch++;
            tracked.lastTelegraphedWindowIndex = -1;
        }
        tracked.lastTick = state.currentTick();
        tracked.lastSeenGameTime = mob.level().getGameTime();
        tracked.rules = rules;
        tracked.moveRule = moveRule;

        ParriedWindowKey key = new ParriedWindowKey(mob.getUUID(), player.getUUID(), tracked.instanceEpoch, window.windowIndex());
        if (PARRIED_WINDOWS.containsKey(key)) {
            return null;
        }

        boolean freezeMob = moveRule.freezeMobOverride() != null
                ? moveRule.freezeMobOverride()
                : rules.freezeMobOnParry();
        double reachBonus = moveRule.reachBonusOverride() != null
                ? moveRule.reachBonusOverride()
                : rules.reachBonus();

        return new AnimatedParryMatch(
                mob,
                rules,
                moveRule,
                window,
                state.currentTick(),
                tracked.instanceEpoch,
                freezeMob,
                reachBonus,
                player.getEyePosition().distanceToSqr(mob.getBoundingBox().getCenter())
        );
    }

    /**
     * Scans all currently active rule-matched mobs in the player's melee swing arc for safe-distance air clashes.
     */
    public static List<AnimatedParryMatch> findParryableWindowsInArc(ServerPlayer player) {
        List<AnimatedParryMatch> matches = new ArrayList<>();
        if (TRACKED_MOBS.isEmpty()) {
            return matches;
        }

        Vec3 eyePos = player.getEyePosition();
        Vec3 lookDir = player.getLookAngle();
        double baseReach = player.entityInteractionRange() + HollowParryConfig.SERVER.clashReachBonus.get();
        double expand = HollowParryConfig.SERVER.clashHitboxExpansion.get();
        double minDot = HollowParryConfig.SERVER.clashArcMinDot.get();

        for (TrackedMob tracked : TRACKED_MOBS.values()) {
            Mob mob = tracked.mobRef.get();
            if (mob == null || !mob.isAlive() || mob.isRemoved() || mob.level() != player.level()) {
                continue;
            }
            if (!ParryManager.isMobParryable(mob)) {
                continue;
            }
            AnimatedParryMatch match = findParryableWindow(mob, player);
            if (match == null) {
                continue;
            }

            double maxReach = baseReach + match.reachBonus();
            AABB attackBox = ((MobAccessor) mob).hollow_parry$getAttackBoundingBox()
                    .minmax(mob.getBoundingBox())
                    .inflate(expand + Math.min(1.5, match.reachBonus() * 0.5));

            if (ParryWindowMath.isWithinSwingArc(eyePos, lookDir, attackBox, maxReach, minDot)) {
                matches.add(match);
            }
        }

        matches.sort(Comparator.comparingDouble(AnimatedParryMatch::distanceSq));
        return matches;
    }

    /**
     * Marks a specific boss attack window as parried by {@code player}, guaranteeing that the
     * attack's hit tick (plus configured grace ticks) cannot damage this player.
     */
    public static void markWindowParried(AnimatedParryMatch match, ServerPlayer player, long gameTime) {
        int ticksUntilHit = Math.max(0, match.window().hitTick() - match.currentTick());
        long immuneUntilGameTime = gameTime + ticksUntilHit + match.rules().damageImmuneGraceTicks();
        ParriedWindowKey key = new ParriedWindowKey(
                match.mob().getUUID(),
                player.getUUID(),
                match.instanceEpoch(),
                match.window().windowIndex()
        );
        PARRIED_WINDOWS.put(key, immuneUntilGameTime);
    }

    /**
     * Returns true if {@code player} has an active parried-window immunity specifically against {@code mob}.
     */
    public static boolean isAttackNegatedFor(Mob mob, ServerPlayer player, long gameTime) {
        if (mob == null || player == null || PARRIED_WINDOWS.isEmpty()) {
            return false;
        }
        UUID mobId = mob.getUUID();
        UUID playerId = player.getUUID();
        for (Map.Entry<ParriedWindowKey, Long> entry : PARRIED_WINDOWS.entrySet()) {
            ParriedWindowKey key = entry.getKey();
            if (key.mobId().equals(mobId) && key.playerId().equals(playerId) && gameTime <= entry.getValue()) {
                return true;
            }
        }
        return false;
    }

    public static void cleanupExpired(long gameTime) {
        if (!PARRIED_WINDOWS.isEmpty()) {
            PARRIED_WINDOWS.entrySet().removeIf(e -> gameTime > e.getValue() + 20L);
        }
        if (!TRACKED_MOBS.isEmpty()) {
            Iterator<Map.Entry<UUID, TrackedMob>> it = TRACKED_MOBS.entrySet().iterator();
            while (it.hasNext()) {
                TrackedMob tracked = it.next().getValue();
                Mob mob = tracked.mobRef.get();
                if (mob == null || !mob.isAlive() || mob.isRemoved() || gameTime > tracked.lastSeenGameTime + 40L) {
                    it.remove();
                }
            }
        }
    }

    public static void clear() {
        TRACKED_MOBS.clear();
        PARRIED_WINDOWS.clear();
    }

    public record AnimatedParryMatch(
            Mob mob,
            EntityAttackRuleSet rules,
            AttackMoveRule moveRule,
            ParryTickWindow window,
            int currentTick,
            long instanceEpoch,
            boolean freezeMob,
            double reachBonus,
            double distanceSq
    ) {
    }

    private record ParriedWindowKey(UUID mobId, UUID playerId, long instanceEpoch, int windowIndex) {
    }

    private static final class TrackedMob {
        WeakReference<Mob> mobRef;
        EntityAttackRuleSet rules;
        AttackMoveRule moveRule;
        String attackId = "";
        int lastTick = -1;
        long instanceEpoch = 0L;
        int lastTelegraphedWindowIndex = -1;
        long lastSeenGameTime = 0L;

        private TrackedMob(WeakReference<Mob> mobRef) {
            this.mobRef = mobRef;
        }
    }
}
