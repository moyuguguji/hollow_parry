package com.hollowparry.data;

import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Immutable data-driven attack parry rule definitions loaded from
 * {@code data/<namespace>/hollow_parry/attack_rules/*.json}.
 */
public final class AttackParryRule {
    private AttackParryRule() {
    }

    public record ParryTickWindow(
            int startTick,
            int hitTick,
            int windowIndex,
            @Nullable String label
    ) {
        public boolean contains(int tick) {
            return tick >= startTick && tick <= hitTick;
        }
    }

    public record AttackMoveRule(
            String id,
            @Nullable String label,
            boolean parryable,
            List<ParryTickWindow> windows,
            @Nullable Boolean freezeMobOverride,
            @Nullable Double reachBonusOverride
    ) {
        @Nullable
        public ParryTickWindow findActiveWindow(int currentTick) {
            if (!parryable || windows.isEmpty()) {
                return null;
            }
            for (ParryTickWindow window : windows) {
                if (window.contains(currentTick)) {
                    return window;
                }
            }
            return null;
        }
    }

    public record EntityAttackRuleSet(
            String entityId,
            String provider,
            boolean freezeMobOnParry,
            double reachBonus,
            int damageImmuneGraceTicks,
            Map<String, AttackMoveRule> attacks
    ) {
        @Nullable
        public AttackMoveRule getMoveRule(String attackId) {
            if (attackId == null) {
                return null;
            }
            return attacks.get(attackId);
        }

        public EntityAttackRuleSet mergeWith(EntityAttackRuleSet override, boolean replace) {
            if (replace) {
                return override;
            }
            Map<String, AttackMoveRule> merged = new LinkedHashMap<>(this.attacks);
            merged.putAll(override.attacks);
            String resolvedProvider = !"auto".equals(override.provider) ? override.provider : this.provider;
            return new EntityAttackRuleSet(
                    this.entityId,
                    resolvedProvider,
                    override.freezeMobOnParry,
                    override.reachBonus,
                    override.damageImmuneGraceTicks,
                    Collections.unmodifiableMap(merged)
            );
        }
    }
}
