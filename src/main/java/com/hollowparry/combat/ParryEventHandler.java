package com.hollowparry.combat;

import com.hollowparry.HollowParryMod;
import com.hollowparry.bridge.StrikeAfterSwingBridge;
import com.hollowparry.config.HollowParryConfig;
import com.hollowparry.data.AttackRuleManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = HollowParryMod.MOD_ID)
public final class ParryEventHandler {
    private ParryEventHandler() {
    }

    @SubscribeEvent
    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new AttackRuleManager());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onPlayerAttackEntity(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!(event.getTarget() instanceof Mob mob)) {
            return;
        }
        ParryManager.DirectParryOutcome outcome = ParryManager.tryParryDirectAttackOutcome(player, mob);
        if (outcome.result() == ParryManager.DirectParryResult.PARRIED_CANCEL_DAMAGE) {
            event.setCanceled(true);
            player.resetAttackStrengthTicker();
        }
        if (outcome.successEvent() != null) {
            NeoForge.EVENT_BUS.post(outcome.successEvent());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        if (ParryManager.hasParryInvulnerability(player)) {
            event.setCanceled(true);
            return;
        }
        if (event.getSource().getEntity() instanceof Mob attacker
                && AnimatedAttackTracker.isAttackNegatedFor(attacker, player, player.level().getGameTime())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMobTickPre(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (ParryManager.isMobFrozen(mob)) {
            if (StrikeAfterSwingBridge.hasPendingAttack(mob)) {
                StrikeAfterSwingBridge.deferPendingAttack(mob, 1L);
            }
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onMobTickPost(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Mob mob && !mob.level().isClientSide()) {
            AnimatedAttackTracker.onMobTickPost(mob);
        }
    }

    @SubscribeEvent
    public static void onServerTickPost(ServerTickEvent.Post event) {
        ParryManager.onServerTick(event.getServer());
        AnimatedAttackTracker.cleanupExpired(event.getServer().overworld().getGameTime());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ParryManager.onPlayerLogout(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        SwingTracker.clear();
        AnimatedAttackTracker.clear();
        ParryManager.clear();
        AttackRuleManager.clear();
    }
}
