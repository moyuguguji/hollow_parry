package com.hollowparry.compat.kubejs;

import com.hollowparry.api.ParrySource;
import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingRegistry;

/**
 * KubeJS 7.2 plugin entrypoint registered via {@code kubejs.plugins.txt}.
 */
public class HollowParryKubeJSPlugin implements KubeJSPlugin {
    @Override
    public void registerEvents(EventGroupRegistry registry) {
        registry.register(HollowParryKubeJSEvents.GROUP);
    }

    @Override
    public void registerBindings(BindingRegistry bindings) {
        if (bindings.type().isServer()) {
            bindings.add("HollowParry", HollowParryKubeJSBindings.INSTANCE);
            bindings.add("ParrySource", ParrySource.class);
        }
    }
}
