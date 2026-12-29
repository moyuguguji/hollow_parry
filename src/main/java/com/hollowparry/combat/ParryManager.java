package com.hollowparry.combat;

import com.hollowparry.HollowParryMod;
import com.hollowparry.api.ParrySource;
import com.hollowparry.api.event.ParryAttemptEvent;
import com.hollowparry.api.event.ParrySuccessEvent;
import com.hollowparry.api.event.ParryTelegraphEvent;
import com.hollowparry.bridge.StrikeAfterSwingBridge;
import com.hollowparry.config.HollowParryConfig;
import com.hollowparry.mixin.LivingEntityAccessor;
import com.hollowparry.network.HollowParryNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Core Hollow Knight parry (拼刀) coordinator:
 * <ul>
 *   <li>Detects clashes against StrikeAfterSwing delayed mob attacks (direct hits &amp; safe-distance air clashes).</li>
 *   <li>Neutralizes the mob's pending attack and grants exact Hollow Knight 0.25s (5 tick) parry i-frames.</li>
 *   <li>Applies crisp hitstop freeze (mob AI/movement freeze + client frame freeze) while keeping player
 *       attack cooldown advancing for rapid consecutive parries.</li>
 *   <li>Applies horizontal recoil or airborne down-slash pogo bounce.</li>
 * </ul>
 */
