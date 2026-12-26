package com.hollowparry.combat;

import com.hollowparry.HollowParryMod;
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
import org.jetbrains.annotations.Nullable;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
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

    private ParryManager() {
    }

    /**
     * Called when a player directly melee-attacks a mob ({@code AttackEntityEvent}).
     *
     * @return true if a parry occurred.
     */
    public static boolean tryParryDirectAttack(ServerPlayer player, Mob mob) {
        if (!HollowParryConfig.SERVER.enabled.get()) {
            return false;
        }
        if (player == null || mob == null || !player.isAlive() || !mob.isAlive() || player.isSpectator()) {
            return false;
        }
        if (!isValidParryWeapon(player.getMainHandItem())) {
            return false;
        }
        if (!isMobParryable(mob)) {
            return false;
        }

        float attackStrength = player.getAttackStrengthScale(0.5F);
        if (attackStrength < HollowParryConfig.SERVER.minAttackStrength.get()) {
            return false;
        }

        long swingTick = StrikeAfterSwingBridge.currentTick();
        SwingTracker.ActiveMobSwing swing = SwingTracker.findParryableSwing(mob, swingTick);
        if (swing != null) {
            if (HollowParryConfig.SERVER.allowParryingAttacksOnOthers.get()
                    || swing.targetId == null
                    || swing.targetId.equals(player.getUUID())) {
                executeSwingParry(player, mob, swing, true);
                return true;
            }
        }

        AnimatedAttackTracker.AnimatedParryMatch animatedMatch = AnimatedAttackTracker.findParryableWindow(mob, player);
        if (animatedMatch != null) {
            executeAnimatedParry(player, animatedMatch, true);
            return true;
        }

        return false;
    }

    /**
     * Called when the player performs a left-click swing at empty air (sent via C2S packet).
     * Replicates Hollow Knight's safe-distance blade-on-blade clash without touching the enemy's body hitbox.
     */
    public static boolean tryParryAirSwing(ServerPlayer player) {
        if (!HollowParryConfig.SERVER.enabled.get() || !HollowParryConfig.SERVER.enableAirSwingClash.get()) {
            return false;
        }
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        if (!isValidParryWeapon(player.getMainHandItem())) {
            return false;
        }

        long gameTime = player.level().getGameTime();
        PlayerParryState state = PLAYER_STATES.computeIfAbsent(player.getUUID(), id -> new PlayerParryState());
        if (state.lastAirClashAttemptGameTime == gameTime) {
            return false;
        }
        state.lastAirClashAttemptGameTime = gameTime;

        float attackStrength = player.getAttackStrengthScale(0.5F);
        if (attackStrength < HollowParryConfig.SERVER.minAttackStrength.get()) {
            return false;
        }

        long swingTick = StrikeAfterSwingBridge.currentTick();
        List<SwingTracker.SwingMatch> swingMatches = SwingTracker.findSwingsInArc(player, swingTick);
        List<AnimatedAttackTracker.AnimatedParryMatch> animatedMatches = AnimatedAttackTracker.findParryableWindowsInArc(player);
        if (swingMatches.isEmpty() && animatedMatches.isEmpty()) {
            return false;
        }

        // Consume the air swing's vanilla attack strength ticker cleanly so players can't zero-cooldown spam,
        // while hitstop cooldown progression still lets them chain-parry consecutive strikes.
        player.resetAttackStrengthTicker();

        boolean multi = HollowParryConfig.SERVER.allowMultiMobParry.get();
        int parriedCount = 0;

        for (SwingTracker.SwingMatch match : swingMatches) {
            executeSwingParry(player, match.mob(), match.swing(), false);
            parriedCount++;
            if (!multi) {
                return true;
            }
        }

        for (AnimatedAttackTracker.AnimatedParryMatch match : animatedMatches) {
            executeAnimatedParry(player, match, false);
            parriedCount++;
            if (!multi) {
                return true;
            }
        }
        return parriedCount > 0;
    }

    private static void executeSwingParry(
            ServerPlayer player,
            Mob mob,
            SwingTracker.ActiveMobSwing swing,
            boolean directHit
    ) {
        swing.parried = true;
        StrikeAfterSwingBridge.cancelPendingAttack(mob);
        SwingTracker.remove(mob.getUUID());
        finalizeParryEffects(player, mob, directHit, true);
    }

    private static void executeAnimatedParry(
            ServerPlayer player,
            AnimatedAttackTracker.AnimatedParryMatch match,
            boolean directHit
    ) {
        long gameTime = player.level().getGameTime();
        AnimatedAttackTracker.markWindowParried(match, player, gameTime);
        finalizeParryEffects(player, match.mob(), directHit, match.freezeMob());
    }

    private static void finalizeParryEffects(
            ServerPlayer player,
            Mob mob,
            boolean directHit,
            boolean freezeMob
    ) {
        long gameTime = player.level().getGameTime();

        int hitstopTicks = HollowParryConfig.SERVER.hitstopTicks.get();
        int postFreezeInvulnTicks = HollowParryConfig.SERVER.postFreezeInvulnTicks.get();
        int totalInvulnTicks = Math.max(0, hitstopTicks + postFreezeInvulnTicks);

        PlayerParryState state = PLAYER_STATES.computeIfAbsent(player.getUUID(), id -> new PlayerParryState());
        long streakWindow = HollowParryConfig.SERVER.parryStreakWindowTicks.get();
        if (gameTime - state.lastParryGameTime <= streakWindow) {
            state.parryStreak++;
        } else {
            state.parryStreak = 1;
        }
        state.lastParryGameTime = gameTime;
        state.invulnUntilGameTime = Math.max(state.invulnUntilGameTime, gameTime + totalInvulnTicks);

        // Hollow Knight detail: the player's slash cooldown timer keeps advancing during the parry freeze
        // so consecutive rapid slashes can cleanly parry multi-hit combos.
        if (HollowParryConfig.SERVER.advanceAttackCooldownDuringHitstop.get() && hitstopTicks > 0) {
            state.pendingCooldownRefundTicks += hitstopTicks;
        }

        // Freeze the parried mob in place for hitstopTicks when enabled for this mob/rule.
        if (freezeMob && hitstopTicks > 0) {
            boolean directDamageProceeds = directHit && HollowParryConfig.SERVER.dealDamageOnDirectParry.get();
            long freezeStart = directDamageProceeds ? gameTime + 1L : gameTime;
            FROZEN_MOBS.put(mob.getUUID(), new FrozenMobState(freezeStart, freezeStart + hitstopTicks));
        }

        // Recoil or airborne down-slash pogo bounce
        Vec3 mobCenter = mob.getBoundingBox().getCenter();
        boolean isPogo = HollowParryConfig.SERVER.enableDownSlashPogo.get()
                && ParryWindowMath.shouldTriggerPogo(
                player.onGround(),
                player.getXRot(),
                player.getY(),
                mobCenter.y,
                HollowParryConfig.SERVER.pogoMinPitchDegrees.get().floatValue()
        );

        applyParryKinematics(player, mob, isPogo, directHit);

        Vec3 clashPoint = ParryWindowMath.computeClashPoint(player.getEyePosition(), player.getLookAngle(), mobCenter);
        int hitstopMs = HollowParryConfig.SERVER.clientHitstopDurationMs.get();
        HollowParryNetworking.sendParryFeedback(
                player,
                mob,
                clashPoint,
                hitstopMs,
                state.parryStreak,
                isPogo,
                directHit
        );
    }

    private static void applyParryKinematics(ServerPlayer player, Mob mob, boolean isPogo, boolean directHit) {
        if (isPogo) {
            double bounceY = HollowParryConfig.SERVER.pogoBounceVelocity.get();
            Vec3 current = player.getDeltaMovement();
            player.setDeltaMovement(current.x, Math.max(current.y, bounceY), current.z);
            player.fallDistance = 0.0F;
            player.hurtMarked = true;
        } else {
            double recoil = HollowParryConfig.SERVER.horizontalRecoil.get();
            if (recoil > 0.0) {
                Vec3 away = player.position().subtract(mob.position());
                Vec3 horiz = new Vec3(away.x, 0.0, away.z);
                if (horiz.lengthSqr() > 1.0E-4) {
                    Vec3 push = horiz.normalize().scale(recoil);
                    Vec3 current = player.getDeltaMovement();
                    player.setDeltaMovement(current.x + push.x, Math.max(current.y, 0.06), current.z + push.z);
                    player.hurtMarked = true;
                }
            }
        }

        // For pure blade-clash (no vanilla knockback applied), apply a subtle stagger/push to the mob.
        if (!directHit || !HollowParryConfig.SERVER.dealDamageOnDirectParry.get()) {
            double mobKnockback = HollowParryConfig.SERVER.mobParryKnockback.get();
            if (mobKnockback > 0.0) {
                Vec3 awayMob = mob.position().subtract(player.position());
                Vec3 horiz = new Vec3(awayMob.x, 0.0, awayMob.z);
                if (horiz.lengthSqr() > 1.0E-4) {
                    Vec3 push = horiz.normalize().scale(mobKnockback);
                    mob.push(push.x, 0.08, push.z);
                    mob.hurtMarked = true;
                }
            }
        }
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
        if (stack == null || stack.isEmpty()) {
            return HollowParryConfig.SERVER.allowBareHandParry.get();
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
        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (key != null && HollowParryConfig.SERVER.unparryableMobBlacklist.get().contains(key.toString())) {
            return false;
        }
        if (HollowParryConfig.SERVER.onlyWeaponHoldingMobs.get() && mob.getMainHandItem().isEmpty()) {
            return false;
        }
        return true;
    }

    public static void clear() {
        PLAYER_STATES.clear();
        FROZEN_MOBS.clear();
    }

    private static final class PlayerParryState {
        long invulnUntilGameTime;
        long lastParryGameTime = -1000L;
        long lastAirClashAttemptGameTime = -1000L;
        int parryStreak;
        int pendingCooldownRefundTicks;
    }

    private record FrozenMobState(long freezeStartTick, long freezeEndTick) {
    }
}
