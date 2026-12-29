package com.hollowparry.api;

/**
 * Identifies which subsystem detected the mob melee attack being parried.
 */
public enum ParrySource {
    /**
     * Vanilla or modded mob attack intercepted via StrikeAfterSwing's delayed swing queue.
     */
    STRIKE_AFTER_SWING("strike_after_swing"),

    /**
     * Animated boss or mob attack matched via a data-driven rule in
     * {@code data/<namespace>/hollow_parry/attack_rules/*.json}.
     */
    ANIMATED_RULE("animated_rule");

    private final String id;

    ParrySource(String id) {
        this.id = id;
    }

    public String getId() {
        return id;
    }
}
