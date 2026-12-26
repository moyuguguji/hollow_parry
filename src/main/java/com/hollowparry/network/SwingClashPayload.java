package com.hollowparry.network;

import com.hollowparry.HollowParryMod;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Sent from client to server when the player left-clicks empty air with a melee weapon,
 * allowing Hollow Knight-style safe-distance blade clashes against incoming mob swings.
 */
public record SwingClashPayload() implements CustomPacketPayload {
    public static final Type<SwingClashPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(HollowParryMod.MOD_ID, "swing_clash")
    );

    public static final StreamCodec<ByteBuf, SwingClashPayload> STREAM_CODEC =
            StreamCodec.unit(new SwingClashPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
