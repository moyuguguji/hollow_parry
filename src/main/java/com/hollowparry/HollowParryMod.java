package com.hollowparry;

import com.hollowparry.compat.kubejs.HollowParryKubeJSBridge;
import com.hollowparry.config.HollowParryConfig;
import com.hollowparry.network.HollowParryNetworking;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(HollowParryMod.MOD_ID)
public final class HollowParryMod {
    public static final String MOD_ID = "hollow_parry";
    public static final Logger LOGGER = LogUtils.getLogger();

    public HollowParryMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.SERVER, HollowParryConfig.SERVER_SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, HollowParryConfig.CLIENT_SPEC);
        modEventBus.addListener(HollowParryNetworking::registerPayloads);
        if (ModList.get().isLoaded("kubejs")) {
            HollowParryKubeJSBridge.register();
        }
    }
}
