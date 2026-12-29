package com.hollowparry.compat.kubejs;

import com.hollowparry.api.event.ParryAttemptEvent;
import com.hollowparry.api.event.ParrySuccessEvent;
import com.hollowparry.api.event.ParryTelegraphEvent;
import dev.latvian.mods.kubejs.event.EventResult;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.common.NeoForge;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bridges native NeoForge parry events to KubeJS {@link HollowParryKubeJSEvents}.
 * Only loaded when KubeJS is present.
 */
public final class HollowParryKubeJSBridge {
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private HollowParryKubeJSBridge() {
    }

    public static void register() {
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(HollowParryKubeJSBridge::onParryAttempt);
        NeoForge.EVENT_BUS.addListener(HollowParryKubeJSBridge::onParrySuccess);
        NeoForge.EVENT_BUS.addListener(HollowParryKubeJSBridge::onParryTelegraph);
    }

    public static void onParryAttempt(ParryAttemptEvent event) {
        ResourceKey<EntityType<?>> attackerKey = event.getAttacker().getType().builtInRegistryHolder().key();
        if (!HollowParryKubeJSEvents.PARRY_ATTEMPT.hasListeners(attackerKey)) {
            return;
        }
        ResourceLocation attackerId = attackerKey == null ? null : attackerKey.location();
        EventResult result = HollowParryKubeJSEvents.PARRY_ATTEMPT.post(
                new ParryAttemptKubeEvent(event, attackerId),
                attackerKey
        );
        result.applyCancel(event);
    }

    public static void onParrySuccess(ParrySuccessEvent event) {
        ResourceKey<EntityType<?>> attackerKey = event.getAttacker().getType().builtInRegistryHolder().key();
        if (!HollowParryKubeJSEvents.PARRY_SUCCESS.hasListeners(attackerKey)) {
            return;
        }
        ResourceLocation attackerId = attackerKey == null ? null : attackerKey.location();
        HollowParryKubeJSEvents.PARRY_SUCCESS.post(
                new ParrySuccessKubeEvent(event, attackerId),
                attackerKey
        );
    }

    public static void onParryTelegraph(ParryTelegraphEvent event) {
        ResourceKey<EntityType<?>> attackerKey = event.getAttacker().getType().builtInRegistryHolder().key();
        if (!HollowParryKubeJSEvents.PARRY_TELEGRAPH.hasListeners(attackerKey)) {
            return;
        }
        ResourceLocation attackerId = attackerKey == null ? null : attackerKey.location();
        EventResult result = HollowParryKubeJSEvents.PARRY_TELEGRAPH.post(
                new ParryTelegraphKubeEvent(event, attackerId),
                attackerKey
        );
        result.applyCancel(event);
    }
}
