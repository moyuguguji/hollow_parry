package com.hollowparry.api;

import com.hollowparry.api.event.ParryAttemptEvent;
import com.hollowparry.api.event.ParrySuccessEvent;
import com.hollowparry.api.event.ParryTelegraphEvent;
import com.hollowparry.combat.ParryManager;
import com.hollowparry.config.HollowParryConfig;
import com.hollowparry.network.SwingClashPayload;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import com.hollowparry.compat.kubejs.HollowParryKubeJSBindings;
import com.hollowparry.compat.kubejs.HollowParryKubeJSBridge;
import com.hollowparry.compat.kubejs.HollowParryKubeJSEvents;
import com.hollowparry.compat.kubejs.HollowParryKubeJSPlugin;
import com.hollowparry.compat.kubejs.ParryAttemptKubeEvent;
import com.hollowparry.compat.kubejs.ParrySuccessKubeEvent;
import com.hollowparry.compat.kubejs.ParryTelegraphKubeEvent;
import dev.latvian.mods.kubejs.event.EventGroups;
import dev.latvian.mods.kubejs.event.EventResult;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugins;
import dev.latvian.mods.kubejs.plugin.builtin.event.EntityEvents;
import dev.latvian.mods.kubejs.script.ScriptType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParryEventAndKubeJSTest {

    private static <T> T allocateShell(Class<T> type) throws Exception {
        Field theUnsafe = Unsafe.class.getDeclaredField("theUnsafe");
        theUnsafe.setAccessible(true);
        Unsafe unsafe = (Unsafe) theUnsafe.get(null);
        return type.cast(unsafe.allocateInstance(type));
    }

    private static void setField(Object target, Class<?> owner, String name, Object value) throws Exception {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        field.set(target, value);
    }

    @Test
    void parryAttemptEventSanitizesMutableParametersAndSupportsCancel() throws Exception {
        ServerPlayer player = allocateShell(ServerPlayer.class);
        Mob mob = allocateShell(Zombie.class);
        Vec3 initialPoint = new Vec3(1.0, 2.0, 3.0);

        ParryAttemptEvent event = new ParryAttemptEvent(
                player,
                mob,
                ParrySource.ANIMATED_RULE,
                true,
                "SWING_ATTACK",
                "vertical_slash",
                0,
                false,
                true,
                false,
                -5,
                -2,
                -100,
                -0.5,
                Double.NaN,
                Double.POSITIVE_INFINITY,
                initialPoint
        );

        assertEquals(1, event.getUpcomingStreak());
        assertEquals(0, event.getHitstopTicks());
        assertEquals(0, event.getPostFreezeInvulnTicks());
        assertEquals(0, event.getClientHitstopDurationMs());
        assertEquals(0.0, event.getHorizontalRecoil());
        assertEquals(0.0, event.getPogoBounceVelocity());
        assertEquals(0.0, event.getMobKnockback());
        assertEquals(initialPoint, event.getClashPoint());

        event.setClashPoint(null);
        assertEquals(initialPoint, event.getClashPoint());
        event.setClashPoint(new Vec3(Double.NaN, 1.0, 1.0));
        assertEquals(initialPoint, event.getClashPoint());

        Vec3 updated = new Vec3(4.0, 5.0, 6.0);
        event.setClashPoint(updated);
        event.setPogo(true);
        event.setDealDamageOnDirectHit(false);
        event.setFreezeMob(true);
        event.setHitstopTicks(6);
        event.setPostFreezeInvulnTicks(4);
        event.setClientHitstopDurationMs(220);
        event.setHorizontalRecoil(0.5);
        event.setPogoBounceVelocity(0.8);
        event.setMobKnockback(0.6);

        assertEquals(updated, event.getClashPoint());
        assertTrue(event.isPogo());
        assertFalse(event.isDealDamageOnDirectHit());
        assertTrue(event.isFreezeMob());
        assertEquals(6, event.getHitstopTicks());
        assertEquals(4, event.getPostFreezeInvulnTicks());
        assertEquals(220, event.getClientHitstopDurationMs());
        assertEquals(0.5, event.getHorizontalRecoil());
        assertEquals(0.8, event.getPogoBounceVelocity());
        assertEquals(0.6, event.getMobKnockback());

        assertFalse(event.isCanceled());
        event.setCanceled(true);
        assertTrue(event.isCanceled());
    }

    @Test
    void parrySuccessAndTelegraphEventsExposeExpectedFields() throws Exception {
        ServerPlayer player = allocateShell(ServerPlayer.class);
        Mob mob = allocateShell(Zombie.class);
        Vec3 clash = new Vec3(2.0, 3.0, 4.0);

        ParrySuccessEvent success = new ParrySuccessEvent(
                player,
                mob,
                ParrySource.STRIKE_AFTER_SWING,
                false,
                null,
                null,
                3,
                true,
                false,
                true,
                3,
                5,
                clash
        );
        assertEquals(ParrySource.STRIKE_AFTER_SWING, success.getSource());
        assertEquals("strike_after_swing", success.getSource().getId());
        assertEquals(3, success.getParryStreak());
        assertTrue(success.isPogo());
        assertFalse(success.isDealtDamageOnDirectHit());
        assertTrue(success.isMobFrozen());
        assertEquals(5, success.getTotalInvulnTicks());
        assertEquals(clash, success.getClashPoint());
        assertNull(success.getAttackId());

        ParryTelegraphEvent telegraph = new ParryTelegraphEvent(
                mob,
                ParrySource.ANIMATED_RULE,
                "COMBO1",
                "combo1_slash_2"
        );
        assertEquals("COMBO1", telegraph.getAttackId());
        assertEquals("combo1_slash_2", telegraph.getWindowLabel());
        assertFalse(telegraph.isCanceled());
        telegraph.setCanceled(true);
        assertTrue(telegraph.isCanceled());
    }

    @Test
    void kubeJsPluginRegistersEventGroupAndUsesEntityTargetType() {
        assertEquals("HollowParryEvents", HollowParryKubeJSEvents.GROUP.name);
        assertSame(EntityEvents.TARGET, HollowParryKubeJSEvents.PARRY_ATTEMPT.target);
        assertSame(EntityEvents.TARGET, HollowParryKubeJSEvents.PARRY_SUCCESS.target);
        assertSame(EntityEvents.TARGET, HollowParryKubeJSEvents.PARRY_TELEGRAPH.target);
        assertNotNull(HollowParryKubeJSEvents.PARRY_ATTEMPT.getResult());
        assertNotNull(HollowParryKubeJSEvents.PARRY_TELEGRAPH.getResult());
        assertNull(HollowParryKubeJSEvents.PARRY_SUCCESS.getResult());

        EventGroups registry = new EventGroups(new HashMap<>());
        new HollowParryKubeJSPlugin().registerEvents(registry);
        assertSame(HollowParryKubeJSEvents.GROUP, registry.map().get("HollowParryEvents"));

        // Verify KubeJSBindings null-safety and unloaded-config safety
        assertFalse(HollowParryKubeJSBindings.INSTANCE.isPlayerInvulnerable(null));
        assertEquals(0, HollowParryKubeJSBindings.INSTANCE.getParryStreak(null));
        assertFalse(HollowParryKubeJSBindings.INSTANCE.isMobFrozen(null));
        assertFalse(HollowParryKubeJSBindings.INSTANCE.isMobParryable(null));
        assertFalse(HollowParryKubeJSBindings.INSTANCE.isValidParryWeapon(null));
        assertFalse(ParryManager.isValidParryWeapon(ItemStack.EMPTY));
        assertFalse(HollowParryKubeJSBindings.INSTANCE.hasAttackRule(null));
        assertNull(HollowParryKubeJSBindings.INSTANCE.getEntityAttackRule(null));

        assertNotNull(KubeJSPlugins.getAll());
    }

    @Test
    void kubeJsTargetedAndGlobalListenersAndBridgeForwardAndCancelCorrectly() throws Exception {
        ServerPlayer player = allocateShell(ServerPlayer.class);
        Mob zombie = allocateShell(Zombie.class);
        // Assign EntityType.ZOMBIE on the shell so builtInRegistryHolder().key() works inside the bridge
        setField(zombie, net.minecraft.world.entity.Entity.class, "type", EntityType.ZOMBIE);

        ResourceKey<EntityType<?>> zombieKey = EntityType.ZOMBIE.builtInRegistryHolder().key();
        ResourceKey<EntityType<?>> ignisKey = ResourceKey.create(
                Registries.ENTITY_TYPE,
                ResourceLocation.fromNamespaceAndPath("cataclysm", "ignis")
        );

        AtomicBoolean ignisListenerFired = new AtomicBoolean(false);
        AtomicInteger globalAttemptCount = new AtomicInteger(0);
        AtomicBoolean successFired = new AtomicBoolean(false);
        AtomicReference<String> observedAttackId = new AtomicReference<>();

        try {
            // Targeted cancel for cataclysm:ignis
            HollowParryKubeJSEvents.PARRY_ATTEMPT.listenJava(ScriptType.SERVER, ignisKey, e -> {
                ignisListenerFired.set(true);
                ParryAttemptKubeEvent ke = (ParryAttemptKubeEvent) e;
                observedAttackId.set(ke.getAttackId());
                throw EventResult.Type.INTERRUPT_FALSE.exit(null, null);
            });

            // Global listener sees all parry attempts
            HollowParryKubeJSEvents.PARRY_ATTEMPT.listenJava(ScriptType.SERVER, null, e -> {
                globalAttemptCount.incrementAndGet();
                return null;
            });

            // Verify targeted cancel for ignis
            ParryAttemptEvent ignisAttempt = new ParryAttemptEvent(
                    player, zombie, ParrySource.ANIMATED_RULE, true, "SWING_ATTACK", "vertical_slash",
                    2, false, true, false, 3, 2, 180, 0.26, 0.56, 0.32, new Vec3(1.0, 1.5, 2.0)
            );
            ParryAttemptKubeEvent ignisKube = new ParryAttemptKubeEvent(ignisAttempt, ignisKey.location());
            assertEquals("cataclysm:ignis", ignisKube.getAttackerId());
            ignisKube.setHitstopTicks(7);
            ignisKube.setClashPoint(9.0, 8.0, 7.0);
            assertEquals(7, ignisAttempt.getHitstopTicks());
            assertEquals(new Vec3(9.0, 8.0, 7.0), ignisAttempt.getClashPoint());

            EventResult ignisResult = HollowParryKubeJSEvents.PARRY_ATTEMPT.post(ignisKube, ignisKey);
            ignisResult.applyCancel(ignisAttempt);
            assertTrue(ignisListenerFired.get());
            assertEquals("SWING_ATTACK", observedAttackId.get());
            assertTrue(ignisAttempt.isCanceled());

            // Verify bridge forwarding for real EntityType.ZOMBIE (must NOT trigger ignis targeted listener,
            // MUST trigger global listener without cancelling)
            ignisListenerFired.set(false);
            ParryAttemptEvent zombieAttempt = new ParryAttemptEvent(
                    player, zombie, ParrySource.STRIKE_AFTER_SWING, true, null, null,
                    1, false, true, true, 3, 2, 180, 0.26, 0.56, 0.32, Vec3.ZERO
            );
            HollowParryKubeJSBridge.onParryAttempt(zombieAttempt);
            assertFalse(ignisListenerFired.get());
            assertEquals(1, globalAttemptCount.get());
            assertFalse(zombieAttempt.isCanceled());

            // Verify bridge forwarding for ParrySuccessEvent
            HollowParryKubeJSEvents.PARRY_SUCCESS.listenJava(ScriptType.SERVER, zombieKey, e -> {
                ParrySuccessKubeEvent se = (ParrySuccessKubeEvent) e;
                successFired.set("minecraft:zombie".equals(se.getAttackerId()) && se.getParryStreak() == 4);
                return null;
            });
            ParrySuccessEvent success = new ParrySuccessEvent(
                    player, zombie, ParrySource.STRIKE_AFTER_SWING, true, null, null,
                    4, false, true, true, 3, 5, new Vec3(1.0, 2.0, 3.0)
            );
            HollowParryKubeJSBridge.onParrySuccess(success);
            assertTrue(successFired.get());

            // Verify bridge forwarding & cancellation for ParryTelegraphEvent
            HollowParryKubeJSEvents.PARRY_TELEGRAPH.listenJava(ScriptType.SERVER, zombieKey, e -> {
                ParryTelegraphKubeEvent te = (ParryTelegraphKubeEvent) e;
                assertEquals("minecraft:zombie", te.getAttackerId());
                throw EventResult.Type.INTERRUPT_FALSE.exit(null, null);
            });
            ParryTelegraphEvent telegraph = new ParryTelegraphEvent(zombie, ParrySource.STRIKE_AFTER_SWING, null, null);
            HollowParryKubeJSBridge.onParryTelegraph(telegraph);
            assertTrue(telegraph.isCanceled());

            // Verify NeoForge bus can register and post ParrySuccessEvent cleanly
            AtomicBoolean busFired = new AtomicBoolean(false);
            var listener = (java.util.function.Consumer<ParrySuccessEvent>) e -> busFired.set(true);
            NeoForge.EVENT_BUS.addListener(listener);
            try {
                NeoForge.EVENT_BUS.post(success);
                assertTrue(busFired.get());
            } finally {
                NeoForge.EVENT_BUS.unregister(listener);
            }
        } finally {
            HollowParryKubeJSEvents.PARRY_ATTEMPT.clear(ScriptType.SERVER);
            HollowParryKubeJSEvents.PARRY_SUCCESS.clear(ScriptType.SERVER);
            HollowParryKubeJSEvents.PARRY_TELEGRAPH.clear(ScriptType.SERVER);
        }
    }

    @Test
    void configDefaultsAndSwingClashPayloadCodecMatchRequirements() {
        assertFalse(HollowParryConfig.SERVER.allowBareHandParry.getDefault());
        assertEquals(1.0, HollowParryConfig.SERVER.minAttackStrength.getDefault(), 1.0E-6);
        assertFalse(HollowParryConfig.SERVER.showParryTelegraph.getDefault());
        assertFalse(HollowParryConfig.CLIENT.enableTelegraphVfx.getDefault());

        ByteBuf buf = Unpooled.buffer();
        try {
            SwingClashPayload original = new SwingClashPayload(0.75F);
            SwingClashPayload.STREAM_CODEC.encode(buf, original);
            SwingClashPayload decoded = SwingClashPayload.STREAM_CODEC.decode(buf);
            assertEquals(0.75F, decoded.clientAttackStrength(), 1.0E-6F);
        } finally {
            buf.release();
        }
    }
}
