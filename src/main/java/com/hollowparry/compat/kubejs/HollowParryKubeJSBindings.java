package com.hollowparry.compat.kubejs;

import com.hollowparry.api.HollowParryAPI;
import com.hollowparry.data.AttackParryRule.EntityAttackRuleSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Global {@code HollowParry} binding exposed to KubeJS scripts.
 */
public final class HollowParryKubeJSBindings {
    public static final HollowParryKubeJSBindings INSTANCE = new HollowParryKubeJSBindings();

    private HollowParryKubeJSBindings() {
    }

    public boolean isPlayerInvulnerable(@Nullable Player player) {
        return player instanceof ServerPlayer sp && HollowParryAPI.isPlayerParryInvulnerable(sp);
    }

    public void grantParryInvulnerability(@Nullable Player player, int ticks) {
        if (player instanceof ServerPlayer sp) {
            HollowParryAPI.grantParryInvulnerability(sp, ticks);
        }
    }

    public int getParryStreak(@Nullable Player player) {
        return player instanceof ServerPlayer sp ? HollowParryAPI.getParryStreak(sp) : 0;
    }

    public boolean isMobFrozen(@Nullable LivingEntity entity) {
        return entity instanceof Mob mob && HollowParryAPI.isMobHitstopFrozen(mob);
    }

    public boolean isValidParryWeapon(@Nullable ItemStack stack) {
        return HollowParryAPI.isValidParryWeapon(stack);
    }

    public boolean isMobParryable(@Nullable LivingEntity entity) {
        return entity instanceof Mob mob && HollowParryAPI.isMobParryable(mob);
    }

    public Set<String> getAttackRuleIds() {
        return HollowParryAPI.getLoadedAttackRules().keySet();
    }

    public boolean hasAttackRule(@Nullable String entityId) {
        return HollowParryAPI.getEntityAttackRule(entityId) != null;
    }

    @Nullable
    public EntityAttackRuleSet getEntityAttackRule(@Nullable String entityId) {
        return HollowParryAPI.getEntityAttackRule(entityId);
    }
}