public final class ParryManager {
    public static final TagKey<Item> PARRY_WEAPONS_TAG = TagKey.create(
            Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(HollowParryMod.MOD_ID, "parry_weapons")
    );
    public static final TagKey<EntityType<?>> UNPARRYABLE_MOBS_TAG = TagKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(HollowParryMod.MOD_ID, "unparryable_mobs")
    );

    private static final Map<UUID, PlayerParryState> PLAYER_STATES = new ConcurrentHashMap<>();
    private static final Map<UUID, FrozenMobState> FROZEN_MOBS = new ConcurrentHashMap<>();
    private static final Set<UUID> IN_FLIGHT_PARRY_MOBS = ConcurrentHashMap.newKeySet();

    private ParryManager() {
    }

    public enum DirectParryResult {
        NOT_PARRIED,
        PARRIED_DEAL_DAMAGE,
        PARRIED_CANCEL_DAMAGE
    }

    public record DirectParryOutcome(DirectParryResult result, @Nullable ParrySuccessEvent successEvent) {
        public static final DirectParryOutcome NONE = new DirectParryOutcome(DirectParryResult.NOT_PARRIED, null);
    }

    /**
     * Called when a player directly melee-attacks a mob ({@code AttackEntityEvent}).
     *
     * @return the parry outcome including the deferred {@link ParrySuccessEvent} to post after
     *         {@code AttackEntityEvent} cancellation and attack-strength reset.
     */
    public static DirectParryOutcome tryParryDirectAttackOutcome(ServerPlayer player, Mob mob) {
        if (!HollowParryConfig.SERVER.enabled.get()) {
            return DirectParryOutcome.NONE;
        }
        if (player == null || mob == null || !player.isAlive() || player.isRemoved() || !mob.isAlive() || mob.isRemoved() || player.isSpectator()) {
            return DirectParryOutcome.NONE;
        }
        ItemStack mainHand = player.getMainHandItem();
        if (!isValidParryWeapon(mainHand)) {
            return DirectParryOutcome.NONE;
        }
        if (!mainHand.isEmpty() && player.getCooldowns().isOnCooldown(mainHand.getItem())) {
            return DirectParryOutcome.NONE;
        }
        if (!isMobParryable(mob)) {
            return DirectParryOutcome.NONE;
        }

        float attackStrength = player.getAttackStrengthScale(0.0F);
        if (!ParryWindowMath.meetsAttackStrengthRequirement(
                attackStrength,
                attackStrength,
                HollowParryConfig.SERVER.minAttackStrength.get()
        )) {
            return DirectParryOutcome.NONE;
        }

        long swingTick = StrikeAfterSwingBridge.currentTick();
        SwingTracker.ActiveMobSwing swing = SwingTracker.findParryableSwing(mob, swingTick);
        if (swing != null) {
            if (HollowParryConfig.SERVER.allowParryingAttacksOnOthers.get()
                    || swing.targetId == null
                    || swing.targetId.equals(player.getUUID())) {
                return commitParry(
                        player,
                        mob,
                        ParrySource.STRIKE_AFTER_SWING,
                        true,
                        null,
                        null,
                        true,
                        () -> {
                            swing.parried = true;
                            StrikeAfterSwingBridge.cancelPendingAttack(mob);
                            SwingTracker.remove(mob.getUUID());
                        }
                );
            }
        }

        AnimatedAttackTracker.AnimatedParryMatch animatedMatch = AnimatedAttackTracker.findParryableWindow(mob, player);
        if (animatedMatch != null) {
            long gameTime = player.level().getGameTime();
            return commitParry(
                    player,
                    animatedMatch.mob(),
                    ParrySource.ANIMATED_RULE,
                    true,
                    animatedMatch.moveRule().id(),
                    animatedMatch.window().label(),
                    animatedMatch.freezeMob(),
                    () -> AnimatedAttackTracker.markWindowParried(animatedMatch, player, gameTime)
            );
        }

        return DirectParryOutcome.NONE;
    }

    /**
     * Convenience entry point that posts {@link ParrySuccessEvent} immediately when committed.
     */
    public static DirectParryResult tryParryDirectAttack(ServerPlayer player, Mob mob) {
        DirectParryOutcome outcome = tryParryDirectAttackOutcome(player, mob);
        if (outcome.successEvent() != null) {
            NeoForge.EVENT_BUS.post(outcome.successEvent());
        }
        return outcome.result();
    }

    /**
     * Called when the player performs a left-click swing at empty air.
     */
    public static boolean tryParryAirSwing(ServerPlayer player) {
        return tryParryAirSwing(player, player == null ? 0.0F : player.getAttackStrengthScale(0.0F));
    }

    /**
     * Called when the player performs a left-click swing at empty air (sent via C2S packet).
     * Replicates Hollow Knight's safe-distance blade-on-blade clash without touching the enemy's body hitbox.
     */
    public static boolean tryParryAirSwing(ServerPlayer player, float clientAttackStrength) {
        if (!HollowParryConfig.SERVER.enabled.get() || !HollowParryConfig.SERVER.enableAirSwingClash.get()) {
            return false;
        }
        if (player == null || !player.isAlive() || player.isRemoved() || player.isSpectator()) {
            return false;
        }
        ItemStack mainHand = player.getMainHandItem();
        if (!isValidParryWeapon(mainHand)) {
            return false;
        }
        if (!mainHand.isEmpty() && player.getCooldowns().isOnCooldown(mainHand.getItem())) {
            return false;
        }

        float serverAttackStrength = player.getAttackStrengthScale(0.0F);
        if (!ParryWindowMath.meetsAttackStrengthRequirement(
                serverAttackStrength,
                clientAttackStrength,
                HollowParryConfig.SERVER.minAttackStrength.get()
        )) {
            return false;
        }

        long gameTime = player.level().getGameTime();
        PlayerParryState state = PLAYER_STATES.computeIfAbsent(player.getUUID(), id -> new PlayerParryState());
        if (state.lastAirClashAttemptGameTime == gameTime) {
            return false;
        }
        state.lastAirClashAttemptGameTime = gameTime;

        long swingTick = StrikeAfterSwingBridge.currentTick();
        List<SwingTracker.SwingMatch> swingMatches = SwingTracker.findSwingsInArc(player, swingTick);
        List<AnimatedAttackTracker.AnimatedParryMatch> animatedMatches = AnimatedAttackTracker.findParryableWindowsInArc(player);
        if (swingMatches.isEmpty() && animatedMatches.isEmpty()) {
            return false;
        }

        boolean multi = HollowParryConfig.SERVER.allowMultiMobParry.get();
        List<ParrySuccessEvent> committedSuccessEvents = new ArrayList<>();

        for (SwingTracker.SwingMatch match : swingMatches) {
            Mob mob = match.mob();
            if (!isPairStillValid(player, mob)) {
                continue;
            }
            SwingTracker.ActiveMobSwing swing = match.swing();
            DirectParryOutcome outcome = commitParry(
                    player,
                    mob,
                    ParrySource.STRIKE_AFTER_SWING,
                    false,
                    null,
                    null,
                    true,
                    () -> {
                        swing.parried = true;
                        StrikeAfterSwingBridge.cancelPendingAttack(mob);
                        SwingTracker.remove(mob.getUUID());
                    }
            );
            if (outcome.result() != DirectParryResult.NOT_PARRIED) {
                if (outcome.successEvent() != null) {
                    committedSuccessEvents.add(outcome.successEvent());
                }
                if (!multi) {
                    break;
                }
            }
        }

        if (multi || committedSuccessEvents.isEmpty()) {
            for (AnimatedAttackTracker.AnimatedParryMatch match : animatedMatches) {
                Mob mob = match.mob();
                if (!isPairStillValid(player, mob)) {
                    continue;
                }
                long currentGameTime = player.level().getGameTime();
                DirectParryOutcome outcome = commitParry(
                        player,
                        mob,
                        ParrySource.ANIMATED_RULE,
                        false,
                        match.moveRule().id(),
                        match.window().label(),
                        match.freezeMob(),
                        () -> AnimatedAttackTracker.markWindowParried(match, player, currentGameTime)
                );
                if (outcome.result() != DirectParryResult.NOT_PARRIED) {
                    if (outcome.successEvent() != null) {
                        committedSuccessEvents.add(outcome.successEvent());
                    }
                    if (!multi) {
                        break;
                    }
                }
            }
        }

        // Only consume vanilla attack strength ticker if at least one parry actually committed,
        // and reset it BEFORE firing ParrySuccessEvent so listeners see post-swing cooldown state
        // and any listener cooldown refills/modifications are preserved.
        if (!committedSuccessEvents.isEmpty()) {
            player.resetAttackStrengthTicker();
            for (ParrySuccessEvent successEvent : committedSuccessEvents) {
                NeoForge.EVENT_BUS.post(successEvent);
            }
            return true;
        }
        return false;
    }

    private static boolean isPairStillValid(ServerPlayer player, Mob mob) {
        return player.isAlive()
                && !player.isRemoved()
                && mob.isAlive()
                && !mob.isRemoved()
                && player.level() == mob.level();
    }

    private static DirectParryOutcome commitParry(
            ServerPlayer player,
            Mob mob,
            ParrySource source,
            boolean directHit,
            @Nullable String attackId,
            @Nullable String windowLabel,
            boolean defaultFreezeMob,
            Runnable onCommit
    ) {
        UUID mobId = mob.getUUID();
        if (!IN_FLIGHT_PARRY_MOBS.add(mobId)) {
            return DirectParryOutcome.NONE;
        }

        try {
            if (!isPairStillValid(player, mob)) {
                return DirectParryOutcome.NONE;
            }

            long gameTime = player.level().getGameTime();
            PlayerParryState state = PLAYER_STATES.computeIfAbsent(player.getUUID(), id -> new PlayerParryState());
            long streakWindow = HollowParryConfig.SERVER.parryStreakWindowTicks.get();
            int upcomingStreak = (gameTime - state.lastParryGameTime <= streakWindow)
                    ? state.parryStreak + 1
                    : 1;

            Vec3 mobCenter = mob.getBoundingBox().getCenter();
            boolean defaultPogo = HollowParryConfig.SERVER.enableDownSlashPogo.get()
                    && ParryWindowMath.shouldTriggerPogo(
                    player.onGround(),
                    player.getXRot(),
                    player.getY(),
                    mobCenter.y,
                    HollowParryConfig.SERVER.pogoMinPitchDegrees.get().floatValue()
            );
            Vec3 defaultClashPoint = ParryWindowMath.computeClashPoint(player.getEyePosition(), player.getLookAngle(), mobCenter);
            boolean defaultDealDamage = directHit && HollowParryConfig.SERVER.dealDamageOnDirectParry.get();

            ParryAttemptEvent attemptEvent = new ParryAttemptEvent(
                    player,
                    mob,
                    source,
                    directHit,
                    attackId,
                    windowLabel,
                    upcomingStreak,
                    defaultPogo,
                    defaultDealDamage,
                    defaultFreezeMob,
                    HollowParryConfig.SERVER.hitstopTicks.get(),
                    HollowParryConfig.SERVER.postFreezeInvulnTicks.get(),
                    HollowParryConfig.SERVER.clientHitstopDurationMs.get(),
                    HollowParryConfig.SERVER.horizontalRecoil.get(),
                    HollowParryConfig.SERVER.pogoBounceVelocity.get(),
                    HollowParryConfig.SERVER.mobParryKnockback.get(),
                    defaultClashPoint
            );

            NeoForge.EVENT_BUS.post(attemptEvent);
            if (attemptEvent.isCanceled() || !isPairStillValid(player, mob)) {
                return DirectParryOutcome.NONE;
            }

            // Re-read gameTime in case a listener mutated state synchronously.
            gameTime = player.level().getGameTime();

            // Commit cancellation / parried-window tracking only after ParryAttemptEvent succeeds.
            onCommit.run();

            int hitstopTicks = attemptEvent.getHitstopTicks();
            int postFreezeInvulnTicks = attemptEvent.getPostFreezeInvulnTicks();
            int totalInvulnTicks = saturatingAddNonNegative(hitstopTicks, postFreezeInvulnTicks);

            state.parryStreak = upcomingStreak;
            state.lastParryGameTime = gameTime;
            long newInvulnEnd = saturatingAddLong(gameTime, totalInvulnTicks);
            state.invulnUntilGameTime = Math.max(state.invulnUntilGameTime, newInvulnEnd);

            // Hollow Knight detail: the player's slash cooldown timer keeps advancing during the parry freeze
            // so consecutive rapid slashes can cleanly parry multi-hit combos.
            if (HollowParryConfig.SERVER.advanceAttackCooldownDuringHitstop.get() && hitstopTicks > 0) {
                state.pendingCooldownRefundTicks = saturatingAddNonNegative(state.pendingCooldownRefundTicks, hitstopTicks);
            }

            boolean directDamageProceeds = directHit && attemptEvent.isDealDamageOnDirectHit();
            boolean freezeMob = attemptEvent.isFreezeMob() && hitstopTicks > 0;

            // Freeze the parried mob in place for hitstopTicks when enabled, preserving any longer existing freeze.
            if (freezeMob) {
                long freezeStart = directDamageProceeds ? gameTime + 1L : gameTime;
                long freezeEnd = saturatingAddLong(freezeStart, hitstopTicks);
                long currentGameTime = gameTime;
                FROZEN_MOBS.compute(mobId, (id, existing) -> {
                    if (existing == null || currentGameTime >= existing.freezeEndTick) {
                        return new FrozenMobState(freezeStart, freezeEnd);
                    }
                    return new FrozenMobState(
                            Math.min(existing.freezeStartTick, freezeStart),
                            Math.max(existing.freezeEndTick, freezeEnd)
                    );
                });
            }

            boolean isPogo = attemptEvent.isPogo();
            applyParryKinematics(
                    player,
                    mob,
                    isPogo,
                    directDamageProceeds,
                    attemptEvent.getHorizontalRecoil(),
                    attemptEvent.getPogoBounceVelocity(),
                    attemptEvent.getMobKnockback()
            );

            Vec3 clashPoint = attemptEvent.getClashPoint();
            int hitstopMs = attemptEvent.getClientHitstopDurationMs();
            HollowParryNetworking.sendParryFeedback(
                    player,
                    mob,
                    clashPoint,
                    hitstopMs,
                    state.parryStreak,
                    isPogo,
                    directHit
            );

            ParrySuccessEvent successEvent = new ParrySuccessEvent(
                    player,
                    mob,
                    source,
                    directHit,
                    attackId,
                    windowLabel,
                    state.parryStreak,
                    isPogo,
                    directDamageProceeds,
                    freezeMob,
                    hitstopTicks,
                    totalInvulnTicks,
                    clashPoint
            );

            DirectParryResult result = directDamageProceeds
                    ? DirectParryResult.PARRIED_DEAL_DAMAGE
                    : DirectParryResult.PARRIED_CANCEL_DAMAGE;
            return new DirectParryOutcome(result, successEvent);
        } finally {
            IN_FLIGHT_PARRY_MOBS.remove(mobId);
        }
    }

    private static int saturatingAddNonNegative(int a, int b) {
        long sum = (long) Math.max(0, a) + (long) Math.max(0, b);
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    private static long saturatingAddLong(long base, long delta) {
        if (delta > 0L && base > Long.MAX_VALUE - delta) {
            return Long.MAX_VALUE;
        }
        return base + delta;
    }

    private static void applyParryKinematics(
            ServerPlayer player,
            Mob mob,
            boolean isPogo,
            boolean directDamageProceeds,
            double horizontalRecoil,
            double pogoBounceVelocity,
            double mobKnockback
    ) {
        if (isPogo) {
            if (pogoBounceVelocity > 0.0) {
                Vec3 current = player.getDeltaMovement();
                player.setDeltaMovement(current.x, Math.max(current.y, pogoBounceVelocity), current.z);
                player.fallDistance = 0.0F;
                player.hurtMarked = true;
            }
        } else {
            if (horizontalRecoil > 0.0) {
                Vec3 away = player.position().subtract(mob.position());
                Vec3 horiz = new Vec3(away.x, 0.0, away.z);
                if (horiz.lengthSqr() > 1.0E-4) {
                    Vec3 push = horiz.normalize().scale(horizontalRecoil);
                    Vec3 current = player.getDeltaMovement();
                    player.setDeltaMovement(current.x + push.x, Math.max(current.y, 0.06), current.z + push.z);
                    player.hurtMarked = true;
                }
            }
        }

        // For pure blade-clash (no vanilla knockback applied), apply a subtle stagger/push to the mob.
        if (!directDamageProceeds && mobKnockback > 0.0) {
            Vec3 awayMob = mob.position().subtract(player.position());
            Vec3 horiz = new Vec3(awayMob.x, 0.0, awayMob.z);
            if (horiz.lengthSqr() > 1.0E-4) {
                Vec3 push = horiz.normalize().scale(mobKnockback);
                mob.push(push.x, 0.08, push.z);
                mob.hurtMarked = true;
            }
        }
    }

    public static void dispatchTelegraph(
            Mob mob,
            ParrySource source,
            @Nullable String attackId,
            @Nullable String windowLabel
    ) {
        if (mob == null) {
            return;
        }
        ParryTelegraphEvent event = new ParryTelegraphEvent(mob, source, attackId, windowLabel);
        NeoForge.EVENT_BUS.post(event);
        if (!event.isCanceled()) {
            HollowParryNetworking.sendParryTelegraph(mob);
        }
    }

    public static void grantParryInvulnerability(ServerPlayer player, int ticks) {
        if (player == null || ticks <= 0 || player.hasDisconnected() || !player.isAlive() || player.isRemoved()) {
            return;
        }
        long gameTime = player.level().getGameTime();
        PlayerParryState state = PLAYER_STATES.computeIfAbsent(player.getUUID(), id -> new PlayerParryState());
        state.invulnUntilGameTime = Math.max(state.invulnUntilGameTime, saturatingAddLong(gameTime, ticks));
    }

    public static int getParryStreak(ServerPlayer player) {
        if (player == null) {
            return 0;
        }
        PlayerParryState state = PLAYER_STATES.get(player.getUUID());
        if (state == null) {
            return 0;
        }
        long gameTime = player.level().getGameTime();
        long streakWindow = HollowParryConfig.SERVER_SPEC.isLoaded()
                ? HollowParryConfig.SERVER.parryStreakWindowTicks.get()
                : 50L;
        return (gameTime - state.lastParryGameTime <= streakWindow) ? state.parryStreak : 0;
    }

    /**
     * Called right before StrikeAfterSwing executes a delayed attack.
     * Cancels execution if the swing was already parried or if the target currently has parry i-frames.
     */
    public static boolean shouldCancelDelayedExecution(Mob attacker, @Nullable Entity target) {
        if (attacker == null) {
            return false;
        }
        SwingTracker.ActiveMobSwing swing = SwingTracker.getActiveSwing(attacker.getUUID());
        if (swing != null && swing.parried) {
            return true;
        }
        if (target instanceof ServerPlayer player && hasParryInvulnerability(player)) {
            return true;
        }
        return false;
    }

    public static boolean hasParryInvulnerability(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        PlayerParryState state = PLAYER_STATES.get(player.getUUID());
        if (state == null) {
            return false;
        }
        return player.level().getGameTime() < state.invulnUntilGameTime;
    }

    public static boolean isMobFrozen(Mob mob) {
        if (mob == null) {
            return false;
        }
        FrozenMobState frozen = FROZEN_MOBS.get(mob.getUUID());
        if (frozen == null) {
            return false;
        }
        long now = mob.level().getGameTime();
        if (now >= frozen.freezeEndTick) {
            FROZEN_MOBS.remove(mob.getUUID());
            return false;
        }
        return now >= frozen.freezeStartTick;
    }

    public static void onServerTick(MinecraftServer server) {
        long overworldTime = server.overworld().getGameTime();

        // Apply deferred cooldown advancement cleanly after Player#attack has reset the ticker.
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PlayerParryState state = PLAYER_STATES.get(player.getUUID());
            if (state != null && state.pendingCooldownRefundTicks > 0) {
                LivingEntityAccessor accessor = (LivingEntityAccessor) player;
                int current = accessor.hollow_parry$getAttackStrengthTicker();
                accessor.hollow_parry$setAttackStrengthTicker(current + state.pendingCooldownRefundTicks);
                state.pendingCooldownRefundTicks = 0;
            }
        }

        // Clean up expired mob freezes (safety net for unloaded/dead mobs).
        Iterator<Map.Entry<UUID, FrozenMobState>> it = FROZEN_MOBS.entrySet().iterator();
        while (it.hasNext()) {
            FrozenMobState frozen = it.next().getValue();
            if (overworldTime > frozen.freezeEndTick + 200L) {
                it.remove();
            }
        }
    }

    public static void onPlayerLogout(UUID playerId) {
        PLAYER_STATES.remove(playerId);
    }

    public static boolean isValidParryWeapon(ItemStack stack) {
        if (stack == null) {
            return false;
        }
        if (stack.isEmpty()) {
            return HollowParryConfig.SERVER_SPEC.isLoaded() && HollowParryConfig.SERVER.allowBareHandParry.get();
        }
        if (stack.is(PARRY_WEAPONS_TAG)
                || stack.is(ItemTags.SWORDS)
                || stack.is(ItemTags.AXES)) {
            return true;
        }
        Item item = stack.getItem();
        if (item instanceof SwordItem || item instanceof TridentItem || item instanceof MaceItem || item instanceof DiggerItem) {
            return true;
        }
        // Automatically support modded melee weapons that declare an ATTACK_DAMAGE attribute modifier.
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        AtomicBoolean hasAttackDamage = new AtomicBoolean(false);
        modifiers.forEach(EquipmentSlotGroup.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_DAMAGE) && modifier.amount() > 0.0) {
                hasAttackDamage.set(true);
            }
        });
        return hasAttackDamage.get();
    }

    public static boolean isMobParryable(Mob mob) {
        if (mob == null) {
            return false;
        }
        EntityType<?> type = mob.getType();
        if (type.is(UNPARRYABLE_MOBS_TAG)) {
            return false;
        }
        if (HollowParryConfig.SERVER_SPEC.isLoaded()) {
            ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if (key != null && HollowParryConfig.SERVER.unparryableMobBlacklist.get().contains(key.toString())) {
                return false;
            }
            if (HollowParryConfig.SERVER.onlyWeaponHoldingMobs.get() && mob.getMainHandItem().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public static void clear() {
        PLAYER_STATES.clear();
        FROZEN_MOBS.clear();
        IN_FLIGHT_PARRY_MOBS.clear();
    }

    private static final class PlayerParryState {
        volatile long invulnUntilGameTime;
        volatile long lastParryGameTime = -1000L;
        volatile long lastAirClashAttemptGameTime = -1000L;
        volatile int parryStreak;
        volatile int pendingCooldownRefundTicks;
    }

    private record FrozenMobState(long freezeStartTick, long freezeEndTick) {
    }
}
