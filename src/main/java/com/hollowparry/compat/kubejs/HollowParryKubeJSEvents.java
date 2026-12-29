package com.hollowparry.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.TargetedEventHandler;
import dev.latvian.mods.kubejs.plugin.builtin.event.EntityEvents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;

/**
 * KubeJS 7.2 event group definition for Hollow Parry.
 *
 * <p>Registered as {@code HollowParryEvents} in {@code server_scripts}:</p>
 * <ul>
 *   <li>{@code HollowParryEvents.parryAttempt([entityTypeOrId], event => ...)} (cancellable)</li>
 *   <li>{@code HollowParryEvents.parrySuccess([entityTypeOrId], event => ...)}</li>
 *   <li>{@code HollowParryEvents.parryTelegraph([entityTypeOrId], event => ...)} (cancellable)</li>
 * </ul>
 */
public interface HollowParryKubeJSEvents {
    EventGroup GROUP = EventGroup.of("HollowParryEvents");

    TargetedEventHandler<ResourceKey<EntityType<?>>> PARRY_ATTEMPT = GROUP
            .server("parryAttempt", () -> ParryAttemptKubeEvent.class)
            .hasResult()
            .supportsTarget(EntityEvents.TARGET);

    TargetedEventHandler<ResourceKey<EntityType<?>>> PARRY_SUCCESS = GROUP
            .server("parrySuccess", () -> ParrySuccessKubeEvent.class)
            .supportsTarget(EntityEvents.TARGET);

    TargetedEventHandler<ResourceKey<EntityType<?>>> PARRY_TELEGRAPH = GROUP
            .server("parryTelegraph", () -> ParryTelegraphKubeEvent.class)
            .hasResult()
            .supportsTarget(EntityEvents.TARGET);
}
