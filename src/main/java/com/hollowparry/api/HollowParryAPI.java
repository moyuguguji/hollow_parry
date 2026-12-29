package com.hollowparry.api;

import com.hollowparry.combat.ParryManager;
import com.hollowparry.data.AttackParryRule.EntityAttackRuleSet;
import com.hollowparry.data.AttackRuleManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Public Java API facade for addons and scripting integrations (such as KubeJS).
 */
public final class HollowParryAPI {
    private HollowParryAPI() {
    }

    public static boolean isPlayerParryInvulnerable(ServerPlayer player) {
        return ParryManager.hasParryInvulnerability(player);
    }

    public static void grantParryInvulnerability(ServerPlayer player, int ticks) {
        ParryManager.grantParryInvulnerability(player, ticks);
    }

    public static int getParryStreak(ServerPlayer player) {
        return ParryManager.getParryStreak(player);
    }

    public static boolean isMobHitstopFrozen(Mob mob) {
        return ParryManager.isMobFrozen(mob);
    }

    public static boolean isValidParryWeapon(ItemStack stack) {
        return ParryManager.isValidParryWeapon(stack);
    }

    public static boolean isMobParryable(Mob mob) {
        return ParryManager.isMobParryable(mob);
    }

    public static Map<String, EntityAttackRuleSet> getLoadedAttackRules() {
        return AttackRuleManager.getAllRules();
    }

    @Nullable
    public static EntityAttackRuleSet getEntityAttackRule(String entityId) {
        if (entityId == null) {
            return null;
        }
        return AttackRuleManager.getAllRules().get(entityId);
    }
}
