package com.hollowparry.client;

import com.hollowparry.HollowParryMod;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client-only mod entrypoint that registers NeoForge's built-in {@link ConfigurationScreen},
 * enabling in-game configuration editing inside both NeoForge's Mods screen and {@code neo_mod_menu}.
 */
@Mod(value = HollowParryMod.MOD_ID, dist = Dist.CLIENT)
public final class HollowParryClientMod {
    public HollowParryClientMod(ModContainer modContainer) {
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }
}
