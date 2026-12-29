package com.hollowparry.api.event;

import com.hollowparry.api.ParrySource;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Fired on {@link net.neoforged.neoforge.common.NeoForge#EVENT_BUS} on the logical server
 * when a mob's melee attack enters its active parryable clash window and is about to broadcast
 * the white glint telegraph to nearby players.
 *
 * <p>Cancelling this event suppresses the telegraph glint packet for that attack window.</p>
 */
public class ParryTelegraphEvent extends Event implements ICancellableEvent {
    private final Mob attacker;
    private final ParrySource source;
    @Nullable
    private final String attackId;
    @Nullable
    private final String windowLabel;

    public ParryTelegraphEvent(
            Mob attacker,
            ParrySource source,
            @Nullable String attackId,
            @Nullable String windowLabel
    ) {
        this.attacker = Objects.requireNonNull(attacker, "attacker");
        this.source = Objects.requireNonNull(source, "source");
        this.attackId = attackId;
        this.windowLabel = windowLabel;
    }

    public Mob getAttacker() {
        return attacker;
    }

    public ParrySource getSource() {
        return source;
    }

    @Nullable
    public String getAttackId() {
        return attackId;
    }

    @Nullable
    public String getWindowLabel() {
        return windowLabel;
    }
}
