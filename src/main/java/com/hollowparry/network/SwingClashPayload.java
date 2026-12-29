package com.hollowparry.network;

import com.hollowparry.HollowParryMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Sent from client to server when the player left-clicks empty air with a melee weapon,
 * carrying the client-side attack strength scale at click time so air-swing cooldown
 * checks match what the player sees.
 */
public record SwingClashPayload(float clientAttackStrength) implements CustomPacketPayload {
    public static final Type<SwingClashPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(HollowParryMod.MOD_ID, "swing_clash")
    );

    public static final StreamCodec<ByteBuf, SwingClashPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.FLOAT,
            SwingClashPayload::clientAttackStrength,
            SwingClashPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
